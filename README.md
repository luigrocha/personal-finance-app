# Personal Finance App

> A dual-currency (BRL + USD) personal finance tracker that turns credit-card statement PDFs into budgets, installment forecasts and a payments calendar.

[![CI](https://github.com/luigrocha/personal-finance-app/actions/workflows/ci.yml/badge.svg)](https://github.com/luigrocha/personal-finance-app/actions/workflows/ci.yml)
[![CodeQL](https://github.com/luigrocha/personal-finance-app/actions/workflows/codeql.yml/badge.svg)](https://github.com/luigrocha/personal-finance-app/actions/workflows/codeql.yml)
![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3-6DB33F?logo=springboot&logoColor=white)
![Angular](https://img.shields.io/badge/Angular-signals%20%2B%20standalone-DD0031?logo=angular&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-compose-2496ED?logo=docker&logoColor=white)
![PWA](https://img.shields.io/badge/PWA-installable-5A0FC8?logo=pwa&logoColor=white)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

A full-stack portfolio project built like a product: an Angular PWA and a Spring Boot modular monolith on
PostgreSQL that import bank statement PDFs, categorize and reconcile them, and turn them into budgets, a payments
calendar, a cash projection and savings goals, shared with the people you choose. Every layer is tested and
guarded in CI, from ArchUnit rules to Playwright, Lighthouse and a CSP check in headless Chrome.

**Live demo: [luigrocha.github.io/personal-finance-app](https://luigrocha.github.io/personal-finance-app/)**
(synthetic data, runs entirely in your browser).

### What's inside

- **PDF import pipeline** for three banks (strategy pattern), regex rules engine and statement reconciliation.
- **Google login (BFF)**: the backend runs the OIDC flow; the browser only holds an `HttpOnly` session cookie and
  a CSRF token, never a token ([ADR 0009](docs/adr/0009-login-bff-session.md)).
- **Multi-user spaces**: a personal space per user plus shared ones, with roles (owner, admin, editor, viewer),
  per-section permissions and members limited to some accounts ([ADR 0010](docs/adr/0010-spaces-tenancy.md),
  [ADR 0011](docs/adr/0011-roles-and-permissions.md)).
- **Security hardening**: strict CSP and security headers, rate limiting, PostgreSQL Row-Level Security as a
  second tenancy check, absolute session lifetime, encrypted backups ([ADR 0012](docs/adr/0012-security-hardening.md)).
- **Architecture tests**: ArchUnit fails the build on module cycles, unscoped queries or a handler without a
  declared permission; ESLint forbids imports between frontend features ([ADR 0005](docs/adr/0005-modular-monolith-enforced-rules.md)).
- **Fast, accessible PWA**: Angular signals and standalone components, lazy routes, a performance budget
  ([ADR 0008](docs/adr/0008-frontend-performance-budget.md)) and Lighthouse CI on every push. The public demo is
  prerendered at build time and hydrated (incremental hydration, HTTP transfer cache): Lighthouse mobile 97–99,
  LCP 0.9 s, CLS 0.

> **Try the demo as three different people** (menu of the avatar, or "Entrar a la demo como…" on the login page):
>
> | Persona | Role in "Casa (compartido)" | What to look at |
> |---|---|---|
> | **Dueño** — Demo User | Owner of both spaces | Switch space (Personal ↔ Casa), open **Miembros** and change what others can do |
> | **Editor** — Ana Ejemplo | Editor, sees only "Cuenta conjunta Demo" | Movimientos, the month and recurring charges only show her account; no Miembros |
> | **Lector** — Bruno Ejemplo | Viewer, with *Pagos* raised to edit | Every page is read-only and Importar is hidden, yet he can mark a payment as paid |
>
> A banner shows who you are viewing as, with "Volver a Dueño". The mock backend applies the same permission
> table and account filter as the real API.

### Design

The product and its design system are written down for people and agents alike: [PRODUCT.md](PRODUCT.md) (who it is
for, what it does, principles) and [DESIGN.md](DESIGN.md) (Material 3 tokens, the `--pf-*` money colours, type,
layout and components). Design reviews live in [docs/design/](docs/design/).

## Why

I live in Brazil and also have income in Ecuador. My month was spread across three credit cards
(Santander, Nubank, Diners Club Ecuador), two currencies, and a lot of *parcelas / cuotas*
(installments) that silently eat next month's budget. I was tracking it all with spreadsheets and
manual analysis of each statement.

This app replaces that routine: drop the statement PDF, and it is parsed, categorized, reconciled
against the bank total, and rolled into budgets and forecasts.

## Features

- **PDF statement import** for Santander Brasil, Nubank and Diners Club Ecuador, with automatic
  **reconciliation** (previous balance + movements = statement total) and per-line warnings.
- **Rules engine**: regex-based categorization with priorities; recategorizing a transaction can
  create a new rule.
- **Recurring charges**: subscriptions and memberships detected from the statements, with the monthly and
  yearly cost, price increases and the ones that stopped being charged. Mark each one keep / cancel /
  downgrade and see the planned savings against your subscriptions budget.
- **Trips**: a budget per line (food, transport, gifts…), quick expense logging and a pace check that flags
  the lines spending faster than the days of the trip.
- **"Por revisar" inbox**: imported purchases wait to be confirmed, in bulk or one by one; a corrected
  category becomes a rule, so the next statement is categorized right.
- **Monthly budget caps** per category, with an **expected pace** line for the current month
  (day of month / days in month) so you know if you are overspending *before* the month ends.
- **Installment burden**: previous vs. new installments, future committed amount per month.
- **Payments calendar**: card bills, rent, utilities, subscriptions and income days, with **mark as paid** and a CSV register.
- **90-day cash projection**: liquid balance day by day from scheduled income and payments, with the lowest point and a warning before it goes negative.
- **Savings goals**: an emergency fund measured in months of expenses, plus dated goals with the monthly amount needed; progress can follow an asset.
- **Dual-currency KPIs** (BRL base + USD), income, expenses, balance and savings rate.
- **12-month trend** split into upfront purchases, previous installments and new installments.
- **Installable PWA** that works on desktop and mobile, with an offline-friendly shell.
- **Shared spaces with roles and permissions**: owner, admin, editor and viewer, per-section overrides
  (e.g. a viewer who can mark payments as paid) and members limited to some accounts; managed from
  "Miembros y permisos" ([ADR 0011](docs/adr/0011-roles-and-permissions.md)).
- **Invitations and history**: invite someone to a shared space by email with a role (and optionally only some
  accounts); the single-use link is valid 7 days and only works for that verified email. A "Historial" shows who
  changed members, invitations and data (metadata only).
- **Mock mode** for the frontend so the UI can be explored without the backend; the public demo adds
  "Ver la demo como…" to see the app as an editor or a viewer of the shared space.

## Live demo

**[luigrocha.github.io/personal-finance-app](https://luigrocha.github.io/personal-finance-app/)** — the Angular PWA running in mock mode with synthetic data (no backend, nothing leaves your browser), with the summary and login pages prerendered at build time. Try importing one of the [sample statements](samples/), switching between the personal and the shared space, and viewing the demo as Ana (editor) or Bruno (viewer), see [What's inside](#whats-inside).

![Demo: review inbox, bulk confirm with a learned rule, savings goals](docs/screenshots/demo-flow.gif)

## Quality gates

Every push runs, in GitHub Actions:

| Job | What it checks |
|---|---|
| Backend | `mvn verify`: JUnit + JaCoCo, parser tests with the sample PDFs, integration tests (H2), permission matrix per role, ArchUnit |
| Backend on PostgreSQL | the test suite on PostgreSQL 16 with a non-superuser role, so Row-Level Security is enforced |
| Frontend | ESLint + icon-subset check, Vitest unit tests, `npm audit --omit=dev --audit-level=high`, production build, **`npm run check:csp`** (the built app runs in headless Chrome under the real CSP with no violations) |
| End-to-end | Playwright on desktop and mobile against the mock build: review inbox, mark as paid, goals, spaces, members and the demo personas |
| Lighthouse CI | demo build: accessibility, best practices and SEO ≥ 95, layout shift ≤ 0.1; performance ≥ 90 and LCP ≤ 2.5 s on the prerendered pages (warnings); **`npm run check:prerender`** (the prerendered pages hydrate without re-rendering or console errors) |
| Docker | both images build |

CodeQL scans Java and TypeScript weekly and on pull requests; Dependabot keeps dependencies current.

**Architecture is tested too**: ArchUnit rules in `mvn verify` reject package cycles, cross-module
repository access, controllers that leak entities, data queries that do not name their space and space-scoped
handlers without a `@RequiresPermission` / `@RequiresMembership`; ESLint rejects imports between frontend features
([ADR 0005](docs/adr/0005-modular-monolith-enforced-rules.md), [ADR 0011](docs/adr/0011-roles-and-permissions.md)).

## Screenshots

All data shown is synthetic: taken from the demo build (`npm run build:demo`, same as `npm run start:mock`).

![Dashboard](docs/screenshots/dashboard-dark.png)

| Members and permissions (shared space) | Viewing the demo as Bruno (viewer) |
|---|---|
| ![Members and per-section permissions](docs/screenshots/members-dark.png) | ![Persona banner: viewing as Bruno Ejemplo, read-only pages](docs/screenshots/persona-viewer-dark.png) |

| Mobile (PWA) | Transactions on mobile |
|---|---|
| <img src="docs/screenshots/dashboard-mobile.png" width="300" alt="Dashboard on mobile"> | <img src="docs/screenshots/transactions-mobile.png" width="300" alt="Transactions on mobile"> |

| Import PDF statements | Transactions |
|---|---|
| ![Import](docs/screenshots/import-dark.png) | ![Transactions](docs/screenshots/transactions-dark.png) |

| Budgets | Payments calendar |
|---|---|
| ![Budgets](docs/screenshots/budgets-dark.png) | ![Payments](docs/screenshots/payments-dark.png) |

| Categorization rules | Light theme |
|---|---|
| ![Rules](docs/screenshots/rules-dark.png) | ![Dashboard light](docs/screenshots/dashboard-light.png) |

## Architecture

```mermaid
flowchart LR
    subgraph Client
        PWA["Angular PWA<br/>standalone + signals<br/>ngx-echarts"]
    end
    subgraph Server["Spring Boot 3 (Java 21)"]
        API["REST API /api/v1<br/>(OpenAPI / Swagger UI)"]
        subgraph Import["PDF import pipeline"]
            direction LR
            PDF["PDFBox<br/>text extraction"] --> STRAT["Bank parser<br/>strategy"]
            STRAT --> RULES["Rules engine<br/>(regex categories)"]
            RULES --> REC["Reconciliation<br/>prev + movements = total"]
        end
        SVC["Services<br/>budgets, dashboard, calendar"]
    end
    DB[("PostgreSQL 16<br/>Flyway migrations")]

    PWA -- "HTTPS / JSON (nginx proxy /api)" --> API
    API --> PDF
    REC --> DB
    API --> SVC --> DB
```

More detail in [docs/architecture.md](docs/architecture.md): modules, the
[security and multi-user overview](docs/architecture.md#security--multi-user-overview) (the path of a request from
nginx to Row-Level Security), tenancy, permissions, events, domain model and the import sequence.

### Architecture Decision Records

| # | Decision |
|---|---|
| [0001](docs/adr/0001-monorepo-angular-spring.md) | Monorepo with Angular frontend and Spring Boot backend |
| [0002](docs/adr/0002-pdf-parsing-strategy-pattern.md) | Strategy pattern for bank statement PDF parsing |
| [0003](docs/adr/0003-postgres-flyway.md) | PostgreSQL with Flyway migrations |
| [0004](docs/adr/0004-pwa-instead-of-native-app.md) | Progressive Web App instead of a native mobile app |
| [0005](docs/adr/0005-modular-monolith-enforced-rules.md) | Modular monolith with rules enforced by the build |
| [0006](docs/adr/0006-domain-events-and-ports.md) | Domain events and ports between modules |
| [0007](docs/adr/0007-recurring-charge-detection.md) | Detecting recurring charges with a simple statistical rule |
| [0008](docs/adr/0008-frontend-performance-budget.md) | Frontend performance budget |
| [0009](docs/adr/0009-login-bff-session.md) | Login with Google done by the backend (BFF), session cookie |
| [0010](docs/adr/0010-spaces-tenancy.md) | Spaces: the tenancy boundary of the data |
| [0011](docs/adr/0011-roles-and-permissions.md) | Roles and permissions inside a space |
| [0012](docs/adr/0012-security-hardening.md) | Security hardening: headers, CSP, rate limits, Row-Level Security, sessions, backups |
| [0013](docs/adr/0013-invitations-and-audit.md) | Invitations (single-use hashed links, verified email) and the audit log |

## Tech stack

| Layer | Technology |
|-------|------------|
| Frontend | Angular (standalone components, signals), Angular Material, ngx-echarts, Service Worker (PWA), Vitest, Playwright, Lighthouse CI |
| Backend | Java 21, Spring Boot 3 (Web, Data JPA, Validation, Security + OAuth2 client, Spring Session JDBC), Apache PDFBox, springdoc-openapi, JUnit 5, ArchUnit |
| Database | PostgreSQL 16, Flyway |
| Infra | Docker, Docker Compose, nginx, GitHub Actions, CodeQL, Dependabot |

## Quick start

Requirements: Docker with Compose v2.

```bash
git clone https://github.com/luigrocha/personal-finance-app.git
cd personal-finance-app
cp .env.example .env          # set POSTGRES_PASSWORD, APP_DB_PASSWORD (openssl rand -base64 32),
                              # GOOGLE_CLIENT_ID/SECRET, APP_OWNER_EMAIL
docker compose up --build     # or: make up
```

The stack requires a login with Google (see [Login with Google](#login-with-google)). For a private,
single-user setup without login use `docker compose -f docker-compose.yml -f docker-compose.local.yml up`
(`APP_SECURITY_MODE=permit-all`, ports bound to 127.0.0.1; `scripts/local-up.sh` creates the `.env` with random
passwords and starts it).

| Service | URL |
|---------|-----|
| Web app (PWA) | http://localhost:8081 |
| REST API | http://localhost:8081/api/v1 (through nginx; the backend port is not published) |
| Swagger UI | `./mvnw spring-boot:run` (dev profile): http://localhost:8080/swagger-ui.html |

Then import one of the [synthetic sample statements](samples/) from the *Import* screen, or, with the local
(no login) setup:

```bash
curl -F file=@samples/nubank-example.pdf -F institution=NUBANK -F accountId=2 \
     http://localhost:8080/api/v1/spaces/1/statements/import
```

### Database role

The backend connects as `APP_DB_USER` (`finance_app`), a regular role that owns the database, so PostgreSQL
Row-Level Security applies to it; `POSTGRES_USER` stays the superuser for administration and backups. On a new
data volume `scripts/db/10-app-role.sh` creates the role on the first start (`docker-compose.yml` mounts it in
`/docker-entrypoint-initdb.d`). Compose refuses to start when `APP_DB_USER` is set without `APP_DB_PASSWORD`.

An `.env` from before 2026-12-07 has neither variable: the stack keeps working as before, connected as the
superuser (RLS inert; the backend logs a warning). To switch an **existing volume** to the role, once:

```bash
docker compose stop backend
# add to .env:  APP_DB_USER=finance_app  and  APP_DB_PASSWORD=<openssl rand -base64 32>
docker compose up -d db          # recreates the db container with the new variables (the volume is kept)
docker compose exec db sh /docker-entrypoint-initdb.d/10-app-role.sh   # creates the role, hands over ownership
docker compose up -d             # the backend now connects as finance_app
```

The script is idempotent (running it again only resets the password). Take a backup first
(`scripts/backup.sh`, which keeps using the superuser).

### Local development

```bash
# 1. Database only
docker compose -f docker-compose.dev.yml up -d      # or: make dev-db

# 2. Backend (http://localhost:8080)
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev    # or ./mvnw if the wrapper is present

# 3. Frontend (http://localhost:4200, calls the API on :8080 with cookies)
cd frontend
npm ci
npm start
```

The `dev` profile has no login (`permit-all`: you are the demo user). To try the login locally start the
backend with `APP_SECURITY_MODE=dev-login` (log in with any email, no password) or with
`APP_SECURITY_MODE=oauth` and a Google client (below). The SPA on :4200 talks to :8080 with cookies.

### Login with Google

The backend does the OIDC login and keeps the session in an `HttpOnly` cookie
([ADR 0009](docs/adr/0009-login-bff-session.md)).

1. [Google Cloud console](https://console.cloud.google.com/apis/credentials) → *Create credentials* →
   *OAuth client ID* → **Web application** (set up the consent screen first; add yourself as a test user).
2. Authorized redirect URIs:
   - `http://localhost:8080/login/oauth2/code/google` — backend on your machine (`./mvnw spring-boot:run`, port `PORT`, default 8080)
   - `http://localhost:8081/login/oauth2/code/google` — Docker Compose (nginx on `FRONTEND_PORT`, same origin as the app)
3. Put the values in `.env` (Compose) or export them (never commit them):

| Env var | Meaning |
|---------|---------|
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | OAuth client from step 1 |
| `APP_SECURITY_MODE` | `oauth` (default), `dev-login` (local only, refused in prod) or `permit-all` (no login) |
| `APP_OWNER_EMAIL` | your Google email: on your first login it takes over the existing data (user 1) |
| `APP_FRONTEND_URL` | where to go after login: `http://localhost:4200` (ng serve) or `http://localhost:8081` (Compose) |
| `SESSION_TIMEOUT` | inactivity timeout, default `30d` |
| `SESSION_COOKIE_SECURE` | `true` by default; browsers accept it on `localhost`, elsewhere use HTTPS |

```bash
cd backend
GOOGLE_CLIENT_ID=… GOOGLE_CLIENT_SECRET=… APP_SECURITY_MODE=oauth APP_OWNER_EMAIL=you@example.com \
  ./mvnw spring-boot:run
```

**Frontend without backend (mock mode)**: serves the UI with in-memory fake data.

```bash
cd frontend
npx ng serve --configuration mock
```

## Security

- **Login**: Google OIDC done by the backend (BFF); the browser only holds an `HttpOnly`, `Secure`,
  `SameSite=Lax` session cookie plus a CSRF token ([ADR 0009](docs/adr/0009-login-bff-session.md)).
- **Spaces**: every data route is `/api/v1/spaces/{spaceId}/…`, membership checked on each request,
  non-members get 404; ArchUnit fails the build if a query forgets its space ([ADR 0010](docs/adr/0010-spaces-tenancy.md)).
- **Row-Level Security** in PostgreSQL as a second check: a space-scoped request only sees its space's rows
  even if a query forgets the filter. Docker Compose connects the backend as the non-superuser owner role
  `finance_app`, so it is active by default ([Database role](#database-role),
  [ADR 0012](docs/adr/0012-security-hardening.md)).
- **Headers**: strict Content-Security-Policy for the SPA (verified in headless Chrome by `npm run check:csp`),
  HSTS over HTTPS, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, `Cross-Origin-Opener-Policy`, no framing.
- **Rate limiting**: 20 requests/min per IP on the login endpoints, 300/min on the API (`429` + `Retry-After`),
  chosen on the decoded path; `X-Forwarded-*` is honoured only from trusted proxies (`APP_TRUSTED_PROXIES`).
- **Exposure**: Compose publishes only nginx; the database and the API are internal. The no-login `permit-all`
  mode only answers `Host: localhost` (DNS rebinding), and a jar started without a profile requires login.
- **Sign-up**: optional allow-list `APP_SECURITY_ALLOWED_EMAILS` (emails and `@domains`); empty = any Google
  account.
- **Data hygiene**: the service worker caches no API response (cleared on logout / 401); category rules run on
  RE2/J (no ReDoS); CSV exports neutralize spreadsheet formulas.
- **Sessions**: new id on login, 30-day inactivity timeout and 30-day absolute lifetime, logout deletes the
  session server side.
- **Backups**: encrypted with age or openssl, see below.
- **Supply chain**: `npm audit` (high/critical fail CI), Dependabot, CodeQL.

## Backups

`scripts/backup.sh` writes an encrypted, compressed `pg_dump` to `./backups/` (git-ignored) and keeps the
newest 14. It never writes an unencrypted dump to disk.

```bash
# Recommended: age (https://age-encryption.org). Keep the private key OFF this machine.
age-keygen -o ~/finance-backup.key          # once; prints the public key (age1…)
BACKUP_AGE_RECIPIENT=age1… scripts/backup.sh

# Without age: openssl AES-256 + PBKDF2, passphrase read from a file (never on the command line)
BACKUP_PASSPHRASE_FILE=~/.finance-backup-pass scripts/backup.sh

# Restore (stop the backend first; asks for confirmation, single transaction)
docker compose stop backend
BACKUP_AGE_IDENTITY=~/finance-backup.key scripts/restore.sh backups/finance-20260101T030000Z.dump.age
docker compose start backend
```

| Variable | Meaning | Default |
|---|---|---|
| `DATABASE_URL` | dump/restore this database with local `pg_dump`/`pg_restore` | the compose `db` service |
| `BACKUP_DIR` | where backups go | `./backups` |
| `BACKUP_KEEP` | how many backups to keep | `14` |
| `BACKUP_AGE_RECIPIENT` / `BACKUP_AGE_IDENTITY` | age public key (backup) / private key file (restore) | |
| `BACKUP_PASSPHRASE_FILE` | passphrase file for openssl (backup and restore) | |

Schedule it with cron or a systemd timer and copy `backups/` to another machine or cloud storage.

## API documentation

- Interactive docs: **Swagger UI** at `/swagger-ui.html` (OpenAPI JSON at `/v3/api-docs`).
- Contract shared by backend and frontend: [docs/api-contract.md](docs/api-contract.md).
- Errors follow RFC 7807 (`application/problem+json`); an unknown PDF layout returns `422`.

## Project structure

```
personal-finance-app/
├── backend/                 Spring Boot API (Maven, Dockerfile)
├── frontend/                Angular PWA (npm, nginx Dockerfile)
├── docs/
│   ├── api-contract.md      REST contract (v1)
│   ├── architecture.md      Modules, security & multi-user, domain model, import sequence
│   ├── adr/                 Architecture Decision Records
│   └── screenshots/
├── samples/                 Synthetic statement PDFs + generator script
├── .github/                 CI, CodeQL, Dependabot, templates
├── docker-compose.yml       Full stack
├── docker-compose.dev.yml   PostgreSQL only
└── Makefile
```

## Testing

```bash
make backend-test     # mvn verify: unit tests, parser tests with sample PDFs, integration tests
make frontend-test    # ng lint + ng test (Vitest, headless)
make samples          # regenerate the synthetic PDFs (requires python3 + reportlab)
```

CI (GitHub Actions) runs both test suites on every push and pull request to `main` (the backend also on
PostgreSQL with Row-Level Security enforced), audits production npm dependencies, checks the CSP in headless
Chrome, then builds both Docker images. CodeQL scans Java and TypeScript weekly and on PRs.

## Roadmap

- [x] Login with Google (backend-for-frontend, session cookie — ADR 0009)
- [ ] Open Finance Brasil integration to pull transactions without PDFs
- [ ] Email ingestion of statements (forward the bank e-mail, get it imported)
- [x] Multi-user spaces: shared spaces, roles, per-section permissions and visible accounts (ADR 0010, 0011)
- [ ] FX rates API for USD ⇄ BRL instead of a fixed rate
- [ ] Mobile push alerts (budget at 80 %, bill due in 3 days)

## Privacy

This project handles sensitive financial data, so:

- **Never commit real statements.** All seed data, fixtures and `samples/*.pdf` are synthetic
  ("Demo User", card `4000 XXXX XXXX 0000`, invented merchants).
- The root [`.gitignore`](.gitignore) blocks common statement filenames
  (`*fatura*.pdf`, `*extrato*.pdf`, `*statement*.pdf`, `*estado*cuenta*.pdf`, `real-data/`, `.env`)
  and only re-allows `samples/*.pdf`.
- Everything runs locally/self-hosted; no data is sent to third parties.

## Resumen en español

**Personal Finance App** es un gestor de finanzas personales para quien vive en Brasil y también
tiene ingresos en Ecuador (BRL + USD). Importa los PDF de las facturas de tarjeta de crédito
(Santander, Nubank y Diners Club Ecuador), categoriza los movimientos con un motor de reglas
basado en expresiones regulares, concilia el total de la factura, y muestra presupuestos mensuales
con el *ritmo esperado* del mes, el peso de las cuotas/parcelas, un calendario de pagos y KPIs en
dos monedas. Nació para reemplazar hojas de cálculo y análisis manual. Tiene login con Google (BFF),
espacios compartidos con roles y permisos por sección, y una demo pública donde se puede ver la app como
Dueño, Editor o Lector.

Arranque rápido: `cp .env.example .env && docker compose up --build`, luego abrir
http://localhost:8081. Los PDF de `samples/` son **sintéticos**; nunca se deben subir facturas reales.

## Author

**Luis Rocha** — Full Stack Developer (Java / Spring Boot · Angular · AWS · Kubernetes), Certified Scrum Master.

- GitHub: [github.com/luigrocha](https://github.com/luigrocha)

## License

[MIT](LICENSE) © 2026 Luis Rocha
