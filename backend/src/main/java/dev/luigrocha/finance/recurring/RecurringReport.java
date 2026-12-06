package dev.luigrocha.finance.recurring;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Result of {@code GET /recurring}: what repeats every month and what it costs, in the base currency.
 *
 * @param monthlyTotal sum of {@code amountBase} of the charges still active
 * @param priceIncreases how many active charges went up 5% or more in their latest month
 */
public record RecurringReport(YearMonth from, YearMonth to, CurrencyCode currency, BigDecimal fxUsd,
                              BigDecimal monthlyTotal, BigDecimal annualTotal, int priceIncreases,
                              List<RecurringCharge> charges) {
}
