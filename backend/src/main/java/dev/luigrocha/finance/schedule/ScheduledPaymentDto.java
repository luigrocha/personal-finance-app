package dev.luigrocha.finance.schedule;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/** @param paidThisMonth the payment record of the current month, or {@code null} when not paid yet */
public record ScheduledPaymentDto(Long id, String name, int dayOfMonth, BigDecimal amount, CurrencyCode currency,
                                  Long accountId, PaymentType type, PaidThisMonth paidThisMonth) {

    public record PaidThisMonth(Long recordId, LocalDate paidOn) {
    }

    static ScheduledPaymentDto from(ScheduledPayment p, PaidThisMonth paidThisMonth) {
        return new ScheduledPaymentDto(p.getId(), p.getName(), p.getDayOfMonth(), p.getAmount(), p.getCurrency(),
                p.getAccountId(), p.getType(), paidThisMonth);
    }
}
