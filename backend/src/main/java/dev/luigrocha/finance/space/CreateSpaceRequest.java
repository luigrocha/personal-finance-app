package dev.luigrocha.finance.space;

import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/spaces}. */
public record CreateSpaceRequest(@NotBlank @Size(max = 120) String name, @NotNull CurrencyCode baseCurrency) {
}
