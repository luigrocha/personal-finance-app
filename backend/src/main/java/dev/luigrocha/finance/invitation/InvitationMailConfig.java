package dev.luigrocha.finance.invitation;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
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
        message.setSubject(mail.invitedBy() + " te invita a «" + mail.spaceName() + "»");
        message.setText("""
                Hola:

                %s te invitó a unirte al espacio «%s» como %s en Finanzas personales.

                Acepta la invitación con este enlace (válido hasta el %s):
                %s

                Si no esperabas esta invitación, ignora este correo.
                """.formatted(mail.invitedBy(), mail.spaceName(), mail.role().label(),
                DATE.format(mail.expiresAt()), mail.link()));
        return message;
    }
}
