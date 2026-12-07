package dev.luigrocha.finance.common.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * {@code permit-all} mode has no login, so it must only answer the local machine: a request whose {@code Host} header
 * is not {@code localhost}, {@code 127.0.0.1} or {@code [::1]} (or one of {@code app.security.allowed-hosts}) gets
 * 403. This stops DNS rebinding, where a malicious page points its own domain at 127.0.0.1 and reads the API with
 * same-origin requests (security review #12): the browser still sends the attacker's host name.
 *
 * <p>The raw {@code Host} header is checked, never {@code X-Forwarded-Host} (a page can set that one itself). nginx
 * forwards {@code Host $host}, so the local Docker setup sends {@code localhost}. The port is ignored unless an
 * allowed-hosts entry names one. Health checks are always answered (orchestrators probe the container address).
 */
public class LocalHostOnlyFilter extends OncePerRequestFilter {

    private static final Set<String> LOCAL = Set.of("localhost", "127.0.0.1", "[::1]");

    private final Set<String> allowed;

    public LocalHostOnlyFilter(List<String> allowedHosts) {
        this.allowed = Stream.concat(LOCAL.stream(), allowedHosts.stream())
                .map(h -> h.trim().toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    boolean isAllowed(String hostHeader) {
        if (hostHeader == null || hostHeader.isBlank()) {
            return false;
        }
        String host = hostHeader.trim().toLowerCase(Locale.ROOT);
        return allowed.contains(host) || allowed.contains(withoutPort(host));
    }

    private static String withoutPort(String host) {
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            return end < 0 ? host : host.substring(0, end + 1);
        }
        int colon = host.indexOf(':');
        return colon < 0 || host.indexOf(':', colon + 1) >= 0 ? host : host.substring(0, colon);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path != null && path.startsWith(request.getContextPath() + "/actuator/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Browsers always send Host; without one (HTTP/1.0, mock requests) the server name is what Tomcat resolved.
        String host = request.getHeader(HttpHeaders.HOST);
        if (isAllowed(host != null ? host : request.getServerName())) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"type":"https://personal-finance.luigrocha.dev/problems/forbidden","title":"Forbidden","status":403,\
                "detail":"This instance runs without login (permit-all) and only answers localhost; add the host to \
                app.security.allowed-hosts (APP_SECURITY_ALLOWED_HOSTS) if it is yours"}""");
    }
}
