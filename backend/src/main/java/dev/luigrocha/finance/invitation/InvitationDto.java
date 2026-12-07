package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.AccountScope;
import dev.luigrocha.finance.space.SpaceRole;
import java.time.Instant;
import java.util.List;

/**
 * An invitation as shown to the space's managers.
 *
 * @param status    PENDING, ACCEPTED, REVOKED or EXPIRED (a pending one past {@code expiresAt} is EXPIRED)
 * @param invitedBy display name of whoever created it
 * @param link      the acceptance link: only in the response that creates the invitation (the token is not stored)
 */
public record InvitationDto(Long id, String email, SpaceRole role, AccountScope accountScope, List<Long> accountIds,
                            InvitationStatus status, String invitedBy, Instant createdAt, Instant expiresAt,
                            Instant acceptedAt, String link) {
}
