package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.MemberRemoved;
import dev.luigrocha.finance.space.MemberUpdated;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A pending invitation never outlives its inviter's rights (security review 2, N2): when a member is removed, leaves,
 * or has their role, overrides or accounts changed, their pending invitations that they could no longer grant are
 * revoked in the same transaction (audit: {@code INVITATION_REVOKED} with reason {@code INVITER_NO_LONGER_ALLOWED}).
 * The space module publishes the events and knows nothing about invitations.
 */
@Component
class InviterRightsListener {

    private final InvitationService invitations;

    InviterRightsListener(InvitationService invitations) {
        this.invitations = invitations;
    }

    @EventListener
    void on(MemberUpdated e) {
        invitations.revokeWhatInviterCannotGrant(e.spaceId(), e.userId());
    }

    @EventListener
    void on(MemberRemoved e) {
        invitations.revokeWhatInviterCannotGrant(e.spaceId(), e.userId());
    }
}
