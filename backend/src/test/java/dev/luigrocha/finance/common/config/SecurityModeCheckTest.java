package dev.luigrocha.finance.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SecurityModeCheckTest {

    @Test
    void devLoginIsRefusedInProduction() {
        assertThatThrownBy(() -> SecurityConfig.checkMode(props(SecurityMode.DEV_LOGIN, null, "local"), true))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("dev-login");
        assertThatThrownBy(() -> SecurityConfig.checkMode(props(SecurityMode.DEV_LOGIN, null, "prod"), false))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("dev-login");
        assertThat(SecurityConfig.checkMode(props(SecurityMode.DEV_LOGIN, null, "local"), false))
                .isEqualTo(SecurityMode.DEV_LOGIN);
    }

    @Test
    void oauthNeedsAGoogleClient() {
        assertThatThrownBy(() -> SecurityConfig.checkMode(props(SecurityMode.OAUTH, null, "prod"), true))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("GOOGLE_CLIENT_ID");
        assertThat(SecurityConfig.checkMode(props(SecurityMode.OAUTH, "id", "prod"), true))
                .isEqualTo(SecurityMode.OAUTH);
    }

    @Test
    void googleIsOfferedOnlyWhenConfiguredAndAuthenticating() {
        assertThat(props(SecurityMode.OAUTH, "id", "local").security().googleEnabled()).isTrue();
        assertThat(props(SecurityMode.DEV_LOGIN, null, "local").security().googleEnabled()).isFalse();
        assertThat(props(SecurityMode.PERMIT_ALL, "id", "local").security().googleEnabled()).isFalse();
    }

    private static AppProperties props(SecurityMode mode, String clientId, String environment) {
        AppProperties.Google google = new AppProperties.Google(clientId, clientId == null ? null : "secret");
        return new AppProperties(new AppProperties.Fx(new BigDecimal("5.05")), new AppProperties.Cors(List.of()),
                new AppProperties.Security(mode, google), 1L, "http://localhost:4200",
                new AppProperties.Bootstrap(null), environment);
    }
}
