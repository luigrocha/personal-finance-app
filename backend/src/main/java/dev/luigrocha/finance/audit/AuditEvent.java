package dev.luigrocha.finance.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One entry of a space's audit log; append-only. Deleted with the space (ON DELETE CASCADE, ADR 0013). */
@Entity
@Table(name = "audit_event")
class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "space_id", nullable = false)
    private Long spaceId;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuditAction action;

    @Column(name = "target_type")
    private String targetType;

    @Column(name = "target_id")
    private Long targetId;

    /** Small JSON object of metadata (ids, roles, counts, a masked email). */
    private String details;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuditEvent() {
    }

    @SuppressWarnings("java:S107")
    AuditEvent(Long spaceId, Long actorUserId, AuditAction action, String targetType, Long targetId, String details,
               Instant createdAt) {
        this.spaceId = spaceId;
        this.actorUserId = actorUserId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.details = details;
        this.createdAt = createdAt;
    }

    Long getId() {
        return id;
    }

    Long getSpaceId() {
        return spaceId;
    }

    Long getActorUserId() {
        return actorUserId;
    }

    AuditAction getAction() {
        return action;
    }

    String getTargetType() {
        return targetType;
    }

    Long getTargetId() {
        return targetId;
    }

    String getDetails() {
        return details;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
