package dev.luigrocha.finance.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Security review #13: started without any profile (a hand-run jar) the app is the production-like base: login
 * required, no Swagger, no H2 console, CORS limited to the frontend URL. (The Google client is a dummy: without one
 * startup fails, which {@link SecurityModeCheckTest} covers.)
 */
@SpringBootTest(properties = {
    "GOOGLE_CLIENT_ID=dummy-client", "GOOGLE_CLIENT_SECRET=dummy-secret",
    "APP_FRONTEND_URL=https://finance.example", "app.rate-limit.enabled=false"
})
@AutoConfigureMockMvc
class DefaultProfileIsSafeTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Environment env;

    @Autowired
    private AppProperties props;

    @Test
    void noProfileMeansLoginRequiredAndNoDeveloperTools() throws Exception {
        assertThat(env.getActiveProfiles()).isEmpty();
        assertThat(props.security().mode()).isEqualTo(SecurityMode.OAUTH);
        assertThat(props.cors().allowedOrigins()).containsExactly("https://finance.example");
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mvc.perform(get("/h2-console")).andExpect(status().is4xxClientError());
    }
}
