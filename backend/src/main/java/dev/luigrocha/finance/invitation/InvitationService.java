package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.error.ForbiddenException;
import dev.luigrocha.finance.common.error.GoneException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.space.AccountScope;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.MemberService;
import dev.luigrocha.finance.space.SpaceDto;
import dev.luigrocha.finance.space.SpaceService;
import dev.luigrocha.finance.user.CurrentUser;
import dev.luigrocha.finance.user.MeResponse;
import dev.luigrocha.finance.user.UserService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Invitations to a shared space (ADR 0013): created by a member with {@code MEMBERS EDIT} for a role they may grant,
 * valid 7 days, accepted once by a logged-in user whose verified email is the invited one.
 */
@Service
public class InvitationService {

    static final Duration VALIDITY = Duration.ofDays(7);
    /** How long accepted, revoked and expired invitations stay in the managers' list. */
    static final Duration RECENT = Duration.ofDays(30);
    static final String PATH = "/invitacion/";

    private final InvitationRepository invitations;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;
    private final MemberService members;
    private final SpaceService spaces;
    private final UserService users;
    private final InvitationMailer mailer;
    private final ApplicationEventPublisher events;
    private final String frontendUrl;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public InvitationService(InvitationRepository invitations, CurrentSpace currentSpace, CurrentUser currentUser,
                             MemberService members, SpaceService spaces, UserService users, InvitationMailer mailer,
                             ApplicationEventPublisher events, AppProperties props, Clock clock) {
        this.invitations = invitations;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.members = members;
        this.spaces = spaces;
        this.users = users;
        this.mailer = mailer;
        this.events = events;
        this.frontendUrl = props.frontendUrl().replaceAll("/+$", "");
        this.clock = clock;
    }

    /**
     * Invites an email to the current space. A personal space is never shared (409). A pending invitation to the same
     * email is replaced (revoked): the link is only shown once, so inviting again is how to get a new one.
     */
    @Transactional
    public InvitationDto create(CreateInvitationRequest request) {
        Long spaceId = currentSpace.id();
        SpaceDto space = spaces.describe(spaceId, null);
        if (space.personal()) {
            throw new ConflictException("A personal space cannot be shared: create a shared space and invite there");
        }
        String email = normalize(request.email());
        AccountScope scope = request.accountScope() == null ? AccountScope.ALL : request.accountScope();
        Set<Long> accountIds = scope == AccountScope.SELECTED && request.accountIds() != null
                ? new LinkedHashSet<>(request.accountIds()) : Set.of();
        members.checkGrantable(request.role(), scope, accountIds);
        if (members.anyIsMember(spaceId, users.idsWithEmail(email))) {
            throw new ConflictException("This person is already a member of the space");
        }
        for (Invitation previous : invitations.findBySpaceIdAndEmailAndStatus(spaceId, email,
                InvitationStatus.PENDING)) {
            revoke(previous);
        }

        String token = InvitationTokens.newToken();
        Instant now = clock.instant();
        Long inviter = currentUser.id();
        Invitation invitation = invitations.saveAndFlush(new Invitation(spaceId, email, request.role(), scope,
                accountIds, InvitationTokens.hash(token), inviter, now, now.plus(VALIDITY)));
        String link = frontendUrl + PATH + token;
        events.publishEvent(new InvitationCreated(spaceId, invitation.getId(), InvitationTokens.mask(email),
                invitation.getRole()));

        String inviterName = displayName(users.profiles(List.of(inviter)).get(inviter));
        afterCommit(() -> mailer.send(new InvitationMailer.Mail(email, space.name(), inviterName,
                invitation.getRole(), link, invitation.getExpiresAt())));
        return toDto(invitation, inviterName, link, now);
    }

    /** Pending invitations plus those accepted, revoked or expired in the last 30 days, newest first. */
    @Transactional(readOnly = true)
    public List<InvitationDto> list() {
        Instant now = clock.instant();
        Instant since = now.minus(RECENT);
        List<Invitation> all = invitations.findBySpaceIdOrderByIdDesc(currentSpace.id()).stream()
                .filter(i -> i.statusAt(now) == InvitationStatus.PENDING || i.getCreatedAt().isAfter(since))
                .toList();
        Map<Long, MeResponse> inviters = users.profiles(all.stream().map(Invitation::getCreatedBy).distinct().toList());
        return all.stream().map(i -> toDto(i, displayName(inviters.get(i.getCreatedBy())), null, now)).toList();
    }

    /** Revokes a pending invitation; only one whose role the caller could grant (an admin never revokes an owner's). */
    @Transactional
    public void revoke(Long invitationId) {
        Invitation invitation = invitations.findByIdAndSpaceId(invitationId, currentSpace.id())
                .orElseThrow(() -> new NotFoundException("Invitation", invitationId));
        if (invitation.statusAt(clock.instant()) != InvitationStatus.PENDING) {
            throw new ConflictException("This invitation is no longer pending");
        }
        revoke(invitation);
    }

    /**
     * What the holder of a link sees. Unknown or revoked: 404 (a revoked link says nothing about the space); expired
     * or already used: 410 with {@code reason} EXPIRED / ACCEPTED, and nothing about the space either.
     */
    @Transactional(readOnly = true)
    public InvitationPreviewDto preview(String token) {
        Invitation invitation = usable(find(token), clock.instant());
        MeResponse inviter = users.profiles(List.of(invitation.getCreatedBy())).get(invitation.getCreatedBy());
        return new InvitationPreviewDto(spaces.describe(invitation.getSpaceId(), null).name(), displayName(inviter),
                invitation.getRole(), InvitationTokens.mask(invitation.getEmail()), invitation.getExpiresAt(),
                InvitationStatus.PENDING);
    }

    /**
     * Joins the space of the invitation. The caller's verified email must be the invited one (403, reason
     * EMAIL_MISMATCH); already a member: 409; expired or already used: 410. Single use even under concurrent
     * requests: see {@link InvitationRepository#acceptByIdAndSpaceId}.
     */
    @Transactional
    public SpaceDto accept(String token) {
        Instant now = clock.instant();
        Invitation invitation = usable(find(token), now);
        Long userId = currentUser.id();
        String verified = currentUser.verifiedEmail().map(InvitationService::normalize).orElse(null);
        if (!invitation.getEmail().equals(verified)) {
            throw new ForbiddenException("This invitation was sent to another email address. Log in with "
                    + InvitationTokens.mask(invitation.getEmail()) + " to accept it.",
                    Map.of("reason", "EMAIL_MISMATCH", "invitedEmail", InvitationTokens.mask(invitation.getEmail())));
        }
        Long spaceId = invitation.getSpaceId();
        if (members.anyIsMember(spaceId, List.of(userId))) {
            throw new ConflictException("You are already a member of this space");
        }
        int changed;
        try {
            changed = invitations.acceptByIdAndSpaceId(invitation.getId(), spaceId, userId, now);
        } catch (ConcurrencyFailureException concurrentAccept) {
            changed = 0;
        }
        if (changed == 0) {
            throw new GoneException("This invitation has already been used", "ACCEPTED");
        }
        Long memberId = members.join(spaceId, userId, invitation.getRole(), invitation.getAccountScope(),
                invitation.getAccountIds());
        events.publishEvent(new InvitationAccepted(spaceId, invitation.getId(), memberId, userId,
                invitation.getRole()));
        return spaces.describe(spaceId, invitation.getRole());
    }

    private void revoke(Invitation invitation) {
        if (!currentSpace.permissions().canGrantRole(invitation.getRole())) {
            throw new ForbiddenException("You cannot revoke an invitation as " + invitation.getRole());
        }
        invitation.revoke();
        invitations.saveAndFlush(invitation);
        events.publishEvent(new InvitationRevoked(invitation.getSpaceId(), invitation.getId(),
                InvitationTokens.mask(invitation.getEmail()), invitation.getRole()));
    }

    private Invitation find(String token) {
        if (!InvitationTokens.wellFormed(token)) {
            throw new NotFoundException("Invitation", "link");
        }
        return invitations.findByTokenHash(InvitationTokens.hash(token))
                .orElseThrow(() -> new NotFoundException("Invitation", "link"));
    }

    private static Invitation usable(Invitation invitation, Instant now) {
        return switch (invitation.statusAt(now)) {
            case PENDING -> invitation;
            case REVOKED -> throw new NotFoundException("Invitation", "link");
            case EXPIRED -> throw new GoneException("This invitation has expired: ask for a new one", "EXPIRED");
            case ACCEPTED -> throw new GoneException("This invitation has already been used", "ACCEPTED");
        };
    }

    private static InvitationDto toDto(Invitation i, String invitedBy, String link, Instant now) {
        return new InvitationDto(i.getId(), i.getEmail(), i.getRole(), i.getAccountScope(),
                i.getAccountIds().stream().sorted().toList(), i.statusAt(now), invitedBy, i.getCreatedAt(),
                i.getExpiresAt(), i.getAcceptedAt(), link);
    }

    private static String displayName(MeResponse profile) {
        return profile == null ? null : profile.displayName();
    }

    static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
