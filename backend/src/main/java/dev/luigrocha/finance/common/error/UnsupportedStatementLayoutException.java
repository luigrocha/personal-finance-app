package dev.luigrocha.finance.common.error;

/** Raised when an uploaded PDF does not match the layout expected for the selected institution. */
public class UnsupportedStatementLayoutException extends RuntimeException {

    public UnsupportedStatementLayoutException(String message) {
        super(message);
    }
}
