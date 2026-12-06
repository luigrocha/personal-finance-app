package dev.luigrocha.finance.asset;

import com.fasterxml.jackson.annotation.JsonIgnore;
import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Body of {@code POST/PUT /assets}; {@code id} and {@code updatedAt} are assigned by the server. */
public record AssetRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull AssetType type,
        @NotNull CurrencyCode currency,
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal value,
        @NotNull Liquidity liquidity) {

    /** Debts are stored with a negative value; every other type must not be negative. */
    @JsonIgnore
    @AssertTrue(message = "DEBT values must be <= 0 and other asset values must be >= 0")
    public boolean isSignConsistentWithType() {
        if (type == null || value == null) {
            return true;
        }
        return type == AssetType.DEBT ? value.signum() <= 0 : value.signum() >= 0;
    }
}
