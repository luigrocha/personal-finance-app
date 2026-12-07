package dev.luigrocha.finance.payment;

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
import java.time.YearMonth;

/** Says that a scheduled payment was paid (or an income received) for a given month. */
@Entity
@Table(name = "payment_record")
public class PaymentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "space_id", nullable = false)
    private Long spaceId;

    /** Who created the row (column {@code user_id}, kept from before spaces; never used for access control). */
    @Column(name = "user_id", nullable = false)
    private Long createdBy;

    @Column(name = "scheduled_payment_id", nullable = false)
    private Long scheduledPaymentId;

    /** {@code yyyy-MM}; stored as text so it sorts and compares naturally on every database. */
    @Column(nullable = false, length = 7)
    private String period;

    @Column(name = "paid_on", nullable = false)
    private LocalDate paidOn;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    @Column(name = "from_asset_id")
    private Long fromAssetId;

    /** Change applied to the asset value (asset currency); {@code null} when the asset was not adjusted. */
    @Column(name = "asset_delta", precision = 14, scale = 2)
    private BigDecimal assetDelta;

    @Column
    private String note;

    protected PaymentRecord() {
    }

    @SuppressWarnings("java:S107")
    public PaymentRecord(Long spaceId, Long createdBy, Long scheduledPaymentId, YearMonth period, LocalDate paidOn,
                         BigDecimal amount,
                         CurrencyCode currency, Long fromAssetId, BigDecimal assetDelta, String note) {
        this.spaceId = spaceId;
        this.createdBy = createdBy;
        this.scheduledPaymentId = scheduledPaymentId;
        this.period = period.toString();
        this.paidOn = paidOn;
        this.amount = amount;
        this.currency = currency;
        this.fromAssetId = fromAssetId;
        this.assetDelta = assetDelta;
        this.note = note;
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

    public Long getScheduledPaymentId() {
        return scheduledPaymentId;
    }

    public YearMonth getPeriod() {
        return YearMonth.parse(period);
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public Long getFromAssetId() {
        return fromAssetId;
    }

    public BigDecimal getAssetDelta() {
        return assetDelta;
    }

    public String getNote() {
        return note;
    }
}
