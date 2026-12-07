package dev.luigrocha.finance.trip;

import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** A trip with its own budget, split in lines (food, transport, gifts…). */
@Entity
@Table(name = "trip")
public class Trip {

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

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    @OneToMany(mappedBy = "trip", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<TripBudgetLine> lines = new ArrayList<>();

    protected Trip() {
    }

    public Trip(Long spaceId, Long createdBy, String name, LocalDate startDate, LocalDate endDate,
                CurrencyCode currency) {
        this.spaceId = spaceId;
        this.createdBy = createdBy;
        update(name, startDate, endDate, currency);
    }

    public final void update(String name, LocalDate startDate, LocalDate endDate, CurrencyCode currency) {
        this.name = name;
        this.startDate = startDate;
        this.endDate = endDate;
        this.currency = currency;
    }

    public TripBudgetLine addLine(String lineName, java.math.BigDecimal limit) {
        TripBudgetLine line = new TripBudgetLine(this, lineName, limit, lines.size());
        lines.add(line);
        return line;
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

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public List<TripBudgetLine> getLines() {
        return lines;
    }
}
