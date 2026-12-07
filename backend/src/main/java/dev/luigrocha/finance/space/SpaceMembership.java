package dev.luigrocha.finance.space;

/**
 * The current user's verified membership of the space addressed by the request.
 *
 * @param memberId id of the {@code space_member} row (null in tests that only simulate a membership)
 */
public record SpaceMembership(Long spaceId, Long userId, SpaceRole role, Long memberId) {

    public SpaceMembership(Long spaceId, Long userId, SpaceRole role) {
        this(spaceId, userId, role, null);
    }
}
