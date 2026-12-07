package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.AccountScope;
import dev.luigrocha.finance.space.SpaceRole;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** An invitation to join a space with a role (ADR 0013). The raw token is never stored, only its SHA-256. */
@Entity
@Table(name = "space_invitation")
class Invitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "space_id", nullable = false)
    private Long spaceId;

    /** Lower-cased. */
    @Column(nullable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SpaceRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_scope", nullable = false)
    private AccountScope accountScope = AccountScope.ALL;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "invitation_account", joinColumns = @JoinColumn(name = "invitation_id"))
    @Column(name = "account_id", nullable = false)
    private Set<Long> accountIds = new LinkedHashSet<>();

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvitationStatus status = InvitationStatus.PENDING;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "accepted_by")
    private Long acceptedBy;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Invitation() {
    }

    @SuppressWarnings("java:S107")
    Invitation(Long spaceId, String email, SpaceRole role, AccountScope scope, Set<Long> accountIds,
               String tokenHash, Long createdBy, Instant createdAt, Instant expiresAt) {
        this.spaceId = spaceId;
        this.email = email;
        this.role = role;
        this.accountScope = scope;
        this.accountIds = new LinkedHashSet<>(accountIds);
        this.tokenHash = tokenHash;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    /** The status as of {@code now}: a pending invitation past its expiry is EXPIRED even before it is saved so. */
    InvitationStatus statusAt(Instant now) {
        return status == InvitationStatus.PENDING && !now.isBefore(expiresAt) ? InvitationStatus.EXPIRED : status;
    }

    void revoke() {
        this.status = InvitationStatus.REVOKED;
    }

    void expire() {
        this.status = InvitationStatus.EXPIRED;
    }

    Long getId() {
        return id;
    }

    Long getSpaceId() {
        return spaceId;
    }

    String getEmail() {
        return email;
    }

    SpaceRole getRole() {
        return role;
    }

    AccountScope getAccountScope() {
        return accountScope;
    }

    Set<Long> getAccountIds() {
        return accountIds;
    }

    String getTokenHash() {
        return tokenHash;
    }

    InvitationStatus getStatus() {
        return status;
    }

    Long getCreatedBy() {
        return createdBy;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getExpiresAt() {
        return expiresAt;
    }

    Long getAcceptedBy() {
        return acceptedBy;
    }

    Instant getAcceptedAt() {
        return acceptedAt;
    }
}
