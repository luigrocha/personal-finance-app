package dev.luigrocha.finance.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.web.filter.ForwardedHeaderFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Honours {@code Forwarded} / {@code X-Forwarded-*} only from a trusted proxy (security review #5, ADR 0012).
 *
 * <p>A request whose remote address is one of {@code app.trusted-proxies} (by default loopback only; nginx's fixed address on the compose network in docker-compose.yml) goes
 * through Spring's {@link ForwardedHeaderFilter}: the client address comes from {@code X-Forwarded-For} (rate-limit
 * key) and the scheme, host and port from {@code X-Forwarded-Proto/Host} (the Google {@code redirect_uri}, ADR 0009).
 * From any other address the same headers are removed and ignored ({@code removeOnly}), so a client that reaches the
 * backend directly cannot choose its rate-limit key or its redirect URI.
 *
 * <p>Spring Boot's own {@code server.forward-headers-strategy} must stay {@code none}: {@code framework} would trust
 * every client, and {@code native} (Tomcat's {@code RemoteIpValve}) drops the port of {@code X-Forwarded-Host} and
 * needs an {@code X-Forwarded-Port} that nginx inside its container cannot know.
 */
public class TrustedForwardedHeaderFilter extends OncePerRequestFilter {

    private final List<String> trustedProxies;
    private final List<IpAddressMatcher> trusted;
    private final ForwardedHeaderFilter apply = new ForwardedHeaderFilter();
    private final ForwardedHeaderFilter remove = new ForwardedHeaderFilter();

    /** @param trustedProxies IP addresses or CIDR ranges ({@code 10.0.0.0/8}, {@code ::1}) */
    public TrustedForwardedHeaderFilter(List<String> trustedProxies) {
        this.trustedProxies = trustedProxies.stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
        this.trusted = this.trustedProxies.stream().map(IpAddressMatcher::new).toList();
        remove.setRemoveOnly(true);
    }

    /** The effective list (trimmed, blanks dropped), as logged at startup. */
    public List<String> trustedProxies() {
        return trustedProxies;
    }

    boolean isTrusted(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isEmpty()) {
            return false;
        }
        try {
            return trusted.stream().anyMatch(m -> m.matches(remoteAddr));
        } catch (IllegalArgumentException ex) {
            return false; // not an IP address (e.g. a Unix socket peer)
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        (isTrusted(request.getRemoteAddr()) ? apply : remove).doFilter(request, response, chain);
    }

    // Like ForwardedHeaderFilter itself: also on error and async dispatches, so they see the same request.
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }
}
