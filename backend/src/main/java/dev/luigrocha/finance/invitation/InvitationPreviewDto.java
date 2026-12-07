package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.SpaceRole;
import java.time.Instant;

/**
 * What the holder of a valid link sees before accepting.
 *
 * @param invitedBy display name of whoever invited
 * @param email     the invited address, masked ({@code a***@example.com})
 */
public record InvitationPreviewDto(String spaceName, String invitedBy, SpaceRole role, String email,
                                   Instant expiresAt, InvitationStatus status) {
}
