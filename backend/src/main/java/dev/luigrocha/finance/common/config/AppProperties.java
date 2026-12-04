package dev.luigrocha.finance.common.config;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Application-specific configuration bound from the {@code app.*} namespace.
 *
 * @param fx          foreign-exchange rates used to convert amounts to the base currency (BRL)
 * @param cors        CORS settings for the SPA frontend
 * @param security    security switches (permit-all for local development)
 * @param demoUserId  id of the single demo user until OAuth2 login is introduced
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotNull Fx fx,
        @NotNull Cors cors,
        @NotNull Security security,
        @DefaultValue("1") Long demoUserId) {

    public record Fx(@Positive @DefaultValue("5.05") BigDecimal usd) {
    }

    public record Cors(@DefaultValue List<String> allowedOrigins) {
    }

    public record Security(@DefaultValue("true") boolean permitAll) {
    }
}
