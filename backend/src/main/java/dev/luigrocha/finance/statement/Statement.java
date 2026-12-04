package dev.luigrocha.finance.statement;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** An imported credit-card statement (invoice). */
@Entity
@Table(name = "statement")
public class Statement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Institution institution;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "closing_date")
    private LocalDate closingDate;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal total;

    @Column(name = "previous_balance", precision = 14, scale = 2)
    private BigDecimal previousBalance;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    @Column(nullable = false)
    private boolean reconciled;

    @Column(name = "transaction_count", nullable = false)
    private int transactionCount;

    @Convert(converter = StringListConverter.class)
    @Column(length = 4000)
    private List<String> warnings = new ArrayList<>();

    @Column(name = "imported_at", nullable = false)
    private Instant importedAt;

    protected Statement() {
    }

    @SuppressWarnings("java:S107") // plain value holder created in one place
    public Statement(Long accountId, Institution institution, LocalDate dueDate, LocalDate closingDate,
                     BigDecimal total, BigDecimal previousBalance, CurrencyCode currency, boolean reconciled,
                     int transactionCount, List<String> warnings, Instant importedAt) {
        this.accountId = accountId;
        this.institution = institution;
        this.dueDate = dueDate;
        this.closingDate = closingDate;
        this.total = total;
        this.previousBalance = previousBalance;
        this.currency = currency;
        this.reconciled = reconciled;
        this.transactionCount = transactionCount;
        this.warnings = new ArrayList<>(warnings);
        this.importedAt = importedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Institution getInstitution() {
        return institution;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public LocalDate getClosingDate() {
        return closingDate;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public BigDecimal getPreviousBalance() {
        return previousBalance;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public boolean isReconciled() {
        return reconciled;
    }

    public int getTransactionCount() {
        return transactionCount;
    }

    public List<String> getWarnings() {
        return List.copyOf(warnings);
    }

    public Instant getImportedAt() {
        return importedAt;
    }
}
