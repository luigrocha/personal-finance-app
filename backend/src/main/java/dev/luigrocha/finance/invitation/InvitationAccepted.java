package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.SpaceRole;

/** Published inside the transaction after a user accepted an invitation and became member {@code memberId}. */
public record InvitationAccepted(Long spaceId, Long invitationId, Long memberId, Long userId, SpaceRole role) {
}
