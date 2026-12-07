package dev.luigrocha.finance.common.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The filter in the real filter chain, behind Spring's {@code ForwardedHeaderFilter}: the client is the
 * {@code X-Forwarded-For} address set by the proxy.
 */
@SpringBootTest(properties = {
    "app.rate-limit.enabled=true",
    "app.rate-limit.auth.requests=2",
    "app.rate-limit.api.requests=1000",
    "server.forward-headers-strategy=framework"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RateLimitIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void tooManyLoginCallsFromOneClientAre429ProblemJson() throws Exception {
        mvc.perform(get("/api/v1/auth/providers").header("X-Forwarded-For", "203.0.113.7"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/providers").header("X-Forwarded-For", "203.0.113.7"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/providers").header("X-Forwarded-For", "203.0.113.7"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429));

        // another client (as resolved from the forwarded header) is not affected
        mvc.perform(get("/api/v1/auth/providers").header("X-Forwarded-For", "203.0.113.8"))
                .andExpect(status().isOk());
    }
}
