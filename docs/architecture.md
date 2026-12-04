# Architecture

Monorepo with an Angular PWA (`frontend/`) talking to a Spring Boot REST API (`backend/`) backed by
PostgreSQL. See the [README](../README.md#architecture) for the container view and
[`api-contract.md`](api-contract.md) for the endpoints.

## Domain model

```mermaid
erDiagram
    USER ||--o{ ACCOUNT : owns
    USER ||--o{ CATEGORY_RULE : defines
    USER ||--o{ BUDGET : sets
    USER ||--o{ SCHEDULED_PAYMENT : plans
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
    ACCOUNT {
        bigint id PK
        bigint user_id FK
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
        bigint user_id FK
        string pattern "regex, e.g. AMAZON|SHOPEE"
        enum category
        int priority
    }
    BUDGET {
        bigint id PK
        bigint user_id FK
        enum category UK
        decimal monthly_limit
        char3 currency
    }
    SCHEDULED_PAYMENT {
        bigint id PK
        bigint user_id FK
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
    FE->>C: POST /api/v1/statements/import (multipart)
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
