# Architecture

Monorepo with an Angular PWA (`frontend/`) talking to a Spring Boot REST API (`backend/`) backed by
PostgreSQL. See the [README](../README.md#architecture) for the container view and
[`api-contract.md`](api-contract.md) for the endpoints.

## Modules

The backend is a **modular monolith**: one top-level package per module under `dev.luigrocha.finance`.
Each module owns its tables, entities and repository; other modules use its `*Service` or `*Queries`
class, never its repository. The rules are enforced on every build by
[`ArchitectureTest`](../backend/src/test/java/dev/luigrocha/finance/architecture/ArchitectureTest.java)
(ArchUnit) — see [ADR 0005](adr/0005-modular-monolith-enforced-rules.md).

```mermaid
flowchart TB
  subgraph read["Read models"]
    dashboard
    recurring
  end
  subgraph core["Core"]
    statement --> transaction
    transaction --> account
    transaction --> category
    budget --> category
    payment --> schedule
    payment --> asset
    schedule --> account
    goal --> asset
  end
  trip
  dashboard --> statement & transaction & budget & schedule & payment & asset & account
  recurring --> transaction & budget & account
  goal --> dashboard
  common[(common: errors, money, config)]
  space[(space: Space, members, CurrentSpace)]
  user[(user: CurrentUser, login)]
  space --> user
  invitation --> space & user
  audit --> invitation & space & statement & schedule & trip & user
```

`invitation` (ADR 0013) and `audit` sit on top: nothing depends on them; `audit` only listens to events.

Every data module also depends on `space` (for `CurrentSpace` and the `SpaceCreated` / `SpaceDeleting`
events); `space` depends only on `user` and `common`.

| Rule (ArchUnit) | Why |
|---|---|
| No cycles between modules | A module that must react to another one listens to an event or defines a port |
| Repositories used only inside their module (demo seeder excepted) | Each module controls its own data and invariants |
| `common` depends on no feature module | It is the bottom layer |
| Nothing depends on `demo` | Demo data is an add-on, removable without breaking anything |
| Controllers never touch repositories, never return entities | Thin HTTP layer; the API contract is DTO records |
| No field injection | Explicit dependencies, classes testable without Spring |
| Repository queries of data modules name `SpaceId` or a space-scoped parent id | No query can read another space's rows |
| Data modules never call `findById` / `findAll()` / `count()` & co. | Inherited finders ignore the space |
| Data controllers are mapped under `/api/v1/spaces/{spaceId}` | The membership check only guards that prefix |
| Exceptions, listed in `UNSCOPED_BY_DESIGN`: `InvitationRepository.findByTokenHash`, `InvitationController` | The invitee is not a member yet: the 256-bit token is the capability (ADR 0013) |

The frontend applies the same idea with ESLint `no-restricted-imports`: a `features/*` folder never
imports another feature, and `core/` and `shared/` never import features.

## Security & multi-user (overview)

One request crosses every layer below; each one can stop it on its own, so a bug in one layer is not a leak.
Details live in the sections that follow and in the ADRs: login and session ([ADR 0009](adr/0009-login-bff-session.md),
[Security](#security)), spaces ([ADR 0010](adr/0010-spaces-tenancy.md), [Tenancy](#tenancy-spaces)), roles and
permissions ([ADR 0011](adr/0011-roles-and-permissions.md), [Permissions](#permissions)) and hardening
([ADR 0012](adr/0012-security-hardening.md), [Hardening](#hardening-adr-0012)).

```mermaid
flowchart LR
  B["Browser (SPA)<br/>HttpOnly session cookie<br/>+ XSRF token"] --> N["nginx<br/>CSP, HSTS, nosniff…"]
  N --> SS["Spring Security<br/>session, CSRF,<br/>rate limit (429)"]
  SS --> SA["SpaceAccessInterceptor<br/>not a member → 404"]
  SA --> PI["PermissionInterceptor<br/>below @RequiresPermission → 403"]
  PI --> SV["Service<br/>visible accounts only"]
  SV --> PG[("PostgreSQL<br/>Row-Level Security<br/>per space")]
```

| Layer | Stops | Checked by |
|---|---|---|
| nginx | script injection, framing, sniffing | `npm run check:csp` (headless Chrome) |
| Spring Security | no session (401), missing CSRF token (403), floods (429) | integration tests |
| `SpaceAccessInterceptor` | another user's space (404: existence never leaks) | ArchUnit: every space query is scoped |
| `PermissionInterceptor` | a section below the required level (403) | ArchUnit: every handler declares a permission |
| Services | accounts the member may not see (filtered reads, 404 on writes) | permission tests per role |
| PostgreSQL RLS | a query that forgot its space filter | CI job on PostgreSQL with a non-superuser role |

The public demo runs the same rules in the browser: the mock backend applies the route table of ADR 0011 and
the visible-account filter, and "Ver la demo como…" (Dueño / Editor / Lector) shows them from another member's
seat (`frontend/src/app/core/demo`, wired only in the `mock` and `demo` builds through
`environments/demo-hooks.ts`). In those builds the mock is `HttpClient`'s `HttpBackend` (`environments/mock-http.ts`),
behind every interceptor. The `demo` build (GitHub Pages) also prerenders `/` and `/login` at build time and
hydrates them in the browser, replaying the mock answers from the HTTP transfer cache (`app.config.server.ts`,
`environments/hydration.ts`); the production build stays a plain SPA served by nginx (ADR 0008).

## Tenancy: spaces

The **space** is the boundary of the data ([ADR 0010](adr/0010-spaces-tenancy.md)). Each data row has a
`space_id` (statements and transactions through their account, trip lines and expenses through their trip);
`user_id` is kept and means "created by". Every data route is `/api/v1/spaces/{spaceId}/...`:
`SpaceAccessInterceptor` resolves the path variable, checks that the current user is a member (404 otherwise,
so existence never leaks) and stores the membership for `CurrentSpace`, which services use to scope every
query. Every user gets a personal space on sign-up (`UserSignedUp`); deleting a shared space publishes
`SpaceDeleting` and each module deletes its rows in foreign-key order, in one transaction. In the frontend,
`SpaceService` holds the active space (personal by default, remembered in localStorage), builds the API URLs
and drives the data resources, which reload when the user switches space from the toolbar.

## Permissions

Inside a space, what a member may do is **role defaults → per-section overrides → visible accounts**
([ADR 0011](adr/0011-roles-and-permissions.md)). Every space-scoped handler declares
`@RequiresPermission(section, level)` (or `@RequiresMembership`), enforced right after the membership check; an
ArchUnit rule rejects a handler without one. Account-linked reads start from
`AccountService.currentSpaceAccounts()`, which applies `CurrentSpace.visibleAccountIds()`, so transactions,
statements, the dashboard and recurring detection only see the member's accounts.

```mermaid
sequenceDiagram
  participant B as Browser
  participant SA as SpaceAccessInterceptor
  participant PI as PermissionInterceptor
  participant C as Controller
  participant S as Service
  participant CS as CurrentSpace
  B->>SA: GET /api/v1/spaces/{sid}/transactions
  SA->>SA: membership of current user (404 if none)
  SA->>PI: membership + lazy EffectivePermissions in request attributes
  PI->>CS: permissions() (loads overrides + selected accounts once)
  alt level below @RequiresPermission
    PI-->>B: 403 problem+json
  else allowed
    PI->>C: handler
    C->>S: search(...)
    S->>CS: visibleAccountIds()
    S-->>B: only rows of visible accounts (hidden ids are 404 on writes)
  end
```

In the frontend, `PermissionsService` loads `GET /spaces/{id}/me` whenever the active space changes; the nav
hides sections at `NONE`, `permissionGuard` sends a direct URL to `/`, and pages hide their write actions unless
the section is at `EDIT`.

## Invitations and audit

A manager of a shared space invites an email with a role ([ADR 0013](adr/0013-invitations-and-audit.md)); the
`invitation` module stores only the SHA-256 of a 256-bit token and hands the link to the inviter once. The invitee
opens `/invitacion/{token}` (needs a session, not a membership), and accepting joins the space through
`MemberService.join`. The `audit` module listens to domain events (`MemberUpdated`, `MemberRemoved`,
`InvitationCreated/Revoked/Accepted`, `SpaceRenamed`, `StatementImported`, `ScheduledPaymentDeleted`,
`TripDeleted`) in the publishing transaction and writes metadata-only entries.

```mermaid
sequenceDiagram
  participant O as Owner (browser)
  participant API as Backend
  participant DB as PostgreSQL
  participant I as Invitee (browser)
  O->>API: POST /spaces/{sid}/invitations {email, role}
  API->>API: MEMBERS EDIT + role grantable + not personal
  API->>DB: insert space_invitation (sha256(token), expires +7d)
  API-)DB: audit INVITATION_CREATED (same transaction)
  API-->>O: 201 {link: /invitacion/{token}} (shown once; optional email after commit)
  O-->>I: shares the link
  I->>I: /invitacion/{token} → token in sessionStorage, URL replaced by /invitacion
  opt not logged in
    I->>API: POST /auth/pending-invitation {token} (CSRF) → sha256 in the HTTP session
    I->>API: login (Google / dev) → a new account only for this invitation's verified email
  end
  I->>API: POST /invitations/preview {token} (session, strict rate limit)
  API-->>I: preview {spaceName, invitedBy, role, c***@example.com}
  I->>API: POST /invitations/accept {token} (CSRF)
  API->>API: verified email == invited email (else 403); inviter can still grant it (else 410, revoked)
  API->>DB: UPDATE … SET status=ACCEPTED WHERE id=? AND status='PENDING' (0 rows → 410)
  API->>DB: insert space_member (role, account scope)
  API-)DB: audit INVITATION_ACCEPTED
  API-->>I: 200 space → SPA reloads spaces, selects it, goes home
```

## Events between modules

`schedule` must not know about `payment`, yet deleting a scheduled payment has to undo its
records. Both directions are decoupled ([ADR 0006](adr/0006-domain-events-and-ports.md)):

```mermaid
sequenceDiagram
  participant UI
  participant S as schedule.ScheduledPaymentService
  participant P as payment.PaymentRecordService
  participant A as asset.AssetService
  participant X as payment.PaymentRegisterExportListener
  UI->>S: DELETE /spaces/{sid}/scheduled-payments/{id}
  S-)P: ScheduledPaymentDeleted (same transaction)
  P->>A: revert each record's asset delta
  P-)X: PaymentRegisterChanged
  S->>S: delete scheduled payment
  Note over S,X: commit
  X->>X: AFTER_COMMIT → write registro_pagos.csv
```

- **Port**: `schedule.PaymentStatusLookup` ("which payments are paid this month") is defined by
  `schedule` and implemented by `payment.PaymentRecordQueries`.
- **Synchronous event**: `ScheduledPaymentDeleted` runs in the caller's transaction, so if undoing
  fails, nothing is deleted.
- **After-commit event**: the CSV export only sees committed data; a rolled-back payment never
  reaches the file.

## Security

Login with Google is done by the backend (BFF, [ADR 0009](adr/0009-login-bff-session.md)); the browser
only holds an `HttpOnly` session cookie (Spring Session JDBC, PostgreSQL) and the `XSRF-TOKEN` cookie.

```mermaid
sequenceDiagram
  participant B as Browser (SPA)
  participant N as nginx (same origin)
  participant A as Spring Boot
  participant G as Google
  B->>N: GET /api/v1/me
  N->>A: proxy
  A-->>B: 401 problem+json
  B->>B: /login → "Continuar con Google"
  B->>N: GET /oauth2/authorization/google
  A-->>B: 302 accounts.google.com (state, nonce)
  B->>G: consent
  G-->>B: 302 /login/oauth2/code/google?code=…
  B->>N: GET /login/oauth2/code/google
  A->>G: code → ID token (validated)
  A->>A: OidcUserProvisioner → UserProvisioning (link sub / owner email / sign up)
  A-->>B: 302 app.frontend-url + Set-Cookie SESSION (HttpOnly, Secure, Lax)
  B->>N: GET /api/v1/me (cookie)
  A-->>B: 200 { id, email, displayName, avatarUrl }
```

| `app.security.mode` | Used for | Behaviour |
|---|---|---|
| `oauth` (default) | production | Google login, session + CSRF, `/api/**` → 401 without session. Needs `GOOGLE_CLIENT_ID/SECRET` |
| `dev-login` | local dev, E2E against the real backend | as `oauth` + `POST /api/v1/auth/dev-login {email}`; startup fails with profile `prod` or `app.environment=prod` |
| `permit-all` | tests, the private local setup, `dev` profile default | no login, every request is the demo user; only `Host` localhost (DNS rebinding guard) |

- `common.config.SecurityConfig` builds the filter chain; it does not know the `user` module: the
  provisioner is plugged in as an `OAuth2UserService<OidcUserRequest, OidcUser>` bean.
- `user.CurrentUser.id()` reads the `AppPrincipal` (Google or dev login) from the `SecurityContext`; in
  `permit-all` it returns `app.demo-user-id`.
- A new user publishes `user.UserSignedUp(userId)` so other modules can prepare what a new user needs.
- Public: health, OpenAPI/Swagger, `/oauth2/**`, `/login/**`, `GET /api/v1/auth/providers`.
- Frontend: `SessionBootstrap` asks `/me`, and in parallel `/spaces` and the likely space's permissions when a
  session hint says a session is plausible (quiet probes: a 401 there neither redirects nor shows an error);
  `authGuard` on every route but `/login`; `authInterceptor` sends a 401 to
  `/login?returnUrl=…`; `credentialsInterceptor` adds cookies and the XSRF header when the API is on another
  origin (`ng serve`). The demo build answers `/me` and `/auth/providers` from the mock backend (no login).

### Hardening (ADR 0012)

Layers that limit the damage of a bug or an attack ([ADR 0012](adr/0012-security-hardening.md)):

```mermaid
flowchart LR
  B[Browser] -->|CSP, HSTS, nosniff…<br/>security-headers.inc| N[nginx]
  N -->|X-Forwarded-For = $remote_addr| F1[TrustedForwardedHeaderFilter]
  subgraph Spring Boot
    F1 --> RL[RateLimitFilter<br/>429 + Retry-After] --> SR[Spring Session JDBC] --> MA[SessionMaxAgeFilter] --> SEC[Spring Security<br/>headers, CSRF, auth] --> I[SpaceAccessInterceptor<br/>membership]
    I --> S[Services → repositories]
  end
  S -->|"checkout: set_config('app.space_id')"| DS[SpaceScopedDataSource] --> PG[(PostgreSQL<br/>RLS policies V11)]
```

| Measure | Where | Notes |
|---|---|---|
| API security headers | `common.config.SecurityHeaders` | HSTS on HTTPS only; JSON-only CSP on `/api/**` |
| SPA CSP + headers, caching | `frontend/security-headers.inc`, `nginx.conf` | hash for Angular's inline loader; `npm run check:csp` in CI |
| Rate limiting | `common.web.RateLimitFilter` | per IP; 20/min login endpoints, 300/min API; `app.rate-limit.*` |
| Session lifetime | `common.web.SessionMaxAgeFilter` | absolute `app.security.session.max-age` (30d) on top of the inactivity timeout |
| Row-Level Security | Flyway `db/vendor/postgresql/V11`, `space.SpaceScopedDataSource` | narrows space requests to their space; inert for superuser roles (startup warning) |
| Backups | `scripts/backup.sh`, `scripts/restore.sh` | `pg_dump` → age / openssl, retention `BACKUP_KEEP` |
| Supply chain | CI `npm audit --omit=dev --audit-level=high`, Dependabot, CodeQL | |

| Env var | Property | Default |
|---|---|---|
| `APP_RATE_LIMIT_ENABLED` | `app.rate-limit.enabled` | `true`; `false` in the test profile |
| `APP_RATE_LIMIT_AUTH` / `APP_RATE_LIMIT_API` | `app.rate-limit.auth.requests` / `.api.requests` (per minute) | `20` / `300` |
| `SESSION_MAX_AGE` | `app.security.session.max-age` | `30d` |
| `APP_RLS_ENABLED` | `app.security.rls.enabled` | `true` |
| `APP_SECURITY_ALLOWED_HOSTS` | `app.security.allowed-hosts` | empty: `permit-all` only answers `Host` localhost / 127.0.0.1 / [::1] |
| `APP_SECURITY_ALLOWED_EMAILS` | `app.security.allowed-emails` | empty: anyone may sign up; else emails and `@domains` (`user.SignUpPolicy`) |
| `SWAGGER_ENABLED` | `springdoc.*.enabled` | `false`; `true` in the `dev` profile |
| `APP_DB_USER` / `APP_DB_PASSWORD` | Compose only: the backend's database role | `finance_app`, see README "Database role" |

The findings of the security review of 2026-12-07 and their fixes are listed in
[ADR 0012](adr/0012-security-hardening.md#security-review-2026-12-07).

### Running the login locally

1. Google Cloud console → *APIs & Services* → *Credentials* → *Create credentials* → *OAuth client ID*,
   type **Web application** (configure the consent screen first, *External*, with yourself as test user).
2. Authorized redirect URIs: `http://localhost:8080/login/oauth2/code/google` (backend run with
   `./mvnw spring-boot:run`, SPA on `ng serve`) and `http://localhost:8081/login/oauth2/code/google`
   (Docker Compose: nginx on `FRONTEND_PORT`). Add your public origin the same way in production.
3. Export the credentials (never commit them):
   ```bash
   export GOOGLE_CLIENT_ID=… GOOGLE_CLIENT_SECRET=…
   export APP_SECURITY_MODE=oauth APP_OWNER_EMAIL=you@example.com
   ```
4. Without Google: `APP_SECURITY_MODE=dev-login ./mvnw spring-boot:run` and log in with any email on `/login`
   (`demo@example.com` is the seeded demo user).

| Env var | Property | Default |
|---|---|---|
| `APP_SECURITY_MODE` | `app.security.mode` | `oauth`; `permit-all` in the `dev` profile |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | `app.security.google.*` | empty |
| `APP_OWNER_EMAIL` | `app.bootstrap.owner-email` | empty (no linking) |
| `APP_FRONTEND_URL` | `app.frontend-url` | `http://localhost:4200` |
| `APP_CORS_ALLOWED_ORIGINS` | `app.cors.allowed-origins` | `app.frontend-url` |
| `APP_ENVIRONMENT` | `app.environment` | `local`; `prod` in the `prod` profile |
| `SESSION_TIMEOUT` | `spring.session.timeout` | `30d` |
| `SESSION_COOKIE_SECURE` | `server.servlet.session.cookie.secure` | `true`; `false` in the `dev` profile |
| `APP_TRUSTED_PROXIES` | `app.trusted-proxies` | `127.0.0.1,::1` (compose: nginx's fixed `172.28.0.10`): `Forwarded`/`X-Forwarded-*` honoured only from these; logged at startup |

## Domain model

```mermaid
erDiagram
    USER ||--o{ SPACE_MEMBER : "is member"
    SPACE ||--o{ SPACE_MEMBER : has
    SPACE ||--o{ ACCOUNT : contains
    SPACE ||--o{ CATEGORY_RULE : defines
    SPACE ||--o{ BUDGET : sets
    SPACE ||--o{ SCHEDULED_PAYMENT : plans
    ACCOUNT ||--o{ STATEMENT : "receives"
    ACCOUNT ||--o{ TRANSACTION : "records"
    STATEMENT ||--o{ TRANSACTION : "contains"
    ACCOUNT |o--o{ SCHEDULED_PAYMENT : "paid from"

    USER {
        bigint id PK
        string name
        string email
        char3 base_currency "BRL"
        string google_sub UK "nullable, Google account"
        string display_name
        string avatar_url
        timestamp last_login_at
    }
    SPACE {
        bigint id PK
        string name
        char3 base_currency
        boolean personal
        bigint created_by FK
    }
    SPACE_MEMBER {
        bigint space_id FK
        bigint user_id FK
        enum role "OWNER | ADMIN | EDITOR | VIEWER"
    }
    ACCOUNT {
        bigint id PK
        bigint space_id FK
        bigint user_id FK "created by"
        string name
        enum type "CHECKING | SAVINGS | CREDIT_CARD | INVESTMENT"
        enum institution "SANTANDER | NUBANK | DINERS_EC | MERCADO_PAGO | OTHER"
        char3 currency "BRL | USD"
        enum owner "SELF | PARTNER"
    }
    STATEMENT {
        bigint id PK
        bigint account_id FK
        enum institution
        date closing_date
        date due_date
        decimal previous_balance
        decimal total
        char3 currency
        boolean reconciled
        string file_sha256 "dedup of re-imports"
        timestamp imported_at
    }
    TRANSACTION {
        bigint id PK
        bigint account_id FK
        bigint statement_id FK "nullable (manual entries)"
        date date
        string description
        decimal amount
        char3 currency
        enum category
        enum kind "PURCHASE | INSTALLMENT | NEW_INSTALLMENT_PURCHASE | FEE | INTEREST | PAYMENT | REFUND"
        int installment_number "nullable"
        int installment_total "nullable"
    }
    CATEGORY_RULE {
        bigint id PK
        bigint space_id FK
        string pattern "regex, e.g. AMAZON|SHOPEE"
        enum category
        int priority
    }
    BUDGET {
        bigint id PK
        bigint space_id FK
        bigint user_id FK "created by"
        enum category "unique per space"
        decimal monthly_limit
        char3 currency
    }
    SCHEDULED_PAYMENT {
        bigint id PK
        bigint space_id FK
        bigint user_id FK "created by"
        bigint account_id FK "nullable"
        string name
        int day_of_month
        decimal amount
        char3 currency
        enum type "CARD_BILL | RENT | UTILITY | SUBSCRIPTION | INCOME | OTHER"
    }
```

Notes:

- Money is stored as `NUMERIC(14,2)` with an explicit ISO currency; conversion to the user's base
  currency happens at query time (fixed rate today, FX API on the roadmap).
- Future installments are derived from `installment_number`/`installment_total` of the latest
  occurrence of each purchase, which powers the "future installments" KPI and trend chart.
- Schema evolves only through Flyway migrations ([ADR 0003](adr/0003-postgres-flyway.md)).

## Statement import sequence

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant FE as Angular PWA
    participant C as StatementController
    participant S as StatementImportService
    participant X as PDFBox extractor
    participant R as ParserRegistry
    participant P as Bank parser (e.g. NubankParser)
    participant E as Rules engine
    participant DB as PostgreSQL

    U->>FE: Select PDF + institution + account
    FE->>C: POST /api/v1/spaces/{id}/statements/import (multipart)
    C->>S: import(file, institution, accountId)
    S->>S: SHA-256 of file (reject duplicates)
    S->>X: extractText(pdf)
    X-->>S: plain text
    S->>R: parserFor(institution)
    alt no parser / layout not recognized
        R-->>S: none
        S-->>C: UnsupportedLayoutException
        C-->>FE: 422 problem+json "Unsupported statement layout"
    else parser found
        R-->>S: StatementParser
        S->>P: parse(text)
        P-->>S: ParsedStatement (header + lines + warnings)
        S->>E: categorize(lines)
        E->>DB: load CategoryRules by priority
        E-->>S: lines with category
        S->>S: reconcile: previousBalance + Σ movements == total ?
        S->>DB: save Statement + Transactions (one transaction)
        S-->>C: StatementSummary (reconciled, warnings)
        C-->>FE: 201 Created
        FE-->>U: Summary + link to transactions
    end
```
