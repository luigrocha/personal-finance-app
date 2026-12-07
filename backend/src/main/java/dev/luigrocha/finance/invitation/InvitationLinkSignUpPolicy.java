package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.MemberService;
import dev.luigrocha.finance.user.SignUpPolicy;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lets a person who is not on {@code app.security.allowed-emails} sign up only while they are following an invitation
 * link (security review 2, N1). Being invited is not enough by itself: the login must carry that invitation (its
 * token hash in the HTTP session, stored by the invitation page before the login, see
 * {@link PendingInvitationSession}), and that invitation must
 * <ul>
 *   <li>still be pending and unexpired (a revoked link no longer opens the door),
 *   <li>have been sent to exactly the login's <em>verified</em> email,
 *   <li>come from someone who is still a member allowed to grant it ({@link MemberService#couldGrant}, N2).
 * </ul>
 * An invitation that merely exists for the email, without its link, lets nobody in.
 */
@Component
class InvitationLinkSignUpPolicy implements SignUpPolicy {

    private static final Logger log = LoggerFactory.getLogger(InvitationLinkSignUpPolicy.class);

    private final InvitationRepository invitations;
    private final PendingInvitationSession pending;
    private final MemberService members;
    private final Clock clock;

    InvitationLinkSignUpPolicy(InvitationRepository invitations, PendingInvitationSession pending,
                               MemberService members, Clock clock) {
        this.invitations = invitations;
        this.pending = pending;
        this.members = members;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isAllowed(String email, boolean verified) {
        if (!verified || email == null || email.isBlank()) {
            return false;
        }
        String login = InvitationService.normalize(email);
        boolean allowed = pending.currentHash()
                .flatMap(invitations::findByTokenHash)
                .filter(i -> i.statusAt(clock.instant()) == InvitationStatus.PENDING)
                .filter(i -> i.getEmail().equals(login))
                .filter(i -> members.couldGrant(i.getSpaceId(), i.getCreatedBy(), i.getRole(), i.getAccountScope(),
                        i.getAccountIds()))
                .isPresent();
        if (allowed) {
            log.info("Sign-up allowed by the invitation link being followed");
        }
        return allowed;
    }
}
