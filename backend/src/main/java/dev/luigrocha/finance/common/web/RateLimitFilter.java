package dev.luigrocha.finance.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Per-client rate limits (ADR 0012): a strict one on the login endpoints (credential stuffing, OAuth flow abuse) and
 * on the invitation-token endpoints (link guessing, ADR 0013), and a general one on the API (scraping, runaway clients). Over the limit: {@code 429} problem+json with
 * {@code Retry-After}.
 *
 * <p>The client is {@link HttpServletRequest#getRemoteAddr()}. Behind the nginx proxy
 * {@link TrustedForwardedHeaderFilter} (ordered before this filter) already replaced it with the
 * {@code X-Forwarded-For} client address, which nginx sets to the address it saw (never a value sent by the client),
 * but only for requests that come from a trusted proxy ({@code app.trusted-proxies}); anyone else's forwarded headers
 * are dropped. Session cookies are not used as keys: an attacker can send a new random one on every request.
 *
 * <p>The bucket is chosen on the <em>decoded, normalized</em> path, the one Spring MVC routes on, so
 * {@code /%61pi/v1/auth/...} counts as {@code /api/v1/auth/...} (security review #6). URIs with an encoded
 * {@code /}, {@code \}, {@code .} or {@code %} are refused with 400 here (Spring Security's firewall refuses them too, but
 * runs after this filter).
 */
public class RateLimitFilter extends OncePerRequestFilter {

    /** Encoded slash, backslash, dot or percent: could make the decoded path differ from what the router sees. */
    private static final Pattern SUSPICIOUS_ENCODING = Pattern.compile("%(2f|5c|2e|25)");

    private static final UrlPathHelper PATHS = decodingPathHelper();

    private final RateLimiter auth;
    private final RateLimiter api;

    public RateLimitFilter(RateLimiter auth, RateLimiter api) {
        this.auth = auth;
        this.api = api;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String raw = request.getRequestURI();
        if (raw != null && SUSPICIOUS_ENCODING.matcher(raw.toLowerCase(Locale.ROOT)).find()) {
            response.sendError(HttpStatus.BAD_REQUEST.value());
            return;
        }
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

    /** Decoded ({@code %61} → {@code a}), without {@code ;params}, {@code //} collapsed, {@code .}/{@code ..} resolved. */
    static String path(HttpServletRequest request) {
        String path = StringUtils.cleanPath(PATHS.getPathWithinApplication(request));
        return path.startsWith("/") ? path : "/" + path;
    }

    private static UrlPathHelper decodingPathHelper() {
        UrlPathHelper helper = new UrlPathHelper();
        helper.setUrlDecode(true);
        helper.setRemoveSemicolonContent(true);
        return helper;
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
