package dev.luigrocha.finance.common.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * The filter in the real filter chain, behind {@link TrustedForwardedHeaderFilter}: the client is the
 * {@code X-Forwarded-For} / {@code Forwarded} address only when the request comes from a trusted proxy (MockMvc's
 * default remote address, 127.0.0.1, is one); anyone else is keyed by their own address (security review #5).
 */
@SpringBootTest(properties = {
    "app.rate-limit.enabled=true",
    "app.rate-limit.auth.requests=2",
    "app.rate-limit.api.requests=1000",
    "app.trusted-proxies=127.0.0.1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext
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

    @Test
    void forwardedHeadersFromTheTrustedProxyChooseTheKey() throws Exception {
        for (int i = 0; i < 4; i++) {
            mvc.perform(get("/api/v1/auth/providers").header("Forwarded", "for=198.51.100." + (10 + i)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void spoofedForwardedHeadersFromAnUntrustedClientAreIgnored() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(fromUntrusted(get("/api/v1/auth/providers"), i)).andExpect(status().isOk());
        }
        mvc.perform(fromUntrusted(get("/api/v1/auth/providers"), 2)).andExpect(status().isTooManyRequests());
    }

    @Test
    void percentEncodedPathsHitTheStrictBucket() throws Exception {
        String ip = "203.0.113.50";
        mvc.perform(get("/api/v1/auth/providers").header("X-Forwarded-For", ip)).andExpect(status().isOk());
        mvc.perform(get(URI.create("/%61pi/v1/auth/providers")).header("X-Forwarded-For", ip))
                .andExpect(status().isOk());
        mvc.perform(get(URI.create("/%61pi/v1/%61uth/providers")).header("X-Forwarded-For", ip))
                .andExpect(status().isTooManyRequests());
        mvc.perform(get(URI.create("/api/v1%2fauth/providers")).header("X-Forwarded-For", "203.0.113.51"))
                .andExpect(status().isBadRequest());
    }

    /** Direct client 192.0.2.99 rotating every forwarded header it can think of. */
    private static MockHttpServletRequestBuilder fromUntrusted(MockHttpServletRequestBuilder request, int i) {
        RequestPostProcessor remote = r -> {
            r.setRemoteAddr("192.0.2.99");
            return r;
        };
        return request.with(remote)
                .header("Forwarded", "for=10.1.0." + i)
                .header("X-Forwarded-For", "9.9.9." + i)
                .header("X-Real-IP", "8.8.8." + i);
    }
}
