package dev.luigrocha.finance.dashboard;

import static dev.luigrocha.finance.dashboard.DashboardData.categoryOf;
import static dev.luigrocha.finance.dashboard.DashboardData.sum;
import static dev.luigrocha.finance.dashboard.DashboardData.zero;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetService;
import dev.luigrocha.finance.asset.Liquidity;
import dev.luigrocha.finance.budget.Budget;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.dashboard.Overview.CutBack;
import dev.luigrocha.finance.dashboard.Overview.CutBackItem;
import dev.luigrocha.finance.dashboard.Overview.FlowKind;
import dev.luigrocha.finance.dashboard.Overview.FlowLine;
import dev.luigrocha.finance.dashboard.Overview.Kpis;
import dev.luigrocha.finance.dashboard.Overview.NormalMonth;
import dev.luigrocha.finance.dashboard.Overview.Period;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.statement.Statement;
import dev.luigrocha.finance.transaction.Transaction;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Normal month" overview on billing basis: card spending comes from the statements whose due month falls in
 * the last {@code months} due months (ending at the most recent statement), recurring lines from the payments
 * calendar and net worth from the assets. Everything is scoped to the current space.
 */
@Service
@Transactional(readOnly = true)
public class OverviewService {

    static final int MAX_MONTHS = 24;

    private final DashboardData data;
    private final AssetService assets;

    OverviewService(DashboardData data, AssetService assets) {
        this.data = data;
        this.assets = assets;
    }

    public Overview overview(int months) {
        if (months < 1 || months > MAX_MONTHS) {
            throw new BadRequestException("'months' must be between 1 and " + MAX_MONTHS);
        }
        List<Long> accountIds = data.accountIds();
        YearMonth last = data.latestBilledMonth(accountIds);
        YearMonth first = last.minusMonths(months - 1L);

        Map<Statement, List<Transaction>> billed = new LinkedHashMap<>();
        data.statementsBetween(accountIds, first, last).forEach(st -> billed.put(st, data.billedTransactions(st)));
        List<ScheduledPayment> fixed = data.fixedExpenses();

        List<FlowLine> flow = new ArrayList<>();
        data.incomes().forEach(p -> flow.add(new FlowLine(p.getName(), FlowKind.INCOME, p.getCurrency(),
                p.getAmount(), data.toBase(p))));
        fixed.forEach(p -> flow.add(new FlowLine(p.getName(), FlowKind.FIXED, p.getCurrency(),
                p.getAmount().negate(), data.toBase(p).negate())));
        for (Account account : data.accounts()) {
            cardLine(account, billed).ifPresent(flow::add);
        }

        BigDecimal income = total(flow, FlowKind.INCOME);
        BigDecimal fixedExpenses = total(flow, FlowKind.FIXED).negate();
        BigDecimal cardSpending = total(flow, FlowKind.CARD).negate();
        BigDecimal expenses = fixedExpenses.add(cardSpending);
        BigDecimal balance = income.subtract(expenses);
        NormalMonth normalMonth = new NormalMonth(income, fixedExpenses, cardSpending, expenses, balance,
                DashboardService.savingsRate(balance, income));

        Map<Category, BigDecimal> categoryAvg = categoryAverages(billed, fixed, months);
        CutBack cutBack = cutBack(categoryAvg, balance);

        // Asset figures only for members who may see the assets (ADR 0011, security review #3): null otherwise.
        BigDecimal netWorth = null;
        BigDecimal liquidAssets = null;
        BigDecimal reserveMonths = null;
        if (data.canSeeAssets()) {
            List<Asset> owned = assets.currentSpaceAssets();
            netWorth = sum(owned.stream().map(a -> data.fx().toBase(a.getValue(), a.getCurrency())).toList());
            liquidAssets = sum(owned.stream().filter(a -> a.getLiquidity() == Liquidity.HIGH)
                    .map(a -> data.fx().toBase(a.getValue(), a.getCurrency())).toList());
            reserveMonths = expenses.signum() == 0
                    ? zero() : liquidAssets.divide(expenses, 2, RoundingMode.HALF_UP);
        }
        Kpis kpis = new Kpis(categoryAvg.getOrDefault(Category.ONLINE_SHOPPING, zero()),
                data.futureInstallments(accountIds), netWorth, liquidAssets, reserveMonths);

        return new Overview(new Period(first.toString(), last.toString(), months), CurrencyCode.BRL,
                data.fx().usdRate(), normalMonth, flow, cutBack, kpis);
    }

    /**
     * Average monthly card spending of one account: its billed transactions in the period divided by the number
     * of due months it actually has statements for (so a card added mid-period is not under-estimated).
     */
    private Optional<FlowLine> cardLine(Account account, Map<Statement, List<Transaction>> billed) {
        List<Statement> own = billed.keySet().stream()
                .filter(st -> account.getId().equals(st.getAccountId()))
                .toList();
        long dueMonths = own.stream().map(st -> YearMonth.from(st.getDueDate())).distinct().count();
        if (dueMonths == 0) {
            return Optional.empty();
        }
        List<Transaction> txs = own.stream().flatMap(st -> billed.get(st).stream()).toList();
        BigDecimal original = sum(txs.stream().map(Transaction::getAmount).toList());
        BigDecimal base = sum(txs.stream().map(data::toBase).toList());
        BigDecimal divisor = BigDecimal.valueOf(dueMonths);
        String concept = "%s (avg %d statement%s)".formatted(account.getName(), dueMonths, dueMonths == 1 ? "" : "s");
        return Optional.of(new FlowLine(concept, FlowKind.CARD, account.getCurrency(),
                original.divide(divisor, 2, RoundingMode.HALF_UP).negate(),
                base.divide(divisor, 2, RoundingMode.HALF_UP).negate()));
    }

    /** Card spending per category averaged over {@code months}, plus the fixed lines mapped to a category. */
    private Map<Category, BigDecimal> categoryAverages(Map<Statement, List<Transaction>> billed,
                                                       List<ScheduledPayment> fixed, int months) {
        Map<Category, BigDecimal> totals = new EnumMap<>(Category.class);
        billed.values().forEach(txs -> txs.forEach(t -> totals.merge(t.getCategory(), data.toBase(t),
                BigDecimal::add)));
        BigDecimal divisor = BigDecimal.valueOf(months);
        Map<Category, BigDecimal> averages = new EnumMap<>(Category.class);
        totals.forEach((category, total) -> averages.put(category, total.divide(divisor, 2, RoundingMode.HALF_UP)));
        fixed.forEach(p -> averages.merge(categoryOf(p), data.toBase(p), BigDecimal::add));
        return averages;
    }

    private CutBack cutBack(Map<Category, BigDecimal> categoryAvg, BigDecimal balance) {
        List<CutBackItem> items = new ArrayList<>();
        for (Budget budget : data.budgets()) {
            BigDecimal limit = data.fx().toBase(budget.getMonthlyLimit(), budget.getCurrency());
            BigDecimal avg = categoryAvg.getOrDefault(budget.getCategory(), zero());
            if (avg.compareTo(limit) > 0) {
                items.add(new CutBackItem(budget.getCategory(), avg, limit, avg.subtract(limit)));
            }
        }
        items.sort(Comparator.comparing(CutBackItem::savings).reversed()
                .thenComparing(CutBackItem::category));
        BigDecimal totalSavings = sum(items.stream().map(CutBackItem::savings).toList());
        return new CutBack(List.copyOf(items), totalSavings, balance.add(totalSavings));
    }

    private static BigDecimal total(List<FlowLine> flow, FlowKind kind) {
        return sum(flow.stream().filter(l -> l.kind() == kind).map(FlowLine::amountBase).toList());
    }
}
