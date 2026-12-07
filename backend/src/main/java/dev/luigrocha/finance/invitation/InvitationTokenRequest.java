package dev.luigrocha.finance.invitation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The token of an invitation link, sent in a POST body rather than in the URL so it never lands in proxy access logs
 * (security review 2, N6). The service checks its exact format.
 */
public record InvitationTokenRequest(@NotBlank @Size(max = 64) String token) {
}
