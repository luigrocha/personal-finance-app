package dev.luigrocha.finance.common.web;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.web.http.SessionRepositoryFilter;

/** Registers {@link SessionMaxAgeFilter} between Spring Session and Spring Security. */
@Configuration
@EnableConfigurationProperties(SessionProperties.class)
public class SessionHardeningConfig {

    /** After {@code SessionRepositoryFilter} (it provides the session), before the security filter chain. */
    static final int ORDER = SessionRepositoryFilter.DEFAULT_ORDER + 1;

    @Bean
    FilterRegistrationBean<SessionMaxAgeFilter> sessionMaxAgeFilter(SessionProperties props) {
        FilterRegistrationBean<SessionMaxAgeFilter> registration =
                new FilterRegistrationBean<>(new SessionMaxAgeFilter(props.maxAge(), Clock.systemUTC()));
        registration.setOrder(ORDER);
        registration.addUrlPatterns("/*");
        return registration;
    }
}
