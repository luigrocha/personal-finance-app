package dev.luigrocha.finance.space;

import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.error.ForbiddenException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.user.CurrentUser;
import dev.luigrocha.finance.user.UserSignedUp;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Spaces and their members (ADR 0010). */
@Service
public class SpaceService {

    static final String PERSONAL_NAME = "Personal";

    private final SpaceRepository spaces;
    private final SpaceMemberRepository members;
    private final CurrentUser currentUser;
    private final CurrentSpace currentSpace;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public SpaceService(SpaceRepository spaces, SpaceMemberRepository members, CurrentUser currentUser,
                        CurrentSpace currentSpace, ApplicationEventPublisher events, Clock clock) {
        this.spaces = spaces;
        this.members = members;
        this.currentUser = currentUser;
        this.currentSpace = currentSpace;
        this.events = events;
        this.clock = clock;
    }

    /** Every new user gets a personal space, in the sign-up transaction. */
    @EventListener
    public void onUserSignedUp(UserSignedUp event) {
        personalSpaceOf(event.userId());
    }

    /** The user's personal space, created (with the user as OWNER) the first time; idempotent. */
    @Transactional
    public Long personalSpaceOf(Long userId) {
        return spaces.findFirstByCreatedByAndPersonalTrueOrderByIdAsc(userId)
                .map(Space::getId)
                .orElseGet(() -> create(PERSONAL_NAME, CurrencyCode.BRL, true, userId).getId());
    }

    /** Spaces the user belongs to, personal first, with the user's role in each. */
    @Transactional(readOnly = true)
    public List<SpaceDto> spacesOf(Long userId) {
        Map<Long, SpaceRole> roles = members.findByUserId(userId).stream()
                .collect(Collectors.toMap(SpaceMember::getSpaceId, SpaceMember::getRole, (a, b) -> a));
        if (roles.isEmpty()) {
            return List.of();
        }
        return spaces.findByIdInOrderByPersonalDescIdAsc(roles.keySet()).stream()
                .map(s -> SpaceDto.from(s, roles.get(s.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SpaceDto> mySpaces() {
        return spacesOf(currentUser.id());
    }

    /** A shared space with the creator as OWNER. */
    @Transactional
    public SpaceDto create(CreateSpaceRequest r) {
        Space space = create(r.name().trim(), r.baseCurrency(), false, currentUser.id());
        return SpaceDto.from(space, SpaceRole.OWNER);
    }

    /** The space of the current request (membership already verified). */
    @Transactional(readOnly = true)
    public SpaceDto current() {
        SpaceMembership m = currentSpace.member();
        return SpaceDto.from(require(m.spaceId()), m.role());
    }

    @Transactional
    public SpaceDto rename(RenameSpaceRequest r) {
        SpaceMembership m = currentSpace.member();
        if (m.role() != SpaceRole.OWNER && m.role() != SpaceRole.ADMIN) {
            throw new ForbiddenException("Only owners and admins can rename a space");
        }
        Space space = require(m.spaceId());
        String name = r.name().trim();
        if (!name.equals(space.getName())) {
            space.rename(name);
            events.publishEvent(new SpaceRenamed(space.getId(), name));
        }
        return SpaceDto.from(space, m.role());
    }

    /** Any space by id, described for a user who has (or is about to have) {@code role} in it; 404 if missing. */
    @Transactional(readOnly = true)
    public SpaceDto describe(Long spaceId, SpaceRole role) {
        return SpaceDto.from(require(spaceId), role);
    }

    /**
     * Deletes the current space and all its data. Only its owner may, and never a personal space. Data modules delete
     * their rows on {@link SpaceDeleting} in the same transaction, then members and the space go.
     */
    @Transactional
    public void delete() {
        SpaceMembership m = currentSpace.member();
        if (m.role() != SpaceRole.OWNER) {
            throw new ForbiddenException("Only the owner can delete a space");
        }
        Space space = require(m.spaceId());
        if (space.isPersonal()) {
            throw new ConflictException("A personal space cannot be deleted");
        }
        events.publishEvent(new SpaceDeleting(space.getId()));
        members.deleteBySpaceId(space.getId());
        spaces.deleteById(space.getId());
        spaces.flush();
    }

    private Space create(String name, CurrencyCode currency, boolean personal, Long userId) {
        Space space = spaces.save(new Space(name, currency, personal, userId, clock.instant()));
        members.save(new SpaceMember(space.getId(), userId, SpaceRole.OWNER, clock.instant()));
        events.publishEvent(new SpaceCreated(space.getId()));
        return space;
    }

    private Space require(Long id) {
        return spaces.findById(id).orElseThrow(() -> new NotFoundException("Space", id));
    }
}
