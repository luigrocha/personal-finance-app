package dev.luigrocha.finance.trip;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseDto(Long id, Long lineId, String lineName, LocalDate date, String description,
                         BigDecimal amount) {
}
