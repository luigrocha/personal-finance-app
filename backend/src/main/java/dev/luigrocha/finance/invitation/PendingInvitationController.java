package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.config.SecurityMode;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /api/v1/auth/pending-invitation {token}} → 204, called by the invitation page right before it sends a
 * not-logged-in user to the login (security review 2, N1). Stores only the token's SHA-256 in the HTTP session (see
 * {@link PendingInvitationSession}); nothing is looked up, so the answer says nothing about the link. Public (the
 * caller is not logged in yet), CSRF-protected like every POST, in the strict rate-limit bucket ({@code /api/v1/auth}).
 * A no-op in {@code permit-all} mode, which has no sign-up and no session.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
public class PendingInvitationController {

    private final PendingInvitationSession pending;
    private final boolean enabled;

    public PendingInvitationController(PendingInvitationSession pending, AppProperties props) {
        this.pending = pending;
        this.enabled = props.security().mode() != SecurityMode.PERMIT_ALL;
    }

    @PostMapping("/pending-invitation")
    public ResponseEntity<Void> remember(@Valid @RequestBody InvitationTokenRequest body, HttpServletRequest request) {
        if (enabled) {
            pending.remember(request, body.token());
        }
        return ResponseEntity.noContent().build();
    }
}
