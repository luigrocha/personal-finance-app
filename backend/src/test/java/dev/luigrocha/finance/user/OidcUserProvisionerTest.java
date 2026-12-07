package dev.luigrocha.finance.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.common.config.SecurityConfig;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;

class OidcUserProvisionerTest {

    @Test
    void returnsAnAppPrincipalWithTheProvisionedUserId() {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60), Map.of(
                "sub", "sub-1", "email", "carla@example.com", "email_verified", true, "name", "Carla Example",
                "picture", "https://img.example/c.png"));
        DefaultOidcUser google = new DefaultOidcUser(List.of(new OidcUserAuthority(token)), token);
        UserProvisioning provisioning = mock(UserProvisioning.class);
        LoginIdentity identity = new LoginIdentity("sub-1", "carla@example.com", true, "Carla Example",
                "https://img.example/c.png");
        when(provisioning.provisionGoogle(identity)).thenReturn(42L);

        OidcUser user = new OidcUserProvisioner(request -> google, provisioning).loadUser(null);

        verify(provisioning).provisionGoogle(identity);
        assertThat(user).isInstanceOf(AppPrincipal.class);
        assertThat(((AppPrincipal) user).userId()).isEqualTo(42L);
        assertThat(user.getSubject()).isEqualTo("sub-1");
    }

    @Test
    void aRefusedSignUpBecomesAnOAuthErrorThatTheLoginPageExplains() throws Exception {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60), Map.of(
                "sub", "sub-2", "email", "stranger@example.com", "email_verified", true));
        DefaultOidcUser google = new DefaultOidcUser(List.of(new OidcUserAuthority(token)), token);
        UserProvisioning provisioning = mock(UserProvisioning.class);
        when(provisioning.provisionGoogle(any())).thenThrow(new SignUpNotAllowedException());

        OAuth2AuthenticationException refused = catchThrowableOfType(OAuth2AuthenticationException.class,
                () -> new OidcUserProvisioner(request -> google, provisioning).loadUser(null));
        assertThat(refused.getError().getErrorCode()).isEqualTo(SecurityConfig.SIGN_UP_NOT_ALLOWED);

        MockHttpServletResponse response = new MockHttpServletResponse();
        SecurityConfig.loginFailure("http://localhost:8081").onAuthenticationFailure(new MockHttpServletRequest(),
                response, refused);
        assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:8081/login?error=not-allowed");
        MockHttpServletResponse other = new MockHttpServletResponse();
        SecurityConfig.loginFailure("http://localhost:8081").onAuthenticationFailure(new MockHttpServletRequest(),
                other, new OAuth2AuthenticationException("invalid_token"));
        assertThat(other.getRedirectedUrl()).isEqualTo("http://localhost:8081/login?error=oauth");
    }
}
