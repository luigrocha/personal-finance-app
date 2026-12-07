package dev.luigrocha.finance.space;

/** The current user's verified membership of the space addressed by the request. */
public record SpaceMembership(Long spaceId, Long userId, SpaceRole role) {
}
