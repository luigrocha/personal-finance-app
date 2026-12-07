package dev.luigrocha.finance.space;

import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** The boundary of the data: every account, budget, payment... belongs to exactly one space (ADR 0010). */
@Entity
@Table(name = "space")
public class Space {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "base_currency", nullable = false)
    private CurrencyCode baseCurrency;

    @Column(nullable = false)
    private boolean personal;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Space() {
    }

    public Space(String name, CurrencyCode baseCurrency, boolean personal, Long createdBy, Instant createdAt) {
        this.name = name;
        this.baseCurrency = baseCurrency;
        this.personal = personal;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public void rename(String newName) {
        this.name = newName;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public CurrencyCode getBaseCurrency() {
        return baseCurrency;
    }

    public boolean isPersonal() {
        return personal;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
