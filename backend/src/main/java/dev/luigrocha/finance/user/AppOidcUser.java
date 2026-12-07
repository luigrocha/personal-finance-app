package dev.luigrocha.finance.user;

import java.io.Serial;
import java.util.Collection;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

/** A Google (OIDC) user linked to an app user. */
public class AppOidcUser extends DefaultOidcUser implements AppPrincipal {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long userId;

    public AppOidcUser(Long userId, Collection<? extends GrantedAuthority> authorities, OidcIdToken idToken,
                       OidcUserInfo userInfo) {
        super(authorities, idToken, userInfo);
        this.userId = userId;
    }

    @Override
    public Long userId() {
        return userId;
    }
}
