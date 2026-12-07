package dev.luigrocha.finance.category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "category_rule")
public class CategoryRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "space_id", nullable = false)
    private Long spaceId;

    @Column(nullable = false, length = 500)
    private String pattern;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Column(nullable = false)
    private int priority;

    protected CategoryRule() {
    }

    public CategoryRule(Long spaceId, String pattern, Category category, int priority) {
        this.spaceId = spaceId;
        this.pattern = pattern;
        this.category = category;
        this.priority = priority;
    }

    public Long getId() {
        return id;
    }

    public Long getSpaceId() {
        return spaceId;
    }

    public String getPattern() {
        return pattern;
    }

    public Category getCategory() {
        return category;
    }

    public int getPriority() {
        return priority;
    }
}
