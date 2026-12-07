package dev.luigrocha.finance.schedule;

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

/** A recurring monthly payment or income (rent, card bill, salary...). */
@Entity
@Table(name = "scheduled_payment")
public class ScheduledPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "space_id", nullable = false)
    private Long spaceId;

    /** Who created the row (column {@code user_id}, kept from before spaces; never used for access control). */
    @Column(name = "user_id", nullable = false)
    private Long createdBy;

    @Column(nullable = false)
    private String name;

    @Column(name = "day_of_month", nullable = false)
    private int dayOfMonth;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    @Column(name = "account_id")
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", nullable = false)
    private PaymentType type;

    protected ScheduledPayment() {
    }

    @SuppressWarnings("java:S107")
    public ScheduledPayment(Long spaceId, Long createdBy, String name, int dayOfMonth, BigDecimal amount,
                            CurrencyCode currency,
                            Long accountId, PaymentType type) {
        this.spaceId = spaceId;
        this.createdBy = createdBy;
        update(name, dayOfMonth, amount, currency, accountId, type);
    }

    public final void update(String name, int dayOfMonth, BigDecimal amount, CurrencyCode currency,
                             Long accountId, PaymentType type) {
        this.name = name;
        this.dayOfMonth = dayOfMonth;
        this.amount = amount;
        this.currency = currency;
        this.accountId = accountId;
        this.type = type;
    }

    public Long getId() {
        return id;
    }

    public Long getSpaceId() {
        return spaceId;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public String getName() {
        return name;
    }

    public int getDayOfMonth() {
        return dayOfMonth;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public Long getAccountId() {
        return accountId;
    }

    public PaymentType getType() {
        return type;
    }
}
