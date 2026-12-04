package dev.luigrocha.finance.dashboard;

import java.math.BigDecimal;

/**
 * Spending of one month split by origin.
 *
 * @param installmentsPrevious installments of purchases made in earlier months
 * @param installmentsNew      first installment of purchases made this month
 * @param upfront              everything else (one-off purchases, fees, interest, net of refunds)
 */
public record TrendPoint(String month, BigDecimal total, BigDecimal installmentsPrevious,
                         BigDecimal installmentsNew, BigDecimal upfront) {
}
