package dev.luigrocha.finance.invitation;

import static dev.luigrocha.finance.support.InvitationRequests.acceptRequest;
import static dev.luigrocha.finance.support.InvitationRequests.previewRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The whole flow through the real security chain with two dev-login sessions: the owner of a shared space invites a
 * reader limited to one account, the reader logs in, previews, accepts (CSRF), and then sees exactly what the invited
 * role allows. A third user cannot reuse the link. All names and emails invented.
 */
@SpringBootTest(properties = "app.security.mode=dev-login")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InvitationDevLoginFlowTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void inviteAcceptAndSeeTheSharedSpaceWithTheInvitedLimits() throws Exception {
        Cookie owner = login("flow-owner@example.com");
        long spaceId = id(mvc.perform(as(owner, post("/api/v1/spaces")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Casa (flujo)\",\"baseCurrency\":\"BRL\"}")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String base = "/api/v1/spaces/" + spaceId;
        try {
            long shared = account(owner, base, "Tarjeta compartida (test)");
            account(owner, base, "Tarjeta privada (test)");

            mvc.perform(as(owner, post(base + "/invitations")).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"flow-reader@example.com\",\"role\":\"VIEWER\"}"))
                    .andExpect(status().isForbidden()); // no CSRF token
            String created = mvc.perform(as(owner, post(base + "/invitations")).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"email":"Flow-Reader@Example.com","role":"VIEWER",
                                     "accountScope":"SELECTED","accountIds":[%d]}""".formatted(shared)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.email").value("flow-reader@example.com"))
                    .andReturn().getResponse().getContentAsString();
            String token = InvitationIntegrationTest.token(created);

            mvc.perform(previewRequest(token).with(csrf())).andExpect(status().isUnauthorized());

            Cookie reader = login("flow-reader@example.com");
            mvc.perform(as(reader, previewRequest(token)).with(csrf())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.spaceName").value("Casa (flujo)"))
                    .andExpect(jsonPath("$.invitedBy").value("flow-owner@example.com"))
                    .andExpect(jsonPath("$.role").value("VIEWER"));
            mvc.perform(as(reader, get(base + "/accounts"))).andExpect(status().isNotFound()); // not yet a member
            mvc.perform(as(reader, acceptRequest(token)))
                    .andExpect(status().isForbidden()); // CSRF
            mvc.perform(as(reader, acceptRequest(token)).with(csrf()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("VIEWER"));

            mvc.perform(as(reader, get("/api/v1/spaces")))
                    .andExpect(jsonPath("$[*].name", hasItem("Casa (flujo)")));
            mvc.perform(as(reader, get(base + "/accounts"))).andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].id").value(shared));
            mvc.perform(as(reader, post(base + "/accounts")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"name":"X","type":"CREDIT_CARD","institution":"SANTANDER","currency":"BRL"}"""))
                    .andExpect(status().isForbidden());
            mvc.perform(as(reader, get(base + "/members"))).andExpect(status().isForbidden());
            mvc.perform(as(reader, get(base + "/audit"))).andExpect(status().isForbidden());

            Cookie intruder = login("flow-intruder@example.com");
            mvc.perform(as(intruder, acceptRequest(token)).with(csrf()))
                    .andExpect(status().isGone());

            String audit = mvc.perform(as(owner, get(base + "/audit"))).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            List<String> actions = JsonPath.read(audit, "$[*].action");
            assertThat(actions).containsExactly("INVITATION_ACCEPTED", "INVITATION_CREATED");
        } finally {
            mvc.perform(as(owner, delete(base)).with(csrf())).andExpect(status().isNoContent());
        }
    }

    private long account(Cookie session, String base, String name) throws Exception {
        return id(mvc.perform(as(session, post(base + "/accounts")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"%s","type":"CREDIT_CARD","institution":"SANTANDER","currency":"BRL"}"""
                                .formatted(name)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private Cookie login(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/dev-login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("SESSION");
    }

    private static MockHttpServletRequestBuilder as(Cookie session, MockHttpServletRequestBuilder request) {
        return request.cookie(session);
    }

    private static long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }
}
