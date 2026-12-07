package dev.luigrocha.finance.user;

/**
 * Decides whether a login that has no app user yet may create one (security review #9).
 *
 * <p>{@link UserProvisioning} asks every {@code SignUpPolicy} bean and lets the sign-up through when <em>any</em> of
 * them allows it. Existing users, and the owner taking over the demo data ({@code app.bootstrap.owner-email}), are
 * never asked. The built-in {@link AllowListSignUpPolicy} reads {@code app.security.allowed-emails} (empty = anyone).
 * Another module can add a policy, e.g. "this email has a pending invitation", without this module knowing it.
 *
 * <p>Refused Google logins end on {@code /login?error=not-allowed}; a refused dev login is 403.
 */
public interface SignUpPolicy {

    /**
     * @param email the login's email, already lower-case-insensitive compared by implementations; {@code null} when
     *              the provider gave none
     * @param verified whether the identity provider verified the email (Google's {@code email_verified})
     */
    boolean isAllowed(String email, boolean verified);
}
