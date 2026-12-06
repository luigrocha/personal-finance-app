package dev.luigrocha.finance.trip;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A trip with its progress, all amounts in {@code currency}.
 *
 * @param status        UPCOMING, ONGOING or FINISHED (relative to today)
 * @param day           day of the trip today (1..totalDays), 0 before it starts, totalDays after it ends
 * @param expectedShare day / totalDays: the share of the budget a steady pace would have used by today
 * @param baseLimit     total limit in the base currency (BRL)
 */
public record TripDto(Long id, String name, LocalDate startDate, LocalDate endDate, CurrencyCode currency,
                      String status, int day, int totalDays, BigDecimal expectedShare, BigDecimal limit,
                      BigDecimal spent, BigDecimal remaining, BigDecimal baseLimit, BigDecimal baseSpent,
                      List<LineDto> lines) {

    /** @param overPace spent more than the expected share + 10 points of its limit */
    public record LineDto(Long id, String name, BigDecimal limit, BigDecimal spent, BigDecimal remaining,
                          BigDecimal share, boolean overPace) {
    }
}
