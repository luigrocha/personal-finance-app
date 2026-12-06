package dev.luigrocha.finance.payment;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

public record PaymentRecordDto(Long id, Long scheduledPaymentId, String name, YearMonth period, LocalDate paidOn,
                               BigDecimal amount, CurrencyCode currency, Long fromAssetId, String note) {

    static PaymentRecordDto from(PaymentRecord r, String name) {
        return new PaymentRecordDto(r.getId(), r.getScheduledPaymentId(), name, r.getPeriod(), r.getPaidOn(),
                r.getAmount(), r.getCurrency(), r.getFromAssetId(), r.getNote());
    }
}
