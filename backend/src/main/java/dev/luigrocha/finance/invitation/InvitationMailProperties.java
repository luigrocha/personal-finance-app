package dev.luigrocha.finance.invitation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.mail.*} (ADR 0013).
 *
 * @param enabled also email the invitation link (needs {@code spring.mail.host}); off by default: the link is shown
 *                to the inviter, who shares it however they like
 * @param from    sender address; empty uses the mail server's default
 */
@ConfigurationProperties(prefix = "app.mail")
public record InvitationMailProperties(@DefaultValue("false") boolean enabled, String from) {
}
