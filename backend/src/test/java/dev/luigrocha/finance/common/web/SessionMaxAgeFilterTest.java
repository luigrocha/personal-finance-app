package dev.luigrocha.finance.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

class SessionMaxAgeFilterTest {

    private static final Duration MAX_AGE = Duration.ofDays(30);

    @Test
    void keepsASessionYoungerThanTheMaxAge() throws Exception {
        MockHttpSession session = new MockHttpSession();
        run(session, session.getCreationTime() + MAX_AGE.toMillis());
        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void invalidatesAnOlderSessionAndLetsTheRequestGoOn() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MockFilterChain chain = run(session, session.getCreationTime() + MAX_AGE.toMillis() + 1);
        assertThat(session.isInvalid()).isTrue();
        assertThat(chain.getRequest()).isNotNull(); // continues, unauthenticated
    }

    @Test
    void noSessionNothingToDo() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        new SessionMaxAgeFilter(MAX_AGE, Clock.systemUTC())
                .doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);
        assertThat(chain.getRequest()).isNotNull();
    }

    private static MockFilterChain run(MockHttpSession session, long nowMillis) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/me");
        request.setSession(session);
        MockFilterChain chain = new MockFilterChain();
        Clock clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), ZoneOffset.UTC);
        new SessionMaxAgeFilter(MAX_AGE, clock).doFilter(request, new MockHttpServletResponse(), chain);
        return chain;
    }
}
