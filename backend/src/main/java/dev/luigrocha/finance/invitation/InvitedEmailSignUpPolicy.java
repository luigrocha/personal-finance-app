package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.user.SignUpPolicy;
import java.time.Clock;
import java.util.Locale;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lets a person with a pending, unexpired invitation sign up even when {@code app.security.allowed-emails} restricts
 * sign-ups: being invited by a member is the permission. Only verified emails count, the same rule as accepting.
 */
@Component
public class InvitedEmailSignUpPolicy implements SignUpPolicy {

    private final InvitationRepository invitations;
    private final Clock clock;

    public InvitedEmailSignUpPolicy(InvitationRepository invitations, Clock clock) {
        this.invitations = invitations;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isAllowed(String email, boolean verified) {
        if (!verified || email == null || email.isBlank()) {
            return false;
        }
        return invitations.existsByEmailAndStatusAndExpiresAtAfter(email.trim().toLowerCase(Locale.ROOT),
                InvitationStatus.PENDING, clock.instant());
    }
}
