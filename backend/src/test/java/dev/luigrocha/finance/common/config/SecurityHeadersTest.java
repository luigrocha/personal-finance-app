package dev.luigrocha.finance.common.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.user.AuthController;
import dev.luigrocha.finance.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Security headers of the API (ADR 0012), in the session mode (the one exposed to the internet). */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
@TestPropertySource(properties = "app.security.mode=dev-login")
class SecurityHeadersTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService users;

    @Test
    void apiResponsesCarryTheHardeningHeaders() throws Exception {
        mvc.perform(get("/api/v1/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()"))
                .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
    }

    @Test
    void errorsAlsoCarryThem() throws Exception {
        mvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void hstsOnlyOverHttps() throws Exception {
        mvc.perform(get("/api/v1/auth/providers"))
                .andExpect(header().doesNotExist("Strict-Transport-Security"));
        mvc.perform(get("/api/v1/auth/providers").secure(true))
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains"));
    }

    @Test
    void htmlPagesOutsideTheApiGetNoApiCsp() throws Exception {
        // Swagger UI / H2 console are HTML with scripts: the JSON-only CSP would break them.
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(header().doesNotExist("Content-Security-Policy"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }
}
