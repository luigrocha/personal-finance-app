package dev.luigrocha.finance.trip;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "trip_budget_line")
public class TripBudgetLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id")
    private Trip trip;

    @Column(nullable = false)
    private String name;

    @Column(name = "limit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal limitAmount;

    @Column(nullable = false)
    private int position;

    protected TripBudgetLine() {
    }

    TripBudgetLine(Trip trip, String name, BigDecimal limitAmount, int position) {
        this.trip = trip;
        this.name = name;
        this.limitAmount = limitAmount;
        this.position = position;
    }

    void update(String newName, BigDecimal newLimit, int newPosition) {
        this.name = newName;
        this.limitAmount = newLimit;
        this.position = newPosition;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getLimitAmount() {
        return limitAmount;
    }

    public int getPosition() {
        return position;
    }
}
