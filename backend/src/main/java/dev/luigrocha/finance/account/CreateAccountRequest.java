package dev.luigrocha.finance.account;

import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/accounts}. */
public record CreateAccountRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull AccountType type,
        @NotNull Institution institution,
        @NotNull CurrencyCode currency,
        AccountOwner owner) {
}
