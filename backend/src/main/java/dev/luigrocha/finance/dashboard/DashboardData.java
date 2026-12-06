package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.budget.Budget;
import dev.luigrocha.finance.budget.BudgetRepository;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentRepository;
import dev.luigrocha.finance.statement.Statement;
import dev.luigrocha.finance.statement.StatementRepository;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import dev.luigrocha.finance.transaction.TransactionRepository;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Data access and conversions shared by the dashboard read models ({@link DashboardService},
 * {@link OverviewService}). Everything is scoped to the current user.
 */
@Component
class DashboardData {

    private static final java.util.List<String> FOOD_HINTS = java.util.List.of("comida", "food", "alimenta", "refei", "meal");

    private final AccountService accounts;
    private final TransactionRepository transactions;
    private final StatementRepository statements;
    private final BudgetRepository budgets;
    private final ScheduledPaymentRepository scheduledPayments;
    private final FxConverter fx;
    private final CurrentUser currentUser;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    DashboardData(AccountService accounts, TransactionRepository transactions, StatementRepository statements,
                  BudgetRepository budgets, ScheduledPaymentRepository scheduledPayments, FxConverter fx,
                  CurrentUser currentUser, Clock clock) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.statements = statements;
        this.budgets = budgets;
        this.scheduledPayments = scheduledPayments;
        this.fx = fx;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    FxConverter fx() {
        return fx;
    }

    Clock clock() {
        return clock;
    }

    List<Account> accounts() {
        return accounts.currentUserAccounts();
    }

    List<Long> accountIds() {
        return accounts().stream().map(Account::getId).toList();
    }

    List<Budget> budgets() {
        return budgets.findByUserIdOrderByIdAsc(currentUser.id());
    }

    /** Due month of the most recent imported statement, or the current month when there is none. */
    YearMonth latestBilledMonth(List<Long> accountIds) {
        if (accountIds.isEmpty()) {
            return YearMonth.now(clock);
        }
        return statements.findByAccountIdInOrderByDueDateDesc(accountIds).stream().findFirst()
                .map(st -> YearMonth.from(st.getDueDate()))
                .orElse(YearMonth.now(clock));
    }

    /** Statements whose due month lies in {@code [first, last]}, most recent first. */
    List<Statement> statementsBetween(List<Long> accountIds, YearMonth first, YearMonth last) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return statements.findByAccountIdInOrderByDueDateDesc(accountIds).stream()
                .filter(st -> {
                    YearMonth due = YearMonth.from(st.getDueDate());
                    return !due.isBefore(first) && !due.isAfter(last);
                })
                .toList();
    }

    /** Non-payment transactions of one statement. */
    List<Transaction> billedTransactions(Statement statement) {
        return withoutPayments(transactions.findByStatementId(statement.getId()));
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
        return transactions.findByAccountIdInAndDateBetweenAndKindNot(accountIds, first.atDay(1),
                last.atEndOfMonth(), TransactionKind.PAYMENT);
    }

    private static List<Transaction> withoutPayments(List<Transaction> txs) {
        return txs.stream().filter(t -> t.getKind() != TransactionKind.PAYMENT).toList();
    }

    /** Recurring non-card outflows (rent, condo, utilities...): card bills are already counted via statements. */
    List<ScheduledPayment> fixedExpenses() {
        return scheduledPayments.findByUserIdOrderByDayOfMonthAscIdAsc(currentUser.id()).stream()
                .filter(p -> p.getType() != PaymentType.INCOME && p.getType() != PaymentType.CARD_BILL)
                .toList();
    }

    List<ScheduledPayment> incomes() {
        return scheduledPayments.findByUserIdAndType(currentUser.id(), PaymentType.INCOME);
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
                .flatMap(id -> statements.findFirstByAccountIdOrderByDueDateDesc(id).stream())
                .flatMap(s -> transactions.findByStatementId(s.getId()).stream())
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
