package dev.luigrocha.finance.goal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Body of {@code POST /goals/{id}/contributions}; negative = withdrawal. Amount in the goal's currency. */
public record ContributionRequest(@NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount) {
}
