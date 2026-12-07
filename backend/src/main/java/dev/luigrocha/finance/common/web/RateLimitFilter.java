package dev.luigrocha.finance.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Per-client rate limits (ADR 0012): a strict one on the login endpoints (credential stuffing, OAuth flow abuse) and
 * on the invitation-token endpoints (link guessing, ADR 0013), and a general one on the API (scraping, runaway clients). Over the limit: {@code 429} problem+json with
 * {@code Retry-After}.
 *
 * <p>The client is {@link HttpServletRequest#getRemoteAddr()}. Behind the nginx proxy Spring's
 * {@code ForwardedHeaderFilter} ({@code server.forward-headers-strategy=framework}, ordered before this filter)
 * already replaced it with the {@code X-Forwarded-For} client address, which nginx sets to the address it saw
 * (never a value sent by the client). Session cookies are not used as keys: an attacker can send a new random one
 * on every request.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter auth;
    private final RateLimiter api;

    public RateLimitFilter(RateLimiter auth, RateLimiter api) {
        this.auth = auth;
        this.api = api;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RateLimiter limiter = limiterFor(path(request));
        if (limiter != null) {
            RateLimiter.Decision decision = limiter.tryAcquire(request.getRemoteAddr());
            if (!decision.allowed()) {
                reject(response, Math.max(1, (decision.retryAfter().toMillis() + 999) / 1000));
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private RateLimiter limiterFor(String path) {
        if (path.startsWith("/oauth2/authorization/") || path.startsWith("/login/oauth2/")
                || path.startsWith("/api/v1/auth/") || path.startsWith("/api/v1/invitations/")) {
            return auth;
        }
        return path.startsWith("/api/") ? api : null;
    }

    private static String path(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        return context.isEmpty() ? uri : uri.substring(context.length());
    }

    private static void reject(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"type":"https://personal-finance.luigrocha.dev/problems/too-many-requests","title":"Too Many Requests",\
                "status":429,"detail":"Rate limit exceeded, retry in %d s"}""".formatted(retryAfterSeconds));
    }
}
