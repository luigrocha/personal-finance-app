package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.config.SecurityMode;
import java.math.BigDecimal;
import java.util.List;

/** {@link AppProperties} for unit tests (invented example values only). */
final class TestProps {

    static final String OWNER = "owner@example.com";

    private TestProps() {
    }

    static AppProperties of(SecurityMode mode) {
        return of(mode, List.of());
    }

    static AppProperties of(SecurityMode mode, List<String> allowedEmails) {
        return new AppProperties(new AppProperties.Fx(new BigDecimal("5.05")), new AppProperties.Cors(List.of()),
                new AppProperties.Security(mode, new AppProperties.Google(null, null), List.of(), allowedEmails), 1L,
                "http://localhost:4200", new AppProperties.Bootstrap(OWNER), "local");
    }
}
