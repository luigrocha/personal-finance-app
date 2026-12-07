package dev.luigrocha.finance.asset;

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

/** An asset or a debt (stored with a negative value) used for net worth. */
@Entity
@Table(name = "asset")
public class Asset {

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
    @Column(name = "asset_type", nullable = false)
    private AssetType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    // "value" is a keyword in H2, so the column name is quoted.
    @Column(name = "\"value\"", nullable = false, precision = 14, scale = 2)
    private BigDecimal value;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Liquidity liquidity;

    @Column(name = "updated_at", nullable = false)
    private LocalDate updatedAt;

    protected Asset() {
    }

    @SuppressWarnings("java:S107")
    public Asset(Long spaceId, Long createdBy, String name, AssetType type, CurrencyCode currency, BigDecimal value,
                 Liquidity liquidity, LocalDate updatedAt) {
        this.spaceId = spaceId;
        this.createdBy = createdBy;
        update(name, type, currency, value, liquidity, updatedAt);
    }

    public final void update(String name, AssetType type, CurrencyCode currency, BigDecimal value,
                             Liquidity liquidity, LocalDate updatedAt) {
        this.name = name;
        this.type = type;
        this.currency = currency;
        this.value = value;
        this.liquidity = liquidity;
        this.updatedAt = updatedAt;
    }

    /** Adds {@code delta} (in the asset's currency, may be negative) to the value and stamps {@code updatedAt}. */
    public void adjustValue(BigDecimal delta, LocalDate on) {
        this.value = value.add(delta).setScale(2, RoundingMode.HALF_UP);
        this.updatedAt = on;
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

    public AssetType getType() {
        return type;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public BigDecimal getValue() {
        return value;
    }

    public Liquidity getLiquidity() {
        return liquidity;
    }

    public LocalDate getUpdatedAt() {
        return updatedAt;
    }
}
