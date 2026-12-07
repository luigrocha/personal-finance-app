package dev.luigrocha.finance.space;

import static org.assertj.core.api.Assertions.assertThat;

import dev.luigrocha.finance.support.InSpace;
import java.sql.Connection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** The RLS setting (ADR 0012) outside PostgreSQL; the PostgreSQL side is in {@code PostgresIntegrationTest}. */
class SpaceScopedDataSourceTest {

    @AfterEach
    void leave() {
        InSpace.leave();
    }

    @Test
    void theSettingIsTheVerifiedSpaceOfTheRequestOrEmpty() {
        assertThat(SpaceScopedDataSource.currentSpace()).isEmpty(); // no request: startup, jobs

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        assertThat(SpaceScopedDataSource.currentSpace()).isEmpty(); // a request outside /spaces/{id}

        InSpace.enter(42L, 7L);
        assertThat(SpaceScopedDataSource.currentSpace()).isEqualTo("42");
    }

    @Test
    void isANoOpOnH2() throws Exception {
        SpaceScopedDataSource dataSource = new SpaceScopedDataSource(
                new DriverManagerDataSource("jdbc:h2:mem:rls-noop;MODE=PostgreSQL", "sa", ""));
        InSpace.enter(42L, 7L);
        // H2 has no set_config(): running it would throw. The connection comes back untouched and usable.
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.isValid(1)).isTrue();
        }
    }

    @Test
    void theApplicationDataSourceIsWrappedAndReportsNoRlsOnH2() {
        // No PostgreSQL: nothing to report (the startup check returns null instead of failing).
        assertThat(SpaceRowSecurityConfig.bypassesRowSecurity(
                new DriverManagerDataSource("jdbc:h2:mem:rls-check;MODE=PostgreSQL", "sa", ""))).isNull();
    }
}
