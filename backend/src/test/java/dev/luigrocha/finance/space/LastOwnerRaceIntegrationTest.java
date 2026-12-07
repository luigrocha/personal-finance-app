package dev.luigrocha.finance.space;

import static org.assertj.core.api.Assertions.assertThat;

import dev.luigrocha.finance.support.InSpace;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Security review #11: two owners demoting each other at the same moment must not leave the space without an owner.
 * The last-owner check locks the owner rows (SELECT ... FOR UPDATE), so the second demotion sees one owner and fails.
 * Not transactional: both threads commit for real; the test cleans up.
 */
@SpringBootTest
@ActiveProfiles("test")
class LastOwnerRaceIntegrationTest {

    static final long ANA = 950001L;
    static final long BRUNO = 950002L;

    @Autowired
    private MemberService members;

    @Autowired
    private JdbcTemplate jdbc;

    private Long spaceId;

    @AfterEach
    void cleanUp() {
        if (spaceId != null) {
            jdbc.update("DELETE FROM space WHERE id = ?", spaceId); // members and audit entries cascade
        }
        jdbc.update("DELETE FROM app_user WHERE id IN (?, ?)", ANA, BRUNO);
    }

    @RepeatedTest(3)
    void twoOwnersDemotingEachOtherKeepAtLeastOneOwner() throws Exception {
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, 'Ana (test)', 'ana-race@example.com', 'BRL')", ANA);
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, 'Bruno (test)', 'bruno-race@example.com', 'BRL')", BRUNO);
        // Plain INSERT + SELECT: runs the same on H2 and PostgreSQL (the CI job runs this suite on both).
        jdbc.update("INSERT INTO space (name, base_currency, personal, created_by, created_at) "
                + "VALUES ('Carrera (test)', 'BRL', FALSE, ?, CURRENT_TIMESTAMP)", ANA);
        spaceId = jdbc.queryForObject("SELECT MAX(id) FROM space WHERE created_by = ?", Long.class, ANA);
        Long anaMember = members.addMember(spaceId, ANA, SpaceRole.OWNER);
        Long brunoMember = members.addMember(spaceId, BRUNO, SpaceRole.OWNER);

        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> results = List.of(
                    pool.submit(demote(ANA, brunoMember, start)), pool.submit(demote(BRUNO, anaMember, start)));
            int done = 0;
            for (Future<Boolean> r : results) {
                done += r.get() ? 1 : 0;
            }
            assertThat(done).isLessThanOrEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM space_member WHERE space_id = ? AND role = 'OWNER'",
                Integer.class, spaceId)).isGreaterThanOrEqualTo(1);
    }

    private Callable<Boolean> demote(long actor, Long target, CyclicBarrier start) {
        return () -> {
            InSpace.enter(spaceId, actor);
            try {
                start.await();
                members.update(target, new UpdateMemberRequest(SpaceRole.EDITOR, null, null, null));
                return true;
            } catch (RuntimeException refused) {
                return false;
            } finally {
                InSpace.leave();
            }
        };
    }
}
