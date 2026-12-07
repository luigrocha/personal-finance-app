package dev.luigrocha.finance.common.web;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Registers {@link RateLimitFilter} unless {@code app.rate-limit.enabled=false}. */
@Configuration
@EnableConfigurationProperties(RateLimitProperties.class)
@ConditionalOnProperty(prefix = "app.rate-limit", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RateLimitConfig {

    /**
     * Right after Spring Boot's {@code ForwardedHeaderFilter} ({@link Ordered#HIGHEST_PRECEDENCE}), so the remote
     * address is already the real client, and before Spring Security, so refused requests cost no session lookup.
     */
    static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    @Bean
    FilterRegistrationBean<RateLimitFilter> rateLimitFilter(RateLimitProperties props) {
        Clock clock = Clock.systemUTC();
        RateLimitFilter filter = new RateLimitFilter(
                new RateLimiter(props.auth().requests(), props.auth().period(), props.maxKeys(), clock),
                new RateLimiter(props.api().requests(), props.api().period(), props.maxKeys(), clock));
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(ORDER);
        registration.addUrlPatterns("/*");
        return registration;
    }
}
