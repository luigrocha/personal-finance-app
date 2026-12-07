package dev.luigrocha.finance.recurring;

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

@Entity
@Table(name = "recurring_decision")
public class RecurringDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "space_id", nullable = false)
    private Long spaceId;

    /** Who created the row (column {@code user_id}, kept from before spaces; never used for access control). */
    @Column(name = "user_id", nullable = false)
    private Long createdBy;

    @Column(name = "charge_key", nullable = false)
    private String chargeKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Decision decision;

    @Column(name = "new_amount", precision = 14, scale = 2)
    private BigDecimal newAmount;

    private String note;

    @Column(name = "decided_on", nullable = false)
    private LocalDate decidedOn;

    protected RecurringDecision() {
    }

    public RecurringDecision(Long spaceId, Long createdBy, String chargeKey, CurrencyCode currency) {
        this.spaceId = spaceId;
        this.createdBy = createdBy;
        this.chargeKey = chargeKey;
        this.currency = currency;
    }

    public void decide(Decision decision, BigDecimal newAmount, String note, LocalDate on) {
        this.decision = decision;
        this.newAmount = decision == Decision.DOWNGRADE ? newAmount : null;
        this.note = note;
        this.decidedOn = on;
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

    public String getChargeKey() {
        return chargeKey;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public Decision getDecision() {
        return decision;
    }

    public BigDecimal getNewAmount() {
        return newAmount;
    }

    public String getNote() {
        return note;
    }

    public LocalDate getDecidedOn() {
        return decidedOn;
    }
}
