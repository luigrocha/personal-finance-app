package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.AppProperties;
import org.springframework.stereotype.Component;

/**
 * Resolves the id of the user making the request.
 *
 * <p>The MVP runs as a single demo user; once OAuth2 login is added this is the single place that will
 * read the authenticated principal from the {@code SecurityContext}.
 */
@Component
public class CurrentUser {

    private final AppProperties props;

    public CurrentUser(AppProperties props) {
        this.props = props;
    }

    public Long id() {
        return props.demoUserId();
    }
}
