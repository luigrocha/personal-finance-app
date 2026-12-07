package dev.luigrocha.finance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Flyway V9 (spaces) on a database that already holds data: migrate up to V7 (the schema before spaces), insert rows
 * for two users the way the app did, migrate to the latest version, then check that nothing was lost and every row
 * landed in its creator's personal space. Runs on H2 ({@code SpacesMigrationTest}) and, in CI, on PostgreSQL
 * ({@code PostgresIntegrationTest}).
 */
public final class SpacesBackfillScenario {

    private static final String[] DATA_TABLES = {
        "account", "budget", "scheduled_payment", "asset", "payment_record", "savings_goal", "recurring_decision",
        "trip", "category_rule"
    };

    private SpacesBackfillScenario() {
    }

    public static void run(DataSource dataSource, String... schemas) {
        flyway(dataSource, "7", schemas).migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        // V2 already inserted user 1 with budgets and the global category rules.
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (2, 'Second user (demo)', "
                + "'second@example.com', 'BRL')");
        for (long user : new long[] {1, 2}) {
            jdbc.update("INSERT INTO account (user_id, name, account_type, institution, currency, account_owner) "
                    + "VALUES (?, 'Card (demo)', 'CREDIT_CARD', 'NUBANK', 'BRL', 'SELF')", user);
            Long account = jdbc.queryForObject("SELECT MAX(id) FROM account WHERE user_id = ?", Long.class, user);
            jdbc.update("INSERT INTO statement (account_id, institution, due_date, total, currency, reconciled, "
                    + "transaction_count, imported_at) VALUES (?, 'NUBANK', DATE '2026-11-10', 100.00, 'BRL', TRUE, 1, "
                    + "CURRENT_TIMESTAMP)", account);
            jdbc.update("INSERT INTO financial_transaction (account_id, txn_date, description, amount, currency, "
                    + "category, kind) VALUES (?, DATE '2026-11-01', 'SHOP (demo)', 100.00, 'BRL', 'OTHER', 'PURCHASE')",
                    account);
            jdbc.update("INSERT INTO scheduled_payment (user_id, name, day_of_month, amount, currency, account_id, "
                    + "payment_type) VALUES (?, 'Rent (demo)', 5, 1000.00, 'BRL', ?, 'RENT')", user, account);
            Long payment = jdbc.queryForObject("SELECT MAX(id) FROM scheduled_payment WHERE user_id = ?", Long.class,
                    user);
            jdbc.update("INSERT INTO asset (user_id, name, asset_type, currency, \"value\", liquidity, updated_at) "
                    + "VALUES (?, 'Cash (demo)', 'CASH', 'BRL', 500.00, 'HIGH', DATE '2026-11-01')", user);
            jdbc.update("INSERT INTO payment_record (user_id, scheduled_payment_id, period, paid_on, amount, currency) "
                    + "VALUES (?, ?, '2026-11', DATE '2026-11-05', 1000.00, 'BRL')", user, payment);
            jdbc.update("INSERT INTO savings_goal (user_id, name, kind, currency, target_amount, created_at) "
                    + "VALUES (?, 'Laptop (demo)', 'SAVINGS', 'BRL', 5000.00, DATE '2026-11-01')", user);
            // Same key for both users: legal before (unique per user) and must stay legal (unique per space).
            jdbc.update("INSERT INTO recurring_decision (user_id, charge_key, currency, decision, decided_on) "
                    + "VALUES (?, 'STREAMING', 'BRL', 'KEEP', DATE '2026-11-01')", user);
            jdbc.update("INSERT INTO trip (user_id, name, start_date, end_date, currency) "
                    + "VALUES (?, 'Trip (demo)', DATE '2026-12-01', DATE '2026-12-10', 'USD')", user);
        }
        jdbc.update("INSERT INTO budget (user_id, category, monthly_limit, currency) VALUES (2, 'GROCERIES', 500.00, "
                + "'BRL')");
        Map<String, Integer> before = counts(jdbc);

        flyway(dataSource, "latest", schemas).migrate();

        assertThat(counts(jdbc)).as("no row is lost").isEqualTo(before);
        List<Map<String, Object>> spaces = jdbc.queryForList(
                "SELECT id, name, base_currency, personal, created_by FROM space ORDER BY created_by");
        assertThat(spaces).hasSize(2);
        assertThat(spaces).allSatisfy(s -> {
            assertThat(s.get("name")).isEqualTo("Personal");
            assertThat(s.get("base_currency")).isEqualTo("BRL");
            assertThat(s.get("personal")).isEqualTo(Boolean.TRUE);
        });
        Long space1 = ((Number) spaces.get(0).get("id")).longValue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM space_member WHERE role = 'OWNER' AND user_id = "
                + "(SELECT created_by FROM space WHERE space.id = space_member.space_id)", Integer.class)).isEqualTo(2);
        for (String table : DATA_TABLES) {
            if (!"category_rule".equals(table)) {
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " t JOIN space s ON s.id = t.space_id "
                        + "WHERE s.created_by <> t.user_id OR s.personal = FALSE", Integer.class))
                        .as("%s rows are in their creator's personal space", table).isZero();
            }
        }
        assertThat(jdbc.queryForList("SELECT DISTINCT space_id FROM category_rule", Long.class))
                .as("global rules go to the first user's space").containsExactly(space1);
        // The per-space unique constraints exist: a second GROCERIES budget in space 1 is rejected.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO budget (user_id, space_id, category, monthly_limit, currency) "
                        + "VALUES (2, ?, 'GROCERIES', 1.00, 'BRL')", space1))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private static Map<String, Integer> counts(JdbcTemplate jdbc) {
        Map<String, Integer> counts = new java.util.TreeMap<>();
        for (String table : DATA_TABLES) {
            counts.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class));
        }
        for (String table : new String[] {"statement", "financial_transaction", "app_user"}) {
            counts.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class));
        }
        return counts;
    }

    private static Flyway flyway(DataSource dataSource, String target, String... schemas) {
        return Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .schemas(schemas)
                .target(target)
                .load();
    }
}
