package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.schedule.ScheduledPaymentQueries;
import dev.luigrocha.finance.budget.BudgetQueries;
import dev.luigrocha.finance.statement.StatementQueries;
import dev.luigrocha.finance.transaction.TransactionQueries;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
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
import dev.luigrocha.finance.dashboard.MonthSummary.BudgetStatus;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentRepository;
import dev.luigrocha.finance.statement.Statement;
import dev.luigrocha.finance.statement.StatementRepository;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import dev.luigrocha.finance.transaction.TransactionRepository;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class DashboardServiceTest {

    private static final Clock DEC_4_2026 = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC);

    private final AccountService accounts = mock(AccountService.class);
    private final TransactionRepository transactions = mock(TransactionRepository.class);
    private final StatementRepository statements = mock(StatementRepository.class);
    private final BudgetRepository budgets = mock(BudgetRepository.class);
    private final ScheduledPaymentRepository scheduled = mock(ScheduledPaymentRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CurrentSpace currentSpace = mock(CurrentSpace.class);

    private DashboardService service;

    @BeforeEach
    void setUp() {
        service = new DashboardService(new DashboardData(accounts, new TransactionQueries(transactions), new StatementQueries(statements),
                new BudgetQueries(budgets), new ScheduledPaymentQueries(scheduled),
                new FxConverter(new BigDecimal("5.05")), currentSpace, DEC_4_2026));
        when(currentUser.id()).thenReturn(1L);
        when(currentSpace.id()).thenReturn(1L);
        Account brl = account(1L, CurrencyCode.BRL);
        Account usd = account(2L, CurrencyCode.USD);
        when(accounts.currentSpaceAccounts()).thenReturn(List.of(brl, usd));
        when(budgets.findBySpaceIdOrderByIdAsc(1L)).thenReturn(List.of(
                new Budget(1L, 1L, Category.ONLINE_SHOPPING, new BigDecimal("300.00"), CurrencyCode.BRL),
                new Budget(1L, 1L, Category.CLOTHING, new BigDecimal("300.00"), CurrencyCode.BRL)));
        when(scheduled.findBySpaceIdAndType(1L, PaymentType.INCOME)).thenReturn(List.of(
                new ScheduledPayment(1L, 1L, "Salary", 30, new BigDecimal("8700.00"), CurrencyCode.BRL, null,
                        PaymentType.INCOME),
                new ScheduledPayment(1L, 1L, "Freelance", 2, new BigDecimal("700.00"), CurrencyCode.USD, null,
                        PaymentType.INCOME)));
    }

    @Test
    void summarizesCurrentMonthConvertingUsdAndExcludingPayments() {
        when(transactions.findByAccountIdInAndDateBetweenAndKindNot(anyList(), eq(LocalDate.of(2026, 12, 1)),
                eq(LocalDate.of(2026, 12, 31)), eq(TransactionKind.PAYMENT))).thenReturn(List.of(
                tx(1L, "450.00", CurrencyCode.BRL, Category.ONLINE_SHOPPING, TransactionKind.PURCHASE),
                tx(1L, "-50.00", CurrencyCode.BRL, Category.ONLINE_SHOPPING, TransactionKind.REFUND),
                tx(2L, "100.00", CurrencyCode.USD, Category.GROCERIES, TransactionKind.PURCHASE)));
        when(statements.findFirstByAccountIdOrderByDueDateDesc(any())).thenReturn(Optional.empty());

        MonthSummary summary = service.monthSummary(YearMonth.of(2026, 12), Basis.PURCHASE);

        assertThat(summary.month()).isEqualTo("2026-12");
        assertThat(summary.income()).isEqualByComparingTo("12235.00");   // 8700 + 700 * 5.05
        assertThat(summary.expenses()).isEqualByComparingTo("905.00");   // 450 - 50 + 100 * 5.05
        assertThat(summary.balance()).isEqualByComparingTo("11330.00");
        assertThat(summary.savingsRate()).isEqualByComparingTo("0.926");
        assertThat(summary.byCategory()).first()
                .satisfies(c -> assertThat(c.category()).isEqualTo(Category.GROCERIES));

        BudgetStatus online = summary.budgets().getFirst();
        assertThat(online.spent()).isEqualByComparingTo("400.00");
        assertThat(online.pctUsed()).isEqualByComparingTo("1.33");
        assertThat(online.expectedPct()).isEqualByComparingTo("0.13");   // day 4 of 31
        assertThat(summary.budgets().get(1).spent()).isEqualByComparingTo("0.00");
    }

    @Test
    void pastMonthsHaveFullExpectedPct() {
        MonthSummary summary = service.monthSummary(YearMonth.of(2026, 10), Basis.PURCHASE);
        assertThat(summary.budgets()).allSatisfy(b -> assertThat(b.expectedPct()).isEqualByComparingTo("1.00"));
        assertThat(summary.expenses()).isEqualByComparingTo("0");
    }

    @Test
    void futureInstallmentsUseLatestStatementPerAccount() {
        Statement latest = mock(Statement.class);
        when(latest.getId()).thenReturn(10L);
        when(statements.findFirstByAccountIdOrderByDueDateDesc(1L)).thenReturn(Optional.of(latest));
        when(statements.findFirstByAccountIdOrderByDueDateDesc(2L)).thenReturn(Optional.empty());
        when(transactions.findByStatementId(10L)).thenReturn(List.of(
                installment("129.90", 2, 6),   // 4 remaining
                installment("100.00", 3, 3),   // none remaining
                tx(1L, "80.00", CurrencyCode.BRL, Category.OTHER, TransactionKind.PURCHASE)));

        assertThat(service.monthSummary(YearMonth.of(2026, 12), Basis.PURCHASE).futureInstallments())
                .isEqualByComparingTo("519.60");
    }

    @Test
    void trendSplitsInstallmentsFromUpfrontSpending() {
        when(transactions.findByAccountIdInAndDateBetweenAndKindNot(anyList(), eq(LocalDate.of(2026, 11, 1)),
                eq(LocalDate.of(2026, 12, 31)), eq(TransactionKind.PAYMENT))).thenReturn(List.of(
                tx(1L, "100.00", CurrencyCode.BRL, Category.OTHER, TransactionKind.PURCHASE, LocalDate.of(2026, 11, 3)),
                tx(1L, "50.00", CurrencyCode.BRL, Category.OTHER, TransactionKind.INSTALLMENT, LocalDate.of(2026, 12, 1)),
                tx(1L, "30.00", CurrencyCode.BRL, Category.OTHER, TransactionKind.NEW_INSTALLMENT_PURCHASE,
                        LocalDate.of(2026, 12, 2)),
                tx(1L, "20.00", CurrencyCode.BRL, Category.OTHER, TransactionKind.PURCHASE, LocalDate.of(2026, 12, 3))));

        List<TrendPoint> trend = service.trend(2, Basis.PURCHASE);

        assertThat(trend).extracting(TrendPoint::month).containsExactly("2026-11", "2026-12");
        TrendPoint dec = trend.get(1);
        assertThat(dec.total()).isEqualByComparingTo("100.00");
        assertThat(dec.installmentsPrevious()).isEqualByComparingTo("50.00");
        assertThat(dec.installmentsNew()).isEqualByComparingTo("30.00");
        assertThat(dec.upfront()).isEqualByComparingTo("20.00");
        assertThat(trend.getFirst().upfront()).isEqualByComparingTo("100.00");
    }

    @Test
    void billingBasisCountsStatementsByDueMonthPlusFixedExpenses() {
        Statement dec = mock(Statement.class);
        when(dec.getId()).thenReturn(20L);
        when(dec.getDueDate()).thenReturn(LocalDate.of(2026, 12, 7));
        Statement nov = mock(Statement.class);
        when(nov.getId()).thenReturn(19L);
        when(nov.getDueDate()).thenReturn(LocalDate.of(2026, 11, 7));
        when(statements.findByAccountIdInOrderByDueDateDesc(anyList())).thenReturn(List.of(dec, nov));
        when(statements.findFirstByAccountIdOrderByDueDateDesc(any())).thenReturn(Optional.empty());
        // purchases made in November, billed in the statement due in December
        when(transactions.findByStatementId(20L)).thenReturn(List.of(
                tx(1L, "500.00", CurrencyCode.BRL, Category.ONLINE_SHOPPING, TransactionKind.PURCHASE,
                        LocalDate.of(2026, 11, 20)),
                tx(1L, "-1000.00", CurrencyCode.BRL, Category.OTHER, TransactionKind.PAYMENT,
                        LocalDate.of(2026, 11, 7))));
        when(scheduled.findBySpaceIdOrderByDayOfMonthAscIdAsc(1L)).thenReturn(List.of(
                new ScheduledPayment(1L, 1L, "Rent", 7, new BigDecimal("2000.00"), CurrencyCode.BRL, null,
                        PaymentType.RENT),
                new ScheduledPayment(1L, 1L, "Condominio", 10, new BigDecimal("700.00"), CurrencyCode.BRL, null,
                        PaymentType.OTHER),
                new ScheduledPayment(1L, 1L, "Card bill", 7, new BigDecimal("999.00"), CurrencyCode.BRL, 1L,
                        PaymentType.CARD_BILL)));

        MonthSummary summary = service.monthSummary(YearMonth.of(2026, 12));

        assertThat(summary.expenses()).isEqualByComparingTo("3200.00");
        assertThat(summary.byCategory()).extracting(MonthSummary.CategoryAmount::category)
                .containsExactly(Category.RENT, Category.CONDO, Category.ONLINE_SHOPPING);
        assertThat(summary.budgets().getFirst().expectedPct()).isEqualByComparingTo("1.00");
        assertThat(service.trend(2)).extracting(TrendPoint::month).containsExactly("2026-11", "2026-12");
        assertThat(service.trend(2).get(1).total()).isEqualByComparingTo("500.00");
    }

    @Test
    void trendRejectsOutOfRangeMonths() {
        assertThatThrownBy(() -> service.trend(0, Basis.PURCHASE)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.trend(37, Basis.PURCHASE)).isInstanceOf(BadRequestException.class);
    }

    private static Account account(Long id, CurrencyCode currency) {
        Account a = new Account(1L, 1L, "Card " + id, null, null, currency, null);
        ReflectionTestUtils.setField(a, "id", id);
        return a;
    }

    private static Transaction tx(Long accountId, String amount, CurrencyCode currency, Category category,
                                  TransactionKind kind) {
        return tx(accountId, amount, currency, category, kind, LocalDate.of(2026, 12, 2));
    }

    private static Transaction tx(Long accountId, String amount, CurrencyCode currency, Category category,
                                  TransactionKind kind, LocalDate date) {
        return Transaction.builder().accountId(accountId).date(date).description("DEMO")
                .amount(new BigDecimal(amount)).currency(currency).category(category).kind(kind).build();
    }

    private static Transaction installment(String amount, int number, int total) {
        return Transaction.builder().accountId(1L).date(LocalDate.of(2026, 11, 10)).description("DEMO")
                .amount(new BigDecimal(amount)).currency(CurrencyCode.BRL).category(Category.ONLINE_SHOPPING)
                .kind(TransactionKind.INSTALLMENT).installment(number, total).build();
    }
}
