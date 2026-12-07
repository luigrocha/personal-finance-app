package dev.luigrocha.finance.common.web;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.rate-limit.*} (ADR 0012).
 *
 * @param enabled  on by default; {@code application-test.yml} turns it off for the test suite
 * @param auth     login endpoints: {@code /oauth2/authorization/**}, {@code /login/oauth2/**}, {@code /api/v1/auth/**},
 *                 and the invitation links {@code /api/v1/invitations/**} (ADR 0013)
 * @param api      every other {@code /api/**} request
 * @param maxKeys  most clients tracked per limiter (least recently seen dropped first)
 */
@Validated
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        @DefaultValue("true") boolean enabled,
        Limit auth,
        Limit api,
        @Positive @DefaultValue("10000") int maxKeys) {

    public RateLimitProperties {
        auth = auth == null ? new Limit(20, Duration.ofMinutes(1)) : auth;
        api = api == null ? new Limit(300, Duration.ofMinutes(1)) : api;
    }

    /** {@code requests} per {@code period} and client, refilled continuously. */
    public record Limit(@Positive int requests, @DefaultValue("1m") Duration period) {
    }
}
