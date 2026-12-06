package dev.luigrocha.finance.transaction;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;

public record TransactionDto(Long id, Long accountId, Long statementId, LocalDate date, String description,
                             BigDecimal amount, CurrencyCode currency, Category category,
                             Installment installment, TransactionKind kind, boolean reviewed) {

    public record Installment(int number, int total) {
    }

    public static TransactionDto from(Transaction t) {
        Installment installment = t.getInstallmentNumber() != null && t.getInstallmentTotal() != null
                ? new Installment(t.getInstallmentNumber(), t.getInstallmentTotal())
                : null;
        return new TransactionDto(t.getId(), t.getAccountId(), t.getStatementId(), t.getDate(), t.getDescription(),
                t.getAmount(), t.getCurrency(), t.getCategory(), installment, t.getKind(), t.isReviewed());
    }
}
