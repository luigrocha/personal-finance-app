package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.SpaceRole;

/** Published inside the transaction after an invitation was created; {@code maskedEmail} like {@code a***@example.com}. */
public record InvitationCreated(Long spaceId, Long invitationId, String maskedEmail, SpaceRole role) {
}
