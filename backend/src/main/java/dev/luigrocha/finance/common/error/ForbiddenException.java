package dev.luigrocha.finance.common.error;

import java.net.URI;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * The caller can see the resource but may not perform this action (403). Rendered as problem+json by the
 * framework's {@code ErrorResponseException} handling. Never use it to hide existence: that is a 404.
 */
public class ForbiddenException extends ErrorResponseException {

    public ForbiddenException(String detail) {
        super(HttpStatus.FORBIDDEN, problem(detail), null);
    }

    /** With extra problem properties (e.g. a machine readable {@code reason}) for the SPA. */
    public ForbiddenException(String detail, Map<String, Object> properties) {
        super(HttpStatus.FORBIDDEN, withProperties(problem(detail), properties), null);
    }

    private static ProblemDetail withProperties(ProblemDetail pd, Map<String, Object> properties) {
        properties.forEach(pd::setProperty);
        return pd;
    }

    private static ProblemDetail problem(String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, detail);
        pd.setTitle("Forbidden");
        pd.setType(URI.create("https://personal-finance.luigrocha.dev/problems/forbidden"));
        return pd;
    }
}
