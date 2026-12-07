package dev.luigrocha.finance.invitation;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.util.StringUtils;

/**
 * Email delivery of invitations: plain text through Spring's {@link JavaMailSender} when {@code app.mail.enabled=true}
 * and {@code spring.mail.host} is configured; otherwise a no-op (the link is only returned to the inviter). No
 * template engine: one short message.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(InvitationMailProperties.class)
class InvitationMailConfig {

    private static final Logger log = LoggerFactory.getLogger(InvitationMailConfig.class);
    /** Generic: user-controlled text (space name, display name) never goes in a header (security review 2, N4). */
    static final String SUBJECT = "Te invitaron a un espacio en Finanzas personales";
    static final int MAX_NAME = 80;
    /** C0 and C1 control characters, DEL, and invisible format characters (bidi overrides, zero-width...). */
    private static final Pattern UNSAFE = Pattern.compile("[\\p{Cc}\\p{Cf}\\u2028\\u2029]+");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.of("UTC"));

    @Bean
    InvitationMailer invitationMailer(InvitationMailProperties props, ObjectProvider<JavaMailSender> senders) {
        JavaMailSender sender = props.enabled() ? senders.getIfAvailable() : null;
        if (sender == null) {
            if (props.enabled()) {
                log.warn("app.mail.enabled=true but no mail server is configured (spring.mail.host): "
                        + "invitation links are only shown to the inviter");
            }
            return mail -> log.debug("Invitation email not sent (mail disabled)");
        }
        return mail -> {
            try {
                sender.send(message(props, mail));
            } catch (RuntimeException ex) {
                log.warn("Could not email an invitation: {}", ex.getMessage());
            }
        };
    }

    static SimpleMailMessage message(InvitationMailProperties props, InvitationMailer.Mail mail) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (StringUtils.hasText(props.from())) {
            message.setFrom(props.from());
        }
        message.setTo(mail.to());
        message.setSubject(SUBJECT);
        String invitedBy = clean(mail.invitedBy(), "Alguien");
        String spaceName = clean(mail.spaceName(), "un espacio");
        message.setText("""
                Hola:

                %s te invitó a unirte al espacio «%s» como %s en Finanzas personales.

                Acepta la invitación con este enlace (válido hasta el %s):
                %s

                Si no esperabas esta invitación, ignora este correo.
                """.formatted(invitedBy, spaceName, mail.role().label(),
                DATE.format(mail.expiresAt()), mail.link()));
        return message;
    }

    /**
     * User-controlled text in the message: control and invisible characters become a space (no header or line
     * injection, no bidi tricks), whitespace is collapsed and the result is cut to {@value #MAX_NAME} characters.
     */
    static String clean(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String cleaned = UNSAFE.matcher(value).replaceAll(" ").replaceAll("\\s+", " ").strip();
        if (cleaned.isEmpty()) {
            return fallback;
        }
        if (cleaned.codePointCount(0, cleaned.length()) > MAX_NAME) {
            cleaned = cleaned.substring(0, cleaned.offsetByCodePoints(0, MAX_NAME - 1)).strip() + "…";
        }
        return cleaned;
    }
}
