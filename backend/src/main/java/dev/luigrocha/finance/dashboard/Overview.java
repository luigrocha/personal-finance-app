package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.util.List;

/**
 * "A normal month": averages over the last {@code months} billing (due) months, in the base currency (BRL)
 * unless a field says {@code Original}.
 */
public record Overview(Period period, CurrencyCode currency, BigDecimal fxUsd, NormalMonth normalMonth,
                       List<FlowLine> flow, CutBack cutBack, Kpis kpis) {

    /** Due months {@code from..to} (inclusive, {@code yyyy-MM}). */
    public record Period(String from, String to, int months) {
    }

    public record NormalMonth(BigDecimal income, BigDecimal fixedExpenses, BigDecimal cardSpending,
                              BigDecimal expenses, BigDecimal balance, BigDecimal savingsRate) {
    }

    public enum FlowKind {
        INCOME,
        FIXED,
        CARD
    }

    /** One monthly flow line; outflows are negative. */
    public record FlowLine(String concept, FlowKind kind, CurrencyCode currency, BigDecimal amountOriginal,
                           BigDecimal amountBase) {
    }

    public record CutBack(List<CutBackItem> items, BigDecimal totalSavings, BigDecimal balanceWithCaps) {
    }

    /** A budget whose monthly average exceeds its limit; {@code savings = avgSpent - limit}. */
    public record CutBackItem(Category category, BigDecimal avgSpent, BigDecimal limit, BigDecimal savings) {
    }

    /** {@code netWorth}, {@code liquidAssets} and {@code reserveMonths} are null without {@code ASSETS >= VIEW}. */
    public record Kpis(BigDecimal onlineShoppingAvg, BigDecimal futureInstallments, BigDecimal netWorth,
                       BigDecimal liquidAssets, BigDecimal reserveMonths) {
    }
}
