package dev.luigrocha.finance.common.error;

import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * A business quota was used up (429), e.g. the daily invitation caps (security review 2, N4). Same problem type as the
 * rate-limit filter's 429, with a {@code Retry-After} header and a machine-readable {@code reason}.
 */
public class TooManyRequestsException extends ErrorResponseException {

    public TooManyRequestsException(String detail, String reason, long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, problem(detail, reason), null);
        getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, retryAfterSeconds)));
    }

    private static ProblemDetail problem(String detail, String reason) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, detail);
        pd.setTitle("Too Many Requests");
        pd.setType(URI.create("https://personal-finance.luigrocha.dev/problems/too-many-requests"));
        pd.setProperty("reason", reason);
        return pd;
    }
}
