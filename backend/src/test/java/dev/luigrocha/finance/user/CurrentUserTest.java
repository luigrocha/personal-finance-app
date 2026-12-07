package dev.luigrocha.finance.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.common.config.SecurityMode;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class CurrentUserTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void readsTheAppPrincipal() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new DevLoginPrincipal(55L, "dana@example.com"), null, List.of()));

        assertThat(new CurrentUser(TestProps.of(SecurityMode.OAUTH)).id()).isEqualTo(55L);
        assertThat(new CurrentUser(TestProps.of(SecurityMode.PERMIT_ALL)).id()).isEqualTo(55L);
    }

    @Test
    void permitAllWithoutLoginIsTheDemoUser() {
        assertThat(new CurrentUser(TestProps.of(SecurityMode.PERMIT_ALL)).id()).isEqualTo(1L);
    }

    @Test
    void authenticatedModesWithoutLoginFail() {
        assertThatThrownBy(() -> new CurrentUser(TestProps.of(SecurityMode.OAUTH)).id())
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }
}
