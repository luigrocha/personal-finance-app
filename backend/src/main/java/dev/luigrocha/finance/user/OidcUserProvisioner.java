package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.SecurityConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

/**
 * Plugged into {@code oauth2Login()}: lets Spring validate the Google ID token (delegate), then links it to an app
 * user and returns an {@link AppOidcUser} carrying the app user id.
 */
@Component
public class OidcUserProvisioner implements OAuth2UserService<OidcUserRequest, OidcUser> {

    private final OAuth2UserService<OidcUserRequest, OidcUser> delegate;
    private final UserProvisioning provisioning;

    @Autowired
    public OidcUserProvisioner(UserProvisioning provisioning) {
        this(new OidcUserService(), provisioning);
    }

    OidcUserProvisioner(OAuth2UserService<OidcUserRequest, OidcUser> delegate, UserProvisioning provisioning) {
        this.delegate = delegate;
        this.provisioning = provisioning;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
        OidcUser oidc = delegate.loadUser(request);
        Long userId;
        try {
            userId = provisioning.provisionGoogle(new LoginIdentity(oidc.getSubject(), oidc.getEmail(),
                    Boolean.TRUE.equals(oidc.getEmailVerified()), oidc.getFullName(), oidc.getPicture()));
        } catch (SignUpNotAllowedException ex) {
            // SecurityConfig's failure handler sends this error code to /login?error=not-allowed.
            throw new OAuth2AuthenticationException(new OAuth2Error(SecurityConfig.SIGN_UP_NOT_ALLOWED,
                    ex.getMessage(), null), ex);
        }
        return new AppOidcUser(userId, oidc.getAuthorities(), oidc.getIdToken(), oidc.getUserInfo());
    }
}
