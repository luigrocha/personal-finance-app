package dev.luigrocha.finance.budget;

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

/** Monthly spending cap for one category. */
@Entity
@Table(name = "budget")
public class Budget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Column(name = "monthly_limit", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyLimit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    protected Budget() {
    }

    public Budget(Long userId, Category category, BigDecimal monthlyLimit, CurrencyCode currency) {
        this.userId = userId;
        this.category = category;
        this.monthlyLimit = monthlyLimit;
        this.currency = currency;
    }

    public void changeLimit(BigDecimal newLimit) {
        this.monthlyLimit = newLimit;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Category getCategory() {
        return category;
    }

    public BigDecimal getMonthlyLimit() {
        return monthlyLimit;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }
}
