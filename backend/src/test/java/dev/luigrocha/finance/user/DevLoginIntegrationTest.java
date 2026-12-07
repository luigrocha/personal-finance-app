package dev.luigrocha.finance.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Dev login end to end on H2: Flyway V8, the JDBC session and {@code CurrentUser} from the session. */
@SpringBootTest(properties = "app.security.mode=dev-login")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@RecordApplicationEvents
class DevLoginIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationEvents events;

    @Test
    void signUpThenUseTheSessionCookie() throws Exception {
        MvcResult login = mvc.perform(post("/api/v1/auth/dev-login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"frank@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("frank@example.com"))
                .andReturn();
        long id = ((Number) com.jayway.jsonpath.JsonPath.read(login.getResponse().getContentAsString(), "$.id"))
                .longValue();
        assertThat(id).isGreaterThanOrEqualTo(1000L); // V8 moved the identity past the seeded demo user
        assertThat(events.stream(UserSignedUp.class)).containsExactly(new UserSignedUp(id));

        Cookie session = login.getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();
        assertThat(session.isHttpOnly()).isTrue();

        mvc.perform(get("/api/v1/me").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value("frank@example.com"));
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void theDemoUserCanLogInByEmail() throws Exception {
        mvc.perform(post("/api/v1/auth/dev-login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"demo@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
        assertThat(events.stream(UserSignedUp.class)).isEmpty();
    }
}
