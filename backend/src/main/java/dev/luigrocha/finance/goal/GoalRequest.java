package dev.luigrocha.finance.goal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of {@code POST/PUT /goals}. EMERGENCY needs {@code targetMonths} (and is always in BRL, the base currency);
 * SAVINGS needs {@code targetAmount}. {@code savedAmount} is ignored when {@code assetId} is set.
 */
public record GoalRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull GoalKind kind,
        @NotNull CurrencyCode currency,
        @Positive @Digits(integer = 12, fraction = 2) BigDecimal targetAmount,
        @Min(1) @Max(24) Integer targetMonths,
        LocalDate targetDate,
        Long assetId,
        @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal savedAmount) {

    @JsonIgnore
    @AssertTrue(message = "EMERGENCY goals need targetMonths; SAVINGS goals need targetAmount")
    public boolean isTargetConsistentWithKind() {
        if (kind == null) {
            return true;
        }
        return kind == GoalKind.EMERGENCY ? targetMonths != null : targetAmount != null;
    }
}
