package dev.luigrocha.finance.common.config;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * HTTP security headers of the API responses (ADR 0012). Kept apart from {@link SecurityConfig} so the filter chain
 * and the headers evolve independently.
 *
 * <ul>
 *   <li>HSTS (1 year, subdomains): Spring only writes it on secure requests, i.e. HTTPS or
 *       {@code X-Forwarded-Proto: https} from a trusted proxy ({@code TrustedForwardedHeaderFilter}).
 *   <li>{@code X-Content-Type-Options: nosniff}, {@code Referrer-Policy: strict-origin-when-cross-origin},
 *       {@code Permissions-Policy} (no camera, microphone, geolocation, payment) and
 *       {@code Cross-Origin-Opener-Policy: same-origin} on every response.
 *   <li>{@code Content-Security-Policy: default-src 'none'; frame-ancestors 'none'} only on {@code /api/**}: the API
 *       answers JSON, which never needs to load anything nor be framed. Swagger UI and the H2 console (dev) are HTML
 *       pages and keep working: they get {@code X-Frame-Options: SAMEORIGIN} (the H2 console uses frames).
 * </ul>
 */
public final class SecurityHeaders {

    static final String API_CSP = "default-src 'none'; frame-ancestors 'none'";
    static final String PERMISSIONS_POLICY = "camera=(), microphone=(), geolocation=(), payment=()";
    static final long HSTS_MAX_AGE_SECONDS = 31_536_000L; // 1 year

    private SecurityHeaders() {
    }

    static void apply(HeadersConfigurer<HttpSecurity> headers) {
        headers.frameOptions(f -> f.sameOrigin()) // H2 console (dev profile) renders in frames
            .contentTypeOptions(c -> { })
            .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(HSTS_MAX_AGE_SECONDS))
            .referrerPolicy(r -> r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
            .crossOriginOpenerPolicy(c -> c.policy(CrossOriginOpenerPolicy.SAME_ORIGIN))
            .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy", PERMISSIONS_POLICY))
            .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                    PathPatternRequestMatcher.withDefaults().matcher("/api/**"),
                    new StaticHeadersWriter("Content-Security-Policy", API_CSP)));
    }
}
