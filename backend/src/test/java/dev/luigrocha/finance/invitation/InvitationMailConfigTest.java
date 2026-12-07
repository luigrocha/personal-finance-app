package dev.luigrocha.finance.invitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import dev.luigrocha.finance.space.SpaceRole;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class InvitationMailConfigTest {

    private final InvitationMailer.Mail mail = new InvitationMailer.Mail("carla@example.com", "Casa (test)",
            "Ana Ejemplo", SpaceRole.VIEWER, "http://localhost:4200/invitacion/tok", Instant.parse("2030-01-08T10:00:00Z"));

    @Test
    void plainTextMessageWithTheLinkAndExpiry() {
        SimpleMailMessage message = InvitationMailConfig.message(new InvitationMailProperties(true,
                "noreply@example.com"), mail);
        assertThat(message.getTo()).containsExactly("carla@example.com");
        assertThat(message.getFrom()).isEqualTo("noreply@example.com");
        assertThat(message.getSubject()).isEqualTo("Te invitaron a un espacio en Finanzas personales");
        assertThat(message.getText()).contains("como Lector").contains("http://localhost:4200/invitacion/tok")
                .contains("08/01/2030");
    }

    @Test
    void userTextIsStrippedOfControlCharactersAndCutAndNeverInTheSubject() {
        // Security review 2, N4: space and display names are user-controlled.
        String lure = "Tu banco:\r\nBcc: x@example.com\u0000\u0085\u202Everifica " + "x".repeat(200);
        SimpleMailMessage message = InvitationMailConfig.message(new InvitationMailProperties(true, null),
                new InvitationMailer.Mail("carla@example.com", lure, "Ana\nEjemplo\t\u200B", SpaceRole.VIEWER,
                        "http://localhost:4200/invitacion/tok", Instant.parse("2030-01-08T10:00:00Z")));
        assertThat(message.getSubject()).isEqualTo(InvitationMailConfig.SUBJECT).doesNotContain("banco");
        assertThat(message.getText()).contains("Ana Ejemplo te invitó").contains("«Tu banco: Bcc: x@example.com")
                .doesNotContain("\r").doesNotContain("\u0000").doesNotContain("\u0085").doesNotContain("\u202E")
                .doesNotContain("\u200B").doesNotContain("x".repeat(80));
        String clean = InvitationMailConfig.clean(lure, "-");
        assertThat(clean.codePointCount(0, clean.length())).isEqualTo(InvitationMailConfig.MAX_NAME);
        assertThat(clean).endsWith("…").matches("[^\\p{Cc}\\p{Cf}]*");
        assertThat(InvitationMailConfig.clean("\u0007\r\n", "Alguien")).isEqualTo("Alguien");
        assertThat(InvitationMailConfig.clean(null, "Alguien")).isEqualTo("Alguien");
    }

    @Test
    void disabledByDefaultNeverSends() {
        JavaMailSender sender = mock(JavaMailSender.class);
        new InvitationMailConfig().invitationMailer(new InvitationMailProperties(false, null), provider(sender))
                .send(mail);
        verify(sender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void enabledSendsAndSwallowsFailures() {
        JavaMailSender sender = mock(JavaMailSender.class);
        InvitationMailer mailer = new InvitationMailConfig()
                .invitationMailer(new InvitationMailProperties(true, null), provider(sender));
        mailer.send(mail);
        verify(sender).send(any(SimpleMailMessage.class));

        doThrow(new MailSendException("down")).when(sender).send(any(SimpleMailMessage.class));
        mailer.send(mail); // logged, not thrown
    }

    private static ObjectProvider<JavaMailSender> provider(JavaMailSender sender) {
        StaticListableBeanFactory factory = new StaticListableBeanFactory();
        factory.addBean("mailSender", sender);
        return factory.getBeanProvider(JavaMailSender.class);
    }
}
