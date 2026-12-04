package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.util.List;

/** Monthly overview in the user's base currency (USD amounts converted with {@code fxUsd}). */
public record MonthSummary(String month, CurrencyCode currency, BigDecimal fxUsd, BigDecimal income,
                           BigDecimal expenses, BigDecimal balance, BigDecimal savingsRate,
                           List<BudgetStatus> budgets, List<CategoryAmount> byCategory,
                           BigDecimal futureInstallments) {

    /**
     * @param pctUsed     spent / limit (1.0 = 100 %)
     * @param expectedPct fraction of the month elapsed: day / daysInMonth for the current month,
     *                    1.0 for past months and 0.0 for future months
     */
    public record BudgetStatus(Category category, BigDecimal spent, BigDecimal limit, BigDecimal pctUsed,
                               BigDecimal expectedPct) {
    }

    public record CategoryAmount(Category category, BigDecimal amount) {
    }
}
