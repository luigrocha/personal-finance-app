package dev.luigrocha.finance.invitation;

import static dev.luigrocha.finance.space.SpaceRole.ADMIN;
import static dev.luigrocha.finance.space.SpaceRole.EDITOR;
import static dev.luigrocha.finance.space.SpaceRole.OWNER;
import static dev.luigrocha.finance.space.SpaceRole.VIEWER;
import static dev.luigrocha.finance.support.InvitationRequests.acceptRequest;
import static dev.luigrocha.finance.support.InvitationRequests.previewRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.luigrocha.finance.space.MemberService;
import dev.luigrocha.finance.space.SpaceRole;
import dev.luigrocha.finance.space.SpaceService;
import dev.luigrocha.finance.user.CurrentUser;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * Invitation lifecycle and its rules (ADR 0013), end to end on H2 through the real interceptors. A shared space owned
 * by user 1 with one invented member per other role; the invitee is a separate invented user. All names invented.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class InvitationIntegrationTest {

    static final String INVITEE = "carla@example.com";
    static final long INVITEE_USER = 920001L;
    static final long OUTSIDER_USER = 920002L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MemberService memberService;

    @Autowired
    private SpaceService spaceService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private jakarta.persistence.EntityManager entities;

    @MockitoBean
    private CurrentUser currentUser;

    private long spaceId;
    private String base;
    private final Map<SpaceRole, Long> users = new EnumMap<>(SpaceRole.class);
    private final Map<SpaceRole, Long> memberIds = new EnumMap<>(SpaceRole.class);

    @BeforeEach
    void setUp() throws Exception {
        users.put(OWNER, 1L);
        actAs(1L, null);
        spaceId = id(mvc.perform(post("/api/v1/spaces").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Casa (test)\",\"baseCurrency\":\"BRL\"}")).andExpect(status().isCreated()));
        base = "/api/v1/spaces/" + spaceId;
        long next = 920101L;
        for (SpaceRole role : new SpaceRole[] {ADMIN, EDITOR, VIEWER}) {
            long userId = next++;
            insertUser(userId, role.name().toLowerCase() + "-inv@example.com", role.name() + " (test)");
            users.put(role, userId);
            memberIds.put(role, memberService.addMember(spaceId, userId, role));
        }
        insertUser(INVITEE_USER, INVITEE, "Carla Ejemplo");
        insertUser(OUTSIDER_USER, "outsider@example.com", "Outsider (test)");
    }

    @Test
    void createPreviewAcceptThenTheLinkIsSpent() throws Exception {
        String created = invite(INVITEE, "EDITOR").andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(INVITEE))
                .andExpect(jsonPath("$.role").value("EDITOR"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.link").value(matchesPattern(
                        "http://localhost:4200/invitacion/[A-Za-z0-9_-]{43}")))
                .andReturn().getResponse().getContentAsString();
        Instant expires = Instant.parse(JsonPath.read(created, "$.expiresAt"));
        assertThat(expires).isCloseTo(Instant.now().plus(7, ChronoUnit.DAYS), within());
        String token = token(created);

        mvc.perform(get(base + "/invitations")).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].link").doesNotExist());

        actAs(INVITEE_USER, INVITEE.toUpperCase()); // emails compare case-insensitively
        mvc.perform(previewRequest(token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.spaceName").value("Casa (test)"))
                .andExpect(jsonPath("$.role").value("EDITOR"))
                .andExpect(jsonPath("$.email").value("c***@example.com"))
                .andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(acceptRequest(token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(spaceId))
                .andExpect(jsonPath("$.name").value("Casa (test)"))
                .andExpect(jsonPath("$.role").value("EDITOR"));
        mvc.perform(get(base + "/me")).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("EDITOR"));

        mvc.perform(acceptRequest(token)).andExpect(status().isGone()); // single use
        actAs(OUTSIDER_USER, INVITEE);
        mvc.perform(acceptRequest(token)).andExpect(status().isGone())
                .andExpect(jsonPath("$.reason").value("ACCEPTED"));
        mvc.perform(previewRequest(token)).andExpect(status().isGone())
                .andExpect(jsonPath("$.spaceName").doesNotExist());

        actAs(1L, null);
        mvc.perform(get(base + "/invitations")).andExpect(jsonPath("$[0].status").value("ACCEPTED"));
        assertThat(jdbc.queryForObject("SELECT accepted_by FROM space_invitation WHERE space_id = ?", Long.class,
                spaceId)).isEqualTo(INVITEE_USER);
    }

    @Test
    void onlyTheSha256OfTheTokenIsStored() throws Exception {
        String token = token(invite(INVITEE, "VIEWER").andReturn().getResponse().getContentAsString());
        String stored = jdbc.queryForObject("SELECT token_hash FROM space_invitation WHERE space_id = ?",
                String.class, spaceId);
        assertThat(stored).isNotEqualTo(token).isEqualTo(InvitationTokens.hash(token)).hasSize(64);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM space_invitation WHERE space_id = ?",
                spaceId);
        assertThat(rows.toString()).doesNotContain(token);
    }

    @Test
    void anotherOrUnverifiedEmailCannotAccept() throws Exception {
        String token = token(invite(INVITEE, "VIEWER").andReturn().getResponse().getContentAsString());
        actAs(OUTSIDER_USER, "outsider@example.com");
        mvc.perform(acceptRequest(token)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.reason").value("EMAIL_MISMATCH"))
                .andExpect(jsonPath("$.invitedEmail").value("c***@example.com"));
        actAs(INVITEE_USER, null); // e.g. Google did not verify the address
        mvc.perform(acceptRequest(token)).andExpect(status().isForbidden());
        assertThat(memberCount()).isEqualTo(4);
    }

    @Test
    void expiredLinksAreGone() throws Exception {
        String token = token(invite(INVITEE, "VIEWER").andReturn().getResponse().getContentAsString());
        jdbc.update("UPDATE space_invitation SET expires_at = ? WHERE space_id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), spaceId);
        entities.clear(); // the test transaction still caches the invitation as created
        actAs(INVITEE_USER, INVITEE);
        mvc.perform(previewRequest(token)).andExpect(status().isGone())
                .andExpect(jsonPath("$.reason").value("EXPIRED"));
        mvc.perform(acceptRequest(token)).andExpect(status().isGone());
        actAs(1L, null);
        mvc.perform(get(base + "/invitations")).andExpect(jsonPath("$[0].status").value("EXPIRED"));
    }

    @Test
    void revokedLinksLookUnknown() throws Exception {
        String created = invite(INVITEE, "VIEWER").andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();
        mvc.perform(delete(base + "/invitations/" + id)).andExpect(status().isNoContent());
        mvc.perform(delete(base + "/invitations/" + id)).andExpect(status().isConflict());

        actAs(INVITEE_USER, INVITEE);
        mvc.perform(previewRequest(token(created))).andExpect(status().isNotFound());
        mvc.perform(acceptRequest(token(created))).andExpect(status().isNotFound());
        mvc.perform(previewRequest(InvitationTokens.newToken())).andExpect(status().isNotFound());
        mvc.perform(previewRequest("not-a-token")).andExpect(status().isNotFound());
    }

    @Test
    void invitingAgainReplacesThePendingInvitation() throws Exception {
        String first = token(invite(INVITEE, "VIEWER").andReturn().getResponse().getContentAsString());
        String second = token(invite(INVITEE, "EDITOR").andReturn().getResponse().getContentAsString());
        mvc.perform(get(base + "/invitations")).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[1].status").value("REVOKED"));
        actAs(INVITEE_USER, INVITEE);
        mvc.perform(previewRequest(first)).andExpect(status().isNotFound());
        mvc.perform(previewRequest(second)).andExpect(jsonPath("$.role").value("EDITOR"));
    }

    @Test
    void membersCannotBeInvitedAndCannotAcceptTwice() throws Exception {
        invite("editor-inv@example.com", "VIEWER").andExpect(status().isConflict());

        String token = token(invite(INVITEE, "VIEWER").andReturn().getResponse().getContentAsString());
        memberService.addMember(spaceId, INVITEE_USER, VIEWER); // joined meanwhile by other means
        actAs(INVITEE_USER, INVITEE);
        mvc.perform(acceptRequest(token)).andExpect(status().isConflict());
    }

    @Test
    void personalSpacesCannotBeShared() throws Exception {
        long personal = spaceService.personalSpaceOf(1L);
        mvc.perform(post("/api/v1/spaces/" + personal + "/invitations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + INVITEE + "\",\"role\":\"VIEWER\"}")).andExpect(status().isConflict());
    }

    @Test
    void whoMayInviteWhom() throws Exception {
        invite(INVITEE, "OWNER").andExpect(status().isCreated()); // the owner grants anything

        actAs(users.get(ADMIN), null);
        invite("dora@example.com", "OWNER").andExpect(status().isForbidden());
        invite("dora@example.com", "ADMIN").andExpect(status().isCreated());
        // an admin cannot revoke (or replace) an invitation as OWNER
        long ownerInvitation = jdbc.queryForObject(
                "SELECT id FROM space_invitation WHERE space_id = ? AND role = 'OWNER'", Long.class, spaceId);
        mvc.perform(delete(base + "/invitations/" + ownerInvitation)).andExpect(status().isForbidden());
        invite(INVITEE, "VIEWER").andExpect(status().isForbidden());

        actAs(users.get(EDITOR), null);
        invite("eva@example.com", "VIEWER").andExpect(status().isForbidden());
        actAs(users.get(VIEWER), null);
        invite("eva@example.com", "VIEWER").andExpect(status().isForbidden());
        mvc.perform(get(base + "/invitations")).andExpect(status().isForbidden());

        actAs(OUTSIDER_USER, null);
        invite("eva@example.com", "VIEWER").andExpect(status().isNotFound());
        mvc.perform(get(base + "/invitations")).andExpect(status().isNotFound());
    }

    @Test
    void anAdminWithLoweredLevelsCannotGrantAdmin() throws Exception {
        mvc.perform(patch(base + "/members/" + memberIds.get(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"overrides\":{\"ASSETS\":\"VIEW\"}}")).andExpect(status().isOk());

        actAs(users.get(ADMIN), null);
        invite(INVITEE, "ADMIN").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(matchesPattern(".*ADMIN role.*exceed.*")));
        mvc.perform(patch(base + "/members/" + memberIds.get(VIEWER)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"ADMIN\"}")).andExpect(status().isForbidden());
        invite(INVITEE, "EDITOR").andExpect(status().isCreated()); // EDITOR's defaults are within its levels
        mvc.perform(patch(base + "/members/" + memberIds.get(VIEWER)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"EDITOR\"}")).andExpect(status().isOk());
    }

    @Test
    void invitedAccountScopeIsAppliedOnAcceptance() throws Exception {
        long shown = account("Card A (test)");
        long hidden = account("Card B (test)");
        invite(INVITEE, "VIEWER", ",\"accountScope\":\"SELECTED\",\"accountIds\":[999999]")
                .andExpect(status().isNotFound()); // not an account of this space
        invite(INVITEE, "OWNER", ",\"accountScope\":\"SELECTED\",\"accountIds\":[" + shown + "]")
                .andExpect(status().isBadRequest());
        invite(INVITEE, "VIEWER", ",\"accountScope\":\"SELECTED\",\"accountIds\":[]")
                .andExpect(status().isBadRequest());
        String token = token(invite(INVITEE, "VIEWER",
                ",\"accountScope\":\"SELECTED\",\"accountIds\":[" + shown + "]")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountScope").value("SELECTED"))
                .andExpect(jsonPath("$.accountIds[0]").value(shown))
                .andReturn().getResponse().getContentAsString());

        // a restricted admin can neither grant every account nor one it cannot see
        mvc.perform(patch(base + "/members/" + memberIds.get(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountScope\":\"SELECTED\",\"accountIds\":[" + shown + "]}"))
                .andExpect(status().isOk());
        actAs(users.get(ADMIN), null);
        invite("dora@example.com", "VIEWER").andExpect(status().isForbidden());
        invite("dora@example.com", "VIEWER", ",\"accountScope\":\"SELECTED\",\"accountIds\":[" + hidden + "]")
                .andExpect(status().isNotFound());

        actAs(INVITEE_USER, INVITEE);
        mvc.perform(acceptRequest(token)).andExpect(status().isOk());
        mvc.perform(get(base + "/me")).andExpect(jsonPath("$.accountScope").value("SELECTED"))
                .andExpect(jsonPath("$.accountIds", hasSize(1)))
                .andExpect(jsonPath("$.accountIds[0]").value(shown));
        mvc.perform(get(base + "/accounts")).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void restrictingOrRemovingTheInviterRevokesWhatTheyCouldNoLongerGrant() throws Exception {
        // Security review 2, N2 (proven): an admin invites an alias as ADMIN, the owner restricts and removes the
        // admin, and the alias still joined as a full ADMIN. Now the invitations go with the inviter's rights.
        actAs(users.get(ADMIN), null);
        String asAdmin = token(invite("alias-admin@example.com", "ADMIN").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String asEditor = token(invite(INVITEE, "EDITOR").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        actAs(1L, null);
        mvc.perform(patch(base + "/members/" + memberIds.get(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"overrides\":{\"ASSETS\":\"VIEW\"}}")).andExpect(status().isOk());
        assertThat(statusOf(asAdmin)).isEqualTo("REVOKED"); // the admin can no longer grant ADMIN
        assertThat(statusOf(asEditor)).isEqualTo("PENDING"); // but still EDITOR
        mvc.perform(get(base + "/audit")).andExpect(jsonPath("$[0].action").value("INVITATION_REVOKED"))
                .andExpect(jsonPath("$[0].actor.userId").doesNotExist())
                .andExpect(jsonPath("$[0].summary").value(matchesPattern(
                        "Se revocó automáticamente la invitación a a\\*\\*\\*@example.com.*")));

        mvc.perform(delete(base + "/members/" + memberIds.get(ADMIN))).andExpect(status().isNoContent());
        assertThat(statusOf(asEditor)).isEqualTo("REVOKED");

        actAs(INVITEE_USER, INVITEE);
        mvc.perform(acceptRequest(asEditor)).andExpect(status().isNotFound());
        actAs(OUTSIDER_USER, "alias-admin@example.com");
        mvc.perform(acceptRequest(asAdmin)).andExpect(status().isNotFound());
        assertThat(memberCount()).isEqualTo(3); // owner, editor, viewer
    }

    @Test
    void acceptingRechecksTheInviterAndRevokesWhenTheyLostTheirRights() throws Exception {
        // N2 (a): whatever way the inviter lost their rights (here a row deleted behind the service's back), the
        // accept re-checks them: 410 INVITER_NO_LONGER_ALLOWED, and the invitation is revoked for good.
        actAs(users.get(ADMIN), null);
        String token = token(invite(INVITEE, "EDITOR").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        jdbc.update("DELETE FROM space_member WHERE id = ?", memberIds.get(ADMIN));

        actAs(INVITEE_USER, INVITEE);
        mvc.perform(previewRequest(token)).andExpect(status().isGone())
                .andExpect(jsonPath("$.reason").value("INVITER_NO_LONGER_ALLOWED"))
                .andExpect(jsonPath("$.spaceName").doesNotExist());
        mvc.perform(acceptRequest(token)).andExpect(status().isGone())
                .andExpect(jsonPath("$.reason").value("INVITER_NO_LONGER_ALLOWED"));
        assertThat(statusOf(token)).isEqualTo("REVOKED");
        mvc.perform(acceptRequest(token)).andExpect(status().isNotFound());
        assertThat(memberCount()).isEqualTo(3);
    }

    @Test
    void anInviterWhoseAccountsShrankCannotGrantTheHiddenOnes() throws Exception {
        long first = account("Card A (test)");
        long second = account("Card B (test)");
        actAs(users.get(ADMIN), null);
        String both = token(invite(INVITEE, "VIEWER",
                ",\"accountScope\":\"SELECTED\",\"accountIds\":[" + first + "," + second + "]")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String one = token(invite("dora@example.com", "VIEWER",
                ",\"accountScope\":\"SELECTED\",\"accountIds\":[" + first + "]")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        actAs(1L, null);
        mvc.perform(patch(base + "/members/" + memberIds.get(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountScope\":\"SELECTED\",\"accountIds\":[" + first + "]}"))
                .andExpect(status().isOk());
        assertThat(statusOf(both)).isEqualTo("REVOKED");
        assertThat(statusOf(one)).isEqualTo("PENDING");
    }

    @Test
    void invitationsAreCappedPerSpaceAndPerInviterPerDay() throws Exception {
        // Security review 2, N4: at most 20 invitations per space and 50 per inviting user in 24 hours.
        for (int i = 0; i < InvitationService.MAX_PER_SPACE_PER_DAY; i++) {
            invite("cap-" + i + "@example.com", "VIEWER").andExpect(status().isCreated());
        }
        invite("cap-over@example.com", "VIEWER").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.reason").value("SPACE_DAILY_LIMIT"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .exists("Retry-After"));

        int sent = InvitationService.MAX_PER_SPACE_PER_DAY;
        while (sent < InvitationService.MAX_PER_USER_PER_DAY) {
            long other = id(mvc.perform(post("/api/v1/spaces").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Otro " + sent + " (test)\",\"baseCurrency\":\"BRL\"}"))
                    .andExpect(status().isCreated()));
            for (int i = 0; i < InvitationService.MAX_PER_SPACE_PER_DAY && sent < InvitationService.MAX_PER_USER_PER_DAY;
                    i++, sent++) {
                mvc.perform(post("/api/v1/spaces/" + other + "/invitations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cap-" + sent + "@example.com\",\"role\":\"VIEWER\"}"))
                        .andExpect(status().isCreated());
            }
        }
        long fresh = id(mvc.perform(post("/api/v1/spaces").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Nuevo (test)\",\"baseCurrency\":\"BRL\"}")).andExpect(status().isCreated()));
        mvc.perform(post("/api/v1/spaces/" + fresh + "/invitations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cap-over@example.com\",\"role\":\"VIEWER\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.reason").value("USER_DAILY_LIMIT"));

        actAs(users.get(ADMIN), null); // another inviter, but the space is full for today
        invite("cap-admin@example.com", "VIEWER").andExpect(status().isTooManyRequests());
    }

    @Test
    void invalidRequestsAre400() throws Exception {
        invite("not-an-email", "VIEWER").andExpect(status().isBadRequest());
        mvc.perform(post(base + "/invitations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + INVITEE + "\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void deletingTheSpaceDeletesItsInvitationsAndLog() throws Exception {
        invite(INVITEE, "VIEWER").andExpect(status().isCreated());
        assertThat(count("space_invitation")).isEqualTo(1);
        assertThat(count("audit_event")).isPositive();
        mvc.perform(delete(base)).andExpect(status().isNoContent());
        assertThat(count("space_invitation")).isZero();
        assertThat(count("audit_event")).isZero();
    }

    private ResultActions invite(String email, String role) throws Exception {
        return invite(email, role, "");
    }

    private ResultActions invite(String email, String role, String extra) throws Exception {
        return mvc.perform(post(base + "/invitations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"role\":\"" + role + "\"" + extra + "}"));
    }

    private long account(String name) throws Exception {
        return id(mvc.perform(post(base + "/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"%s","type":"CREDIT_CARD","institution":"SANTANDER","currency":"BRL"}""".formatted(name)))
                .andExpect(status().isCreated()));
    }

    private void actAs(Long userId, String verifiedEmail) {
        when(currentUser.id()).thenReturn(userId);
        when(currentUser.verifiedEmail()).thenReturn(Optional.ofNullable(verifiedEmail));
    }

    private void insertUser(long id, String email, String name) {
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, ?, ?, 'BRL')", id, name, email);
    }

    private String statusOf(String token) {
        return jdbc.queryForObject("SELECT status FROM space_invitation WHERE token_hash = ?", String.class,
                InvitationTokens.hash(token));
    }

    private int memberCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM space_member WHERE space_id = ?", Integer.class, spaceId);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE space_id = ?", Integer.class, spaceId);
    }

    static String token(String createdJson) {
        String link = JsonPath.read(createdJson, "$.link");
        return link.substring(link.lastIndexOf('/') + 1);
    }

    private static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private static org.assertj.core.data.TemporalUnitOffset within() {
        return new org.assertj.core.data.TemporalUnitWithinOffset(1, ChronoUnit.MINUTES);
    }
}
