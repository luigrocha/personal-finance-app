package dev.luigrocha.finance.recurring;

import com.fasterxml.jackson.annotation.JsonIgnore;
import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Body of {@code PUT /recurring/decisions}: DOWNGRADE needs {@code newAmount} (the cheaper plan's price). */
public record DecisionRequest(
        @NotBlank @Size(max = 120) String key,
        @NotNull CurrencyCode currency,
        @NotNull Decision decision,
        @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal newAmount,
        @Size(max = 255) String note) {

    @JsonIgnore
    @AssertTrue(message = "DOWNGRADE needs newAmount")
    public boolean isNewAmountConsistent() {
        return decision != Decision.DOWNGRADE || newAmount != null;
    }
}
