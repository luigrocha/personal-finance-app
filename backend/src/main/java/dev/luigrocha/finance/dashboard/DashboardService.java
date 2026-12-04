package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.budget.Budget;
import dev.luigrocha.finance.budget.BudgetRepository;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.dashboard.MonthSummary.BudgetStatus;
import dev.luigrocha.finance.dashboard.MonthSummary.CategoryAmount;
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
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-model calculations for the dashboard. All amounts are returned in BRL. */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    static final int MAX_TREND_MONTHS = 36;

    private final AccountService accounts;
    private final TransactionRepository transactions;
    private final StatementRepository statements;
    private final BudgetRepository budgets;
    private final ScheduledPaymentRepository scheduledPayments;
    private final FxConverter fx;
    private final CurrentUser currentUser;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public DashboardService(AccountService accounts, TransactionRepository transactions,
                            StatementRepository statements, BudgetRepository budgets,
                            ScheduledPaymentRepository scheduledPayments, FxConverter fx, CurrentUser currentUser,
                            Clock clock) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.statements = statements;
        this.budgets = budgets;
        this.scheduledPayments = scheduledPayments;
        this.fx = fx;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public MonthSummary monthSummary(YearMonth requested) {
        return monthSummary(requested, Basis.BILLING);
    }

    public MonthSummary monthSummary(YearMonth requested, Basis basis) {
        YearMonth month = requested != null ? requested : YearMonth.now(clock);
        List<Long> accountIds = accountIds();

        List<Transaction> cardTxs = basis == Basis.BILLING
                ? billedTransactions(accountIds, month, month)
                : purchasedTransactions(accountIds, month);
        Map<Category, BigDecimal> spentByCategory = new EnumMap<>(Category.class);
        cardTxs.forEach(t -> spentByCategory.merge(t.getCategory(), fx.toBase(t.getAmount(), t.getCurrency()),
                BigDecimal::add));
        fixedExpenses().forEach(p -> spentByCategory.merge(categoryOf(p), fx.toBase(p.getAmount(), p.getCurrency()),
                BigDecimal::add));
        BigDecimal expenses = sum(spentByCategory.values());
        BigDecimal income = monthlyIncome();
        BigDecimal balance = income.subtract(expenses);
        BigDecimal savingsRate = income.signum() == 0
                ? BigDecimal.ZERO.setScale(3)
                : balance.divide(income, 3, RoundingMode.HALF_UP);

        BigDecimal expectedPct = basis == Basis.BILLING && !cardTxs.isEmpty()
                ? BigDecimal.ONE.setScale(2) : expectedPct(month);
        List<BudgetStatus> budgetStatuses = budgets.findByUserIdOrderByIdAsc(currentUser.id()).stream()
                .map(b -> budgetStatus(b, spentByCategory.getOrDefault(b.getCategory(), zero()), expectedPct))
                .toList();

        List<CategoryAmount> byCategory = spentByCategory.entrySet().stream()
                .map(e -> new CategoryAmount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(CategoryAmount::amount).reversed())
                .toList();

        return new MonthSummary(month.toString(), CurrencyCode.BRL, fx.usdRate(), income, expenses, balance,
                savingsRate, budgetStatuses, byCategory, futureInstallments(accountIds));
    }

    public List<TrendPoint> trend(int months) {
        return trend(months, Basis.BILLING);
    }

    public List<TrendPoint> trend(int months, Basis basis) {
        if (months < 1 || months > MAX_TREND_MONTHS) {
            throw new BadRequestException("'months' must be between 1 and " + MAX_TREND_MONTHS);
        }
        List<Long> accountIds = accountIds();
        YearMonth last = basis == Basis.BILLING ? latestBilledMonth(accountIds) : YearMonth.now(clock);
        YearMonth first = last.minusMonths(months - 1L);
        Map<YearMonth, List<Transaction>> byMonth;
        if (accountIds.isEmpty()) {
            byMonth = Map.of();
        } else if (basis == Basis.BILLING) {
            byMonth = new java.util.HashMap<>();
            for (Statement st : statementsBetween(accountIds, first, last)) {
                byMonth.computeIfAbsent(YearMonth.from(st.getDueDate()), k -> new ArrayList<>())
                        .addAll(withoutPayments(transactions.findByStatementId(st.getId())));
            }
        } else {
            byMonth = transactions.findByAccountIdInAndDateBetweenAndKindNot(accountIds, first.atDay(1),
                            last.atEndOfMonth(), TransactionKind.PAYMENT).stream()
                    .collect(Collectors.groupingBy(t -> YearMonth.from(t.getDate())));
        }

        List<TrendPoint> points = new ArrayList<>(months);
        for (YearMonth m = first; !m.isAfter(last); m = m.plusMonths(1)) {
            List<Transaction> txs = byMonth.getOrDefault(m, List.of());
            BigDecimal total = sumConverted(txs, t -> true);
            BigDecimal previous = sumConverted(txs, t -> t.getKind() == TransactionKind.INSTALLMENT);
            BigDecimal fresh = sumConverted(txs, t -> t.getKind() == TransactionKind.NEW_INSTALLMENT_PURCHASE);
            points.add(new TrendPoint(m.toString(), total, previous, fresh, total.subtract(previous).subtract(fresh)));
        }
        return points;
    }

    /** Due month of the most recent imported statement, or the current month when there is none. */
    private YearMonth latestBilledMonth(List<Long> accountIds) {
        if (accountIds.isEmpty()) {
            return YearMonth.now(clock);
        }
        return statements.findByAccountIdInOrderByDueDateDesc(accountIds).stream().findFirst()
                .map(st -> YearMonth.from(st.getDueDate()))
                .orElse(YearMonth.now(clock));
    }

    private List<Statement> statementsBetween(List<Long> accountIds, YearMonth first, YearMonth last) {
        return statements.findByAccountIdInOrderByDueDateDesc(accountIds).stream()
                .filter(st -> {
                    YearMonth due = YearMonth.from(st.getDueDate());
                    return !due.isBefore(first) && !due.isAfter(last);
                })
                .toList();
    }

    private List<Transaction> billedTransactions(List<Long> accountIds, YearMonth first, YearMonth last) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return statementsBetween(accountIds, first, last).stream()
                .flatMap(st -> withoutPayments(transactions.findByStatementId(st.getId())).stream())
                .toList();
    }

    private List<Transaction> purchasedTransactions(List<Long> accountIds, YearMonth month) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return transactions.findByAccountIdInAndDateBetweenAndKindNot(accountIds, month.atDay(1),
                month.atEndOfMonth(), TransactionKind.PAYMENT);
    }

    private static List<Transaction> withoutPayments(List<Transaction> txs) {
        return txs.stream().filter(t -> t.getKind() != TransactionKind.PAYMENT).toList();
    }

    /** Recurring non-card outflows (rent, condo, utilities...): card bills are already counted via statements. */
    private List<ScheduledPayment> fixedExpenses() {
        return scheduledPayments.findByUserIdOrderByDayOfMonthAscIdAsc(currentUser.id()).stream()
                .filter(p -> p.getType() != PaymentType.INCOME && p.getType() != PaymentType.CARD_BILL)
                .toList();
    }

    static Category categoryOf(ScheduledPayment p) {
        return switch (p.getType()) {
            case RENT -> Category.RENT;
            case UTILITY -> Category.UTILITIES;
            case SUBSCRIPTION -> Category.SUBSCRIPTIONS;
            default -> p.getName().toLowerCase(Locale.ROOT).contains("condom") ? Category.CONDO : Category.OTHER;
        };
    }

    private BigDecimal monthlyIncome() {
        return sum(scheduledPayments.findByUserIdAndType(currentUser.id(), PaymentType.INCOME).stream()
                .map(p -> fx.toBase(p.getAmount(), p.getCurrency()))
                .toList());
    }

    /** Sum of installments still to be billed, based on the latest statement of each account. */
    private BigDecimal futureInstallments(List<Long> accountIds) {
        return sum(accountIds.stream()
                .flatMap(id -> statements.findFirstByAccountIdOrderByDueDateDesc(id).stream())
                .flatMap(s -> transactions.findByStatementId(s.getId()).stream())
                .filter(t -> t.remainingInstallments() > 0)
                .map(t -> fx.toBase(t.getAmount().multiply(BigDecimal.valueOf(t.remainingInstallments())),
                        t.getCurrency()))
                .toList());
    }

    private BigDecimal expectedPct(YearMonth month) {
        LocalDate today = LocalDate.now(clock);
        YearMonth current = YearMonth.from(today);
        if (month.isBefore(current)) {
            return BigDecimal.ONE.setScale(2);
        }
        if (month.isAfter(current)) {
            return BigDecimal.ZERO.setScale(2);
        }
        return BigDecimal.valueOf(today.getDayOfMonth())
                .divide(BigDecimal.valueOf(month.lengthOfMonth()), 2, RoundingMode.HALF_UP);
    }

    private static BudgetStatus budgetStatus(Budget budget, BigDecimal spent, BigDecimal expectedPct) {
        BigDecimal limit = budget.getMonthlyLimit();
        BigDecimal pctUsed;
        if (limit.signum() == 0) {
            // A zero cap is either untouched (0) or fully consumed (1).
            pctUsed = (spent.signum() > 0 ? BigDecimal.ONE : BigDecimal.ZERO).setScale(2);
        } else {
            pctUsed = spent.divide(limit, 2, RoundingMode.HALF_UP);
        }
        return new BudgetStatus(budget.getCategory(), spent, limit, pctUsed, expectedPct);
    }

    private BigDecimal sumConverted(List<Transaction> txs, Predicate<Transaction> filter) {
        return sum(txs.stream().filter(filter).map(t -> fx.toBase(t.getAmount(), t.getCurrency())).toList());
    }

    private static BigDecimal sum(Collection<BigDecimal> values) {
        return values.stream().reduce(zero(), BigDecimal::add);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2);
    }

    private List<Long> accountIds() {
        return accounts.currentUserAccounts().stream().map(Account::getId).toList();
    }
}
