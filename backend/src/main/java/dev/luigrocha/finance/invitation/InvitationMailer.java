package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.SpaceRole;
import java.time.Instant;

/** Delivers an invitation link by email, or not at all (the default): see {@link InvitationMailConfig}. */
interface InvitationMailer {

    /** Best effort: failures are logged, never thrown (the inviter has the link anyway). */
    void send(Mail mail);

    record Mail(String to, String spaceName, String invitedBy, SpaceRole role, String link, Instant expiresAt) {
    }
}
