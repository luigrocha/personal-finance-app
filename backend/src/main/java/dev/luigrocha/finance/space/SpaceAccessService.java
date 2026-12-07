package dev.luigrocha.finance.space;

import dev.luigrocha.finance.user.CurrentUser;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Production {@link SpaceAccess}: one indexed lookup on {@code space_member (space_id, user_id)} for the membership,
 * and (lazily, once per request) the member's overrides and account selection.
 */
@Service
public class SpaceAccessService implements SpaceAccess {

    private final SpaceMemberRepository members;
    private final MemberPermissionRepository overrides;
    private final MemberAccountRepository selectedAccounts;
    private final CurrentUser currentUser;

    public SpaceAccessService(SpaceMemberRepository members, MemberPermissionRepository overrides,
                              MemberAccountRepository selectedAccounts, CurrentUser currentUser) {
        this.members = members;
        this.overrides = overrides;
        this.selectedAccounts = selectedAccounts;
        this.currentUser = currentUser;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SpaceMembership> membershipOf(Long spaceId) {
        Long userId = currentUser.id();
        if (spaceId == null || userId == null) {
            return Optional.empty();
        }
        return members.findBySpaceIdAndUserId(spaceId, userId)
                .map(m -> new SpaceMembership(m.getSpaceId(), m.getUserId(), m.getRole(), m.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public EffectivePermissions permissionsOf(SpaceMembership membership) {
        if (membership.memberId() == null) {
            return EffectivePermissions.defaults(membership.role());
        }
        return members.findByIdAndSpaceId(membership.memberId(), membership.spaceId())
                .map(this::permissionsOf)
                // removed between the two lookups: nothing at all
                .orElseGet(() -> new EffectivePermissions(SpaceRole.VIEWER, none(), Optional.of(Set.of())));
    }

    EffectivePermissions permissionsOf(SpaceMember member) {
        Map<Section, AccessLevel> map = new EnumMap<>(Section.class);
        overrides.findByMemberId(member.getId()).forEach(p -> map.put(p.getSection(), p.getLevel()));
        Optional<Set<Long>> accounts = member.getAccountScope() == AccountScope.ALL ? Optional.empty()
                : Optional.of(selectedAccounts.findByMemberId(member.getId()).stream()
                        .map(MemberAccount::getAccountId).collect(Collectors.toSet()));
        return new EffectivePermissions(member.getRole(), map, accounts);
    }

    private static Map<Section, AccessLevel> none() {
        Map<Section, AccessLevel> map = new EnumMap<>(Section.class);
        Section.DATA.forEach(s -> map.put(s, AccessLevel.NONE));
        return map;
    }
}
