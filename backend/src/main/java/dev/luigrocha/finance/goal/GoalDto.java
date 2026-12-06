package dev.luigrocha.finance.goal;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A goal with its progress computed server-side, all amounts in {@code currency}.
 *
 * @param savedSource   ASSET (linked asset value), LIQUID_ASSETS (EMERGENCY without asset) or MANUAL
 * @param progress      saved / target, 0..1 (capped)
 * @param monthsLeft    whole months from the current month to {@code targetDate} (min 1); null without a date
 * @param monthlyNeeded remaining / monthsLeft; null without a date
 * @param monthlyExpenses EMERGENCY only: expenses of a normal month (3-month average) used for the target
 */
public record GoalDto(Long id, String name, GoalKind kind, CurrencyCode currency, BigDecimal target, BigDecimal saved,
                      BigDecimal remaining, BigDecimal progress, Integer targetMonths, LocalDate targetDate,
                      Integer monthsLeft, BigDecimal monthlyNeeded, Long assetId, String assetName,
                      String savedSource, BigDecimal monthlyExpenses) {
}
