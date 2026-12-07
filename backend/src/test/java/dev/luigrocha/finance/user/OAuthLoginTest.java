package dev.luigrocha.finance.user;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** {@code app.security.mode=oauth} with a fake Google client (no network: only the redirect is checked). */
@WebMvcTest({MeController.class, AuthController.class})
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
@TestPropertySource(properties = {
    "app.security.mode=oauth",
    "app.security.google.client-id=test-client-id",
    "app.security.google.client-secret=test-client-secret",
    "app.frontend-url=http://localhost:4200"
})
class OAuthLoginTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService users;

    @Test
    void providersOfferGoogleOnly() throws Exception {
        mvc.perform(get("/api/v1/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.google").value(true))
                .andExpect(jsonPath("$.devLogin").value(false))
                .andExpect(jsonPath("$.demo").value(false));
    }

    @Test
    void loginStartsTheGoogleAuthorizationCodeFlow() throws Exception {
        mvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("https://accounts.google.com/o/oauth2/v2/auth")));
    }

    @Test
    void apiStays401AndDevLoginDoesNotExist() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"eva@example.com\"}"))
                .andExpect(status().isForbidden()); // no CSRF token, and the endpoint is not even registered
    }
}
