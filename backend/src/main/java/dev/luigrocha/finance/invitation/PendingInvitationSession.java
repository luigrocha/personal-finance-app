package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.common.error.BadRequestException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The invitation a not-yet-logged-in browser is following (security review 2, N1). The invitation page stores the
 * link's token here ({@code POST /api/v1/auth/pending-invitation}) right before the login; only its SHA-256 is kept,
 * in the server-side HTTP session. Spring changes the session id at login but keeps its attributes, so the login
 * callback (Google) or the dev login can read it: {@link InvitationLinkSignUpPolicy} lets a new user sign up only
 * when they are following that very invitation.
 */
@Component
class PendingInvitationSession {

    static final String ATTRIBUTE = PendingInvitationSession.class.getName() + ".tokenHash";

    /** Remembers the token of the link being followed; a malformed token is 400 and nothing is stored. */
    void remember(HttpServletRequest request, String token) {
        if (!InvitationTokens.wellFormed(token)) {
            throw new BadRequestException("Malformed invitation link");
        }
        request.getSession(true).setAttribute(ATTRIBUTE, InvitationTokens.hash(token));
    }

    /** SHA-256 of the token remembered in the current request's session, if any. */
    Optional<String> currentHash() {
        return session().map(s -> s.getAttribute(ATTRIBUTE)).filter(String.class::isInstance).map(String.class::cast);
    }

    /** Forgets it (the invitation was accepted). */
    void forget() {
        session().ifPresent(s -> s.removeAttribute(ATTRIBUTE));
    }

    private static Optional<HttpSession> session() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            try {
                return Optional.ofNullable(attributes.getRequest().getSession(false));
            } catch (IllegalStateException invalidated) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }
}
