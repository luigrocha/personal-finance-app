package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.SpaceRole;

/**
 * Published inside the transaction after a pending invitation was revoked: explicitly, replaced by a new one
 * ({@code reason} null), or automatically because its inviter can no longer grant it ({@code reason}
 * {@value #INVITER_NO_LONGER_ALLOWED}, security review 2, N2).
 */
public record InvitationRevoked(Long spaceId, Long invitationId, String maskedEmail, SpaceRole role, String reason) {

    public static final String INVITER_NO_LONGER_ALLOWED = "INVITER_NO_LONGER_ALLOWED";

    public boolean automatic() {
        return reason != null;
    }
}
