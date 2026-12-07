package dev.luigrocha.finance.common.config;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/** RFC 7807 bodies for the security layer: the SPA gets JSON, never a redirect to a login page. */
final class ProblemResponses {

    private ProblemResponses() {
    }

    static AuthenticationEntryPoint unauthorized() {
        return (request, response, ex) -> write(response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized",
                "Authentication required", "unauthorized");
    }

    static AccessDeniedHandler forbidden() {
        return (request, response, ex) -> write(response, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                "Access denied (missing or invalid CSRF token?)", "forbidden");
    }

    private static void write(HttpServletResponse response, int status, String title, String detail, String type)
            throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"type":"https://personal-finance.luigrocha.dev/problems/%s","title":"%s","status":%d,"detail":"%s"}"""
                .formatted(type, title, status, detail));
    }
}
