package dev.luigrocha.finance.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.luigrocha.finance.invitation.InvitationAccepted;
import dev.luigrocha.finance.invitation.InvitationCreated;
import dev.luigrocha.finance.invitation.InvitationRevoked;
import dev.luigrocha.finance.schedule.ScheduledPaymentDeleted;
import dev.luigrocha.finance.space.MemberRemoved;
import dev.luigrocha.finance.space.MemberUpdated;
import dev.luigrocha.finance.space.SpaceRenamed;
import dev.luigrocha.finance.statement.StatementImported;
import dev.luigrocha.finance.trip.TripDeleted;
import dev.luigrocha.finance.user.CurrentUser;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Turns domain events into audit log entries (ADR 0013). Listeners run synchronously inside the publishing
 * transaction: an action that rolls back leaves no entry, and an entry that cannot be written rolls the action back.
 * The actor is the current user. Deleting a space is not recorded: its log is deleted with it (privacy, ADR 0013).
 */
@Component
class AuditRecorder {

    static final String MEMBER = "MEMBER";
    static final String INVITATION = "INVITATION";

    private final AuditEventRepository events;
    private final CurrentUser currentUser;
    private final ObjectMapper json;
    private final Clock clock;

    AuditRecorder(AuditEventRepository events, CurrentUser currentUser, ObjectMapper json, Clock clock) {
        this.events = events;
        this.currentUser = currentUser;
        this.json = json;
        this.clock = clock;
    }

    @EventListener
    void on(MemberUpdated e) {
        if (e.previousRole() != e.role()) {
            record(e.spaceId(), AuditAction.MEMBER_ROLE_CHANGED, MEMBER, e.memberId(),
                    details("userId", e.userId(), "from", e.previousRole(), "to", e.role()));
        }
        if (e.permissionsChanged()) {
            record(e.spaceId(), AuditAction.MEMBER_PERMISSIONS_CHANGED, MEMBER, e.memberId(),
                    details("userId", e.userId()));
        }
        if (e.accountsChanged()) {
            record(e.spaceId(), AuditAction.MEMBER_ACCOUNTS_CHANGED, MEMBER, e.memberId(),
                    details("userId", e.userId()));
        }
    }

    @EventListener
    void on(MemberRemoved e) {
        record(e.spaceId(), e.left() ? AuditAction.MEMBER_LEFT : AuditAction.MEMBER_REMOVED, MEMBER, e.memberId(),
                details("userId", e.userId()));
    }

    @EventListener
    void on(InvitationCreated e) {
        record(e.spaceId(), AuditAction.INVITATION_CREATED, INVITATION, e.invitationId(),
                details("email", e.maskedEmail(), "role", e.role()));
    }

    @EventListener
    void on(InvitationRevoked e) {
        if (e.automatic()) {
            // A system action: the inviter lost the right to grant it (security review 2, N2).
            record(e.spaceId(), null, AuditAction.INVITATION_REVOKED, INVITATION, e.invitationId(),
                    details("email", e.maskedEmail(), "role", e.role(), "reason", e.reason()));
            return;
        }
        record(e.spaceId(), AuditAction.INVITATION_REVOKED, INVITATION, e.invitationId(),
                details("email", e.maskedEmail(), "role", e.role()));
    }

    @EventListener
    void on(InvitationAccepted e) {
        record(e.spaceId(), AuditAction.INVITATION_ACCEPTED, INVITATION, e.invitationId(),
                details("userId", e.userId(), "memberId", e.memberId(), "role", e.role()));
    }

    @EventListener
    void on(SpaceRenamed e) {
        record(e.spaceId(), AuditAction.SPACE_RENAMED, "SPACE", e.spaceId(), details("name", e.name()));
    }

    @EventListener
    void on(StatementImported e) {
        record(e.spaceId(), AuditAction.STATEMENT_IMPORTED, "STATEMENT", e.statementId(),
                details("accountId", e.accountId(), "transactions", e.transactionCount()));
    }

    @EventListener
    void on(ScheduledPaymentDeleted e) {
        record(e.spaceId(), AuditAction.SCHEDULED_PAYMENT_DELETED, "SCHEDULED_PAYMENT", e.scheduledPaymentId(),
                Map.of());
    }

    @EventListener
    void on(TripDeleted e) {
        record(e.spaceId(), AuditAction.TRIP_DELETED, "TRIP", e.tripId(), Map.of());
    }

    private void record(Long spaceId, AuditAction action, String targetType, Long targetId,
                        Map<String, Object> details) {
        record(spaceId, actor(), action, targetType, targetId, details);
    }

    private void record(Long spaceId, Long actor, AuditAction action, String targetType, Long targetId,
                        Map<String, Object> details) {
        try {
            String detailsJson = details.isEmpty() ? null : json.writeValueAsString(details);
            events.save(new AuditEvent(spaceId, actor, action, targetType, targetId, detailsJson,
                    clock.instant()));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Audit details are plain values", ex);
        }
    }

    private Long actor() {
        try {
            return currentUser.id();
        } catch (RuntimeException noUser) {
            return null; // e.g. a scheduled job: a system action
        }
    }

    private static Map<String, Object> details(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object value = pairs[i + 1];
            map.put((String) pairs[i], value instanceof Enum<?> e ? e.name() : value);
        }
        return map;
    }
}
