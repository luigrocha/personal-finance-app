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
import dev.luigrocha.finance.support.TestPdfs;
import dev.luigrocha.finance.transaction.TransactionDto;
import dev.luigrocha.finance.transaction.TransactionService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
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

    @Test
    void migrationsSeedReferenceDataAndImportWorksOnPostgres() {
        assertThat(rules.count()).isGreaterThanOrEqualTo(12);

        Account diners = accounts.save(new Account(1L, "Diners Ecuador", AccountType.CREDIT_CARD,
                Institution.DINERS_EC, CurrencyCode.USD, AccountOwner.SELF));
        StatementSummary summary = importService.importPdf(
                TestPdfs.fromText(Fixtures.text("diners-ec-2026-08.txt")), Institution.DINERS_EC, diners.getId());

        assertThat(summary.reconciled()).isTrue();
        assertThat(summary.transactionCount()).isEqualTo(8);

        List<TransactionDto> health = transactions.search(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31),
                diners.getId(), Category.HEALTH);
        assertThat(health).extracting(TransactionDto::description).containsExactly("FYBECA QUITO");

        // V3: the quoted "value" column round-trips negative debts on PostgreSQL
        assets.save(new Asset(1L, "Card debt (demo)", AssetType.DEBT, CurrencyCode.BRL, new BigDecimal("-10.50"),
                Liquidity.DEBT, LocalDate.of(2026, 12, 1)));
        assertThat(assets.findByUserIdOrderByIdAsc(1L)).extracting(Asset::getValue)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("-10.50"));
    }
}
