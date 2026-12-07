package dev.luigrocha.finance.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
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
}
