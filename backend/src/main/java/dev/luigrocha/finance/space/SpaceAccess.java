package dev.luigrocha.finance.space;

import java.util.Optional;

/**
 * Resolves the current user's membership of a space. Empty when the space does not exist <em>or</em> the user is not
 * a member: callers answer 404 in both cases so existence is never leaked.
 */
public interface SpaceAccess {

    Optional<SpaceMembership> membershipOf(Long spaceId);

    /** The member's effective permissions; by default the role's (test slices have no overrides). */
    default EffectivePermissions permissionsOf(SpaceMembership membership) {
        return EffectivePermissions.defaults(membership.role());
    }
}
