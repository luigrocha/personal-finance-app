package dev.luigrocha.finance.schedule;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;

public record ScheduledPaymentDto(Long id, String name, int dayOfMonth, BigDecimal amount, CurrencyCode currency,
                                  Long accountId, PaymentType type) {

    static ScheduledPaymentDto from(ScheduledPayment p) {
        return new ScheduledPaymentDto(p.getId(), p.getName(), p.getDayOfMonth(), p.getAmount(), p.getCurrency(),
                p.getAccountId(), p.getType());
    }
}
