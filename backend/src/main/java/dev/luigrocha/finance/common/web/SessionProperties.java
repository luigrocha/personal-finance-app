package dev.luigrocha.finance.common.web;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.security.session.*} (ADR 0012).
 *
 * @param maxAge absolute lifetime of a login session, however active it is; the inactivity timeout is
 *               {@code spring.session.timeout}
 */
@ConfigurationProperties(prefix = "app.security.session")
public record SessionProperties(@DefaultValue("30d") Duration maxAge) {
}
