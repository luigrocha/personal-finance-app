# 9. Login with Google done by the backend (BFF), session cookie

Date: 2026-12-06

## Status

Accepted

## Context

The app ran as a single demo user (`CurrentUser` returned `app.demo-user-id`). To use it for real, and
later share it with more people, it needs a login. The data is personal finance: the login must be hard
to get wrong, and an XSS bug in the SPA must not be enough to steal a long-lived credential.

Two common designs for an Angular SPA + Spring API:

1. **SPA tokens**: the SPA runs the OIDC flow (PKCE) itself, keeps the access/ID token in memory or
   `localStorage`, and sends `Authorization: Bearer …`; the API is a resource server.
2. **Backend for frontend (BFF)**: the backend is the OAuth client. It runs the authorization code flow
   with Google, validates the ID token, and gives the browser only a session cookie.

## Decision

- **BFF with Spring Security `oauth2Login()`**, Google as the only OIDC provider (client id/secret from
  `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET`, never in the repository). Google's tokens are only used to
  read the identity; they are not stored (`NoTokenStorage`).
- **Session in an `HttpOnly`, `Secure`, `SameSite=Lax` cookie** (`SESSION`), stored in PostgreSQL with
  **Spring Session JDBC** (tables created by Flyway V8). Timeout after 30 days of inactivity
  (`SESSION_TIMEOUT`). No token ever reaches JavaScript.
- **CSRF on**: `CookieCsrfTokenRepository.withHttpOnlyFalse()` + the SPA request handler from the Spring
  Security reference; Angular echoes `XSRF-TOKEN` as `X-XSRF-TOKEN`.
- **Same origin in deployment**: nginx serves the SPA and proxies `/api`, `/oauth2` and `/login/oauth2`, so
  the cookie is first-party and no CORS is needed. In development (`ng serve` on :4200, API on :8080) both
  are `localhost` (same site), and the SPA sends credentials explicitly.
- **The API never redirects**: unauthenticated `/api/**` calls get `401 application/problem+json`; the SPA
  sends the user to `/login`. Logout is `POST /api/v1/auth/logout` → `204` (session invalidated, cookie
  deleted).
- **Users**: an app user is linked to the Google `sub`. On the first login, a verified email equal to
  `app.bootstrap.owner-email` takes over the existing user `app.demo-user-id`, so the owner keeps his data;
  any other new account creates a user and publishes `UserSignedUp(userId)`.
- **`app.security.mode`**: `oauth` (production), `permit-all` (no login, everything is the demo user: tests and
  the private local setup) and `dev-login` (`POST /api/v1/auth/dev-login {email}`, for local development and
  E2E against the real backend). Startup fails for `dev-login` with the `prod` profile or
  `app.environment=prod`, and for `oauth` without a Google client.

## Why not SPA tokens

- A token readable by JavaScript is exfiltrated by any XSS (or a compromised npm dependency); an
  `HttpOnly` cookie cannot be read, and the session can be revoked server-side (logout deletes the row).
- Refresh tokens in the browser need rotation and storage rules; the server session just slides.
- Google does not issue refresh tokens to browser clients without extra consent handling, and the client
  secret could not be kept in a SPA anyway.
- The BFF keeps the SPA simple: no OIDC library, no token renewal, no `Authorization` header plumbing.
  The cost is CSRF protection (handled by Spring Security) and a stateful backend (sessions in the
  existing database, so the API can still run as several instances).

## Consequences

- The demo build on GitHub Pages has no backend and therefore no real login: its mock backend answers
  `/me` with the demo user and `/auth/providers` with `{ demo: true }`.
- Every state-changing request needs the CSRF header; the Angular HTTP client adds it.
- A Google OAuth client must be created per environment, with the redirect URI
  `<origin>/login/oauth2/code/google` (see the README). Behind nginx the backend builds that URI from
  `X-Forwarded-Host/Proto`, honoured only from the proxies listed in `app.trusted-proxies`
  (`TrustedForwardedHeaderFilter`, ADR 0012); the backend port is still best kept off untrusted networks.
