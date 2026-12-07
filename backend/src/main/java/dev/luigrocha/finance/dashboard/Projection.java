package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.schedule.PaymentType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Expected liquid balance for the next {@code days} days, in the base currency (BRL): today's HIGH-liquidity
 * assets plus every scheduled income and payment that has not been marked as paid.
 *
 * @param firstNegative  first day the balance goes below zero, or null
 * @param includesAssets false when the member may not see the assets ({@code ASSETS = NONE}): the balance then starts
 *                       at zero and only shows the scheduled flows
 */
public record Projection(LocalDate start, int days, CurrencyCode currency, BigDecimal fxUsd,
                         BigDecimal startBalance, BigDecimal endBalance, Point lowest, LocalDate firstNegative,
                         List<Point> points, List<Event> events,
                         boolean includesAssets) {

    /** Balance at the end of {@code date}. */
    public record Point(LocalDate date, BigDecimal balance) {
    }

    /**
     * One scheduled occurrence; {@code amountBase} is signed (income positive).
     * {@code overdue} = due earlier this month, not marked as paid, so it is counted today.
     */
    public record Event(LocalDate date, Long scheduledPaymentId, String name, PaymentType type,
                        CurrencyCode currency, BigDecimal amountOriginal, BigDecimal amountBase, boolean overdue) {
    }
}
