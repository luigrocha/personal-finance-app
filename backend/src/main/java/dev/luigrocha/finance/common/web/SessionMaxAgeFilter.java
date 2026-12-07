package dev.luigrocha.finance.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Absolute session lifetime (ADR 0012). Spring Session only expires a session after a period of inactivity, so a
 * stolen cookie that keeps being used would live forever; this filter invalidates (server side, in
 * {@code SPRING_SESSION}) any session older than {@code app.security.session.max-age} before Spring Security reads
 * it, and the request goes on unauthenticated (401 on the API, the SPA shows the login page).
 */
public class SessionMaxAgeFilter extends OncePerRequestFilter {

    private final Duration maxAge;
    private final Clock clock;

    public SessionMaxAgeFilter(Duration maxAge, Clock clock) {
        this.maxAge = maxAge;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null && expired(session)) {
            try {
                session.invalidate();
            } catch (IllegalStateException alreadyInvalidated) {
                // another request got there first
            }
        }
        chain.doFilter(request, response);
    }

    private boolean expired(HttpSession session) {
        try {
            return clock.millis() - session.getCreationTime() > maxAge.toMillis();
        } catch (IllegalStateException invalidated) {
            return false;
        }
    }
}
