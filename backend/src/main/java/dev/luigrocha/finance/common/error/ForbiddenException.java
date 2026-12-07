package dev.luigrocha.finance.common.error;

import java.net.URI;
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

    private static ProblemDetail problem(String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, detail);
        pd.setTitle("Forbidden");
        pd.setType(URI.create("https://personal-finance.luigrocha.dev/problems/forbidden"));
        return pd;
    }
}
