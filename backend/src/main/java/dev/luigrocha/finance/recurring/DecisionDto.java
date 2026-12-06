package dev.luigrocha.finance.recurring;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DecisionDto(Decision decision, BigDecimal newAmount, String note, LocalDate decidedOn) {

    static DecisionDto from(RecurringDecision d) {
        return new DecisionDto(d.getDecision(), d.getNewAmount(), d.getNote(), d.getDecidedOn());
    }
}
