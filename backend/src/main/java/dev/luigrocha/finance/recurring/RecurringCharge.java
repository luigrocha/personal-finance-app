package dev.luigrocha.finance.recurring;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * A charge that repeats every month on the cards (subscriptions, memberships, phone bills).
 *
 * @param key           normalized description used to group charges ("NETFLIX")
 * @param months        how many of the analysed months it appeared in
 * @param amount        what it cost in its latest month (several charges in one month are added up)
 * @param previousAmount what it cost the month before its latest one
 * @param priceChange   (amount - previous) / previous when it moved by 5% or more, else null
 * @param missing       true when it did not appear in the latest analysed month (cancelled or late)
 * @param history       amount per month, oldest first
 * @param decision      what the user decided (null = not decided yet)
 * @param hint          PRICE_UP, STOPPED or CANCEL_PENDING (decided CANCEL but still charged); null otherwise
 * @param plannedBase   monthly cost in the base currency after the decision (CANCEL = 0, DOWNGRADE = new price)
 */
public record RecurringCharge(String key, String name, Category category, CurrencyCode currency, int months,
                              LocalDate lastDate, BigDecimal amount, BigDecimal previousAmount,
                              BigDecimal priceChange, boolean missing, BigDecimal amountBase,
                              BigDecimal annualBase, List<MonthAmount> history, DecisionDto decision,
                              String hint, BigDecimal plannedBase) {

    public record MonthAmount(YearMonth month, BigDecimal amount) {
    }
}
