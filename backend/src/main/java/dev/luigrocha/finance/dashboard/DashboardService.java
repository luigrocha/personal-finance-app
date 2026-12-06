package dev.luigrocha.finance.dashboard;

import static dev.luigrocha.finance.dashboard.DashboardData.categoryOf;
import static dev.luigrocha.finance.dashboard.DashboardData.sum;
import static dev.luigrocha.finance.dashboard.DashboardData.zero;

import dev.luigrocha.finance.budget.Budget;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.dashboard.MonthSummary.BudgetStatus;
import dev.luigrocha.finance.dashboard.MonthSummary.CategoryAmount;
import dev.luigrocha.finance.statement.Statement;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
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

    private final DashboardData data;

    DashboardService(DashboardData data) {
        this.data = data;
    }

    public MonthSummary monthSummary(YearMonth requested) {
        return monthSummary(requested, Basis.BILLING);
    }

    public MonthSummary monthSummary(YearMonth requested, Basis basis) {
        YearMonth month = requested != null ? requested : YearMonth.now(data.clock());
        List<Long> accountIds = data.accountIds();

        List<Transaction> cardTxs = basis == Basis.BILLING
                ? data.billedTransactions(accountIds, month, month)
                : data.purchasedTransactions(accountIds, month, month);
        Map<Category, BigDecimal> spentByCategory = new EnumMap<>(Category.class);
        cardTxs.forEach(t -> spentByCategory.merge(t.getCategory(), data.toBase(t), BigDecimal::add));
        data.fixedExpenses().forEach(p -> spentByCategory.merge(categoryOf(p), data.toBase(p), BigDecimal::add));
        BigDecimal expenses = sum(spentByCategory.values());
        BigDecimal income = data.monthlyIncome();
        BigDecimal balance = income.subtract(expenses);
        BigDecimal savingsRate = savingsRate(balance, income);

        BigDecimal expectedPct = basis == Basis.BILLING && !cardTxs.isEmpty()
                ? BigDecimal.ONE.setScale(2) : expectedPct(month);
        List<BudgetStatus> budgetStatuses = data.budgets().stream()
                .map(b -> budgetStatus(b, spentByCategory.getOrDefault(b.getCategory(), zero()), expectedPct))
                .toList();

        List<CategoryAmount> byCategory = spentByCategory.entrySet().stream()
                .map(e -> new CategoryAmount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(CategoryAmount::amount).reversed())
                .toList();

        return new MonthSummary(month.toString(), CurrencyCode.BRL, data.fx().usdRate(), income, expenses, balance,
                savingsRate, budgetStatuses, byCategory, data.futureInstallments(accountIds));
    }

    public List<TrendPoint> trend(int months) {
        return trend(months, Basis.BILLING);
    }

    public List<TrendPoint> trend(int months, Basis basis) {
        if (months < 1 || months > MAX_TREND_MONTHS) {
            throw new BadRequestException("'months' must be between 1 and " + MAX_TREND_MONTHS);
        }
        List<Long> accountIds = data.accountIds();
        YearMonth last = basis == Basis.BILLING ? data.latestBilledMonth(accountIds) : YearMonth.now(data.clock());
        YearMonth first = last.minusMonths(months - 1L);
        Map<YearMonth, List<Transaction>> byMonth;
        if (basis == Basis.BILLING) {
            byMonth = new HashMap<>();
            for (Statement st : data.statementsBetween(accountIds, first, last)) {
                byMonth.computeIfAbsent(YearMonth.from(st.getDueDate()), k -> new ArrayList<>())
                        .addAll(data.billedTransactions(st));
            }
        } else {
            byMonth = data.purchasedTransactions(accountIds, first, last).stream()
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

    /** balance / income with 3 decimals; 0 when there is no income. */
    static BigDecimal savingsRate(BigDecimal balance, BigDecimal income) {
        return income.signum() == 0
                ? BigDecimal.ZERO.setScale(3)
                : balance.divide(income, 3, RoundingMode.HALF_UP);
    }

    private BigDecimal expectedPct(YearMonth month) {
        LocalDate today = LocalDate.now(data.clock());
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
        return sum(txs.stream().filter(filter).map(data::toBase).toList());
    }
}
