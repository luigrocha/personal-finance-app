# Personal Finance — Backend

Spring Boot 3.5 / Java 21 REST API that imports credit-card statement **PDFs** from Brazilian and
Ecuadorian banks, categorizes every line with a regex rules engine, checks that the statement
reconciles, and serves budgets, a monthly dashboard and a payments calendar to the Angular frontend.

The API is defined in [`../docs/api-contract.md`](../docs/api-contract.md) (base path `/api/v1`).
Swagger UI: <http://localhost:8080/swagger-ui.html>.

## Run it

```bash
./mvnw spring-boot:run          # profile dev: in-memory H2 + synthetic demo data, no auth
APP_SECURITY_MODE=dev-login ./mvnw spring-boot:run   # same, with a password-less login by email
./mvnw verify                   # unit, slice and integration tests + JaCoCo report (target/site/jacoco)
```

With Docker (PostgreSQL required):

```bash
docker build -t personal-finance-backend .
docker run -p 8080:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://host.docker.internal:5432/finance \
  -e SPRING_DATASOURCE_USERNAME=finance -e SPRING_DATASOURCE_PASSWORD=secret \
  personal-finance-backend
```

## Profiles and configuration

| Profile | Database | Security | Notes |
|---------|----------|----------|-------|
| `dev` (default) | H2 in PostgreSQL mode, or Postgres if `SPRING_DATASOURCE_URL` is set | permit all (or `APP_SECURITY_MODE`) | Includes `demo`; H2 console at `/h2-console`; CORS for `http://localhost:4200` |
| `demo` | — | — | Seeds synthetic accounts, scheduled payments and ~3 months of transactions (only if the DB is empty) |
| `prod` | PostgreSQL via `SPRING_DATASOURCE_URL/USERNAME/PASSWORD` | Google login (session cookie) | Swagger off unless `SWAGGER_ENABLED=true` |
| `test` | H2 | permit all | Used by the test suite |

| Property | Env var | Default |
|----------|---------|---------|
| `app.fx.usd` | `APP_FX_USD` | `5.05` (USD to BRL rate for the dashboard) |
| `app.cors.allowed-origins` | `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:4200` |
| `app.security.mode` | `APP_SECURITY_MODE` | `permit-all` in dev, `oauth` otherwise (`dev-login` for local login tests) — ADR 0009 |
| `app.security.google.client-id` / `client-secret` | `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | empty (required by `oauth`) |
| `app.bootstrap.owner-email` | `APP_OWNER_EMAIL` | empty; this Google email takes over user `app.demo-user-id` on first login |
| `app.frontend-url` | `APP_FRONTEND_URL` | `http://localhost:4200` (redirect after login) |
| `spring.session.timeout` | `SESSION_TIMEOUT` | `30d` of inactivity |

The schema is owned by Flyway (`V1__schema.sql`, `V2__reference_data.sql` with category rules and
budgets); Hibernate only validates it.

## Architecture

```
dev.luigrocha.finance
├── account      accounts of the current user
├── statement    PDF import pipeline + StatementParser strategy
│   └── parser   SantanderStatementParser, NubankStatementParser, DinersEcStatementParser
├── transaction  search (JPA Specifications) and manual recategorization
├── category     regex rules engine (priority, accent/case-insensitive) + rules API
├── budget       monthly caps per category
├── dashboard    month summary and 12-month trend (read model)
├── schedule     payments calendar (card bills, rent, income...)
├── user         /me, CurrentUser, login (Google OIDC provisioning, dev-login, /auth/providers)
├── demo         synthetic data seeder (profile demo)
└── common       config (security, CORS, OpenAPI, clock), RFC 7807 errors, money/FX
```

Each package follows controller → service → repository. Controllers only exchange records (DTOs);
entities never leave the service layer. Aggregates reference each other by id.

### Import pipeline

`POST /api/v1/statements/import` → `PdfTextExtractor` (PDFBox, text sorted by position) →
`StatementParser` chosen by institution → `ParsedStatement` → rules engine assigns categories →
reconciliation check (`previous balance + movements ≈ total`, tolerance 0.01; mismatches are
returned as `warnings` with `reconciled: false`) → statement and transactions stored in one DB
transaction. A layout the parser does not recognize returns **422** `Unsupported statement layout`;
importing the same statement twice returns **409**.

Conventions: positive amounts are debits and negative amounts are credits. Installment `n/m` is
`NEW_INSTALLMENT_PURCHASE` when `n = 1`, otherwise `INSTALLMENT`. Santander and Diners print the
original purchase date on installment lines, so the parser books installment `n` at
`purchaseDate + (n − 1) months`.

## Adding a bank parser

1. Add the institution to `account.Institution` (and to the API contract).
2. Write a **synthetic** text fixture in `src/test/resources/fixtures/` that mirrors the bank's layout.
3. Implement `StatementParser` as a `@Component`:
   ```java
   @Component
   public class MyBankStatementParser implements StatementParser {
       public boolean supports(Institution i) { return i == Institution.MY_BANK; }
       public ParsedStatement parse(String text) { /* use ParsingSupport helpers */ }
   }
   ```
   Use `ParsingSupport.require(...)` for mandatory header fields (it throws
   `UnsupportedStatementLayoutException`, mapped to 422), `parseAmount`, `inferDate` and `classify`.
4. Add a unit test like `SantanderStatementParserTest`: header, line count, kinds, installments and
   `isReconciled()`.

`StatementImportService` receives every `StatementParser` bean, so no other wiring is needed.

## Tests

* Parser unit tests that run against text fixtures (`*StatementParserTest`, `ParsingSupportTest`)
* Rules engine: pure unit test plus the Flyway-seeded rules on H2 (`SeededCategoryRulesTest`)
* `DashboardServiceTest`: FX conversion, budgets, expected pace, future installments, trend
* `@WebMvcTest` slices for controllers, covering the JSON contract and ProblemDetail errors
* `StatementImportIntegrationTest`: builds a real PDF in memory, uploads it and checks the dashboard
* `PostgresIntegrationTest`: Testcontainers PostgreSQL, **skipped automatically without Docker**

## Data privacy

All fixtures and seed data are synthetic ("Demo User", card `4000 XXXX XXXX 0000`). Never commit
real statements.
