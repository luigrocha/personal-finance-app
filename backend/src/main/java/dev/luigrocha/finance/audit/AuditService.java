package dev.luigrocha.finance.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceRole;
import dev.luigrocha.finance.user.MeResponse;
import dev.luigrocha.finance.user.UserService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads a space's audit log, newest first, with a Spanish summary per entry (ADR 0013). */
@Service
public class AuditService {

    static final int DEFAULT_LIMIT = 50;
    static final int MAX_LIMIT = 100;

    private final AuditEventRepository events;
    private final CurrentSpace currentSpace;
    private final UserService users;
    private final ObjectMapper json;

    public AuditService(AuditEventRepository events, CurrentSpace currentSpace, UserService users,
                        ObjectMapper json) {
        this.events = events;
        this.currentSpace = currentSpace;
        this.users = users;
        this.json = json;
    }

    /**
     * Entries of the current space older than {@code before} (an entry id; null for the newest), at most
     * {@code limit} (1–100, default 50).
     */
    @Transactional(readOnly = true)
    public List<AuditEventDto> list(Integer limit, Long before) {
        int size = limit == null ? DEFAULT_LIMIT : Math.clamp(limit, 1, MAX_LIMIT);
        Long spaceId = currentSpace.id();
        Optional<Set<Long>> visible = currentSpace.visibleAccountIds();
        PageRequest page = PageRequest.of(0, size);

        // Entries that name an account the reader cannot see are left out (security review 2, N3), so a page is
        // filled from older entries until it has `size` entries or the log ends.
        List<AuditEvent> found = new ArrayList<>();
        List<Map<String, Object>> details = new ArrayList<>();
        Long cursor = before;
        while (found.size() < size) {
            List<AuditEvent> batch = cursor == null ? events.findBySpaceIdOrderByIdDesc(spaceId, page)
                    : events.findBySpaceIdAndIdLessThanOrderByIdDesc(spaceId, cursor, page);
            for (AuditEvent e : batch) {
                Map<String, Object> d = details(e);
                if (found.size() < size && visibleTo(visible, d)) {
                    found.add(e);
                    details.add(d);
                }
            }
            if (batch.size() < size) {
                break;
            }
            cursor = batch.getLast().getId();
        }

        Set<Long> userIds = new HashSet<>();
        for (int i = 0; i < found.size(); i++) {
            if (found.get(i).getActorUserId() != null) {
                userIds.add(found.get(i).getActorUserId());
            }
            if (details.get(i).get("userId") instanceof Number n) {
                userIds.add(n.longValue());
            }
        }
        Map<Long, MeResponse> profiles = users.profiles(userIds);
        return java.util.stream.IntStream.range(0, found.size()).mapToObj(i -> {
            AuditEvent e = found.get(i);
            MeResponse actor = e.getActorUserId() == null ? null : profiles.get(e.getActorUserId());
            return new AuditEventDto(e.getId(), e.getCreatedAt(),
                    new AuditEventDto.Actor(e.getActorUserId(), actor != null ? actor.displayName() : null),
                    e.getAction(), e.getTargetType(), e.getTargetId(), summary(e, details.get(i), profiles));
        }).toList();
    }

    /** An entry naming an account ({@code accountId} in its details) is shown only to members who see it. */
    static boolean visibleTo(Optional<Set<Long>> visible, Map<String, Object> details) {
        Object account = details.get("accountId");
        if (account == null) {
            return true;
        }
        if (!(account instanceof Number n)) {
            return visible.isEmpty();
        }
        return CurrentSpace.isVisible(visible, n.longValue());
    }

    static String summary(AuditEvent e, Map<String, Object> d, Map<Long, MeResponse> profiles) {
        String who = d.get("userId") instanceof Number n && profiles.get(n.longValue()) != null
                ? profiles.get(n.longValue()).displayName() : "un miembro";
        return switch (e.getAction()) {
            case MEMBER_ROLE_CHANGED -> "Cambió el rol de " + who + " de " + role(d.get("from")) + " a "
                    + role(d.get("to"));
            case MEMBER_PERMISSIONS_CHANGED -> "Cambió los permisos por sección de " + who;
            case MEMBER_ACCOUNTS_CHANGED -> "Cambió las cuentas visibles de " + who;
            case MEMBER_REMOVED -> "Quitó a " + who + " del espacio";
            case MEMBER_LEFT -> "Salió del espacio";
            case INVITATION_CREATED -> "Invitó a " + d.get("email") + " como " + role(d.get("role"));
            case INVITATION_REVOKED -> d.get("reason") != null
                    ? "Se revocó automáticamente la invitación a " + d.get("email")
                            + ": quien la envió ya no puede conceder ese acceso"
                    : "Revocó la invitación a " + d.get("email");
            case INVITATION_ACCEPTED -> "Aceptó la invitación y se unió como " + role(d.get("role"));
            case SPACE_RENAMED -> "Renombró el espacio a «" + d.get("name") + "»";
            case STATEMENT_IMPORTED -> "Importó una factura con " + d.get("transactions") + " movimientos";
            case SCHEDULED_PAYMENT_DELETED -> "Eliminó un pago programado (#" + e.getTargetId() + ")";
            case TRIP_DELETED -> "Eliminó un viaje (#" + e.getTargetId() + ")";
        };
    }

    private static String role(Object name) {
        try {
            return SpaceRole.valueOf(String.valueOf(name)).label();
        } catch (IllegalArgumentException ex) {
            return String.valueOf(name);
        }
    }

    private Map<String, Object> details(AuditEvent e) {
        if (e.getDetails() == null || e.getDetails().isBlank()) {
            return Map.of();
        }
        try {
            return json.readValue(e.getDetails(), new TypeReference<>() { });
        } catch (JsonProcessingException ex) {
            return Map.of();
        }
    }
}
