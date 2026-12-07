package dev.luigrocha.finance.space;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A user's membership of a space (unique per space and user). */
@Entity
@Table(name = "space_member")
public class SpaceMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "space_id", nullable = false)
    private Long spaceId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SpaceRole role;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_scope", nullable = false)
    private AccountScope accountScope = AccountScope.ALL;

    protected SpaceMember() {
    }

    public SpaceMember(Long spaceId, Long userId, SpaceRole role, Instant joinedAt) {
        this.spaceId = spaceId;
        this.userId = userId;
        this.role = role;
        this.joinedAt = joinedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getSpaceId() {
        return spaceId;
    }

    public Long getUserId() {
        return userId;
    }

    public SpaceRole getRole() {
        return role;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public AccountScope getAccountScope() {
        return accountScope;
    }

    void changeRole(SpaceRole newRole) {
        this.role = newRole;
    }

    void changeAccountScope(AccountScope scope) {
        this.accountScope = scope;
    }
}
