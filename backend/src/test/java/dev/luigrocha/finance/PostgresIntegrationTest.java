package dev.luigrocha.finance;

import static org.assertj.core.api.Assertions.assertThat;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountOwner;
import dev.luigrocha.finance.account.AccountRepository;
import dev.luigrocha.finance.account.AccountType;
import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetRepository;
import dev.luigrocha.finance.asset.AssetType;
import dev.luigrocha.finance.asset.Liquidity;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.category.CategoryRuleRepository;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.space.SpaceRowSecurityConfig;
import dev.luigrocha.finance.statement.StatementImportService;
import dev.luigrocha.finance.statement.StatementSummary;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.support.InSpace;
import dev.luigrocha.finance.support.SpacesBackfillScenario;
import dev.luigrocha.finance.support.TestPdfs;
import dev.luigrocha.finance.transaction.TransactionDto;
import dev.luigrocha.finance.transaction.TransactionService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Verifies Flyway migrations, the import pipeline and Row-Level Security (V11, ADR 0012) against a real PostgreSQL.
 * The backend connects as {@code finance_app}, a regular role that owns the tables (see
 * {@code db/postgres-app-role.sql}): with the container's superuser RLS would be skipped. Skipped automatically when
 * Docker is not available (e.g. some CI sandboxes).
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("db/postgres-app-role.sql");

    @DynamicPropertySource
    static void connectAsTheAppRole(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "finance_app");
        registry.add("spring.datasource.password", () -> "finance_app");
    }

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private CategoryRuleRepository rules;

    @Autowired
    private AssetRepository assets;

    @Autowired
    private StatementImportService importService;

    @Autowired
    private TransactionService transactions;

    @Autowired
    private DataSource dataSource;

    @Test
    void migrationsSeedReferenceDataAndImportWorksOnPostgres() {
        assertThat(rules.count()).isGreaterThanOrEqualTo(12);
        // V9 backfill on a fresh database: user 1 got a personal space (id 1) that owns the V2 rules and budgets.
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThat(jdbc.queryForObject("SELECT id FROM space WHERE personal AND created_by = 1", Long.class))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT role FROM space_member WHERE space_id = 1 AND user_id = 1",
                String.class)).isEqualTo("OWNER");
        assertThat(jdbc.queryForList("SELECT DISTINCT space_id FROM category_rule", Long.class)).containsExactly(1L);
        assertThat(jdbc.queryForList("SELECT DISTINCT space_id FROM budget", Long.class)).containsExactly(1L);
        InSpace.enter(1L, 1L); // the services are called directly, as if the request were in space 1

        Account diners = accounts.save(new Account(1L, 1L, "Diners Ecuador", AccountType.CREDIT_CARD,
                Institution.DINERS_EC, CurrencyCode.USD, AccountOwner.SELF));
        StatementSummary summary = importService.importPdf(
                TestPdfs.fromText(Fixtures.text("diners-ec-2026-08.txt")), Institution.DINERS_EC, diners.getId());

        assertThat(summary.reconciled()).isTrue();
        assertThat(summary.transactionCount()).isEqualTo(8);

        List<TransactionDto> health = transactions.search(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31),
                diners.getId(), Category.HEALTH);
        assertThat(health).extracting(TransactionDto::description).containsExactly("FYBECA QUITO");

        // V3: the quoted "value" column round-trips negative debts on PostgreSQL
        assets.save(new Asset(1L, 1L, "Card debt (demo)", AssetType.DEBT, CurrencyCode.BRL, new BigDecimal("-10.50"),
                Liquidity.DEBT, LocalDate.of(2026, 12, 1)));
        assertThat(assets.findBySpaceIdOrderByIdAsc(1L)).extracting(Asset::getValue)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("-10.50"));
        InSpace.leave();
    }

    /** V9 on PostgreSQL with existing rows of two users, in a separate schema of the same container. */
    @Test
    void spacesMigrationBackfillsExistingRowsOnPostgres() {
        String url = POSTGRES.getJdbcUrl();
        String inSchema = url + (url.contains("?") ? "&" : "?") + "currentSchema=backfill";
        SpacesBackfillScenario.run(new DriverManagerDataSource(inSchema, POSTGRES.getUsername(),
                POSTGRES.getPassword()), "backfill");
    }

    /**
     * Defense in depth: inside a request for space 1, a query that forgot its space filter (raw SQL or an unscoped
     * repository finder) cannot read, change or insert space 2's rows; outside a space request nothing is narrowed.
     */
    @Test
    void rowLevelSecurityHidesOtherSpacesFromASpaceScopedRequest() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThat(SpaceRowSecurityConfig.bypassesRowSecurity(dataSource)).isFalse();
        assertThat(jdbc.queryForList("SELECT relname FROM pg_class WHERE relrowsecurity AND relforcerowsecurity "
                + "AND relkind = 'r' AND relnamespace = 'public'::regnamespace", String.class))
                .containsExactlyInAnyOrder("account", "budget", "scheduled_payment", "asset", "payment_record",
                        "savings_goal", "recurring_decision", "trip", "category_rule", "statement",
                        "financial_transaction", "trip_budget_line", "trip_expense",
                        // V13 (ADR 0013)
                        "space_invitation", "invitation_account", "audit_event");

        // Outside any request (like the demo seeder or provisioning): a second space with an account, a statement
        // and a transaction.
        Long other = jdbc.queryForObject("INSERT INTO space (name, base_currency, personal, created_by, created_at) "
                + "VALUES ('Other (demo)', 'BRL', FALSE, 1, CURRENT_TIMESTAMP) RETURNING id", Long.class);
        Long mine = accounts.save(new Account(1L, 1L, "Mine (demo)", AccountType.CREDIT_CARD,
                Institution.DINERS_EC, CurrencyCode.USD, AccountOwner.SELF)).getId();
        Long theirs = accounts.save(new Account(other, 1L, "Theirs (demo)", AccountType.CREDIT_CARD,
                Institution.DINERS_EC, CurrencyCode.USD, AccountOwner.SELF)).getId();
        Long statement = jdbc.queryForObject("INSERT INTO statement (account_id, institution, due_date, total, "
                + "currency, reconciled, transaction_count, imported_at) VALUES (?, 'DINERS_EC', DATE '2026-01-10', "
                + "12.34, 'USD', TRUE, 1, CURRENT_TIMESTAMP) RETURNING id", Long.class, theirs);
        jdbc.update("INSERT INTO financial_transaction (account_id, statement_id, txn_date, description, amount, "
                + "currency, category, kind) VALUES (?, ?, DATE '2026-01-05', 'DEMO SHOP', 12.34, 'USD', 'OTHER', "
                + "'PURCHASE')", theirs, statement);

        InSpace.enter(1L, 1L);
        try {
            assertThat(jdbc.queryForList("SELECT DISTINCT space_id FROM account", Long.class)).containsExactly(1L);
            assertThat(accounts.findAll()).extracting(Account::getId).contains(mine).doesNotContain(theirs);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM statement WHERE account_id = ?", Long.class, theirs))
                    .isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM financial_transaction WHERE account_id = ?",
                    Long.class, theirs)).isZero();
            assertThat(jdbc.update("UPDATE account SET name = 'hijacked' WHERE id = ?", theirs)).isZero();
            assertThat(jdbc.update("DELETE FROM financial_transaction WHERE account_id = ?", theirs)).isZero();
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                            "INSERT INTO account (user_id, space_id, name, account_type, institution, currency, "
                            + "account_owner) VALUES (1, ?, 'Planted', 'CREDIT_CARD', 'DINERS_EC', 'USD', 'SELF')",
                            other))
                    .isInstanceOf(DataAccessException.class)
                    .rootCause().hasMessageContaining("violates row-level security policy");
        } finally {
            InSpace.leave();
        }

        Map<String, Object> untouched = jdbc.queryForMap("SELECT name, space_id FROM account WHERE id = ?", theirs);
        assertThat(untouched).containsEntry("name", "Theirs (demo)").containsEntry("space_id", other);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM financial_transaction WHERE account_id = ?",
                Long.class, theirs)).isEqualTo(1L);
    }
}
