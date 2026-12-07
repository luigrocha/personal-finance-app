package dev.luigrocha.finance.common.web;

import jakarta.servlet.DispatcherType;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;

/**
 * Registers {@link TrustedForwardedHeaderFilter} first in the chain (before {@link RateLimitFilter}). Refuses to start
 * with {@code server.forward-headers-strategy=framework}, which would make Spring Boot add its own filter that trusts
 * every client (security review #5).
 */
@Configuration
public class ForwardedHeadersConfig {

    private static final Logger log = LoggerFactory.getLogger(ForwardedHeadersConfig.class);

    static final int ORDER = Ordered.HIGHEST_PRECEDENCE;

    @Bean
    FilterRegistrationBean<TrustedForwardedHeaderFilter> trustedForwardedHeaderFilter(
            @Value("${app.trusted-proxies}") List<String> trustedProxies, Environment env) {
        String strategy = env.getProperty("server.forward-headers-strategy", "none");
        if ("framework".equalsIgnoreCase(strategy.trim())) {
            throw new IllegalStateException("server.forward-headers-strategy=framework trusts X-Forwarded-* from any "
                    + "client; leave it unset and list your proxies in app.trusted-proxies (APP_TRUSTED_PROXIES)");
        }
        TrustedForwardedHeaderFilter filter = new TrustedForwardedHeaderFilter(trustedProxies);
        // Security review 2, N5: make the effective trust visible, a too broad list is a rate-limit bypass.
        log.info("Forwarded / X-Forwarded-* headers are honoured only from app.trusted-proxies {}",
                filter.trustedProxies());
        FilterRegistrationBean<TrustedForwardedHeaderFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(ORDER);
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ASYNC, DispatcherType.ERROR);
        registration.addUrlPatterns("/*");
        return registration;
    }
}
