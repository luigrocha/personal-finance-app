package dev.luigrocha.finance.trip;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Body of {@code POST /trips/{id}/expenses}; amount in the trip's currency. */
public record ExpenseRequest(
        @NotNull Long lineId,
        @NotNull LocalDate date,
        @NotBlank @Size(max = 255) String description,
        @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal amount) {
}
