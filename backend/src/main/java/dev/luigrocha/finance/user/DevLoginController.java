package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.config.SecurityMode;
import dev.luigrocha.finance.common.error.ForbiddenException;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Password-less login by email for local development and E2E tests against the real backend. Only exists with
 * {@code app.security.mode=dev-login}, which {@code SecurityConfig} refuses to start in production.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
@ConditionalOnProperty(name = "app.security.mode", havingValue = "dev-login")
public class DevLoginController {

    private final UserProvisioning provisioning;
    private final UserService users;
    private final SecurityContextRepository contexts;

    public DevLoginController(UserProvisioning provisioning, UserService users, SecurityContextRepository contexts,
                              AppProperties props) {
        if (props.security().mode() != SecurityMode.DEV_LOGIN || props.isProd()) {
            throw new IllegalStateException("dev-login is only for local development");
        }
        this.provisioning = provisioning;
        this.users = users;
        this.contexts = contexts;
    }

    @PostMapping("/dev-login")
    public MeResponse devLogin(@Valid @RequestBody DevLoginRequest body, HttpServletRequest request,
                               HttpServletResponse response) {
        Long userId;
        try {
            userId = provisioning.provisionDevLogin(body.email());
        } catch (SignUpNotAllowedException ex) {
            throw new ForbiddenException(ex.getMessage());
        }
        DevLoginPrincipal principal = new DevLoginPrincipal(userId, body.email().trim());
        var authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));

        // New session id on login (session fixation), then store the context in it.
        request.getSession(true);
        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        return users.profile(userId);
    }
}
