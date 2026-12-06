package dev.luigrocha.finance.trip;

import com.fasterxml.jackson.annotation.JsonIgnore;
import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Body of {@code POST/PUT /trips}. On PUT, lines with an {@code id} are updated, lines without one are added and
 * existing lines left out are removed (with their expenses).
 */
public record TripRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @NotNull CurrencyCode currency,
        @NotEmpty @Size(max = 20) List<@Valid Line> lines) {

    public record Line(Long id, @NotBlank @Size(max = 120) String name,
                       @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal limit) {
    }

    @JsonIgnore
    @AssertTrue(message = "endDate must not be before startDate")
    public boolean isDateRangeValid() {
        return startDate == null || endDate == null || !endDate.isBefore(startDate);
    }
}
