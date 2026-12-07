package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.AppProperties;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * {@code app.security.allowed-emails} ({@code APP_SECURITY_ALLOWED_EMAILS}): a comma-separated list of emails
 * ({@code ana@example.com}) and domains ({@code @example.com}). Empty (default) lets anyone sign up; otherwise only a
 * <em>verified</em> email on the list may.
 */
@Component
public class AllowListSignUpPolicy implements SignUpPolicy {

    private final List<String> entries;

    public AllowListSignUpPolicy(AppProperties props) {
        this.entries = props.security().allowedEmails().stream().map(e -> e.toLowerCase(Locale.ROOT)).toList();
    }

    public boolean open() {
        return entries.isEmpty();
    }

    @Override
    public boolean isAllowed(String email, boolean verified) {
        if (open()) {
            return true;
        }
        if (email == null || !verified) {
            return false;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        int at = normalized.lastIndexOf('@');
        String domain = at < 0 ? null : normalized.substring(at);
        return entries.stream().anyMatch(e -> e.startsWith("@") ? e.equals(domain) : e.equals(normalized));
    }
}
