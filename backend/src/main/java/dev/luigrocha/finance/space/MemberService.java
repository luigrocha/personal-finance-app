package dev.luigrocha.finance.space;

import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.error.ForbiddenException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.user.MeResponse;
import dev.luigrocha.finance.user.UserService;
import java.time.Clock;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Members of the current space and their permissions (ADR 0011). Invariants: a space always keeps at least one OWNER;
 * nobody grants more than they have (a role whose defaults exceed their own levels, a section level or accounts —
 * ADR 0013); an ADMIN never modifies or removes an OWNER; an OWNER always has the full role defaults (no overrides,
 * every account). Changes publish {@link MemberUpdated} / {@link MemberRemoved} for the audit log.
 */
@Service
public class MemberService {

    private final SpaceMemberRepository members;
    private final MemberPermissionRepository overrides;
    private final MemberAccountRepository selectedAccounts;
    private final SpaceAccessService access;
    private final SpaceAccounts spaceAccounts;
    private final CurrentSpace currentSpace;
    private final UserService users;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public MemberService(SpaceMemberRepository members, MemberPermissionRepository overrides,
                         MemberAccountRepository selectedAccounts, SpaceAccessService access,
                         SpaceAccounts spaceAccounts, CurrentSpace currentSpace, UserService users,
                         ApplicationEventPublisher events, Clock clock) {
        this.members = members;
        this.overrides = overrides;
        this.selectedAccounts = selectedAccounts;
        this.access = access;
        this.spaceAccounts = spaceAccounts;
        this.currentSpace = currentSpace;
        this.users = users;
        this.events = events;
        this.clock = clock;
    }

    /** The caller's own role and effective permissions. */
    @Transactional(readOnly = true)
    public MyPermissionsDto me() {
        SpaceMembership m = currentSpace.member();
        EffectivePermissions p = currentSpace.permissions();
        return new MyPermissionsDto(m.memberId(), p.role(), p.levels(), p.accountScope(), sorted(p.accountIds()));
    }

    @Transactional(readOnly = true)
    public List<MemberDto> list() {
        List<SpaceMember> all = members.findBySpaceIdOrderByIdAsc(currentSpace.id());
        Map<Long, MeResponse> profiles = users.profiles(all.stream().map(SpaceMember::getUserId).toList());
        return all.stream().map(m -> toDto(m, profiles.get(m.getUserId()))).toList();
    }

    @Transactional
    public MemberDto update(Long memberId, UpdateMemberRequest request) {
        EffectivePermissions actor = currentSpace.permissions();
        SpaceMember target = require(memberId);
        if (target.getRole() == SpaceRole.OWNER && actor.role() != SpaceRole.OWNER) {
            throw new ForbiddenException("Only an owner can change an owner");
        }
        if (target.getUserId().equals(currentSpace.member().userId()) && actor.role() != SpaceRole.OWNER) {
            // Otherwise an admin restricted by an owner could lift their own restrictions ({"overrides": {}}).
            throw new ForbiddenException("Only an owner can change their own permissions; you can leave the space");
        }
        SpaceRole previousRole = target.getRole();
        EffectivePermissions before = access.permissionsOf(target);

        SpaceRole role = request.role() != null ? request.role() : target.getRole();
        if (role != target.getRole()) {
            requireGrantable(actor, role);
            if (target.getRole() == SpaceRole.OWNER) {
                requireAnotherOwner(target);
            }
            target.changeRole(role);
        }

        if (role == SpaceRole.OWNER) {
            // An owner always has the full defaults: drop any override or selection it had as another role.
            if (hasOverrides(request.overrides()) || request.accountScope() == AccountScope.SELECTED) {
                throw new BadRequestException("An owner always has full access: no overrides or account selection");
            }
            overrides.deleteByMemberId(target.getId());
            selectedAccounts.deleteByMemberId(target.getId());
            target.changeAccountScope(AccountScope.ALL);
        } else {
            if (request.overrides() != null) {
                replaceOverrides(target, role, request.overrides(), actor);
            } else if (request.role() != null) {
                normalizeOverrides(target, role);
            }
            if (request.accountScope() != null || request.accountIds() != null) {
                replaceAccounts(target, request, actor);
            }
        }
        members.saveAndFlush(target);
        EffectivePermissions after = access.permissionsOf(target);
        requireWithinActor(actor, after);
        boolean permissionsChanged = !before.overrides().equals(after.overrides());
        boolean accountsChanged = !before.accountIds().equals(after.accountIds());
        if (previousRole != role || permissionsChanged || accountsChanged) {
            events.publishEvent(new MemberUpdated(target.getSpaceId(), target.getId(), target.getUserId(),
                    previousRole, role, permissionsChanged, accountsChanged));
        }
        return toDto(target, users.profiles(List.of(target.getUserId())).get(target.getUserId()));
    }

    /**
     * Checks that the current member may give someone this role and these accounts (an invitation, ADR 0013):
     * the role rule of {@link EffectivePermissions#canGrantRole}, never more accounts than they see, and an owner
     * always with every account. Throws 403 / 400 / 404 (an account of another space or hidden) like an update.
     */
    @Transactional(readOnly = true)
    public void checkGrantable(SpaceRole role, AccountScope scope, Collection<Long> accountIds) {
        EffectivePermissions actor = currentSpace.permissions();
        requireGrantable(actor, role);
        if (scope == AccountScope.SELECTED) {
            if (role == SpaceRole.OWNER) {
                throw new BadRequestException("An owner always has full access: no account selection");
            }
            if (accountIds == null || accountIds.isEmpty()) {
                throw new BadRequestException("Select at least one account");
            }
            requireVisibleAccounts(new LinkedHashSet<>(accountIds), actor);
        } else if (actor.accountScope() != AccountScope.ALL) {
            throw new ForbiddenException("You cannot grant access to every account");
        }
    }

    /**
     * Whether {@code userId} is <em>still</em> a member of {@code spaceId} who could grant this role and these accounts
     * today: {@code MEMBERS EDIT}, {@link EffectivePermissions#canGrantRole}, and every selected account that still
     * exists visible to them (or, for every account, an unrestricted account scope). An owner always passes. Used to
     * re-check a pending invitation against its inviter's current rights (security review 2, N2): an invitation
     * never outlives the inviter's removal or demotion. Works on any space (no current space needed).
     */
    @Transactional(readOnly = true)
    public boolean couldGrant(Long spaceId, Long userId, SpaceRole role, AccountScope scope,
                              Collection<Long> accountIds) {
        Optional<SpaceMember> member = spaceId == null || userId == null ? Optional.empty()
                : members.findBySpaceIdAndUserId(spaceId, userId);
        if (member.isEmpty()) {
            return false;
        }
        EffectivePermissions p = access.permissionsOf(member.get());
        if (p.role() == SpaceRole.OWNER) {
            return true;
        }
        if (!p.allows(Section.MEMBERS, AccessLevel.EDIT) || !p.canGrantRole(role)) {
            return false;
        }
        if (scope != AccountScope.SELECTED) {
            return p.accountScope() == AccountScope.ALL;
        }
        Set<Long> existing = spaceAccounts.accountIdsIn(spaceId);
        return accountIds == null || accountIds.stream().filter(existing::contains).allMatch(p::canSeeAccount);
    }

    /** True when one of these users already belongs to the space. */
    @Transactional(readOnly = true)
    public boolean anyIsMember(Long spaceId, Collection<Long> userIds) {
        return userIds.stream().anyMatch(id -> members.findBySpaceIdAndUserId(spaceId, id).isPresent());
    }

    /**
     * Adds a user who accepted an invitation, with the invited role and accounts (already checked when the
     * invitation was created; an account deleted since then is simply not selected). 409 when already a member.
     */
    @Transactional
    public Long join(Long spaceId, Long userId, SpaceRole role, AccountScope scope, Collection<Long> accountIds) {
        if (members.findBySpaceIdAndUserId(spaceId, userId).isPresent()) {
            throw new ConflictException("You are already a member of this space");
        }
        SpaceMember member = new SpaceMember(spaceId, userId, role, clock.instant());
        if (scope == AccountScope.SELECTED && role != SpaceRole.OWNER) {
            member.changeAccountScope(AccountScope.SELECTED);
        }
        Long id = members.saveAndFlush(member).getId();
        if (member.getAccountScope() == AccountScope.SELECTED) {
            Set<Long> existing = spaceAccounts.accountIdsIn(spaceId);
            new LinkedHashSet<>(accountIds).stream().filter(existing::contains)
                    .forEach(accountId -> selectedAccounts.save(new MemberAccount(id, accountId)));
        }
        return id;
    }

    /** Removes a member; anyone may remove themselves (leave the space) unless they are its last owner. */
    @Transactional
    public void remove(Long memberId) {
        SpaceMembership me = currentSpace.member();
        EffectivePermissions actor = currentSpace.permissions();
        SpaceMember target = require(memberId);
        boolean self = target.getUserId().equals(me.userId());
        if (!self && !actor.allows(Section.MEMBERS, AccessLevel.EDIT)) {
            throw new ForbiddenException("You cannot remove other members of this space");
        }
        if (!self && target.getRole() == SpaceRole.OWNER && actor.role() != SpaceRole.OWNER) {
            throw new ForbiddenException("Only an owner can remove an owner");
        }
        if (target.getRole() == SpaceRole.OWNER) {
            requireAnotherOwner(target);
        }
        members.delete(target);
        members.flush();
        events.publishEvent(new MemberRemoved(target.getSpaceId(), target.getId(), target.getUserId(), self));
    }

    /**
     * A member whose scope is SELECTED just created an account: it is added to their selection, otherwise they could
     * not see what they created. Called by the account module.
     */
    @Transactional
    public void revealToCurrentMember(Long accountId) {
        SpaceMembership m = currentSpace.member();
        if (m.memberId() == null || currentSpace.visibleAccountIds().isEmpty()) {
            return;
        }
        if (!selectedAccounts.existsByMemberIdAndAccountId(m.memberId(), accountId)) {
            selectedAccounts.save(new MemberAccount(m.memberId(), accountId));
        }
    }

    /** Adds a user to a space with a role, unchecked: tests and fixtures only (users join through invitations). */
    @Transactional
    public Long addMember(Long spaceId, Long userId, SpaceRole role) {
        return members.save(new SpaceMember(spaceId, userId, role, clock.instant())).getId();
    }

    private void replaceOverrides(SpaceMember target, SpaceRole role, Map<Section, AccessLevel> requested,
                                  EffectivePermissions actor) {
        Map<Section, AccessLevel> kept = new EnumMap<>(Section.class);
        requested.forEach((section, level) -> {
            if (section == null || level == null) {
                throw new BadRequestException("Overrides need a section and a level");
            }
            if (!section.overridable()) {
                throw new BadRequestException(section + " follows the role and cannot be overridden");
            }
            if (!actor.level(section).atLeast(level)) {
                throw new ForbiddenException("You cannot grant " + level + " on " + section
                        + " (you have " + actor.level(section) + ")");
            }
            if (level != role.defaultLevel(section)) {
                kept.put(section, level);
            }
        });
        overrides.deleteByMemberId(target.getId());
        kept.forEach((section, level) -> overrides.save(new MemberPermission(target.getId(), section, level)));
    }

    /** After a role change, overrides that now equal the new role's defaults are dropped. */
    private void normalizeOverrides(SpaceMember target, SpaceRole role) {
        List<MemberPermission> current = overrides.findByMemberId(target.getId());
        List<MemberPermission> redundant = current.stream()
                .filter(p -> p.getLevel() == role.defaultLevel(p.getSection())).toList();
        overrides.deleteAll(redundant);
    }

    private void replaceAccounts(SpaceMember target, UpdateMemberRequest request, EffectivePermissions actor) {
        AccountScope scope = request.accountScope() != null ? request.accountScope()
                : target.getAccountScope();
        if (scope == AccountScope.ALL) {
            if (actor.accountScope() != AccountScope.ALL) {
                throw new ForbiddenException("You cannot grant access to every account");
            }
            selectedAccounts.deleteByMemberId(target.getId());
            target.changeAccountScope(AccountScope.ALL);
            return;
        }
        Set<Long> ids = new LinkedHashSet<>(request.accountIds() != null ? request.accountIds() : List.of());
        requireVisibleAccounts(ids, actor);
        selectedAccounts.deleteByMemberId(target.getId());
        ids.forEach(id -> selectedAccounts.save(new MemberAccount(target.getId(), id)));
        target.changeAccountScope(AccountScope.SELECTED);
    }

    private void requireVisibleAccounts(Set<Long> ids, EffectivePermissions actor) {
        Set<Long> ofSpace = spaceAccounts.accountIdsIn(currentSpace.id());
        for (Long id : ids) {
            if (id == null || !ofSpace.contains(id) || !actor.canSeeAccount(id)) {
                throw new NotFoundException("Account", id); // hidden or of another space: as if it did not exist
            }
        }
    }

    /**
     * Nobody but an owner leaves a member with more than they have themselves, in any section, whatever the request
     * changed: an override sent, an override removed (back to a higher role default) or a role change. Checked on
     * the result, so removing restrictions is covered too (security review #2, ADR 0013).
     */
    private static void requireWithinActor(EffectivePermissions actor, EffectivePermissions result) {
        if (actor.role() == SpaceRole.OWNER) {
            return;
        }
        for (Section s : Section.values()) {
            if (!actor.level(s).atLeast(result.level(s))) {
                throw new ForbiddenException("You cannot leave a member with " + result.level(s) + " on " + s
                        + " (you have " + actor.level(s) + ")");
            }
        }
    }

    private static void requireGrantable(EffectivePermissions actor, SpaceRole role) {
        if (!actor.canGrantRole(role)) {
            throw new ForbiddenException(role == SpaceRole.OWNER ? "Only an owner can grant the OWNER role"
                    : "You cannot grant the " + role + " role: its default levels exceed your own");
        }
    }

    private void requireAnotherOwner(SpaceMember owner) {
        // Locks the owner rows (SELECT ... FOR UPDATE) so two owners demoting or removing each other at the same
        // time are serialised: the second one sees a single owner and gets 409 (security review #11).
        if (members.lockBySpaceIdAndRole(owner.getSpaceId(), SpaceRole.OWNER).size() <= 1) {
            throw new ConflictException("A space needs at least one owner: make someone else owner first");
        }
    }

    private SpaceMember require(Long memberId) {
        return members.findByIdAndSpaceId(memberId, currentSpace.id())
                .orElseThrow(() -> new NotFoundException("Member", memberId));
    }

    private MemberDto toDto(SpaceMember m, MeResponse profile) {
        EffectivePermissions p = access.permissionsOf(m);
        return new MemberDto(m.getId(), m.getUserId(),
                profile != null ? profile.displayName() : null,
                profile != null ? profile.email() : null,
                profile != null ? profile.avatarUrl() : null,
                m.getRole(), p.overrides(), p.accountScope(), sorted(p.accountIds()), p.levels());
    }

    private static boolean hasOverrides(Map<Section, AccessLevel> requested) {
        return requested != null && !requested.isEmpty();
    }

    private static List<Long> sorted(Optional<Set<Long>> ids) {
        return ids.map(s -> s.stream().sorted().toList()).orElse(List.of());
    }
}
