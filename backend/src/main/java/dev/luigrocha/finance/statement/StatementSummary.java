package dev.luigrocha.finance.statement;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StatementSummary(Long id, Long accountId, Institution institution, LocalDate dueDate,
                               LocalDate closingDate, BigDecimal total, CurrencyCode currency,
                               int transactionCount, boolean reconciled, List<String> warnings) {

    public static StatementSummary from(Statement s) {
        return new StatementSummary(s.getId(), s.getAccountId(), s.getInstitution(), s.getDueDate(),
                s.getClosingDate(), s.getTotal(), s.getCurrency(), s.getTransactionCount(), s.isReconciled(),
                s.getWarnings());
    }
}
