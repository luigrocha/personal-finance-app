package dev.luigrocha.finance.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.authentication.AbstractAuthenticationProcessingFilter;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Session security with the real Spring Session JDBC store (ADR 0012): a new session id on every login (fixation),
 * logout deletes the session server side, and sessions die after {@code app.security.session.max-age} however active.
 */
@SpringBootTest(properties = {
    "app.security.mode=dev-login",
    "app.security.session.max-age=2s",
    "app.security.google.client-id=test-client-id",
    "app.security.google.client-secret=test-client-secret"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SessionLifecycleIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationContext context;

    @Test
    void loginIssuesANewSessionIdAndTheOldOneStopsWorking() throws Exception {
        Cookie first = login("fixation@example.com", null);
        mvc.perform(get("/api/v1/me").cookie(first)).andExpect(status().isOk());

        // Log in again presenting the existing cookie (as an attacker-planted session would be): new id.
        Cookie second = login("fixation@example.com", first);
        assertThat(second.getValue()).isNotEqualTo(first.getValue());
        mvc.perform(get("/api/v1/me").cookie(first)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").cookie(second)).andExpect(status().isOk());
    }

    @Test
    void googleLoginAlsoChangesTheSessionId() {
        // The OIDC callback is processed by OAuth2LoginAuthenticationFilter; its session strategy must rotate the id.
        FilterChainProxy proxy = context.getBean(FilterChainProxy.class);
        AbstractAuthenticationProcessingFilter oauth = proxy.getFilterChains().stream()
                .flatMap(chain -> chain.getFilters().stream())
                .filter(f -> f.getClass().getSimpleName().equals("OAuth2LoginAuthenticationFilter"))
                .map(AbstractAuthenticationProcessingFilter.class::cast)
                .findFirst().orElseThrow();
        SessionAuthenticationStrategy strategy =
                (SessionAuthenticationStrategy) ReflectionTestUtils.getField(oauth, "sessionStrategy");
        assertThat(flatten(strategy)).hasAtLeastOneElementOfType(ChangeSessionIdAuthenticationStrategy.class);
    }

    @Test
    void logoutDeletesTheSessionServerSide() throws Exception {
        Cookie session = login("logout@example.com", null);
        mvc.perform(post("/api/v1/auth/logout").with(csrf()).cookie(session)).andExpect(status().isNoContent());
        // Replaying the old cookie (e.g. stolen before logout) no longer authenticates.
        mvc.perform(get("/api/v1/me").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void sessionsExpireAfterTheAbsoluteMaxAgeEvenWhenActive() throws Exception {
        Cookie session = login("maxage@example.com", null);
        mvc.perform(get("/api/v1/me").cookie(session)).andExpect(status().isOk());
        Thread.sleep(2_200);
        mvc.perform(get("/api/v1/me").cookie(session)).andExpect(status().isUnauthorized());
    }

    private Cookie login(String email, Cookie existing) throws Exception {
        var request = post("/api/v1/auth/dev-login").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}");
        if (existing != null) {
            request.cookie(existing);
        }
        MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        Cookie cookie = result.getResponse().getCookie("SESSION");
        assertThat(cookie).isNotNull();
        return cookie;
    }

    @SuppressWarnings("unchecked")
    private static List<SessionAuthenticationStrategy> flatten(SessionAuthenticationStrategy strategy) {
        if (strategy instanceof CompositeSessionAuthenticationStrategy composite) {
            return ((List<SessionAuthenticationStrategy>) ReflectionTestUtils.getField(composite,
                    "delegateStrategies")).stream().flatMap(s -> flatten(s).stream()).toList();
        }
        return List.of(strategy);
    }
}
