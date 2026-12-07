package dev.luigrocha.finance.invitation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.space.CreateSpaceRequest;
import dev.luigrocha.finance.space.SpaceDto;
import dev.luigrocha.finance.space.SpaceRole;
import dev.luigrocha.finance.space.SpaceService;
import dev.luigrocha.finance.support.InSpace;
import dev.luigrocha.finance.user.DevLoginPrincipal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Two simultaneous acceptances of the same link: exactly one wins (single use, ADR 0013). Not transactional: each
 * thread commits for real, so the test cleans up after itself.
 */
@SpringBootTest
@ActiveProfiles("test")
class ConcurrentAcceptIntegrationTest {

    static final long OWNER = 940001L;
    static final long INVITEE = 940002L;
    static final String INVITEE_EMAIL = "racer@example.com";

    @Autowired
    private InvitationService invitations;

    @Autowired
    private SpaceService spaces;

    @Autowired
    private JdbcTemplate jdbc;

    private Long spaceId;

    @AfterEach
    void cleanUp() {
        if (spaceId != null) {
            loginAs(OWNER, "owner-race@example.com");
            InSpace.enter(spaceId, OWNER);
            spaces.delete();
            InSpace.leave();
        }
        SecurityContextHolder.clearContext();
        jdbc.update("DELETE FROM app_user WHERE id IN (?, ?)", OWNER, INVITEE);
    }

    @Test
    void onlyOneOfTwoConcurrentAcceptsWins() throws Exception {
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, 'Owner (test)', ?, 'BRL')",
                OWNER, "owner-race@example.com");
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, 'Racer (test)', ?, 'BRL')",
                INVITEE, INVITEE_EMAIL);
        loginAs(OWNER, "owner-race@example.com");
        SpaceDto space = spaces.create(new CreateSpaceRequest("Carrera (test)", CurrencyCode.BRL));
        spaceId = space.id();
        InSpace.enter(spaceId, OWNER);
        String link = invitations.create(new CreateInvitationRequest(INVITEE_EMAIL, SpaceRole.VIEWER, null, null))
                .link();
        InSpace.leave();
        String token = link.substring(link.lastIndexOf('/') + 1);

        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> accept = () -> {
            loginAs(INVITEE, INVITEE_EMAIL);
            start.await();
            try {
                invitations.accept(token);
                return true;
            } catch (RuntimeException refused) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> results = new ArrayList<>(List.of(pool.submit(accept), pool.submit(accept)));
            start.countDown();
            int wins = 0;
            for (Future<Boolean> result : results) {
                wins += result.get() ? 1 : 0;
            }
            assertThat(wins).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM space_member WHERE space_id = ? AND user_id = ?",
                Integer.class, spaceId, INVITEE)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM space_invitation WHERE space_id = ?", String.class,
                spaceId)).isEqualTo("ACCEPTED");
    }

    private static void loginAs(long userId, String email) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new DevLoginPrincipal(userId, email), null, List.of()));
    }
}
