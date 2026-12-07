package dev.luigrocha.finance.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    private final MutableClock clock = new MutableClock();
    private final RateLimitFilter filter = new RateLimitFilter(
            new RateLimiter(2, Duration.ofMinutes(1), 100, clock),
            new RateLimiter(5, Duration.ofMinutes(1), 100, clock));

    @Test
    void loginEndpointsShareTheStrictLimit() throws Exception {
        assertThat(call("/oauth2/authorization/google", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(call("/api/v1/auth/dev-login", "10.0.0.1").getStatus()).isEqualTo(200);

        MockHttpServletResponse refused = call("/login/oauth2/code/google", "10.0.0.1");
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("30");
        assertThat(refused.getContentType()).isEqualTo("application/problem+json");
        assertThat(refused.getContentAsString()).contains("\"status\":429").contains("too-many-requests");

        // the general API budget is separate
        assertThat(call("/api/v1/me", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void invitationLinksUseTheStrictLimit() throws Exception {
        assertThat(call("/api/v1/invitations/abc", "10.0.0.5").getStatus()).isEqualTo(200);
        assertThat(call("/api/v1/invitations/abc/accept", "10.0.0.5").getStatus()).isEqualTo(200);
        assertThat(call("/api/v1/invitations/def", "10.0.0.5").getStatus()).isEqualTo(429);
        // managing invitations inside a space is ordinary API traffic
        assertThat(call("/api/v1/spaces/1/invitations", "10.0.0.5").getStatus()).isEqualTo(200);
    }

    @Test
    void apiHasTheGeneralLimitPerClient() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(call("/api/v1/spaces/1/accounts", "10.0.0.2").getStatus()).isEqualTo(200);
        }
        assertThat(call("/api/v1/spaces/1/accounts", "10.0.0.2").getStatus()).isEqualTo(429);
        assertThat(call("/api/v1/spaces/1/accounts", "10.0.0.3").getStatus()).isEqualTo(200);

        clock.advance(Duration.ofSeconds(12)); // 5 per minute: one token every 12 s
        assertThat(call("/api/v1/spaces/1/accounts", "10.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void otherPathsAreNotLimited() throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(call("/actuator/health", "10.0.0.4").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void theStrictBucketIsChosenOnTheDecodedNormalizedPath() throws Exception {
        assertThat(call("/%61pi/v1/auth/providers", "10.0.0.5").getStatus()).isEqualTo(200);
        assertThat(call("/api/v1/x/../auth/providers", "10.0.0.5").getStatus()).isEqualTo(200);
        assertThat(call("/api/v1/auth;jsessionid=1/providers", "10.0.0.5").getStatus()).isEqualTo(429);
    }

    @Test
    void encodedSlashesDotsAndPercentsAreRefused() throws Exception {
        for (String path : new String[] {"/api/v1%2Fauth/x", "/api/v1/%2e%2e/x", "/api%5cv1", "/api/%2561"}) {
            assertThat(call(path, "10.0.0.6").getStatus()).as(path).isEqualTo(400);
        }
    }

    private MockHttpServletResponse call(String path, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
