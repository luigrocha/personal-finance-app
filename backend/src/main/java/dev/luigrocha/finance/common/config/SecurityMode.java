package dev.luigrocha.finance.common.config;

/** How the API authenticates requests ({@code app.security.mode}); see ADR 0009. */
public enum SecurityMode {
    /** Every request is allowed and acts as the demo user. Tests and the single-user local setup. */
    PERMIT_ALL,
    /** Login with Google (OIDC) done by the backend; session cookie + CSRF. The production mode. */
    OAUTH,
    /** Like {@link #OAUTH} plus {@code POST /api/v1/auth/dev-login {email}}: local development and E2E only. */
    DEV_LOGIN
}
