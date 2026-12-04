package dev.luigrocha.finance.statement.parser;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Result of parsing a statement.
 *
 * @param previousBalance balance carried from the previous statement ({@code null} if not printed)
 * @param warnings        non-fatal parser observations (e.g. unrecognized lines)
 */
public record ParsedStatement(Institution institution, CurrencyCode currency, LocalDate dueDate,
                              LocalDate closingDate, BigDecimal total, BigDecimal previousBalance,
                              List<ParsedTransaction> transactions, List<String> warnings) {

    public static final BigDecimal RECONCILIATION_TOLERANCE = new BigDecimal("0.01");

    public ParsedStatement {
        transactions = List.copyOf(transactions);
        warnings = List.copyOf(warnings);
    }

    /** Sum of all parsed movements (debits minus credits). */
    public BigDecimal movementsTotal() {
        return transactions.stream().map(ParsedTransaction::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** {@code previousBalance + movements} — what the total should be if every line was parsed. */
    public BigDecimal expectedTotal() {
        BigDecimal previous = previousBalance == null ? BigDecimal.ZERO : previousBalance;
        return previous.add(movementsTotal());
    }

    /** True when previous balance + movements equals the printed total within {@link #RECONCILIATION_TOLERANCE}. */
    public boolean isReconciled() {
        return expectedTotal().subtract(total).abs().compareTo(RECONCILIATION_TOLERANCE) <= 0;
    }
}
