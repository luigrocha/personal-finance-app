package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.SpaceRole;

/** Published inside the transaction after a pending invitation was revoked (explicitly or replaced by a new one). */
public record InvitationRevoked(Long spaceId, Long invitationId, String maskedEmail, SpaceRole role) {
}
