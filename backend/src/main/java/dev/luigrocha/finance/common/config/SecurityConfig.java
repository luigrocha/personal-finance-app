package dev.luigrocha.finance.common.config;

import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * API security, chosen by {@code app.security.mode} (ADR 0009).
 *
 * <ul>
 *   <li>{@code permit-all}: every request is allowed and acts as the demo user (tests, single-user local setup).
 *   <li>{@code oauth}: login with Google done here (BFF). The browser only holds an HttpOnly session cookie
 *       (Spring Session JDBC) and the readable {@code XSRF-TOKEN} cookie; unauthenticated API calls get a 401
 *       problem+json, never a redirect.
 *   <li>{@code dev-login}: like {@code oauth} plus {@code POST /api/v1/auth/dev-login}; refused at startup in prod.
 * </ul>
 */
@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class SecurityConfig {

    public static final String LOGOUT_URL = "/api/v1/auth/logout";
    public static final String DEV_LOGIN_URL = "/api/v1/auth/dev-login";

    private static final String[] PUBLIC_ENDPOINTS = {
        "/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
        "/oauth2/**", "/login/**", "/error"
    };

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(new RequestAttributeSecurityContextRepository(),
                new HttpSessionSecurityContextRepository());
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, AppProperties props, Environment env,
            SecurityContextRepository contextRepository,
            ObjectProvider<OAuth2UserService<OidcUserRequest, OidcUser>> oidcUserService,
            @Value("${server.servlet.session.cookie.name:SESSION}") String sessionCookie) throws Exception {
        SecurityMode mode = checkMode(props, env.acceptsProfiles(Profiles.of("prod")));

        http.cors(Customizer.withDefaults())
            .headers(h -> h.frameOptions(f -> f.sameOrigin())) // H2 console in dev
            .logout(logout -> logout.logoutUrl(LOGOUT_URL)
                    .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
                    .invalidateHttpSession(true)
                    .clearAuthentication(true)
                    .deleteCookies(sessionCookie));

        if (mode == SecurityMode.PERMIT_ALL) {
            return http.csrf(csrf -> csrf.disable()) // no session, no cookies to protect
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
        }

        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieCustomizer(c -> c.sameSite("Lax").path("/"));
        http.csrf(csrf -> csrf.csrfTokenRepository(csrfRepository)
                    .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
            .securityContext(c -> c.securityContextRepository(contextRepository))
            .exceptionHandling(e -> e.authenticationEntryPoint(ProblemResponses.unauthorized())
                    .accessDeniedHandler(ProblemResponses.forbidden()))
            .authorizeHttpRequests(auth -> {
                auth.requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/v1/auth/providers").permitAll();
                if (mode == SecurityMode.DEV_LOGIN) {
                    auth.requestMatchers(HttpMethod.POST, DEV_LOGIN_URL).permitAll();
                }
                auth.anyRequest().authenticated();
            });

        if (props.security().googleEnabled()) {
            String frontend = props.frontendUrl().replaceAll("/+$", "");
            http.oauth2Login(login -> {
                login.clientRegistrationRepository(new InMemoryClientRegistrationRepository(google(props)))
                    .authorizedClientRepository(new NoTokenStorage())
                    .loginPage(frontend + "/login")
                    .successHandler(new SimpleUrlAuthenticationSuccessHandler(frontend + "/"))
                    .failureHandler(new SimpleUrlAuthenticationFailureHandler(frontend + "/login?error=oauth"));
                // The user module's provisioner links the Google account to an app user (no dependency on it here).
                oidcUserService.ifAvailable(service -> login.userInfoEndpoint(u -> u.oidcUserService(service)));
            });
        }
        return http.build();
    }

    /**
     * Validates the configured mode: {@code oauth} needs a Google client, and {@code dev-login} (anyone can log in
     * as anyone) must never run in production.
     */
    static SecurityMode checkMode(AppProperties props, boolean prodProfile) {
        SecurityMode mode = props.security().mode();
        if (mode == SecurityMode.DEV_LOGIN && (prodProfile || props.isProd())) {
            throw new IllegalStateException("app.security.mode=dev-login is not allowed in production "
                    + "(profile 'prod' or app.environment=prod)");
        }
        if (mode == SecurityMode.OAUTH && !props.security().google().configured()) {
            throw new IllegalStateException("app.security.mode=oauth needs a Google OAuth client: set the "
                    + "GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET environment variables (see README)");
        }
        return mode;
    }

    private static ClientRegistration google(AppProperties props) {
        return CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(props.security().google().clientId())
                .clientSecret(props.security().google().clientSecret())
                .scope("openid", "profile", "email")
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties props) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(props.cors().allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Location"));
        // The dev SPA (another port) sends the session cookie: credentials need explicit origins, never "*".
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
