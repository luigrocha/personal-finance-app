package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.error.ForbiddenException;
import dev.luigrocha.finance.common.error.GoneException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.error.TooManyRequestsException;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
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
    /** Daily caps (security review 2, N4): invitations created per space and per inviting user in 24 hours. */
    static final int MAX_PER_SPACE_PER_DAY = 20;
    static final int MAX_PER_USER_PER_DAY = 50;
    static final Duration DAY = Duration.ofDays(1);

    private final InvitationRepository invitations;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;
    private final MemberService members;
    private final SpaceService spaces;
    private final UserService users;
    private final InvitationMailer mailer;
    private final PendingInvitationSession pending;
    private final TransactionTemplate transactions;
    private final ApplicationEventPublisher events;
    private final String frontendUrl;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public InvitationService(InvitationRepository invitations, CurrentSpace currentSpace, CurrentUser currentUser,
                             MemberService members, SpaceService spaces, UserService users, InvitationMailer mailer,
                             PendingInvitationSession pending, PlatformTransactionManager transactionManager,
                             ApplicationEventPublisher events, AppProperties props, Clock clock) {
        this.invitations = invitations;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.members = members;
        this.spaces = spaces;
        this.users = users;
        this.mailer = mailer;
        this.pending = pending;
        this.transactions = new TransactionTemplate(transactionManager);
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
        Instant now = clock.instant();
        Long inviter = currentUser.id();
        requireWithinDailyCaps(spaceId, inviter, now);
        if (members.anyIsMember(spaceId, users.idsWithEmail(email))) {
            throw new ConflictException("This person is already a member of the space");
        }
        for (Invitation previous : invitations.findBySpaceIdAndEmailAndStatus(spaceId, email,
                InvitationStatus.PENDING)) {
            revoke(previous);
        }

        String token = InvitationTokens.newToken();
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
        if (!inviterCanStillGrant(invitation)) {
            throw inviterNoLongerAllowed();
        }
        MeResponse inviter = users.profiles(List.of(invitation.getCreatedBy())).get(invitation.getCreatedBy());
        return new InvitationPreviewDto(spaces.describe(invitation.getSpaceId(), null).name(), displayName(inviter),
                invitation.getRole(), InvitationTokens.mask(invitation.getEmail()), invitation.getExpiresAt(),
                InvitationStatus.PENDING);
    }

    /**
     * Joins the space of the invitation. The caller's verified email must be the invited one (403, reason
     * EMAIL_MISMATCH); already a member: 409; expired or already used: 410. Single use even under concurrent
     * requests: see {@link InvitationRepository#acceptByIdAndSpaceId}. When the inviter is no longer a member who
     * could grant the invitation (removed, demoted, restricted: security review 2, N2), the invitation is revoked —
     * in its own, committed transaction — and the answer is 410 with reason {@code INVITER_NO_LONGER_ALLOWED}.
     */
    public SpaceDto accept(String token) {
        boolean revoked = Boolean.TRUE.equals(transactions.execute(status -> revokeIfInviterLostRights(token)));
        if (revoked) {
            throw inviterNoLongerAllowed();
        }
        SpaceDto joined = transactions.execute(status -> join(token));
        pending.forget();
        return joined;
    }

    /**
     * Revokes the pending invitations that {@code userId} sent in {@code spaceId} and could no longer grant (N2).
     * Runs inside the transaction of the member change that triggered it.
     */
    @Transactional
    public void revokeWhatInviterCannotGrant(Long spaceId, Long userId) {
        Instant now = clock.instant();
        for (Invitation invitation : invitations.findBySpaceIdAndCreatedByAndStatus(spaceId, userId,
                InvitationStatus.PENDING)) {
            if (invitation.statusAt(now) == InvitationStatus.PENDING && !inviterCanStillGrant(invitation)) {
                revokeAutomatically(invitation);
            }
        }
    }

    private boolean revokeIfInviterLostRights(String token) {
        Invitation invitation = usable(find(token), clock.instant());
        requireInvitedEmail(invitation);
        if (inviterCanStillGrant(invitation)) {
            return false;
        }
        revokeAutomatically(invitation);
        return true;
    }

    private SpaceDto join(String token) {
        Instant now = clock.instant();
        Invitation invitation = usable(find(token), now);
        Long userId = currentUser.id();
        requireInvitedEmail(invitation);
        if (!inviterCanStillGrant(invitation)) {
            // Changed since the first check: the member change that caused it revokes the invitation itself.
            throw inviterNoLongerAllowed();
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

    private void requireInvitedEmail(Invitation invitation) {
        String verified = currentUser.verifiedEmail().map(InvitationService::normalize).orElse(null);
        if (!invitation.getEmail().equals(verified)) {
            throw new ForbiddenException("This invitation was sent to another email address. Log in with "
                    + InvitationTokens.mask(invitation.getEmail()) + " to accept it.",
                    Map.of("reason", "EMAIL_MISMATCH", "invitedEmail", InvitationTokens.mask(invitation.getEmail())));
        }
    }

    private boolean inviterCanStillGrant(Invitation invitation) {
        return members.couldGrant(invitation.getSpaceId(), invitation.getCreatedBy(), invitation.getRole(),
                invitation.getAccountScope(), invitation.getAccountIds());
    }

    private void revokeAutomatically(Invitation invitation) {
        invitation.revoke();
        invitations.saveAndFlush(invitation);
        events.publishEvent(new InvitationRevoked(invitation.getSpaceId(), invitation.getId(),
                InvitationTokens.mask(invitation.getEmail()), invitation.getRole(),
                InvitationRevoked.INVITER_NO_LONGER_ALLOWED));
    }

    private static GoneException inviterNoLongerAllowed() {
        return new GoneException("The person who invited you can no longer grant this access: ask for a new "
                + "invitation", InvitationRevoked.INVITER_NO_LONGER_ALLOWED);
    }

    private void requireWithinDailyCaps(Long spaceId, Long inviter, Instant now) {
        Instant since = now.minus(DAY);
        if (invitations.countBySpaceIdAndCreatedAtAfter(spaceId, since) >= MAX_PER_SPACE_PER_DAY) {
            throw new TooManyRequestsException("This space already sent " + MAX_PER_SPACE_PER_DAY
                    + " invitations in the last 24 hours: try again later", "SPACE_DAILY_LIMIT", DAY.toSeconds());
        }
        if (inviter != null
                && invitations.countByCreatedByAndCreatedAtAfter(inviter, since) >= MAX_PER_USER_PER_DAY) {
            throw new TooManyRequestsException("You already sent " + MAX_PER_USER_PER_DAY
                    + " invitations in the last 24 hours: try again later", "USER_DAILY_LIMIT", DAY.toSeconds());
        }
    }

    private void revoke(Invitation invitation) {
        if (!currentSpace.permissions().canGrantRole(invitation.getRole())) {
            throw new ForbiddenException("You cannot revoke an invitation as " + invitation.getRole());
        }
        invitation.revoke();
        invitations.saveAndFlush(invitation);
        events.publishEvent(new InvitationRevoked(invitation.getSpaceId(), invitation.getId(),
                InvitationTokens.mask(invitation.getEmail()), invitation.getRole(), null));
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
