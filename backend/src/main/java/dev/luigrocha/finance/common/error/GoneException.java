package dev.luigrocha.finance.common.error;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * The resource existed but is no longer usable (410), e.g. an expired or already used invitation. Carries a machine
 * readable {@code reason} property so the SPA can show the right message. Rendered as problem+json by the
 * framework's {@code ErrorResponseException} handling.
 */
public class GoneException extends ErrorResponseException {

    public GoneException(String detail, String reason) {
        super(HttpStatus.GONE, problem(detail, reason), null);
    }

    private static ProblemDetail problem(String detail, String reason) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.GONE, detail);
        pd.setTitle("Gone");
        pd.setType(URI.create("https://personal-finance.luigrocha.dev/problems/gone"));
        pd.setProperty("reason", reason);
        return pd;
    }
}
