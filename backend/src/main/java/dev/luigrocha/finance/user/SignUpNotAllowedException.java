package dev.luigrocha.finance.user;

/** No {@link SignUpPolicy} lets this email create an account (security review #9). */
public class SignUpNotAllowedException extends RuntimeException {

    public SignUpNotAllowedException() {
        super("This instance only accepts invited or listed accounts");
    }
}
