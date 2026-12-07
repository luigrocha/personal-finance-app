package dev.luigrocha.finance.invitation;

import static dev.luigrocha.finance.support.InvitationRequests.acceptRequest;
import static dev.luigrocha.finance.support.InvitationRequests.pendingInvitationRequest;
import static dev.luigrocha.finance.support.InvitationRequests.previewRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Security review 2, N1 (proven): with the sign-up allow-list on, any user could let anyone in by inviting them (and
 * revoking right after), because "has a pending invitation" was enough to sign up. Now a person who is not on the
 * list signs up only while following that invitation's link (its token stored in the session before the login),
 * sent to exactly their verified email, still pending, from an inviter who can still grant it. Real security chain,
 * dev-login sessions, all emails invented.
 */
@SpringBootTest(properties = {"app.security.mode=dev-login", "app.security.allowed-emails=@listed.example.com"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InvitationSignUpIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String run;
    private Cookie owner;
    private String base;

    @BeforeEach
    void sharedSpaceOfAListedOwner() throws Exception {
        run = UUID.randomUUID().toString().substring(0, 8);
        owner = login("owner-" + run + "@listed.example.com", null).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("SESSION");
        long spaceId = id(mvc.perform(post("/api/v1/spaces").cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Casa (n1)\",\"baseCurrency\":\"BRL\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        base = "/api/v1/spaces/" + spaceId;
    }

    @Test
    void aPendingInvitationAloneNoLongerLetsAnUnlistedEmailSignUp() throws Exception {
        String guest = "guest-" + run + "@unlisted.example.com";
        invite(owner, guest, "VIEWER");
        login(guest, null).andExpect(status().isForbidden()); // invited, but not through the link
        assertThat(userExists(guest)).isFalse();
    }

    @Test
    void followingTheLinkSignsUpAndThenAcceptsExplicitly() throws Exception {
        String guest = "guest-" + run + "@unlisted.example.com";
        String token = invite(owner, guest, "VIEWER");
        Cookie anonymous = pending(token);

        Cookie session = login(guest, anonymous).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("SESSION");
        assertThat(session.getValue()).isNotEqualTo(anonymous.getValue()); // new session id at login
        mvc.perform(previewRequest(token).cookie(session).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.spaceName").value("Casa (n1)"));
        mvc.perform(acceptRequest(token).cookie(session).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("VIEWER"));
        mvc.perform(get(base + "/accounts").cookie(session)).andExpect(status().isOk());
    }

    @Test
    void aRevokedLinkNoLongerLetsAnyoneSignUp() throws Exception {
        String guest = "guest-" + run + "@unlisted.example.com";
        String created = inviteJson(owner, guest, "VIEWER");
        String token = InvitationIntegrationTest.token(created);
        mvc.perform(delete(base + "/invitations/" + id(created)).cookie(owner).with(csrf()))
                .andExpect(status().isNoContent());

        login(guest, pending(token)).andExpect(status().isForbidden());
        assertThat(userExists(guest)).isFalse();
    }

    @Test
    void theLinkOnlyWorksForTheInvitedEmail() throws Exception {
        String token = invite(owner, "guest-" + run + "@unlisted.example.com", "VIEWER");
        String other = "other-" + run + "@unlisted.example.com";
        login(other, pending(token)).andExpect(status().isForbidden());
        assertThat(userExists(other)).isFalse();
    }

    @Test
    void aLinkFromAnInviterWhoLostTheirRightsLetsNobodyIn() throws Exception {
        String adminEmail = "admin-" + run + "@listed.example.com";
        Cookie admin = login(adminEmail, null).andExpect(status().isOk()).andReturn().getResponse()
                .getCookie("SESSION");
        String adminToken = invite(owner, adminEmail, "ADMIN");
        mvc.perform(acceptRequest(adminToken).cookie(admin).with(csrf())).andExpect(status().isOk());

        String guest = "guest-" + run + "@unlisted.example.com";
        String token = invite(admin, guest, "VIEWER");
        // the owner removes the admin: the admin's pending invitation is revoked with them (N2)
        String members = mvc.perform(get(base + "/members").cookie(owner)).andReturn().getResponse()
                .getContentAsString();
        Number adminMember = JsonPath.<java.util.List<Number>>read(members,
                "$[?(@.email == '" + adminEmail + "')].memberId").getFirst();
        mvc.perform(delete(base + "/members/" + adminMember).cookie(owner).with(csrf()))
                .andExpect(status().isNoContent());

        login(guest, pending(token)).andExpect(status().isForbidden());
        assertThat(userExists(guest)).isFalse();
    }

    @Test
    void theInviteThenRevokeLoopOfTheReportIsClosed() throws Exception {
        // The report's chain: an allowed user invites an unlisted address, which signs up and invites the next one.
        String first = "first-" + run + "@unlisted.example.com";
        Cookie firstSession = login(first, pending(invite(owner, first, "ADMIN"))).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("SESSION");
        long own = id(mvc.perform(post("/api/v1/spaces").cookie(firstSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Propio (n1)\",\"baseCurrency\":\"BRL\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String next = "next-" + run + "@unlisted.example.com";
        mvc.perform(post("/api/v1/spaces/" + own + "/invitations").cookie(firstSession).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + next + "\",\"role\":\"VIEWER\"}")).andExpect(status().isCreated());
        login(next, null).andExpect(status().isForbidden()); // the bare invitation opens nothing
    }

    @Test
    void malformedTokensAreRefusedAndTheEndpointNeedsCsrf() throws Exception {
        mvc.perform(pendingInvitationRequest("not-a-token").with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(pendingInvitationRequest(InvitationTokens.newToken())).andExpect(status().isForbidden());
        mvc.perform(pendingInvitationRequest(InvitationTokens.newToken()).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/auth/pending-invitation").with(csrf())).andExpect(status().is4xxClientError());
    }

    private Cookie pending(String token) throws Exception {
        Cookie session = mvc.perform(pendingInvitationRequest(token).with(csrf())).andExpect(status().isNoContent())
                .andReturn().getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();
        return session;
    }

    private org.springframework.test.web.servlet.ResultActions login(String email, Cookie session) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/v1/auth/dev-login").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}");
        if (session != null) {
            request.cookie(session);
        }
        return mvc.perform(request);
    }

    private String invite(Cookie session, String email, String role) throws Exception {
        return InvitationIntegrationTest.token(inviteJson(session, email, role));
    }

    private String inviteJson(Cookie session, String email, String role) throws Exception {
        return mvc.perform(post(base + "/invitations").cookie(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"role\":\"" + role + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private boolean userExists(String email) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM app_user WHERE LOWER(email) = ?", Integer.class,
                email.toLowerCase()) > 0;
    }

    private static long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }
}
