package dev.luigrocha.finance.common.config;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

/**
 * Application-specific configuration bound from the {@code app.*} namespace.
 *
 * @param fx          foreign-exchange rates used to convert amounts to the base currency (BRL)
 * @param cors        CORS settings for the SPA frontend (only needed when the SPA runs on another origin)
 * @param security    how requests are authenticated (see {@link SecurityMode} and ADR 0009)
 * @param demoUserId  id of the demo user: the identity in {@code permit-all} mode, and the existing user the
 *                    owner is linked to on his first Google login
 * @param frontendUrl where the browser goes after a successful login (e.g. {@code http://localhost:4200})
 * @param bootstrap   first-login linking of the owner to the existing data
 * @param environment deployment flag; {@code prod} forbids {@code dev-login}
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotNull Fx fx,
        @NotNull Cors cors,
        @NotNull Security security,
        @DefaultValue("1") Long demoUserId,
        @DefaultValue("http://localhost:4200") String frontendUrl,
        @DefaultValue Bootstrap bootstrap,
        @DefaultValue("local") String environment) {

    public record Fx(@Positive @DefaultValue("5.05") BigDecimal usd) {
    }

    public record Cors(@DefaultValue List<String> allowedOrigins) {
    }

    /**
     * @param mode          authentication mode
     * @param google        OAuth client of the Google login, from {@code GOOGLE_CLIENT_ID} / {@code GOOGLE_CLIENT_SECRET}
     * @param allowedHosts  {@code permit-all} only: Host names accepted besides {@code localhost}, {@code 127.0.0.1}
     *                      and {@code [::1]} (DNS rebinding guard, security review #12)
     * @param allowedEmails who may sign up: emails or {@code @domain} entries; empty = anyone (security review #9)
     */
    public record Security(@DefaultValue("oauth") SecurityMode mode, @DefaultValue Google google,
                           @DefaultValue List<String> allowedHosts, @DefaultValue List<String> allowedEmails) {

        @ConstructorBinding
        public Security {
            mode = mode == null ? SecurityMode.OAUTH : mode;
            google = google == null ? new Google(null, null) : google;
            allowedHosts = clean(allowedHosts);
            allowedEmails = clean(allowedEmails);
        }

        public Security(SecurityMode mode, Google google) {
            this(mode, google, List.of(), List.of());
        }

        private static List<String> clean(List<String> values) {
            return values == null ? List.of()
                    : values.stream().filter(StringUtils::hasText).map(String::trim).toList();
        }

        /** Google login is offered when the mode authenticates and a client is configured. */
        public boolean googleEnabled() {
            return mode != SecurityMode.PERMIT_ALL && google.configured();
        }
    }

    public record Google(String clientId, String clientSecret) {

        public boolean configured() {
            return StringUtils.hasText(clientId) && StringUtils.hasText(clientSecret);
        }
    }

    /** @param ownerEmail Google account that takes over the existing (demo user id) data on first login */
    public record Bootstrap(String ownerEmail) {
    }

    public AppProperties {
        bootstrap = bootstrap == null ? new Bootstrap(null) : bootstrap;
    }

    public boolean isProd() {
        return "prod".equalsIgnoreCase(environment);
    }
}
