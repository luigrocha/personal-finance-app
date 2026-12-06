package dev.luigrocha.finance.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Body of {@code POST /scheduled-payments/{id}/pay}; every field is optional: {@code paidOn} defaults to today,
 * {@code amount} to the scheduled amount, {@code period} to the month of {@code paidOn}.
 */
public record PayRequest(
        LocalDate paidOn,
        @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        YearMonth period,
        Long fromAssetId,
        @Size(max = 255) String note) {

    static final PayRequest EMPTY = new PayRequest(null, null, null, null, null);
}
