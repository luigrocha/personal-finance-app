package dev.luigrocha.finance.goal;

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
import java.math.RoundingMode;
import java.time.LocalDate;

@Entity
@Table(name = "savings_goal")
public class SavingsGoal {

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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private GoalKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    @Column(name = "target_amount", precision = 14, scale = 2)
    private BigDecimal targetAmount;

    @Column(name = "target_months")
    private Integer targetMonths;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Column(name = "asset_id")
    private Long assetId;

    @Column(name = "saved_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal savedAmount;

    @Column(name = "created_at", nullable = false)
    private LocalDate createdAt;

    protected SavingsGoal() {
    }

    @SuppressWarnings("java:S107")
    public SavingsGoal(Long spaceId, Long createdBy, String name, GoalKind kind, CurrencyCode currency,
                       BigDecimal targetAmount,
                       Integer targetMonths, LocalDate targetDate, Long assetId, BigDecimal savedAmount,
                       LocalDate createdAt) {
        this.spaceId = spaceId;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        update(name, kind, currency, targetAmount, targetMonths, targetDate, assetId, savedAmount);
    }

    @SuppressWarnings("java:S107")
    public final void update(String name, GoalKind kind, CurrencyCode currency, BigDecimal targetAmount,
                             Integer targetMonths, LocalDate targetDate, Long assetId, BigDecimal savedAmount) {
        this.name = name;
        this.kind = kind;
        this.currency = currency;
        this.targetAmount = targetAmount;
        this.targetMonths = targetMonths;
        this.targetDate = targetDate;
        this.assetId = assetId;
        this.savedAmount = savedAmount == null ? BigDecimal.ZERO.setScale(2) : savedAmount;
    }

    /** Adds a manual contribution (negative = withdrawal); never goes below zero. */
    public void contribute(BigDecimal amount) {
        BigDecimal next = savedAmount.add(amount).setScale(2, RoundingMode.HALF_UP);
        this.savedAmount = next.signum() < 0 ? BigDecimal.ZERO.setScale(2) : next;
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

    public GoalKind getKind() {
        return kind;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public BigDecimal getTargetAmount() {
        return targetAmount;
    }

    public Integer getTargetMonths() {
        return targetMonths;
    }

    public LocalDate getTargetDate() {
        return targetDate;
    }

    public Long getAssetId() {
        return assetId;
    }

    public BigDecimal getSavedAmount() {
        return savedAmount;
    }

    public LocalDate getCreatedAt() {
        return createdAt;
    }
}
