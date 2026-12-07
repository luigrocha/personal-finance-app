package dev.luigrocha.finance.invitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class InvitedEmailSignUpPolicyTest {

    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC);

    private final InvitationRepository invitations = mock(InvitationRepository.class);
    private final InvitedEmailSignUpPolicy policy = new InvitedEmailSignUpPolicy(invitations, NOW);

    @Test
    void aVerifiedEmailWithAPendingInvitationMaySignUp() {
        when(invitations.existsByEmailAndStatusAndExpiresAtAfter(eq("carla@example.com"), eq(InvitationStatus.PENDING),
                eq(NOW.instant()))).thenReturn(true);

        assertThat(policy.isAllowed(" Carla@Example.com ", true)).isTrue();
    }

    @Test
    void withoutAPendingInvitationItSaysNo() {
        when(invitations.existsByEmailAndStatusAndExpiresAtAfter(any(), any(), any())).thenReturn(false);

        assertThat(policy.isAllowed("someone@example.com", true)).isFalse();
    }

    @Test
    void unverifiedOrMissingEmailsNeverCount() {
        assertThat(policy.isAllowed("carla@example.com", false)).isFalse();
        assertThat(policy.isAllowed(null, true)).isFalse();
        verifyNoInteractions(invitations);
    }
}
