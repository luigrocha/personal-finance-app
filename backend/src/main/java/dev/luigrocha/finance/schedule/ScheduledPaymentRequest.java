package dev.luigrocha.finance.schedule;

import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ScheduledPaymentRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull @Min(1) @Max(31) Integer dayOfMonth,
        @NotNull @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @NotNull CurrencyCode currency,
        Long accountId,
        @NotNull PaymentType type) {
}
