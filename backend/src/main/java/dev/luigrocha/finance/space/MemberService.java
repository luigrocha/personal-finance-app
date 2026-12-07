package dev.luigrocha.finance.space;

import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.error.ForbiddenException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.user.MeResponse;
import dev.luigrocha.finance.user.UserService;
import java.time.Clock;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Members of the current space and their permissions (ADR 0011). Invariants: a space always keeps at least one OWNER;
 * nobody grants more than they have (role, section level or accounts); an ADMIN never modifies or removes an OWNER;
 * an OWNER always has the full role defaults (no overrides, every account).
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
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public MemberService(SpaceMemberRepository members, MemberPermissionRepository overrides,
                         MemberAccountRepository selectedAccounts, SpaceAccessService access,
                         SpaceAccounts spaceAccounts, CurrentSpace currentSpace, UserService users, Clock clock) {
        this.members = members;
        this.overrides = overrides;
        this.selectedAccounts = selectedAccounts;
        this.access = access;
        this.spaceAccounts = spaceAccounts;
        this.currentSpace = currentSpace;
        this.users = users;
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

        SpaceRole role = request.role() != null ? request.role() : target.getRole();
        if (role != target.getRole()) {
            if (role.outranks(actor.role())) {
                throw new ForbiddenException("You cannot grant a role above your own");
            }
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
        return toDto(target, users.profiles(List.of(target.getUserId())).get(target.getUserId()));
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

    /** Adds a user to a space with a role. Invitations are phase 4: today only tests call this. */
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
        Set<Long> ofSpace = spaceAccounts.accountIdsIn(currentSpace.id());
        for (Long id : ids) {
            if (id == null || !ofSpace.contains(id) || !actor.canSeeAccount(id)) {
                throw new NotFoundException("Account", id); // hidden or of another space: as if it did not exist
            }
        }
        selectedAccounts.deleteByMemberId(target.getId());
        ids.forEach(id -> selectedAccounts.save(new MemberAccount(target.getId(), id)));
        target.changeAccountScope(AccountScope.SELECTED);
    }

    private void requireAnotherOwner(SpaceMember owner) {
        if (members.countBySpaceIdAndRole(owner.getSpaceId(), SpaceRole.OWNER) <= 1) {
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
