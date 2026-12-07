package dev.luigrocha.finance.user;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Session login rules with {@code app.security.mode=dev-login} (same filter chain as {@code oauth}). */
@WebMvcTest({MeController.class, AuthController.class, DevLoginController.class})
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
@TestPropertySource(properties = "app.security.mode=dev-login")
class AuthSecurityTest {

    private static final MeResponse EVA = new MeResponse(1001L, "Eva Example", "eva@example.com", "Eva Example",
            null, CurrencyCode.BRL);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService users;

    @MockitoBean
    private UserProvisioning provisioning;

    /**
     * The real SPA flow: the token comes from the XSRF-TOKEN cookie and goes back in the X-XSRF-TOKEN header.
     * (spring-security-test's csrf() would swap the token repository of the cached filter chain.)
     */
    private RequestPostProcessor xsrf() throws Exception {
        Cookie cookie = mvc.perform(get("/api/v1/auth/providers")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request -> {
            request.setCookies(cookie);
            request.addHeader("X-XSRF-TOKEN", cookie.getValue());
            return request;
        };
    }

    @Test
    void apiWithoutSessionIs401JsonNotARedirect() throws Exception {
        mvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }

    @Test
    void providersArePublicAndHandOutTheCsrfCookie() throws Exception {
        mvc.perform(get("/api/v1/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.google").value(false))
                .andExpect(jsonPath("$.devLogin").value(true))
                .andExpect(jsonPath("$.demo").value(false))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false));
    }

    @Test
    void postWithoutCsrfTokenIs403() throws Exception {
        mvc.perform(post("/api/v1/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"eva@example.com\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(post("/api/v1/auth/logout").with(user("eva")))
                .andExpect(status().isForbidden());
    }

    @Test
    void csrfHeaderFromTheCookieIsAccepted() throws Exception {
        when(provisioning.provisionDevLogin("eva@example.com")).thenReturn(1001L);
        when(users.profile(1001L)).thenReturn(EVA);

        mvc.perform(post("/api/v1/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
                        .with(xsrf())
                        .content("{\"email\":\"eva@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("eva@example.com"));
    }

    @Test
    void devLoginStartsASessionThatAuthenticatesTheApi() throws Exception {
        when(provisioning.provisionDevLogin("eva@example.com")).thenReturn(1001L);
        when(users.profile(1001L)).thenReturn(EVA);
        when(users.me()).thenReturn(EVA);

        MvcResult login = mvc.perform(post("/api/v1/auth/dev-login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"eva@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1001))
                .andExpect(jsonPath("$.displayName").value("Eva Example"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(get("/api/v1/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("eva@example.com"));
    }

    @Test
    void devLoginValidatesTheEmail() throws Exception {
        mvc.perform(post("/api/v1/auth/dev-login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void logoutInvalidatesTheSessionAndDeletesTheCookie() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mvc.perform(post("/api/v1/auth/logout").with(xsrf()).with(user("eva")).session(session))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("SESSION", 0))
                .andExpect(header().string("Set-Cookie", containsString("SESSION=")));
        org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();

        mvc.perform(get("/api/v1/me").session(new MockHttpSession())).andExpect(status().isUnauthorized());
    }
}
