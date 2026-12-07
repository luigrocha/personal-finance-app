package dev.luigrocha.finance.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Security review #12: without login ({@code permit-all}, the test profile) the API only answers requests addressed to
 * the local machine, so a DNS-rebinding page (Host: its own domain) is refused.
 */
@SpringBootTest(properties = "app.security.allowed-hosts=finance.home.example")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LocalHostOnlyIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void localHostsAndListedHostsAreAnsweredOthersAre403() throws Exception {
        for (String host : List.of("localhost", "localhost:8081", "127.0.0.1:8080", "[::1]:8080",
                "finance.home.example", "FINANCE.home.example:8443")) {
            mvc.perform(get("/api/v1/me").header("Host", host)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/me").header("Host", "rebind.attacker.example:8080")
                        .header("X-Forwarded-Host", "localhost"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/api/v1/me").header("Host", "localhost.attacker.example")).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/health").header("Host", "172.18.0.4:8080")).andExpect(status().isOk());
    }

    @Test
    void hostParsing() {
        LocalHostOnlyFilter filter = new LocalHostOnlyFilter(List.of("nas.local:8443"));
        assertThat(filter.isAllowed("nas.local:8443")).isTrue();
        assertThat(filter.isAllowed("nas.local")).isFalse(); // the entry names a port
        assertThat(filter.isAllowed("[::1]")).isTrue();
        assertThat(filter.isAllowed("::1")).isFalse();
        assertThat(filter.isAllowed("")).isFalse();
        assertThat(filter.isAllowed(null)).isFalse();
    }
}
