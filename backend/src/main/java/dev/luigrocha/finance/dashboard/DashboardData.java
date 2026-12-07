package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.budget.Budget;
import dev.luigrocha.finance.budget.BudgetQueries;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentQueries;
import dev.luigrocha.finance.statement.Statement;
import dev.luigrocha.finance.statement.StatementQueries;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import dev.luigrocha.finance.transaction.TransactionQueries;
import dev.luigrocha.finance.space.AccessLevel;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.Section;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Data access and conversions shared by the dashboard read models ({@link DashboardService},
 * {@link OverviewService}). Everything is scoped to the current space.
 */
@Component
class DashboardData {

    private static final java.util.List<String> FOOD_HINTS = java.util.List.of("comida", "food", "alimenta", "refei", "meal");

    private final AccountService accounts;
    private final TransactionQueries transactions;
    private final StatementQueries statements;
    private final BudgetQueries budgets;
    private final ScheduledPaymentQueries scheduledPayments;
    private final FxConverter fx;
    private final CurrentSpace currentSpace;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    DashboardData(AccountService accounts, TransactionQueries transactions, StatementQueries statements,
                  BudgetQueries budgets, ScheduledPaymentQueries scheduledPayments, FxConverter fx,
                  CurrentSpace currentSpace, Clock clock) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.statements = statements;
        this.budgets = budgets;
        this.scheduledPayments = scheduledPayments;
        this.fx = fx;
        this.currentSpace = currentSpace;
        this.clock = clock;
    }

    FxConverter fx() {
        return fx;
    }

    Clock clock() {
        return clock;
    }

    List<Account> accounts() {
        return accounts.currentSpaceAccounts();
    }

    List<Long> accountIds() {
        return accounts().stream().map(Account::getId).toList();
    }

    List<Budget> budgets() {
        return budgets.forSpace(currentSpace.id());
    }

    /** Due month of the most recent imported statement, or the current month when there is none. */
    YearMonth latestBilledMonth(List<Long> accountIds) {
        if (accountIds.isEmpty()) {
            return YearMonth.now(clock);
        }
        return statements.newestFirst(accountIds).stream().findFirst()
                .map(st -> YearMonth.from(st.getDueDate()))
                .orElse(YearMonth.now(clock));
    }

    /** Statements whose due month lies in {@code [first, last]}, most recent first. */
    List<Statement> statementsBetween(List<Long> accountIds, YearMonth first, YearMonth last) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return statements.newestFirst(accountIds).stream()
                .filter(st -> {
                    YearMonth due = YearMonth.from(st.getDueDate());
                    return !due.isBefore(first) && !due.isAfter(last);
                })
                .toList();
    }

    /** Non-payment transactions of one statement. */
    List<Transaction> billedTransactions(Statement statement) {
        return withoutPayments(transactions.ofStatement(statement.getId()));
    }

    /** Non-payment transactions of the statements due in {@code [first, last]}. */
    List<Transaction> billedTransactions(List<Long> accountIds, YearMonth first, YearMonth last) {
        return statementsBetween(accountIds, first, last).stream()
                .flatMap(st -> billedTransactions(st).stream())
                .toList();
    }

    /** Non-payment transactions by purchase date within {@code [first, last]}. */
    List<Transaction> purchasedTransactions(List<Long> accountIds, YearMonth first, YearMonth last) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return transactions.between(accountIds, first.atDay(1),
                last.atEndOfMonth(), TransactionKind.PAYMENT);
    }

    private static List<Transaction> withoutPayments(List<Transaction> txs) {
        return txs.stream().filter(t -> t.getKind() != TransactionKind.PAYMENT).toList();
    }

    /** Recurring non-card outflows (rent, condo, utilities...): card bills are already counted via statements. */
    List<ScheduledPayment> fixedExpenses() {
        return scheduledPayments.forSpace(currentSpace.id()).stream()
                .filter(this::visible)
                .filter(p -> p.getType() != PaymentType.INCOME && p.getType() != PaymentType.CARD_BILL)
                .toList();
    }

    List<ScheduledPayment> incomes() {
        return scheduledPayments.forSpace(currentSpace.id(), PaymentType.INCOME).stream().filter(this::visible).toList();
    }

    /** Net worth and liquid assets are shown only to members with {@code ASSETS >= VIEW} (ADR 0011). */
    boolean canSeeAssets() {
        return currentSpace.allows(Section.ASSETS, AccessLevel.VIEW);
    }

    /** A scheduled payment charged to an account the member cannot see does not count (ADR 0011). */
    private boolean visible(ScheduledPayment p) {
        return CurrentSpace.isVisible(currentSpace.visibleAccountIds(), p.getAccountId());
    }

    static Category categoryOf(ScheduledPayment p) {
        return switch (p.getType()) {
            case RENT -> Category.RENT;
            case UTILITY -> Category.UTILITIES;
            case SUBSCRIPTION -> Category.SUBSCRIPTIONS;
            default -> {
                String name = p.getName().toLowerCase(Locale.ROOT);
                if (name.contains("condom")) {
                    yield Category.CONDO;
                }
                // meal/food benefit cards (e.g. VR/VA) spent outside the imported statements
                yield FOOD_HINTS.stream().anyMatch(name::contains) ? Category.GROCERIES : Category.OTHER;
            }
        };
    }

    BigDecimal monthlyIncome() {
        return sum(incomes().stream().map(p -> fx.toBase(p.getAmount(), p.getCurrency())).toList());
    }

    /** Sum of installments still to be billed, based on the latest statement of each account. */
    BigDecimal futureInstallments(List<Long> accountIds) {
        return sum(accountIds.stream()
                .flatMap(id -> statements.latest(id).stream())
                .flatMap(s -> transactions.ofStatement(s.getId()).stream())
                .filter(t -> t.remainingInstallments() > 0)
                .map(t -> fx.toBase(t.getAmount().multiply(BigDecimal.valueOf(t.remainingInstallments())),
                        t.getCurrency()))
                .toList());
    }

    BigDecimal toBase(Transaction t) {
        return fx.toBase(t.getAmount(), t.getCurrency());
    }

    BigDecimal toBase(ScheduledPayment p) {
        return fx.toBase(p.getAmount(), p.getCurrency());
    }

    static BigDecimal sum(Collection<BigDecimal> values) {
        return values.stream().reduce(zero(), BigDecimal::add);
    }

    static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2);
    }
}
