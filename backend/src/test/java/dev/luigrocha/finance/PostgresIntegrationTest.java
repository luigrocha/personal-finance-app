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
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Verifies Flyway migrations and the import pipeline against a real PostgreSQL.
 * Skipped automatically when Docker is not available (e.g. some CI sandboxes).
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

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
}
