# 12. Security hardening: headers, CSP, rate limits, Row-Level Security, sessions, backups

Date: 2026-12-07

## Status

Accepted (hardening of the multi-user plan; builds on ADR 0009 login and ADR 0010 spaces)

## Context

With Google login (0009) and shared spaces (0010) the app holds several people's financial data behind
a public URL. Access control lives in the application (session, CSRF, space membership, ArchUnit rules
that every query names its space). This ADR adds layers that limit the damage of a bug or an attack in
that application code, and the operational basics (backups) that a self-hosted finance app needs.

## Decision

### HTTP security headers

| Header | Where | Protects against |
|---|---|---|
| `Strict-Transport-Security: max-age=31536000; includeSubDomains` | backend (only on secure requests, i.e. HTTPS or `X-Forwarded-Proto: https`) and nginx (only when the request came over HTTPS) | SSL stripping / downgrade to http on later visits |
| `X-Content-Type-Options: nosniff` | both | browsers executing a JSON or uploaded file as script/style |
| `Referrer-Policy: strict-origin-when-cross-origin` | both | leaking paths (space ids, filters) to other sites |
| `Permissions-Policy: camera=(), microphone=(), geolocation=(), payment=()` | both | a compromised script using powerful browser features |
| `Cross-Origin-Opener-Policy: same-origin` | both | cross-window attacks through `window.opener` (tabnabbing, XS-Leaks) |
| `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'` | backend, `/api/**` only | an API response rendered as a document loading anything; framing |
| `X-Frame-Options` | backend `SAMEORIGIN` (H2 console in dev uses frames), nginx `DENY` | clickjacking (older browsers) |
| Content-Security-Policy (below) | nginx, every file of the SPA | XSS: injected scripts, exfiltration, framing, form hijacking |

Backend: `common.config.SecurityHeaders` (one method applied by `SecurityConfig`). Swagger UI and the H2
console are HTML pages, so the JSON-only CSP is limited to `/api/**`. nginx: `frontend/security-headers.inc`,
included in every location that serves files (an `add_header` inside a location drops all server-level
ones); proxied API responses keep the backend's headers.

### Content-Security-Policy of the SPA

```
default-src 'self';
script-src 'self' 'sha256-<Angular's critical-CSS loader>';
style-src 'self' 'unsafe-inline' https://fonts.googleapis.com;
font-src 'self' https://fonts.gstatic.com;
img-src 'self' data: https://lh3.googleusercontent.com;
connect-src 'self' https://fonts.googleapis.com https://fonts.gstatic.com https://lh3.googleusercontent.com;
manifest-src 'self'; worker-src 'self';
frame-ancestors 'none'; base-uri 'self'; form-action 'self' https://accounts.google.com; object-src 'none';
upgrade-insecure-requests   (only when served over HTTPS)
```

- **No inline scripts except one hash.** The build's critical-CSS inliner writes a one-line script into
  `index.html` that switches the full stylesheet from `media="print"` to `all`. Blocking it would leave the
  app unstyled, so its SHA-256 is allowed. It is Angular's code, identical between builds.
- **`style-src 'unsafe-inline'` is required**: Angular adds component styles as `<style>` elements at
  runtime and the build inlines critical CSS and the Material Symbols `@font-face`. Nonces would need
  server-side templating of `index.html` (`ngCspNonce`), and a hash in `style-src` would disable
  `'unsafe-inline'`. Inline styles cannot run code; the script policy is what stops XSS.
- **`connect-src` lists the font and avatar hosts** because the Angular service worker intercepts every
  request and re-fetches it with `fetch()`, which the worker's CSP checks as `connect-src`.
- **`upgrade-insecure-requests` and HSTS only over HTTPS**, so plain-http setups (`http://localhost:8081`,
  a LAN address) keep working.
- **Verified automatically**: `npm run check:csp` (CI, frontend job) reads the policy from
  `security-headers.inc`, fails if an inline script of the production `index.html` has no matching hash,
  serves the build with the same headers, opens several routes in headless Chromium, lets the service
  worker take over and probes what it fetches, and fails on any violation. It was checked to catch a
  missing hash, a missing `'unsafe-inline'` and a too-narrow `connect-src` for the worker.
- **The GitHub Pages demo has no CSP**: Pages cannot set headers, and a `<meta>` CSP cannot express
  `frame-ancestors`. The demo has no backend and no real data.

### Rate limiting

`common.web.RateLimitFilter`: in-memory GCRA token buckets keyed by client IP, 20 requests/min on
`/oauth2/authorization/**`, `/login/oauth2/**`, `/api/v1/auth/**` and 300/min on the rest of `/api/**`;
`429` problem+json with `Retry-After`. It runs right after `common.web.TrustedForwardedHeaderFilter` (so the IP
is the client's, from `X-Forwarded-For`) and before Spring Security (a refused request costs no session
lookup). The bucket is chosen on the decoded, normalized path (`/%61pi/v1/auth/…` is `/api/v1/auth/…`), and URIs
with an encoded `/`, `\`, `.` or `%` are refused with 400 before any routing (security review #6). At most
`app.rate-limit.max-keys` (10 000) clients are tracked, least recently seen dropped first.
Properties `app.rate-limit.*`; off in the test profile.

- **Keyed by IP, not by session**: a session cookie is attacker-chosen before login, so a new random
  cookie per request would get a fresh bucket each time. Users behind one NAT share a budget; 300/min is
  generous for one household.
- **Forwarded headers are honoured only from trusted proxies** (security review #5).
  `TrustedForwardedHeaderFilter` applies Spring's `ForwardedHeaderFilter` when the remote address is in
  `app.trusted-proxies` (`APP_TRUSTED_PROXIES`; since the second review default loopback only, and compose trusts
  only nginx's fixed address `172.28.0.10`; first: loopback + private ranges, i.e. nginx on the Docker
  network) and strips `Forwarded` / `X-Forwarded-*` from everyone else. `server.forward-headers-strategy` is no
  longer set (startup fails with `framework`, which trusts every client; Tomcat's `native` valve was rejected
  because it drops the port of `X-Forwarded-Host`, which the OAuth `redirect_uri` needs behind
  `localhost:8081`). nginx (`backend-proxy.inc`) overwrites `X-Forwarded-For/Proto/Host` with what it saw and
  clears `Forwarded`, `X-Forwarded-Prefix`, `X-Forwarded-Port` and `X-Real-IP`. With another proxy in front of
  nginx, configure nginx's realip module. The default `docker-compose.yml` no longer publishes the backend port
  (#8); if you publish it, narrow `APP_TRUSTED_PROXIES` to the nginx address.
- Per instance: with several backend replicas each counts on its own (fine at this scale).

### Row-Level Security in PostgreSQL (defense in depth)

The application already scopes every query to the space of the request (ADR 0010). RLS is a second,
independent check in the database that catches a query that forgot the filter.

- **Flyway V11** (`db/vendor/postgresql`, added through `spring.flyway.locations=classpath:db/migration,
  classpath:db/vendor/{vendor}`; H2 has no RLS and simply has no such folder) enables and **forces** RLS on
  every space-scoped table: the nine tables with `space_id`, and `statement`, `financial_transaction`
  (through `account`), `trip_budget_line`, `trip_expense` (through `trip`). Forced, because the backend
  connects as the owner of the tables and owners skip RLS otherwise.
- Policy: `app_current_space_id() IS NULL OR space_id = app_current_space_id()`, where
  `app_current_space_id()` reads the setting `app.space_id`. Child tables check their parent's space with
  an `EXISTS`. Without a `WITH CHECK` clause the same condition applies to inserted and updated rows.
- **`space.SpaceScopedDataSource`** wraps the application `DataSource` and, on every connection checkout,
  runs `set_config('app.space_id', <space or ''>, false)`: the membership-checked space of the
  `/api/v1/spaces/{spaceId}/...` request being served by the thread, or `''`. Setting it on every checkout
  (instead of set-and-reset) means a pooled connection never carries a previous request's value. It is a
  session-level setting because at checkout the connection is in auto-commit, where a transaction-local
  one would vanish at once. A Hibernate `StatementInspector` or AOP around services were rejected:
  inspectors cannot run SQL, and AOP would miss repositories called directly and `JdbcTemplate`.
- **Permissive when unset**: login and provisioning, creating and listing spaces, the demo seeder,
  Flyway, `pg_dump` and anything outside a space request see every row exactly as before. RLS only ever
  *narrows* a space-scoped request to its own space, so it cannot break a correct query; it turns a
  forgotten filter (read, update, delete or insert into another space) into "no rows" / an error.
- **Enabled by default** (`app.security.rls.enabled=true`, kill switch `APP_RLS_ENABLED=false`, which
  removes the wrapper so the policies never narrow anything). Evidence that it is safe: the whole backend
  suite passes on PostgreSQL as a non-superuser owner with RLS enforced (CI job `backend-postgres`), and
  `PostgresIntegrationTest` (now connected as such a role) proves a forgotten filter inside space 1 cannot
  read, update, delete or insert space 2's rows.
- **Superusers and `BYPASSRLS` roles skip RLS, even when forced.** The `postgres` Docker image makes
  `POSTGRES_USER` a superuser, so since the 2026-12-07 review (#8) Docker Compose connects the backend as
  `APP_DB_USER` (`finance_app`): `scripts/db/10-app-role.sh`, mounted in `/docker-entrypoint-initdb.d`, creates it
  on a new volume (`LOGIN NOSUPERUSER NOBYPASSRLS`) and makes it the owner of the database, the `public` schema
  and everything in it. For a volume created before, the same idempotent script is run once by hand (README,
  "Database role"); it alters each table, sequence and function instead of `REASSIGN OWNED`, which fails for the
  bootstrap superuser. An `.env` without `APP_DB_USER` keeps the superuser: it works, the policies are inert and
  the backend logs a warning at startup.

**What RLS does not do here**: it is not an isolation boundary. The application chooses the value of
`app.space_id`, so a bug in the interceptor, or code that runs outside a request, is not constrained, and
an SQL injection could reset the setting. True isolation would need a separate database role per access
path, policies that deny when the setting is missing, and no table ownership by the application role.
`space`, `space_member`, `app_user` and Spring Session tables have no policies.

### Sessions

- **Fixation**: a new session id on every login. Dev login calls `changeSessionId()`; the Google login's
  `OAuth2LoginAuthenticationFilter` uses Spring Security's `ChangeSessionIdAuthenticationStrategy`. Tested
  with the real Spring Session JDBC store (`SessionLifecycleIntegrationTest`): the pre-login cookie stops
  working after login.
- **Inactivity timeout**: `SESSION_TIMEOUT` (30 days, unchanged).
- **Absolute lifetime**: `app.security.session.max-age` (`SESSION_MAX_AGE`, 30 days).
  `common.web.SessionMaxAgeFilter`, between Spring Session and Spring Security, invalidates (server side)
  any session older than that, however active, so a stolen cookie cannot be kept alive forever.
- **Logout** (`POST /api/v1/auth/logout`) invalidates the session in `SPRING_SESSION` and expires the
  cookie; replaying the old cookie gives 401 (tested).

### Encrypted backups

`scripts/backup.sh` dumps the database (`pg_dump` custom format, compressed) of the compose `db` service
or `DATABASE_URL` and pipes it straight into **age** (`BACKUP_AGE_RECIPIENT`, public-key: the machine
making backups cannot read them) or, without age, **openssl** AES-256-CBC with PBKDF2 (600 000 iterations)
and a passphrase *file* (never on the command line, where `ps` would show it). No unencrypted dump touches
the disk; files are mode 600; the newest `BACKUP_KEEP` (14) are kept. `scripts/restore.sh` decrypts and
restores in one transaction after an explicit confirmation. `pg_dump --enable-row-security` keeps dumps
working when the role is subject to the V11 policies. Prefer age: `openssl enc` provides confidentiality
but no integrity check. Copy the backups off the machine; this ADR does not schedule them (cron/systemd).

### Supply chain

CI runs `npm audit --omit=dev --audit-level=high` (blocking: high/critical advisories in production
dependencies fail the build). Dependabot (already configured) proposes weekly/monthly updates, CodeQL scans
the code. OWASP dependency-check was rejected as too slow for this project; Dependabot alerts cover Maven.

## Consequences

- Out of scope / remaining risks: WAF and DDoS protection (the in-memory limiter only slows down single
  clients); secrets management beyond environment variables; encryption at rest of the database volume;
  audit logging of data access; CSP reporting (`report-to`) endpoint; per-user (not per-IP) quotas;
  the demo on GitHub Pages without security headers.
- The CSP hash must be updated if Angular changes its critical-CSS loader; `npm run check:csp` says so
  and prints the new value.
- One extra round trip (`set_config`) per connection checkout on PostgreSQL.
- `V11` exists only on PostgreSQL: H2's schema history jumps from the previous migration to the next one.

## Security review 2026-12-07

An independent review of the multi-user features (ADR 0009–0012) found no cross-space access. Its findings and
what changed:

| # | Severity | Finding | Fix | Proof |
|---|---|---|---|---|
| 1 | High | The service worker cached every API response (dataGroup `api-read`) and kept it after logout | `ngsw-config.json` has no data group any more (asset groups still make the app shell work offline). Defence in depth: on logout and on any 401, `clearServiceWorkerDataCaches()` deletes `ngsw:*:data:*` caches | `auth.spec.ts` (mocked `caches`), `npm run check:csp` |
| 2 | High (latent) | An ADMIN could remove the overrides that restrict them, or grant above their own levels | Handled with the invitations work (member-management rules) | — |
| 3 | Medium (latent) | `ASSETS = NONE` still showed the asset list and net worth (supporting reads) | `GET /assets` needs `ASSETS VIEW`; the overview's `netWorth`/`liquidAssets`/`reserveMonths` are `null` and the projection starts at 0 (`includesAssets: false`) without it; the dashboard hides them, the payments page only loads assets with `ASSETS EDIT`; ADR 0011 and the mock backend follow | `AssetVisibilityIntegrationTest`, `PermissionMatrixIntegrationTest`, dashboard/payments/mock specs |
| 4 | Medium (latent) | `PAYMENTS EDIT` could set any asset's value through "pay from asset" | Paying with `fromAssetId`, or deleting a record (or a scheduled payment whose records) that moved an asset, needs `ASSETS EDIT` too (403, checked in `PaymentRecordService`) | `AssetVisibilityIntegrationTest.payingFromAnAssetNeedsAssetsEdit` |
| 5 | Medium | A client-sent `Forwarded` header chose the rate-limit key, even through nginx | `TrustedForwardedHeaderFilter`: forwarded headers only from `app.trusted-proxies` (`APP_TRUSTED_PROXIES`), stripped otherwise; `server.forward-headers-strategy` unset (startup fails with `framework`). nginx clears `Forwarded`, `X-Forwarded-Prefix`, `X-Forwarded-Port`, `X-Real-IP` and sets `X-Forwarded-For/Proto/Host` itself. `X-Forwarded-Host` stays `$http_host` (host **and** published port) and no `X-Forwarded-Port` is sent, because inside the container `$server_port` is 80 and Spring would let it override the port of the Google `redirect_uri` | `RateLimitIntegrationTest`, `TrustedForwardedHeaderFilterTest` |
| 6 | Medium | `/%61pi/v1/auth/...` skipped the strict login limit | `RateLimitFilter` classifies the decoded, normalized path and refuses encoded `/`, `\`, `.` and `%` with 400 | `RateLimitFilterTest`, `RateLimitIntegrationTest.percentEncodedPathsHitTheStrictBucket` |
| 7 | Medium | Catastrophic backtracking in user category rules (`(?:.*?){20}!`) | Rules compile and match with RE2/J (linear time); new patterns must be RE2-compatible and ≤ 200 characters (400); rules learned from a description are quoted literals; legacy stored patterns RE2/J rejects run on `java.util.regex` with a 50 ms budget per description | `CategoryRulesEngineTest`, `CategoryRuleReDoSIntegrationTest` |
| 8 | Medium (deployment) | Compose published PostgreSQL and the backend on all interfaces; the app connected as superuser (RLS inert); `change-me` password | Only nginx is published (local compose: 127.0.0.1); `finance_app` owner role by default (above); `.env.example` has empty placeholders that make compose fail, with `openssl rand -base64 32` | `docker compose config`; role script verified on PostgreSQL 16 (legacy volume handed over, fresh database) |
| 9 | Low | Any Google account could sign up | Optional `app.security.allowed-emails` (emails and `@domains`, verified email only; empty = anyone). `user.SignUpPolicy` beans are OR-ed, so another module can add a policy (invitations: since review 2 / N1 only through the invitation link being followed). Refused: `/login?error=not-allowed` (Spanish message), dev login 403 | `UserProvisioningTest`, `OidcUserProvisionerTest`, `login-page.spec.ts` |
| 10 | Low | CSV formula injection in the payment register | Text cells starting with `= + - @`, tab or CR get a leading `'` (amounts stay numeric); the mock backend does the same | `PaymentRecordServiceTest`, `mock-backend.spec.ts` |
| 11 | Low | Two owners demoting each other at once could leave a space without owner | Handled with the invitations work (member-management rules) | — |
| 12 | Low | `permit-all` readable through DNS rebinding | `LocalHostOnlyFilter` (permit-all only): the raw `Host` must be `localhost`, `127.0.0.1`, `[::1]` or in `app.security.allowed-hosts`, else 403; health checks exempt; loud startup warning | `LocalHostOnlyIntegrationTest` |
| 13 | Info | A jar without a profile ran as `dev` (permit-all, H2 console, Swagger) | No default profile: the base is `oauth` (fails fast without a Google client), Swagger off unless `SWAGGER_ENABLED`, no H2 console; `./mvnw spring-boot:run` still uses `dev` (`spring-boot.run.profiles` in the pom); CORS origins default to `app.frontend-url` | `DefaultProfileIsSafeTest` |

### Second review (2026-12-07)

A second independent review of the invitations and audit log (ADR 0013) re-tested the findings above (all fixed) and
found these; details and design choices in ADR 0013 "Second security review".

| # | Severity | Finding | Fix | Proof |
|---|---|---|---|---|
| N1 | Medium (proven) | The sign-up allow-list could be bypassed by inviting anyone (and revoking): "has a pending invitation" was enough | A non-listed email signs up only while following that invitation's link: the SPA sends the token to `POST /api/v1/auth/pending-invitation` before the login, its SHA-256 lives in the HTTP session, and the invitation must be pending, for the verified login email, from an inviter who can still grant it (`InvitationLinkSignUpPolicy`) | `InvitationSignUpIntegrationTest` (bare invitation refused, link works, revoked link / other email / removed inviter refused, the report's chain), `auth.spec.ts` |
| N2 | Medium (proven) | A pending invitation kept the inviter's rights after the inviter was restricted or removed | `MemberService.couldGrant`; preview/accept → `410 INVITER_NO_LONGER_ALLOWED` and the invitation is revoked; `MemberUpdated`/`MemberRemoved` revoke what the member can no longer grant (audit entry, system actor) | `InvitationIntegrationTest` (restrict/remove the inviter, accounts narrowed, accept-time re-check) |
| N3 | Low (proven) | The audit log showed imports into accounts the reader cannot see | Entries naming a hidden `accountId` are left out; pages are refilled from older entries | `AuditIntegrationTest.entriesAboutHiddenAccountsAreLeftOut` |
| N4 | Low | Invitation email: user text in the subject, control characters, no per-user/space limit | Generic subject; names stripped of C0/C1/format characters and cut to 80; 20 invitations per space and 50 per inviter per 24 h → `429` | `InvitationMailConfigTest`, `InvitationIntegrationTest.invitationsAreCappedPerSpaceAndPerInviterPerDay` |
| N5 | Low | Default trusted proxies covered every private range | Default `127.0.0.1,::1`; compose: fixed subnet `172.28.0.0/24`, nginx `172.28.0.10`, `APP_TRUSTED_PROXIES=172.28.0.10`; effective list logged at startup. Local compose: traffic to the published `127.0.0.1:8080` comes from the bridge gateway and is deliberately untrusted (direct traffic; it shares one rate-limit key) | `TrustedForwardedHeaderFilterTest.theDefaultTrustsOnlyLoopback`, `docker compose config` |
| N6 | Info | Invitation tokens in nginx access logs (API path) and in browser history | `POST /api/v1/invitations/preview` and `POST /api/v1/invitations/accept` with `{token}` (old routes removed); nginx `location ^~ /invitacion/` with `access_log off` and `Referrer-Policy: no-referrer`; the SPA redirects `/invitacion/:token` → `/invitacion` replacing the history entry | `InvitationIntegrationTest`, `invitation-page.spec.ts`, `auth.spec.ts`, `e2e/invitations.spec.ts` |
