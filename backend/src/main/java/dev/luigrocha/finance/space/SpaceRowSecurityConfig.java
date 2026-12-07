package dev.luigrocha.finance.space;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Row-Level Security wiring (ADR 0012): wraps the application {@link DataSource} in a {@link SpaceScopedDataSource}
 * and, on PostgreSQL, warns at startup when the database role skips RLS anyway (superuser or BYPASSRLS).
 * {@code app.security.rls.enabled=false} removes the wrapper: the V11 policies then never narrow anything.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.security.rls", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SpaceRowSecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SpaceRowSecurityConfig.class);

    @Bean
    static BeanPostProcessor spaceScopedDataSourcePostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return bean instanceof DataSource dataSource && !(bean instanceof SpaceScopedDataSource)
                        ? new SpaceScopedDataSource(dataSource) : bean;
            }
        };
    }

    @EventListener(ApplicationReadyEvent.class)
    void reportRowSecurity(ApplicationReadyEvent event) {
        Boolean bypass;
        try {
            bypass = bypassesRowSecurity(event.getApplicationContext().getBean(DataSource.class));
        } catch (RuntimeException ex) {
            log.warn("Could not check whether the database role bypasses Row-Level Security: {}", ex.getMessage());
            return;
        }
        if (Boolean.TRUE.equals(bypass)) {
            log.warn("Row-Level Security is inert: the database role is a superuser or has BYPASSRLS, so the "
                    + "V11 space policies are skipped. Connect with a regular role that owns the tables (ADR 0012).");
        } else if (Boolean.FALSE.equals(bypass)) {
            log.info("Row-Level Security active: space-scoped requests only see their space's rows (ADR 0012)");
        }
    }

    /** {@code null} when the database is not PostgreSQL; otherwise whether the current role skips RLS. */
    public static Boolean bypassesRowSecurity(DataSource dataSource) {
        return new JdbcTemplate(dataSource).execute((Connection c) -> {
            if (!"PostgreSQL".equalsIgnoreCase(c.getMetaData().getDatabaseProductName())) {
                return null;
            }
            try (Statement statement = c.createStatement();
                 ResultSet rs = statement.executeQuery(
                         "SELECT rolsuper OR rolbypassrls FROM pg_roles WHERE rolname = current_user")) {
                return rs.next() && rs.getBoolean(1);
            }
        });
    }
}
