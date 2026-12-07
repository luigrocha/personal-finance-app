package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.config.SecurityMode;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public auth metadata. Login itself is {@code GET /oauth2/authorization/google} (Spring Security) and logout is
 * {@code POST /api/v1/auth/logout} (security filter, see {@code SecurityConfig}).
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AppProperties props;

    public AuthController(AppProperties props) {
        this.props = props;
    }

    @GetMapping("/providers")
    public AuthProviders providers() {
        SecurityMode mode = props.security().mode();
        return new AuthProviders(props.security().googleEnabled(), mode == SecurityMode.DEV_LOGIN,
                mode == SecurityMode.PERMIT_ALL);
    }
}
