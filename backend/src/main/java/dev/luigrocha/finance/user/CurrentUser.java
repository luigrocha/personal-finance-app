package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.config.SecurityMode;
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
}
