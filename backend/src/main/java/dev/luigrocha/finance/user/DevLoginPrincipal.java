package dev.luigrocha.finance.user;

import java.security.Principal;

/** Principal of a {@code dev-login} session (local development and E2E only). */
public record DevLoginPrincipal(Long userId, String email) implements AppPrincipal, Principal {

    @Override
    public String getName() {
        return email;
    }
}
