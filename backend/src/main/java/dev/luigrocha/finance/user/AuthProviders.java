package dev.luigrocha.finance.user;

/**
 * Login methods the server offers.
 *
 * @param google   "Continuar con Google" ({@code GET /oauth2/authorization/google})
 * @param devLogin {@code POST /api/v1/auth/dev-login} (local development only)
 * @param demo     no real login: every request is the demo user ({@code permit-all})
 */
public record AuthProviders(boolean google, boolean devLogin, boolean demo) {
}
