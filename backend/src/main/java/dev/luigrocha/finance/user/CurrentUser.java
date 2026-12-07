package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.config.SecurityMode;
import java.util.Optional;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Resolves the id of the user making the request from the authenticated {@link AppPrincipal}
 * (Google or dev login). In {@code permit-all} mode there is no login and every request is the demo user.
 */
@Component
public class CurrentUser {

    private final AppProperties props;

    public CurrentUser(AppProperties props) {
        this.props = props;
    }

    public Long id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppPrincipal principal) {
            return principal.userId();
        }
        if (props.security().mode() == SecurityMode.PERMIT_ALL) {
            return props.demoUserId();
        }
        throw new AuthenticationCredentialsNotFoundException("No authenticated user");
    }

    /**
     * The email the identity provider vouches for: Google's {@code email} when {@code email_verified} is true, the
     * dev-login email (local only, trusted by definition). Empty in {@code permit-all} mode (no login) or when the
     * provider did not verify it. Used where an email proves who someone is (accepting an invitation, ADR 0013).
     */
    public Optional<String> verifiedEmail() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Object principal = auth == null ? null : auth.getPrincipal();
        if (principal instanceof DevLoginPrincipal dev) {
            return Optional.ofNullable(dev.email());
        }
        if (principal instanceof AppOidcUser oidc && Boolean.TRUE.equals(oidc.getEmailVerified())) {
            return Optional.ofNullable(oidc.getEmail());
        }
        return Optional.empty();
    }
}
