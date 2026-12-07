package dev.luigrocha.finance.space;

import dev.luigrocha.finance.support.SpacesBackfillScenario;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** V9 backfill on H2 (PostgreSQL mode) with existing rows of two users; the same scenario runs on PostgreSQL in CI. */
class SpacesMigrationTest {

    @Test
    void existingRowsMoveToTheirCreatorsPersonalSpace() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:spaces-migration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;"
                        + "DB_CLOSE_DELAY=-1", "sa", "");
        SpacesBackfillScenario.run(dataSource);
    }
}
