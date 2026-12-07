# API contract (v1)

Shared contract between `backend/` (Spring Boot) and `frontend/` (Angular). Base path: `/api/v1`. JSON, camelCase. Money as decimal numbers with 2 decimals; currency as ISO code (`BRL`, `USD`). Dates `YYYY-MM-DD`.

> **Since v1.7 every data route lives under `/spaces/{spaceId}`** (see "Spaces (v1.7)" at the end): the paths
> below are relative to `/api/v1/spaces/{spaceId}`, except `/me`, `/auth/**` and `/spaces` itself.

Auth: session cookie after a login with Google, see [Auth (v1.7)](#auth-v17) and ADR 0009.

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
  `pattern`: at most 200 characters, RE2 syntax (matched in linear time with RE2/J: no look-around or back-references); otherwise `400`.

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
Too many requests from one client (ADR 0012: 20/min on `/api/v1/auth/**` and the login redirects, 300/min on the rest of `/api/**`) → `429` with a `Retry-After` header (seconds) and `type …/problems/too-many-requests`. Clients should wait that long; the SPA shows the error like any other.

## Data privacy rule
All seed data, fixtures and sample PDFs are **synthetic**. Names: "Demo User". Card numbers: `4000 XXXX XXXX 0000`. Never commit real statements.

---

# v1.1 additions — "normal month" overview and net worth

## Assets & debts (net worth)
`GET /assets` → `Asset[]`
```json
{ "id": 1, "name": "Emergency fund (CDB)", "type": "CASH", "currency": "BRL", "value": 15000.00,
  "liquidity": "HIGH", "updatedAt": "2026-12-02" }
```
`type`: `CASH | SAVINGS | RETIREMENT | INVESTMENT | DEBT`. `liquidity`: `HIGH | MEDIUM | LOW | VESTING | DEBT`.
Debts are stored with a NEGATIVE `value`. `POST /assets` (body without id/updatedAt) → 201, `PUT /assets/{id}`, `DELETE /assets/{id}` → 204. `updatedAt` is set by the server.

## Dashboard overview ("a normal month")
`GET /dashboard/overview?months=4` — billing basis. The period is the last `months` due-months ending at the due month of the most recent statement.
```json
{
  "period": { "from": "2026-09", "to": "2026-12", "months": 4 },
  "currency": "BRL", "fxUsd": 5.05,
  "normalMonth": { "income": 10500.00, "fixedExpenses": 3000.00, "cardSpending": 8200.00,
                   "expenses": 11200.00, "balance": -700.00, "savingsRate": -0.067 },
  "flow": [
    { "concept": "Salary", "kind": "INCOME", "currency": "BRL", "amountOriginal": 7500.00, "amountBase": 7500.00 },
    { "concept": "Rent", "kind": "FIXED", "currency": "BRL", "amountOriginal": -2300.00, "amountBase": -2300.00 },
    { "concept": "Santander Unique (avg 4 statements)", "kind": "CARD", "currency": "BRL", "amountOriginal": -6000.00, "amountBase": -6000.00 }
  ],
  "cutBack": {
    "items": [ { "category": "ONLINE_SHOPPING", "avgSpent": 1500.00, "limit": 300.00, "savings": 1200.00 } ],
    "totalSavings": 2500.00, "balanceWithCaps": 1800.00
  },
  "kpis": { "onlineShoppingAvg": 1500.00, "futureInstallments": 9000.00, "netWorth": 120000.00,
            "liquidAssets": 15000.00, "reserveMonths": 1.34 }
}
```
Rules:
- `flow` = one INCOME line per scheduled payment of type INCOME, one FIXED line per scheduled payment that is not INCOME/CARD_BILL (negative), and one CARD line per account: average of non-payment transactions of its statements whose due month is in the period, divided by the number of due-months **that account actually has statements for** inside the period (negative).
- `normalMonth.income` = sum INCOME lines; `fixedExpenses` = −sum FIXED; `cardSpending` = −sum CARD; `expenses` = fixed + card; `balance` = income − expenses; `savingsRate` = balance / income (0 when income is 0).
- `cutBack.items`: for every budget whose category average (card transactions in the period, by category, averaged over `months`, plus fixed lines mapped to that category) exceeds the limit; sorted by savings desc. `balanceWithCaps` = balance + totalSavings.
- `kpis.netWorth`, `liquidAssets` and `reserveMonths` are `null` when the member has no `ASSETS VIEW` (ADR 0011).
- `kpis.netWorth` = sum of all assets in base currency; `liquidAssets` = assets with liquidity HIGH; `reserveMonths` = liquidAssets / normalMonth.expenses (2 decimals); `futureInstallments` as in /dashboard/month.
- All amounts in base currency (BRL) unless the field says `Original`; USD converted with `fxUsd`.

---

# v1.2 additions — "mark as paid" and payment register export

## Payment records
A payment record says that a scheduled payment was paid (or an income received) for a given month.
```json
{ "id": 7, "scheduledPaymentId": 3, "name": "Rent", "period": "2026-12", "paidOn": "2026-12-06",
  "amount": 2300.00, "currency": "BRL", "fromAssetId": 1, "note": null }
```
- `GET /payment-records?month=2026-12` → `PaymentRecord[]` for that period (default: current month).
- `POST /scheduled-payments/{id}/pay` body `{ "paidOn": "2026-12-06", "amount": 2300.00, "period": "2026-12", "fromAssetId": 1, "note": "optional" }`
  → `201 PaymentRecord`. All body fields optional: `paidOn` defaults to today, `amount` to the scheduled amount, `period` to the month of `paidOn`, `fromAssetId` to none.
  One record per scheduled payment and period: a second POST for the same pair → `409`.
  `fromAssetId` needs `ASSETS EDIT` on top of `PAYMENTS EDIT` (it changes the asset's value): `403` otherwise; the same
  applies to deleting a record (or a scheduled payment whose records) moved an asset.
  When `fromAssetId` is given, the asset value is adjusted in the asset's currency (converted with the FX rate if needed): decreased for outflows, increased for INCOME. Debts are not touched automatically.
  Implementation notes: if `fromAssetId` is a DEBT the link is stored but the value is not changed; a non-debt asset may go negative after a payment (allowed, no error). Unknown scheduled payment or asset → `404`.
- `DELETE /payment-records/{id}` → `204` and reverts the asset adjustment if one was made.
- `GET /scheduled-payments` items gain `"paidThisMonth": { "recordId": 7, "paidOn": "2026-12-06" } | null` (current month).

## Register export (for syncing with other tools)
- `GET /payment-records/export.csv` → `text/csv` with header `period,paid_on,name,type,amount,currency` (all records, newest first).
  Text cells that start with `=`, `+`, `-`, `@`, tab or CR get a leading `'` so a spreadsheet never runs them as a formula (amounts stay numeric).
- If the property `app.export.dir` is set, the backend also writes that same CSV to `<dir>/registro_pagos.csv` after every create/delete (best effort; failures are logged, never fail the request).

---

# v1.3 additions — savings goals and balance projection

## Savings goals
```json
{ "id": 2, "name": "Beach trip", "kind": "SAVINGS", "currency": "USD", "target": 1500.00, "saved": 450.00,
  "remaining": 1050.00, "progress": 0.3000, "targetMonths": null, "targetDate": "2027-04-01", "monthsLeft": 4,
  "monthlyNeeded": 262.50, "assetId": null, "assetName": null, "savedSource": "MANUAL", "monthlyExpenses": null }
```
- `kind`: `EMERGENCY` (target = `targetMonths` × expenses of a normal month, 3-month average; always BRL) or `SAVINGS` (fixed `targetAmount`).
- `savedSource`: `ASSET` (value of the linked asset, converted to the goal currency), `LIQUID_ASSETS` (EMERGENCY without an asset: all HIGH-liquidity assets) or `MANUAL` (contributions).
- `progress` = saved / target, 4 decimals, capped at 1. `monthsLeft` = months from the current month to `targetDate` (min 1); `monthlyNeeded` = remaining / monthsLeft (rounded up); both null without a date.
- `GET /goals` → `Goal[]`. `POST /goals` → `201 Goal`; `PUT /goals/{id}` → `Goal`; `DELETE /goals/{id}` → `204`.
  Body: `{ "name", "kind", "currency", "targetAmount"?, "targetMonths"? (1..24), "targetDate"?, "assetId"?, "savedAmount"? }`.
  SAVINGS without `targetAmount` or EMERGENCY without `targetMonths` → `400`. Unknown asset → `404`.
- `POST /goals/{id}/contributions` body `{ "amount": 100.00 }` (goal currency; negative = withdrawal, never below 0) → `Goal`.
  Only for MANUAL goals; a goal that follows an asset or liquid assets → `400`.

## Balance projection
- `GET /dashboard/projection?days=90` (7..365) → expected liquid balance day by day, in BRL:
```json
{ "start": "2026-12-06", "days": 90, "currency": "BRL", "fxUsd": 5.05, "startBalance": 1000.00, "endBalance": 4300.00,
  "lowest": { "date": "2026-12-06", "balance": 900.00 }, "firstNegative": null,
  "points": [ { "date": "2026-12-06", "balance": 900.00 } ],
  "events": [ { "date": "2026-12-06", "scheduledPaymentId": 2, "name": "Phone", "type": "UTILITY", "currency": "BRL",
                "amountOriginal": 100.00, "amountBase": -100.00, "overdue": true } ],
  "includesAssets": true }
```
- `startBalance` = HIGH-liquidity assets; `0` with `includesAssets: false` when the member has no `ASSETS VIEW`. Every scheduled payment adds one event per month in the window (day clamped to the month length): INCOME positive, everything else negative.
- Current month: payments already marked as paid are skipped (the cash balance already reflects them); unpaid ones due before today are counted today with `overdue: true`.
- `points` = balance at the end of each day; `lowest` = minimum point; `firstNegative` = first day below zero or null.

---

# v1.4 additions — "Por revisar" inbox

- Transactions gain `"reviewed": true | false`. Imported transactions start with `reviewed: false` (card payments: `true`); rows that existed before v1.4 count as reviewed.
- `GET /transactions?reviewed=false` → the inbox (same filters and order as before).
- `GET /transactions/review/count` → `{ "pending": 7 }`.
- `POST /transactions/review` body `{ "ids": [100, 101], "category": "GROCERIES", "createRule": true }` → the confirmed `Transaction[]` (newest first).
  `ids` 1..500 (duplicates ignored). Without `category` they are only confirmed. With `category` it is set on all of them first; with `createRule: true` one high-priority rule is stored per distinct description so future imports learn it.
  Any id that is unknown or belongs to another user → `404` and nothing changes.
- `PATCH /transactions/{id}` (recategorize) also confirms the transaction.

---

# v1.5 additions — recurring charges

- `GET /recurring?months=6` (3..24) → charges that repeat every month on the cards, detected from purchases
  (installments excluded) dated in the last `months` calendar months:
```json
{ "from": "2026-07", "to": "2026-12", "currency": "BRL", "fxUsd": 5.05, "monthlyTotal": 44.90, "annualTotal": 538.80,
  "priceIncreases": 1,
  "charges": [ { "key": "NETFLIX", "name": "NETFLIX COM", "category": "SUBSCRIPTIONS", "currency": "BRL", "months": 6,
                 "lastDate": "2026-12-06", "amount": 44.90, "previousAmount": 39.90, "priceChange": 0.1253,
                 "missing": false, "amountBase": 44.90, "annualBase": 538.80,
                 "history": [ { "month": "2026-12", "amount": 44.90 } ] } ] }
```
- Grouping: description upper-cased, accents and digits removed, noise words (`COM`, `BR`, `PENDING`, `MEMBERSHIP`, …) dropped, first 3 distinct words. Several charges of the same month are added up; refunds subtract.
- A group is recurring when it appears in **3+ months** and the monthly amounts before its latest month stay within **15% of their median**. `priceChange` is set when the latest month moved **5% or more** against the previous one.
- `missing`: not charged last month or this month, or this month is more than 3 days past the day it used to be charged. Missing charges are not counted in the totals and are listed last.

---

# v1.6 additions — decisions on recurring charges, trips

## Decisions on recurring charges
- Each `RecurringCharge` gains `decision` (`{ "decision": "KEEP"|"CANCEL"|"DOWNGRADE", "newAmount", "note", "decidedOn" }` or null),
  `hint` (`PRICE_UP` | `STOPPED` | `CANCEL_PENDING` = decided CANCEL but charged again on/after that day; null otherwise) and
  `plannedBase` (monthly cost in BRL after the decision: CANCEL = 0, DOWNGRADE = `newAmount` converted).
- `RecurringReport` gains `plannedMonthly`, `plannedSavings` (= monthlyTotal − plannedMonthly) and `budgetLimit` (the SUBSCRIPTIONS budget in BRL, or null).
- `PUT /recurring/decisions` body `{ "key": "NETFLIX", "currency": "BRL", "decision": "DOWNGRADE", "newAmount": 20.90, "note": "plan con anuncios" }` → the decision. DOWNGRADE without `newAmount` → `400`. Replaces an earlier decision for the same key and currency.
- `DELETE /recurring/decisions?key=NETFLIX&currency=BRL` → `204` (back to "not decided").

## Trips
```json
{ "id": 9, "name": "Beach trip", "startDate": "2026-12-16", "endDate": "2027-01-14", "currency": "USD",
  "status": "ONGOING", "day": 6, "totalDays": 30, "expectedShare": 0.2000, "limit": 1200.00, "spent": 240.00,
  "remaining": 960.00, "baseLimit": 6060.00, "baseSpent": 1212.00,
  "lines": [ { "id": 2, "name": "Gifts", "limit": 200.00, "spent": 90.00, "remaining": 110.00, "share": 0.4500, "overPace": true } ] }
```
- `status`: UPCOMING / ONGOING / FINISHED against today; `day` = 0 before the trip; `expectedShare` = day / totalDays.
- A line is `overPace` when `share` > `expectedShare` + 0.10, or over its limit.
- `GET /trips`, `POST /trips` (`201`), `PUT /trips/{id}`, `DELETE /trips/{id}` (`204`, expenses included).
  Body: `{ "name", "startDate", "endDate", "currency", "lines": [ { "id"?, "name", "limit" } ] }` (1..20 lines; end before start → `400`).
  On PUT, lines with `id` are updated, lines without one are added, existing lines left out are removed with their expenses.
- `GET /trips/{id}/expenses` → `[ { "id", "lineId", "lineName", "date", "description", "amount" } ]`, newest first.
- `POST /trips/{id}/expenses` body `{ "lineId", "date", "description", "amount" }` → the updated `Trip`. A line of another trip → `400`.
- `DELETE /trips/{id}/expenses/{expenseId}` → the updated `Trip`.

## Auth (v1.7)

Login with Google done by the backend (ADR 0009). The browser only holds two cookies: `SESSION`
(`HttpOnly; Secure; SameSite=Lax`, the server session) and `XSRF-TOKEN` (readable, the CSRF token). Every
`POST/PUT/PATCH/DELETE` must send the token back in the `X-XSRF-TOKEN` header, otherwise `403`
problem+json. Without a session every `/api/**` endpoint (except `GET /auth/providers`) answers
`401 application/problem+json` — never a redirect:
```json
{ "type": "https://personal-finance.luigrocha.dev/problems/unauthorized", "title": "Unauthorized", "status": 401, "detail": "Authentication required" }
```

`GET /auth/providers` (public) → login methods the server offers:
```json
{ "google": true, "devLogin": false, "demo": false }
```
`demo: true` means there is no real login (backend in `permit-all` mode, or the static demo): every request
is the demo user.

`GET /oauth2/authorization/google` (outside `/api`, a full-page navigation) → `302` to Google. Google
redirects to `/login/oauth2/code/google`; on success the backend creates the session and redirects to
`app.frontend-url` (`/`), on failure to `<frontend>/login?error=oauth`.

`GET /me` → the logged-in user
```json
{ "id": 1, "name": "Demo User", "email": "you@example.com", "displayName": "Ana Example",
  "avatarUrl": "https://lh3.googleusercontent.com/…", "baseCurrency": "BRL" }
```
`displayName` falls back to `name`; `email` and `avatarUrl` may be `null`.

`POST /auth/logout` (CSRF header required) → `204`; the session is invalidated and `SESSION` / `XSRF-TOKEN`
are deleted. Without a session it is also `204`.

`POST /auth/dev-login` — **only with `app.security.mode=dev-login`** (local development / E2E; the backend
refuses to start with it in production; otherwise the endpoint does not exist). Body `{ "email": "ana@example.com" }`
→ `200` `Me` and a new session; logs in as the user with that email or creates it. `400` invalid email,
`403` missing CSRF header.

First login of a Google account: the user linked to its `sub`; else, if the verified email equals
`app.bootstrap.owner-email`, the existing user `app.demo-user-id` (the owner keeps his data); else a new user
(event `UserSignedUp`, which creates the user's personal space).

# v1.7 — Spaces (multi-tenancy)

A space ("espacio") is the boundary of the data ([ADR 0010](adr/0010-spaces-tenancy.md)). Every user has a
personal space; shared spaces have members. **All data routes moved** from `/api/v1/<resource>` to
`/api/v1/spaces/{spaceId}/<resource>` (accounts, assets, budgets, category-rules, dashboard, goals,
scheduled-payments, payment-records and their export, recurring, statements and import, transactions, trips).
Bodies and responses are unchanged. A space the caller is not a member of (or that does not exist) is
**404** for every route under it, never 403.

## Spaces
`GET /spaces` → the caller's spaces, personal first
```json
[{ "id": 1, "name": "Personal", "personal": true, "baseCurrency": "BRL", "role": "OWNER" },
 { "id": 7, "name": "Casa (compartido)", "personal": false, "baseCurrency": "BRL", "role": "OWNER" }]
```
`role`: `OWNER | ADMIN | EDITOR | VIEWER` (the caller's role; what each role may do: "Permissions (v1.8)").

`POST /spaces` `{ "name": "Casa", "baseCurrency": "BRL" }` → `201` + `Location`, a shared space with the
caller as `OWNER`. It starts with a copy of the default categorization rules and no other data.

`GET /spaces/{spaceId}` → the space with the caller's role.

`PATCH /spaces/{spaceId}` `{ "name": "Casa 2027" }` → the renamed space. Owners and admins only (`403`).

`DELETE /spaces/{spaceId}` → `204`; deletes the space **and all its data**. Only the owner (`403`
otherwise); a personal space cannot be deleted (`409`).

## Moved routes (v1.6 → v1.7)
| Before | Now |
|---|---|
| `/api/v1/accounts` | `/api/v1/spaces/{spaceId}/accounts` |
| `/api/v1/assets[/{id}]` | `/api/v1/spaces/{spaceId}/assets[/{id}]` |
| `/api/v1/budgets[/{category}]` | `/api/v1/spaces/{spaceId}/budgets[/{category}]` |
| `/api/v1/category-rules` | `/api/v1/spaces/{spaceId}/category-rules` |
| `/api/v1/dashboard/{month,trend,overview,projection}` | `/api/v1/spaces/{spaceId}/dashboard/...` |
| `/api/v1/goals[/{id}[/contributions]]` | `/api/v1/spaces/{spaceId}/goals/...` |
| `/api/v1/scheduled-payments[/{id}[/pay]]` | `/api/v1/spaces/{spaceId}/scheduled-payments/...` |
| `/api/v1/payment-records[/{id}, /export.csv]` | `/api/v1/spaces/{spaceId}/payment-records/...` |
| `/api/v1/recurring[/decisions]` | `/api/v1/spaces/{spaceId}/recurring/...` |
| `/api/v1/statements[/import]` | `/api/v1/spaces/{spaceId}/statements/...` |
| `/api/v1/transactions[/{id}, /review, /review/count]` | `/api/v1/spaces/{spaceId}/transactions/...` |
| `/api/v1/trips[/{id}[/expenses[/{expenseId}]]]` | `/api/v1/spaces/{spaceId}/trips/...` |
| `/api/v1/me` | unchanged |

# v1.8 — Permissions

Roles, per-section overrides and visible accounts ([ADR 0011](adr/0011-roles-and-permissions.md)).
Sections: `DASHBOARD | TRANSACTIONS | IMPORT | BUDGETS | PAYMENTS | ASSETS | PLANNING | ACCOUNTS | MEMBERS`;
levels `NONE < VIEW < EDIT`. A member whose level is too low gets **403** (`application/problem+json`, type
`.../problems/forbidden`); a non-member still gets 404. Ids of accounts the member cannot see (and of
transactions, statements and scheduled payments of those accounts) behave like ids of another space: lists skip
them and writes that name them are **404**.

## Required level per route (under `/api/v1/spaces/{spaceId}`)
| Route | Read (GET) | Write |
|---|---|---|
| `/accounts` | any data section ≥ VIEW | `ACCOUNTS EDIT` |
| `/assets[/{id}]` | `ASSETS VIEW` (no supporting read) | `ASSETS EDIT` |
| `/goals[/{id}[/contributions]]` | `ASSETS VIEW` | `ASSETS EDIT` |
| `/budgets[/{category}]`, `/category-rules` | `BUDGETS VIEW` | `BUDGETS EDIT` |
| `/dashboard/trend` | `DASHBOARD VIEW` | — |
| `/dashboard/month` | `DASHBOARD`, `BUDGETS`, `PAYMENTS` or `ASSETS` VIEW | — |
| `/dashboard/overview` | `DASHBOARD` or `ASSETS` VIEW (asset KPIs `null` without `ASSETS VIEW`) | — |
| `/dashboard/projection` | `DASHBOARD` or `PAYMENTS` VIEW (starts at 0 without `ASSETS VIEW`) | — |
| `/scheduled-payments[/{id}]` | `PAYMENTS` or `DASHBOARD` VIEW | `PAYMENTS EDIT` |
| `/scheduled-payments/{id}/pay`, `/payment-records[/{id}, /export.csv]` | `PAYMENTS VIEW` | `PAYMENTS EDIT`; with `fromAssetId` (or deleting a record that moved an asset) also `ASSETS EDIT`, else 403 |
| `/recurring[/decisions]`, `/trips/...` | `PLANNING VIEW` | `PLANNING EDIT` |
| `/statements` | `IMPORT` or `TRANSACTIONS` VIEW | — |
| `/statements/import` | — | `IMPORT EDIT` |
| `/transactions`, `/transactions/review/count` | `TRANSACTIONS VIEW` (count also `DASHBOARD`) | — |
| `/transactions/review`, `PATCH /transactions/{id}` | — | `TRANSACTIONS EDIT` |
| `/` (the space) | member | rename `MEMBERS EDIT`; delete owner only |
| `/me` | member | — |
| `/members` | `MEMBERS VIEW` | `PATCH` `MEMBERS EDIT`; `DELETE` yourself: member, others: `MEMBERS EDIT` |

## My permissions
`GET /spaces/{spaceId}/me`
```json
{ "memberId": 12, "role": "EDITOR",
  "effective": { "DASHBOARD": "VIEW", "TRANSACTIONS": "EDIT", "IMPORT": "EDIT", "BUDGETS": "EDIT",
                 "PAYMENTS": "EDIT", "ASSETS": "VIEW", "PLANNING": "EDIT", "ACCOUNTS": "NONE", "MEMBERS": "NONE" },
  "accountScope": "SELECTED", "accountIds": [3] }
```
`accountIds` is empty when `accountScope` is `ALL`.

## Members
`GET /spaces/{spaceId}/members` → every member, oldest first
```json
[{ "memberId": 12, "userId": 5, "displayName": "Ana Ejemplo", "email": "ana@example.com", "avatarUrl": null,
   "role": "EDITOR", "overrides": { "PLANNING": "NONE" }, "accountScope": "SELECTED", "accountIds": [3],
   "effective": { "DASHBOARD": "VIEW", "...": "..." } }]
```
`overrides` only lists levels that differ from the role's defaults.

`PATCH /spaces/{spaceId}/members/{memberId}` `{ "role"?, "overrides"?, "accountScope"?, "accountIds"? }` → the
updated member. Absent fields stay as they are; `overrides` replaces all the overrides (`{}` clears them);
`accountScope: "SELECTED"` needs `accountIds` (accounts of this space the caller can see).
Errors: `400` override of `MEMBERS`, or overrides/selection on an `OWNER`; `403` granting a role or level above your
own, "all accounts" while you are restricted, or an admin changing an owner; `404` unknown member or account;
`409` the last owner stepping down.

`DELETE /spaces/{spaceId}/members/{memberId}` → `204`. Your own member id = leave the space (any role). Removing
someone else needs `MEMBERS EDIT`, and only an owner removes an owner. The last owner cannot leave (`409`).
Removal and role changes apply to the member's next request.

# v1.9 — Invitations and audit (ADR 0013)

[ADR 0013](adr/0013-invitations-and-audit.md). Only shared spaces can be shared: a personal space answers `409`.
The role rule of v1.8 is now level-based: a member other than an owner may only give (by invitation or role change)
a role whose default level in **every** section is within their own effective level, never `OWNER`. An owner grants
anything. Example: an `ADMIN` whose `ASSETS` was lowered to `VIEW` can no longer grant `ADMIN` (`403`), only
`EDITOR`/`VIEWER`.

Member edits (`PATCH /members/{id}`) are also checked on the **result**: a member other than an owner cannot edit
itself (`403`, it can only leave), and after the change every section of the target must be within the editor's own
level (`403`), including levels raised indirectly by removing overrides or changing the role.

## Required level per route (additions)
| Route | Read (GET) | Write |
|---|---|---|
| `/spaces/{spaceId}/invitations[/{id}]` | `MEMBERS VIEW` | create / revoke `MEMBERS EDIT` |
| `/spaces/{spaceId}/audit` | `MEMBERS VIEW` | — |
| `POST /invitations/preview`, `POST /invitations/accept` (token in the body) | — | any logged-in user (not under a space; strict rate limit: 20/min per IP); CSRF |
| `POST /auth/pending-invitation` (token in the body) | — | public (before the login); CSRF; strict rate limit |

## Invitations (managers)
`POST /spaces/{spaceId}/invitations` `{ "email", "role", "accountScope"?: "ALL" | "SELECTED", "accountIds"? }` →
`201`
```json
{ "id": 7, "email": "carla@example.com", "role": "VIEWER", "accountScope": "ALL", "accountIds": [],
  "status": "PENDING", "invitedBy": "Ana Ejemplo", "createdAt": "2026-12-07T10:00:00Z",
  "expiresAt": "2026-12-14T10:00:00Z", "acceptedAt": null,
  "link": "https://app.example.com/invitacion/3q2-7wK…(43 chars)" }
```
`link` is `${app.frontend-url}/invitacion/{token}` and is returned **only here** (the server keeps only the
token's SHA-256). The email is stored lower-cased. A new invitation to an email with a pending one replaces it
(the old link stops working). With `app.mail.enabled=true` and `spring.mail.host` set, the link is also emailed
(plain text). Errors: `400` invalid email / missing role / owner with a selection / `SELECTED` without accounts;
`403` a role you may not grant, "all accounts" while restricted; `404` an account of another space or hidden;
`409` personal space, or the email belongs to a member already; `429` (`Retry-After`, `"reason":
"SPACE_DAILY_LIMIT" | "USER_DAILY_LIMIT"`) after 20 invitations from the space, or 50 from the same inviting user
in any spaces, in the last 24 hours (revoked and replaced ones count). The email never carries user text in its
subject ("Te invitaron a un espacio en Finanzas personales"); names in the body are stripped of control characters
and cut to 80 characters.

`GET /spaces/{spaceId}/invitations` → pending ones plus those accepted, revoked or expired in the last 30 days,
newest first (`link` is always `null`). `status`: `PENDING | ACCEPTED | REVOKED | EXPIRED` (a pending one past
`expiresAt` is `EXPIRED`).

`DELETE /spaces/{spaceId}/invitations/{id}` → `204`. `403` for an invitation with a role you could not grant (an
admin never revokes an owner's invitation); `409` when it is no longer pending.

**Invitations follow their inviter's rights.** When a member is removed, leaves, or gets a lower role, fewer section
levels or fewer accounts, their pending invitations they could no longer create are revoked at once (audit
`INVITATION_REVOKED` with no actor and the summary "Se revocó automáticamente…").

## Invitations (invitee)
The token never travels in a URL of the API (URLs end up in access logs): it goes in a JSON body. The browser link
`/invitacion/{token}` is the SPA, which keeps the token in the tab's `sessionStorage` and replaces the URL by
`/invitacion` at once; nginx does not log `/invitacion/` and serves it with `Referrer-Policy: no-referrer`.

`POST /invitations/preview` `{ "token" }` → preview
```json
{ "spaceName": "Casa", "invitedBy": "Ana Ejemplo", "role": "EDITOR", "email": "c***@example.com",
  "expiresAt": "2026-12-14T10:00:00Z", "status": "PENDING" }
```
Unknown, malformed or revoked link: `404` (nothing about the space). Expired or used: `410` with
`"reason": "EXPIRED" | "ACCEPTED"`, nothing about the space either. The inviter is no longer a member who could
grant it: `410` `"reason": "INVITER_NO_LONGER_ALLOWED"`.

`POST /invitations/accept` `{ "token" }` → `200` the space (`{ id, name, personal, baseCurrency, role }`). The
logged-in user's **verified** email (Google `email_verified`; the dev-login email) must equal the invited one,
case-insensitively, else `403` with `"reason": "EMAIL_MISMATCH", "invitedEmail": "c***@example.com"`. Already a
member: `409`. Expired / already used: `410`. Inviter removed or no longer allowed to grant this role / these
accounts: `410` `"reason": "INVITER_NO_LONGER_ALLOWED"`, and the invitation is revoked (later: `404`). Single use
even with concurrent requests (conditional update on `status = 'PENDING'`). The new member gets the invited role and
account scope.

`POST /auth/pending-invitation` `{ "token" }` → `204`, also without a session. Called by the invitation page right
before it sends a logged-out user to the login: the server keeps the token's SHA-256 in the HTTP session (the id
changes at login, the attribute stays). Nothing is looked up (the answer is the same for any well-formed token);
malformed: `400`. When `app.security.allowed-emails` restricts sign-ups, a **new** account for an email not on the
list is created only if the login carries such a pending invitation that is still pending, was sent to exactly the
verified login email, and whose inviter can still grant it; an invitation that merely exists for the email lets
nobody in. Existing users are not affected. No-op in `permit-all`.

## Audit log
`GET /spaces/{spaceId}/audit?limit=50&before={id}` → newest first; `limit` 1–100 (default 50), `before` = id of the
last entry already shown.
```json
[{ "id": 41, "at": "2026-12-07T10:00:00Z", "actor": { "userId": 5, "displayName": "Ana Ejemplo" },
   "action": "INVITATION_CREATED", "targetType": "INVITATION", "targetId": 7,
   "summary": "Invitó a c***@example.com como Lector" }]
```
`action`: `MEMBER_ROLE_CHANGED`, `MEMBER_PERMISSIONS_CHANGED`, `MEMBER_ACCOUNTS_CHANGED`, `MEMBER_REMOVED`,
`MEMBER_LEFT`, `INVITATION_CREATED`, `INVITATION_REVOKED`, `INVITATION_ACCEPTED`, `SPACE_RENAMED`,
`STATEMENT_IMPORTED` (transaction count only), `SCHEDULED_PAYMENT_DELETED`, `TRIP_DELETED` (ids only).
`summary` is written by the server in Spanish. Entries store metadata only — never amounts, descriptions or full
emails — and are deleted with the space. Entries that name an account (`STATEMENT_IMPORTED`) are left out for a
reader who cannot see that account; a page is still filled up to `limit` from older entries.

