package dev.luigrocha.finance.recurring;

import dev.luigrocha.finance.budget.BudgetQueries;
import dev.luigrocha.finance.transaction.TransactionQueries;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.budget.Budget;
import dev.luigrocha.finance.budget.BudgetRepository;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import dev.luigrocha.finance.transaction.TransactionRepository;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecurringServiceTest {

    private static final Clock DEC_10_2026 = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);

    private final TransactionRepository repository = mock(TransactionRepository.class);
    private final AccountService accounts = mock(AccountService.class);
    private final RecurringDecisionRepository decisions = mock(RecurringDecisionRepository.class);
    private final BudgetRepository budgets = mock(BudgetRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CurrentSpace currentSpace = mock(CurrentSpace.class);
    private final List<Transaction> rows = new ArrayList<>();
    private final List<RecurringDecision> stored = new ArrayList<>();
    private RecurringService service;

    @BeforeEach
    void setUp() {
        Account own = mock(Account.class);
        when(own.getId()).thenReturn(1L);
        when(accounts.currentSpaceAccounts()).thenReturn(List.of(own));
        when(repository.findByAccountIdInAndDateBetweenAndKindNot(anyCollection(), any(), any(), any()))
                .thenReturn(rows);
        when(currentUser.id()).thenReturn(1L);
        when(currentSpace.id()).thenReturn(1L);
        when(decisions.findBySpaceId(1L)).thenReturn(stored);
        when(decisions.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(budgets.findBySpaceIdAndCategory(1L, Category.SUBSCRIPTIONS)).thenReturn(Optional.of(
                new Budget(1L, 1L, Category.SUBSCRIPTIONS, new BigDecimal("50.00"), CurrencyCode.BRL)));
        service = new RecurringService(new TransactionQueries(repository), accounts, decisions, new BudgetQueries(budgets),
                currentSpace, currentUser,
                new FxConverter(new BigDecimal("5.00")), DEC_10_2026);
    }

    @Test
    void detectsAStableMonthlyChargeAndItsPriceIncrease() {
        for (int m = 7; m <= 11; m++) {
            rows.add(purchase("NETFLIX.COM", LocalDate.of(2026, m, 6), "39.90"));
        }
        rows.add(purchase("NETFLIX COM", LocalDate.of(2026, 12, 6), "44.90"));

        RecurringReport report = service.detect(6);

        assertThat(report.charges()).hasSize(1);
        RecurringCharge netflix = report.charges().getFirst();
        assertThat(netflix.key()).isEqualTo("NETFLIX");
        assertThat(netflix.months()).isEqualTo(6);
        assertThat(netflix.amount()).isEqualByComparingTo("44.90");
        assertThat(netflix.previousAmount()).isEqualByComparingTo("39.90");
        assertThat(netflix.priceChange()).isEqualByComparingTo("0.1253");
        assertThat(netflix.missing()).isFalse();
        assertThat(report.monthlyTotal()).isEqualByComparingTo("44.90");
        assertThat(report.annualTotal()).isEqualByComparingTo("538.80");
        assertThat(report.priceIncreases()).isEqualTo(1);
    }

    @Test
    void addsSeveralChargesOfTheSameMonthAndConvertsUsd() {
        for (int m = 9; m <= 11; m++) {
            rows.add(purchase("UBER *ONE MEMBERSHIP", LocalDate.of(2026, m, 3), "19.90"));
            rows.add(purchase("UBER *ONE PENDING", LocalDate.of(2026, m, 4), "3.99"));
            rows.add(usd("GOOGLE WORKSPACE", LocalDate.of(2026, m, 1), "8.40"));
        }

        RecurringReport report = service.detect(6);

        RecurringCharge uber = report.charges().stream().filter(c -> c.key().equals("UBER ONE")).findFirst().orElseThrow();
        assertThat(uber.amount()).isEqualByComparingTo("23.89");
        RecurringCharge google = report.charges().stream().filter(c -> c.key().equals("GOOGLE WORKSPACE")).findFirst()
                .orElseThrow();
        assertThat(google.amountBase()).isEqualByComparingTo("42.00");
        assertThat(google.missing()).isTrue(); // day 1 + 3 days of grace < Dec 10
    }

    @Test
    void ignoresIrregularAmountsInstallmentsAndRareCharges() {
        rows.add(purchase("AMAZON MARKETPLACE", LocalDate.of(2026, 9, 2), "30.00"));
        rows.add(purchase("AMAZON MARKETPLACE", LocalDate.of(2026, 10, 2), "250.00"));
        rows.add(purchase("AMAZON MARKETPLACE", LocalDate.of(2026, 11, 2), "90.00"));
        for (int m = 9; m <= 11; m++) {
            rows.add(Transaction.builder().accountId(1L).date(LocalDate.of(2026, m, 5)).description("LOJA TV")
                    .amount(new BigDecimal("100.00")).currency(CurrencyCode.BRL).kind(TransactionKind.INSTALLMENT)
                    .build());
        }
        rows.add(purchase("CINEMA", LocalDate.of(2026, 10, 9), "40.00"));
        rows.add(purchase("CINEMA", LocalDate.of(2026, 11, 9), "40.00"));

        assertThat(service.detect(6).charges()).isEmpty();
    }

    @Test
    void notYetChargedThisMonthIsNotMissing() {
        for (int m = 8; m <= 11; m++) {
            rows.add(purchase("SPOTIFY", LocalDate.of(2026, m, 8), "21.90"));
        }
        RecurringCharge spotify = service.detect(6).charges().getFirst();
        assertThat(spotify.missing()).isFalse(); // Dec 10 <= day 8 + 3
        assertThat(spotify.priceChange()).isNull();
    }

    @Test
    void decisionsChangeThePlannedMonthAndTheHints() {
        for (int m = 7; m <= 12; m++) {
            rows.add(purchase("STREAMING", LocalDate.of(2026, m, 6), m == 12 ? "44.90" : "39.90"));
            rows.add(purchase("GYM", LocalDate.of(2026, m, 2), "100.00"));
            rows.add(purchase("MUSIC", LocalDate.of(2026, m, 3), "20.00"));
        }
        RecurringReport before = service.detect(6);
        assertThat(before.charges()).filteredOn(c -> c.key().equals("STREAMING"))
                .singleElement().extracting(RecurringCharge::hint).isEqualTo("PRICE_UP");
        assertThat(before.plannedSavings()).isEqualByComparingTo("0");
        assertThat(before.budgetLimit()).isEqualByComparingTo("50.00");

        stored.add(decided("GYM", Decision.DOWNGRADE, "40.00", LocalDate.of(2026, 12, 1)));
        stored.add(decided("MUSIC", Decision.CANCEL, null, LocalDate.of(2026, 12, 1)));
        stored.add(decided("STREAMING", Decision.KEEP, null, LocalDate.of(2026, 12, 1)));

        RecurringReport after = service.detect(6);
        assertThat(after.monthlyTotal()).isEqualByComparingTo("164.90");
        assertThat(after.plannedMonthly()).isEqualByComparingTo("84.90"); // 44.90 + 40 + 0
        assertThat(after.plannedSavings()).isEqualByComparingTo("80.00");
        RecurringCharge music = after.charges().stream().filter(c -> c.key().equals("MUSIC")).findFirst().orElseThrow();
        assertThat(music.decision().decision()).isEqualTo(Decision.CANCEL);
        assertThat(music.hint()).isEqualTo("CANCEL_PENDING"); // decided on Dec 1, charged again on Dec 3
        assertThat(after.charges()).filteredOn(c -> c.key().equals("STREAMING"))
                .singleElement().extracting(RecurringCharge::hint).isNull();
    }

    @Test
    void storesADecisionByNormalizedKey() {
        when(decisions.findBySpaceIdAndChargeKeyAndCurrency(1L, "NETFLIX", CurrencyCode.BRL)).thenReturn(Optional.empty());

        DecisionDto dto = service.decide(new DecisionRequest(" netflix ", CurrencyCode.BRL, Decision.DOWNGRADE,
                new BigDecimal("20.90"), "plan con anuncios"));

        assertThat(dto.decision()).isEqualTo(Decision.DOWNGRADE);
        assertThat(dto.newAmount()).isEqualByComparingTo("20.90");
        assertThat(dto.decidedOn()).isEqualTo(LocalDate.of(2026, 12, 10));
    }

    @Test
    void rejectsOutOfRangeMonths() {
        assertThatThrownBy(() -> service.detect(2)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.detect(25)).isInstanceOf(BadRequestException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "NETFLIX.COM, NETFLIX",
        "NETFLIX COM, NETFLIX",
        "'UBER *ONE MEMBERSHIP UBER', UBER ONE",
        "SPOTIFY* PREMIUM SUB, SPOTIFY PREMIUM",
        "Conta Telefonia 0012, CONTA TELEFONIA",
        "PÃO DE AÇÚCAR 123, PAO DE ACUCAR",
    })
    void normalizesDescriptions(String raw, String expected) {
        assertThat(RecurringService.normalize(raw)).isEqualTo(expected);
    }

    private static RecurringDecision decided(String key, Decision decision, String newAmount, LocalDate on) {
        RecurringDecision d = new RecurringDecision(1L, 1L, key, CurrencyCode.BRL);
        d.decide(decision, newAmount == null ? null : new BigDecimal(newAmount), null, on);
        return d;
    }

    private static Transaction purchase(String description, LocalDate date, String amount) {
        return Transaction.builder().accountId(1L).date(date).description(description).amount(new BigDecimal(amount))
                .currency(CurrencyCode.BRL).category(Category.SUBSCRIPTIONS).kind(TransactionKind.PURCHASE).build();
    }

    private static Transaction usd(String description, LocalDate date, String amount) {
        return Transaction.builder().accountId(1L).date(date).description(description).amount(new BigDecimal(amount))
                .currency(CurrencyCode.USD).category(Category.SUBSCRIPTIONS).kind(TransactionKind.PURCHASE).build();
    }
}
