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
  user[(user: CurrentUser)]
  space --> user
```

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

The frontend applies the same idea with ESLint `no-restricted-imports`: a `features/*` folder never
imports another feature, and `core/` and `shared/` never import features.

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
