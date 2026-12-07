package dev.luigrocha.finance.user;

/**
 * Who just logged in, as told by the identity provider.
 *
 * @param subject       stable provider account id (Google {@code sub}); null for dev-login
 * @param email         email address
 * @param emailVerified whether the provider verified the email (required to link the owner by email)
 * @param displayName   full name, may be null
 * @param avatarUrl     picture URL, may be null
 */
public record LoginIdentity(String subject, String email, boolean emailVerified, String displayName,
                            String avatarUrl) {
}
