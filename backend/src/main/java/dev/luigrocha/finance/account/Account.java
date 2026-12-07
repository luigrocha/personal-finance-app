package dev.luigrocha.finance.account;

import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "account")
public class Account {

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
    @Column(name = "account_type", nullable = false)
    private AccountType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Institution institution;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CurrencyCode currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_owner", nullable = false)
    private AccountOwner owner;

    protected Account() {
    }

    @SuppressWarnings("java:S107")
    public Account(Long spaceId, Long createdBy, String name, AccountType type, Institution institution,
                   CurrencyCode currency, AccountOwner owner) {
        this.spaceId = spaceId;
        this.createdBy = createdBy;
        this.name = name;
        this.type = type;
        this.institution = institution;
        this.currency = currency;
        this.owner = owner;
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

    public AccountType getType() {
        return type;
    }

    public Institution getInstitution() {
        return institution;
    }

    public CurrencyCode getCurrency() {
        return currency;
    }

    public AccountOwner getOwner() {
        return owner;
    }
}
