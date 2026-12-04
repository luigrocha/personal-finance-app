# API contract (v1)

Shared contract between `backend/` (Spring Boot) and `frontend/` (Angular). Base path: `/api/v1`. JSON, camelCase. Money as decimal numbers with 2 decimals; currency as ISO code (`BRL`, `USD`). Dates `YYYY-MM-DD`.

Auth: for the MVP a single demo user. The backend exposes `GET /api/v1/me` → `{ "id": 1, "name": "Demo User", "baseCurrency": "BRL" }`. Security is prepared (Spring Security) but `dev` profile permits all. OAuth2 (Google) is a later step (see docs/adr).

## Accounts
`GET /accounts` → `Account[]`
```json
{ "id": 1, "name": "Santander Unique", "type": "CREDIT_CARD", "institution": "SANTANDER", "currency": "BRL", "owner": "SELF" }
```
`type`: `CHECKING | SAVINGS | CREDIT_CARD | INVESTMENT`. `institution`: `SANTANDER | NUBANK | DINERS_EC | MERCADO_PAGO | OTHER`. `owner`: `SELF | PARTNER`.

## Statements (invoices) — PDF import
`POST /statements/import` multipart: `file` (PDF), `institution` (`SANTANDER | NUBANK | DINERS_EC`), `accountId`.
→ `201` `StatementSummary`
```json
{ "id": 10, "accountId": 1, "institution": "SANTANDER", "dueDate": "2026-12-07", "closingDate": "2026-11-30",
  "total": 3456.78, "currency": "BRL", "transactionCount": 42, "reconciled": true, "warnings": [] }
```
`reconciled` = parser checked that previous balance + movements = total.
`GET /statements?accountId=` → `StatementSummary[]`

## Transactions
`GET /transactions?from=&to=&accountId=&category=` → `Transaction[]`
```json
{ "id": 100, "accountId": 1, "statementId": 10, "date": "2026-11-12", "description": "AMAZON MARKETPLACE",
  "amount": 129.90, "currency": "BRL", "category": "ONLINE_SHOPPING",
  "installment": { "number": 2, "total": 6 }, "kind": "INSTALLMENT" }
```
`kind`: `PURCHASE | INSTALLMENT | NEW_INSTALLMENT_PURCHASE | FEE | INTEREST | PAYMENT | REFUND`. `installment` nullable.
`PATCH /transactions/{id}` body `{ "category": "GROCERIES" }` → updated `Transaction` (manual recategorization; optionally creates a rule).

## Categories
Enum, with labels in Spanish on the frontend:
`ONLINE_SHOPPING, GROCERIES, CLOTHING, DINING_OUT, TRANSPORT, SUBSCRIPTIONS, UTILITIES, HEALTH, RENT, CONDO, TRAVEL, EDUCATION, PERSONAL_CARE, INSTALLMENT_PLAN, FEES_INTEREST, OTHER`.

`GET /category-rules` → `CategoryRule[]` `{ "id": 1, "pattern": "AMAZON|SHOPEE|MERCADOLIVRE", "category": "ONLINE_SHOPPING", "priority": 10 }`
`POST /category-rules` same body without id → created.

## Budgets (monthly caps)
`GET /budgets` → `Budget[]` `{ "id": 1, "category": "ONLINE_SHOPPING", "monthlyLimit": 300.00, "currency": "BRL" }`
`PUT /budgets/{category}` body `{ "monthlyLimit": 300.00 }` → `Budget`

## Dashboard
`GET /dashboard/month?month=2026-12` → `MonthSummary`
```json
{ "month": "2026-12", "currency": "BRL", "fxUsd": 5.05,
  "income": 10500.00, "expenses": 11250.40, "balance": -750.40, "savingsRate": -0.071,
  "budgets": [ { "category": "ONLINE_SHOPPING", "spent": 1250.00, "limit": 300.00, "pctUsed": 4.17, "expectedPct": 0.13 } ],
  "byCategory": [ { "category": "GROCERIES", "amount": 980.25 } ],
  "futureInstallments": 4200.00 }
```
`expectedPct` = day of month / days in month (for the current month; 1.0 for past months).

`GET /dashboard/trend?months=12` → `[ { "month": "2026-01", "total": 5100.00, "installmentsPrevious": 1800.00, "installmentsNew": 700.00, "upfront": 2600.00 } ]`

## Payments calendar
`GET /scheduled-payments` → `ScheduledPayment[]`
```json
{ "id": 1, "name": "Tarjeta Santander", "dayOfMonth": 7, "amount": 5000.00, "currency": "BRL", "accountId": 1, "type": "CARD_BILL" }
```
`type`: `CARD_BILL | RENT | UTILITY | SUBSCRIPTION | INCOME | OTHER`. `POST`, `PUT /{id}`, `DELETE /{id}` standard CRUD.

## Errors
RFC 7807 `application/problem+json` (`type`, `title`, `status`, `detail`). Unknown PDF layout → `422` with `title: "Unsupported statement layout"`.

## Data privacy rule
All seed data, fixtures and sample PDFs are **synthetic**. Names: "Demo User". Card numbers: `4000 XXXX XXXX 0000`. Never commit real statements.
