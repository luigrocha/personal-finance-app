package dev.luigrocha.finance.common.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

/**
 * CSRF for a single-page app, as in the Spring Security reference ("Integrating with JavaScript / SPA").
 *
 * <p>The SPA reads the raw token from the {@code XSRF-TOKEN} cookie and echoes it in the {@code X-XSRF-TOKEN}
 * header, so a header value is resolved as-is; a token rendered in a response body (or sent as a form
 * parameter) keeps the BREACH protection of the XOR-encoded handler.
 */
final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {

    private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
    private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
        // BREACH protection for tokens rendered in a body; also makes the token available as a request attribute.
        xor.handle(request, response, csrfToken);
        // Load the deferred token so the XSRF-TOKEN cookie is written on every response.
        csrfToken.get();
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
        String header = request.getHeader(csrfToken.getHeaderName());
        return (StringUtils.hasText(header) ? plain : xor).resolveCsrfTokenValue(request, csrfToken);
    }
}
