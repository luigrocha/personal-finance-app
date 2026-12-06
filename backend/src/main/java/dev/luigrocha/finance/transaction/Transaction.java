package dev.luigrocha.finance.transaction;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A single card/account movement. Other aggregates (account, statement) are referenced by id.
 * Positive amounts are debits (spending); negative amounts are credits (payments, refunds).
 */
@Entity
@Table(name = "financial_transaction")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(name = "statement_id")
    private Long statementId;

    @Column(name = "txn_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionKind kind;

    @Column(name = "installment_number")
    private Integer installmentNumber;

    @Column(name = "installment_total")
    private Integer installmentTotal;

    /** False while the transaction waits in the "Por revisar" inbox. */
    @Column(nullable = false)
    private boolean reviewed = true;

    protected Transaction() {
    }

    private Transaction(Builder b) {
        this.accountId = b.accountId;
        this.statementId = b.statementId;
        this.date = b.date;
        this.description = b.description;
        this.amount = b.amount;
        this.currency = b.currency;
        this.category = b.category;
        this.kind = b.kind;
        this.installmentNumber = b.installmentNumber;
        this.installmentTotal = b.installmentTotal;
        this.reviewed = b.reviewed;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Changing the category is a review: the transaction leaves the inbox. */
    public void recategorize(Category newCategory) {
        this.category = newCategory;
        this.reviewed = true;
    }

    public void markReviewed() {
        this.reviewed = true;
    }

    public boolean isReviewed() {
        return reviewed;
    }

    /** Installments still to be billed after this one ({@code total - number}), 0 if not an installment. */
    public int remainingInstallments() {
        if (installmentNumber == null || installmentTotal == null) {
            return 0;
        }
        return Math.max(0, installmentTotal - installmentNumber);
    }

    public Long getId() {
        return id;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Long getStatementId() {
        return statementId;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public Category getCategory() {
        return category;
    }

    public TransactionKind getKind() {
        return kind;
    }

    public Integer getInstallmentNumber() {
        return installmentNumber;
    }

    public Integer getInstallmentTotal() {
        return installmentTotal;
    }

    public static final class Builder {
        private Long accountId;
        private Long statementId;
        private LocalDate date;
        private String description;
        private BigDecimal amount;
        private CurrencyCode currency;
        private Category category = Category.OTHER;
        private TransactionKind kind = TransactionKind.PURCHASE;
        private Integer installmentNumber;
        private Integer installmentTotal;
        private boolean reviewed = true;

        public Builder reviewed(boolean v) { this.reviewed = v; return this; }
        public Builder accountId(Long v) { this.accountId = v; return this; }
        public Builder statementId(Long v) { this.statementId = v; return this; }
        public Builder date(LocalDate v) { this.date = v; return this; }
        public Builder description(String v) { this.description = v; return this; }
        public Builder amount(BigDecimal v) { this.amount = v; return this; }
        public Builder currency(CurrencyCode v) { this.currency = v; return this; }
        public Builder category(Category v) { this.category = v; return this; }
        public Builder kind(TransactionKind v) { this.kind = v; return this; }

        public Builder installment(Integer number, Integer total) {
            this.installmentNumber = number;
            this.installmentTotal = total;
            return this;
        }

        public Transaction build() {
            return new Transaction(this);
        }
    }
}
