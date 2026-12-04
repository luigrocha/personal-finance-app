package dev.luigrocha.finance.statement.parser;

import dev.luigrocha.finance.transaction.TransactionKind;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One movement line of a statement.
 *
 * @param amount positive = debit, negative = credit (payment / refund)
 */
public record ParsedTransaction(LocalDate date, String description, BigDecimal amount,
                                Integer installmentNumber, Integer installmentTotal, TransactionKind kind) {

    public boolean hasInstallment() {
        return installmentNumber != null && installmentTotal != null;
    }
}
