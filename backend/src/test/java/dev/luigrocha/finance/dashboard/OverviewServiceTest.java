package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.schedule.ScheduledPaymentQueries;
import dev.luigrocha.finance.budget.BudgetQueries;
import dev.luigrocha.finance.statement.StatementQueries;
import dev.luigrocha.finance.transaction.TransactionQueries;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetService;
import dev.luigrocha.finance.asset.AssetType;
import dev.luigrocha.finance.asset.Liquidity;
import dev.luigrocha.finance.budget.Budget;
import dev.luigrocha.finance.budget.BudgetRepository;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.dashboard.Overview.CutBackItem;
import dev.luigrocha.finance.dashboard.Overview.FlowKind;
import dev.luigrocha.finance.dashboard.Overview.FlowLine;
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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Overview math with synthetic data. Period Sep..Dec 2026 (months = 4):
 * card 1 (BRL) has 4 statements in the period (+1 older one that must be ignored),
 * card 2 (USD) only has statements for 2 of the 4 due months.
 */
class OverviewServiceTest {

    private static final Clock DEC_4_2026 = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC);

    private final AccountService accounts = mock(AccountService.class);
    private final TransactionRepository transactions = mock(TransactionRepository.class);
    private final StatementRepository statements = mock(StatementRepository.class);
    private final BudgetRepository budgets = mock(BudgetRepository.class);
    private final ScheduledPaymentRepository scheduled = mock(ScheduledPaymentRepository.class);
    private final AssetService assets = mock(AssetService.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CurrentSpace currentSpace = mock(CurrentSpace.class);

    private OverviewService service;

    @BeforeEach
    void setUp() {
        service = new OverviewService(new DashboardData(accounts, new TransactionQueries(transactions), new StatementQueries(statements),
                new BudgetQueries(budgets), new ScheduledPaymentQueries(scheduled),
                new FxConverter(new BigDecimal("5.05")), currentSpace, DEC_4_2026), assets);
        when(currentUser.id()).thenReturn(1L);
        when(currentSpace.id()).thenReturn(1L);
        when(currentSpace.allows(any(), any())).thenReturn(true);
        when(accounts.currentSpaceAccounts()).thenReturn(List.of(
                account(1L, "Card BRL", CurrencyCode.BRL), account(2L, "Card USD", CurrencyCode.USD)));
        when(statements.findFirstByAccountIdOrderByDueDateDesc(any())).thenReturn(Optional.empty());
        when(budgets.findBySpaceIdOrderByIdAsc(1L)).thenReturn(List.of(
                budget(Category.ONLINE_SHOPPING, "300.00"),
                budget(Category.CLOTHING, "300.00"),
                budget(Category.GROCERIES, "800.00"),
                budget(Category.RENT, "1500.00")));
        when(scheduled.findBySpaceIdAndType(1L, PaymentType.INCOME)).thenReturn(List.of(
                payment("Salary", "8700.00", CurrencyCode.BRL, PaymentType.INCOME),
                payment("Freelance", "700.00", CurrencyCode.USD, PaymentType.INCOME)));
        when(scheduled.findBySpaceIdOrderByDayOfMonthAscIdAsc(1L)).thenReturn(List.of(
                payment("Rent", "2000.00", CurrencyCode.BRL, PaymentType.RENT),
                payment("Condominio", "700.00", CurrencyCode.BRL, PaymentType.OTHER),
                payment("Card bill", "999.00", CurrencyCode.BRL, PaymentType.CARD_BILL),
                payment("Salary", "8700.00", CurrencyCode.BRL, PaymentType.INCOME)));
        when(assets.currentSpaceAssets()).thenReturn(List.of(
                asset(AssetType.CASH, "21000.00", CurrencyCode.BRL, Liquidity.HIGH),
                asset(AssetType.SAVINGS, "1000.00", CurrencyCode.BRL, Liquidity.HIGH),
                asset(AssetType.INVESTMENT, "1000.00", CurrencyCode.USD, Liquidity.MEDIUM),
                asset(AssetType.DEBT, "-3000.00", CurrencyCode.BRL, Liquidity.DEBT)));

        Statement brlDec = statement(40L, 1L, LocalDate.of(2026, 12, 7));
        Statement usdDec = statement(50L, 2L, LocalDate.of(2026, 12, 4));
        Statement usdNov = statement(49L, 2L, LocalDate.of(2026, 11, 4));
        Statement brlNov = statement(39L, 1L, LocalDate.of(2026, 11, 7));
        Statement brlOct = statement(38L, 1L, LocalDate.of(2026, 10, 7));
        Statement brlSep = statement(37L, 1L, LocalDate.of(2026, 9, 7));
        Statement brlAug = statement(36L, 1L, LocalDate.of(2026, 8, 7));
        when(statements.findByAccountIdInOrderByDueDateDesc(anyList()))
                .thenReturn(List.of(brlDec, usdDec, usdNov, brlNov, brlOct, brlSep, brlAug));
        when(transactions.findByStatementId(40L)).thenReturn(List.of(
                tx("1000.00", CurrencyCode.BRL, Category.ONLINE_SHOPPING, TransactionKind.PURCHASE),
                tx("200.00", CurrencyCode.BRL, Category.GROCERIES, TransactionKind.PURCHASE),
                tx("-5000.00", CurrencyCode.BRL, Category.OTHER, TransactionKind.PAYMENT)));
        when(transactions.findByStatementId(39L)).thenReturn(List.of(
                tx("600.00", CurrencyCode.BRL, Category.ONLINE_SHOPPING, TransactionKind.INSTALLMENT),
                tx("400.00", CurrencyCode.BRL, Category.CLOTHING, TransactionKind.PURCHASE)));
        when(transactions.findByStatementId(38L)).thenReturn(List.of(
                tx("400.00", CurrencyCode.BRL, Category.ONLINE_SHOPPING, TransactionKind.PURCHASE)));
        when(transactions.findByStatementId(37L)).thenReturn(List.of(
                tx("400.00", CurrencyCode.BRL, Category.GROCERIES, TransactionKind.PURCHASE)));
        when(transactions.findByStatementId(36L)).thenReturn(List.of(
                tx("9999.00", CurrencyCode.BRL, Category.ONLINE_SHOPPING, TransactionKind.PURCHASE)));
        when(transactions.findByStatementId(50L)).thenReturn(List.of(
                tx("100.00", CurrencyCode.USD, Category.ONLINE_SHOPPING, TransactionKind.PURCHASE)));
        when(transactions.findByStatementId(49L)).thenReturn(List.of(
                tx("60.00", CurrencyCode.USD, Category.CLOTHING, TransactionKind.PURCHASE)));
    }

    @Test
    void periodEndsAtTheDueMonthOfTheLatestStatement() {
        Overview overview = service.overview(4);

        assertThat(overview.period()).isEqualTo(new Overview.Period("2026-09", "2026-12", 4));
        assertThat(overview.currency()).isEqualTo(CurrencyCode.BRL);
        assertThat(overview.fxUsd()).isEqualByComparingTo("5.05");
    }

    @Test
    void flowHasIncomeFixedAndOneCardLinePerAccount() {
        List<FlowLine> flow = service.overview(4).flow();

        assertThat(flow).extracting(FlowLine::concept).containsExactly("Salary", "Freelance", "Rent",
                "Condominio", "Card BRL (avg 4 statements)", "Card USD (avg 2 statements)");
        assertThat(flow).extracting(FlowLine::kind).containsExactly(FlowKind.INCOME, FlowKind.INCOME,
                FlowKind.FIXED, FlowKind.FIXED, FlowKind.CARD, FlowKind.CARD);

        FlowLine freelance = flow.get(1);
        assertThat(freelance.currency()).isEqualTo(CurrencyCode.USD);
        assertThat(freelance.amountOriginal()).isEqualByComparingTo("700.00");
        assertThat(freelance.amountBase()).isEqualByComparingTo("3535.00");
        assertThat(flow.get(2).amountBase()).isEqualByComparingTo("-2000.00");
    }

    @Test
    void cardAverageUsesOnlyTheDueMonthsTheAccountHasStatementsFor() {
        List<FlowLine> flow = service.overview(4).flow();

        // 1000 + 200 + 600 + 400 + 400 + 400 over 4 statements; payment and the August statement excluded
        FlowLine brl = flow.get(4);
        assertThat(brl.currency()).isEqualTo(CurrencyCode.BRL);
        assertThat(brl.amountOriginal()).isEqualByComparingTo("-750.00");
        assertThat(brl.amountBase()).isEqualByComparingTo("-750.00");

        // (100 + 60) USD over 2 due months, not 4; converted at 5.05
        FlowLine usd = flow.get(5);
        assertThat(usd.currency()).isEqualTo(CurrencyCode.USD);
        assertThat(usd.amountOriginal()).isEqualByComparingTo("-80.00");
        assertThat(usd.amountBase()).isEqualByComparingTo("-404.00");
    }

    @Test
    void normalMonthTotals() {
        Overview.NormalMonth m = service.overview(4).normalMonth();

        assertThat(m.income()).isEqualByComparingTo("12235.00");       // 8700 + 700 * 5.05
        assertThat(m.fixedExpenses()).isEqualByComparingTo("2700.00"); // card bill and income excluded
        assertThat(m.cardSpending()).isEqualByComparingTo("1154.00");  // 750 + 404
        assertThat(m.expenses()).isEqualByComparingTo("3854.00");
        assertThat(m.balance()).isEqualByComparingTo("8381.00");
        assertThat(m.savingsRate()).isEqualByComparingTo("0.685");
    }

    @Test
    void cutBackListsBudgetsOverTheirCapSortedBySavings() {
        Overview overview = service.overview(4);

        // ONLINE_SHOPPING: (1000 + 600 + 400 + 100 * 5.05) / 4 = 626.25 -> 326.25 over
        // RENT: fixed line 2000 vs 1500 -> 500 over (first)
        // CLOTHING: (400 + 303) / 4 = 175.75 and GROCERIES 150 stay under their caps
        assertThat(overview.cutBack().items()).extracting(CutBackItem::category)
                .containsExactly(Category.RENT, Category.ONLINE_SHOPPING);
        CutBackItem online = overview.cutBack().items().get(1);
        assertThat(online.avgSpent()).isEqualByComparingTo("626.25");
        assertThat(online.limit()).isEqualByComparingTo("300.00");
        assertThat(online.savings()).isEqualByComparingTo("326.25");
        assertThat(overview.cutBack().totalSavings()).isEqualByComparingTo("826.25");
        assertThat(overview.cutBack().balanceWithCaps()).isEqualByComparingTo("9207.25"); // 8381 + 826.25
        assertThat(overview.kpis().onlineShoppingAvg()).isEqualByComparingTo("626.25");
    }

    @Test
    void kpisIncludeNetWorthLiquidAssetsAndReserveMonths() {
        Overview.Kpis kpis = service.overview(4).kpis();

        assertThat(kpis.netWorth()).isEqualByComparingTo("24050.00");    // 21000 + 1000 + 1000 * 5.05 - 3000
        assertThat(kpis.liquidAssets()).isEqualByComparingTo("22000.00");
        assertThat(kpis.reserveMonths()).isEqualByComparingTo("5.71");   // 22000 / 3854
        assertThat(kpis.futureInstallments()).isEqualByComparingTo("0.00");
    }

    @Test
    void shorterPeriodOnlyCountsStatementsDueInIt() {
        Overview overview = service.overview(1);

        assertThat(overview.period()).isEqualTo(new Overview.Period("2026-12", "2026-12", 1));
        assertThat(overview.flow()).filteredOn(l -> l.kind() == FlowKind.CARD)
                .extracting(FlowLine::amountBase)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("-1200.00"), new BigDecimal("-505.00"));
    }

    @Test
    void withoutStatementsOrExpensesThePeriodEndsThisMonthAndReserveIsZero() {
        when(statements.findByAccountIdInOrderByDueDateDesc(anyList())).thenReturn(List.of());
        when(scheduled.findBySpaceIdOrderByDayOfMonthAscIdAsc(1L)).thenReturn(List.of());

        Overview overview = service.overview(4);

        assertThat(overview.period().to()).isEqualTo("2026-12");
        assertThat(overview.flow()).extracting(FlowLine::kind).containsOnly(FlowKind.INCOME);
        assertThat(overview.normalMonth().expenses()).isEqualByComparingTo("0");
        assertThat(overview.cutBack().items()).isEmpty();
        assertThat(overview.kpis().reserveMonths()).isEqualByComparingTo("0");
    }

    @Test
    void rejectsOutOfRangeMonths() {
        assertThatThrownBy(() -> service.overview(0)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.overview(25)).isInstanceOf(BadRequestException.class);
    }

    private static Account account(Long id, String name, CurrencyCode currency) {
        Account a = new Account(1L, 1L, name, null, null, currency, null);
        ReflectionTestUtils.setField(a, "id", id);
        return a;
    }

    private static Budget budget(Category category, String limit) {
        return new Budget(1L, 1L, category, new BigDecimal(limit), CurrencyCode.BRL);
    }

    private static ScheduledPayment payment(String name, String amount, CurrencyCode currency, PaymentType type) {
        return new ScheduledPayment(1L, 1L, name, 5, new BigDecimal(amount), currency, null, type);
    }

    private static Asset asset(AssetType type, String value, CurrencyCode currency, Liquidity liquidity) {
        return new Asset(1L, 1L, "Demo " + type, type, currency, new BigDecimal(value), liquidity,
                LocalDate.of(2026, 12, 1));
    }

    private static Statement statement(Long id, Long accountId, LocalDate due) {
        Statement st = mock(Statement.class);
        when(st.getId()).thenReturn(id);
        when(st.getAccountId()).thenReturn(accountId);
        when(st.getDueDate()).thenReturn(due);
        return st;
    }

    private static Transaction tx(String amount, CurrencyCode currency, Category category, TransactionKind kind) {
        return Transaction.builder().accountId(1L).date(LocalDate.of(2026, 11, 2)).description("DEMO")
                .amount(new BigDecimal(amount)).currency(currency).category(category).kind(kind).build();
    }
}
