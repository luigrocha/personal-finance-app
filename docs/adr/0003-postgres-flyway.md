# 3. PostgreSQL with Flyway migrations

Date: 2026-12-04

## Status

Accepted

## Context

The data is relational (accounts → statements → transactions, rules, budgets) and money must be
exact. Dashboards need aggregations by month, category and installment status. The schema will
evolve as banks and features are added, and the app must be runnable by anyone via Docker.

## Decision

- Use **PostgreSQL 16** as the only datastore; money as `NUMERIC(14,2)` + ISO currency column.
- Manage the schema exclusively with **Flyway** versioned migrations
  (`backend/src/main/resources/db/migration/V{n}__*.sql`); Hibernate runs with `ddl-auto=validate`.
- Seed demo data (synthetic only) through a dedicated migration/profile.
- Tests run against a real PostgreSQL (container) rather than an in-memory DB.

## Consequences

- Schema changes are reviewable SQL, reproducible across dev, CI and prod.
- `GROUP BY`/window functions make the monthly trend and installment forecast cheap.
- Requires Docker locally (`docker-compose.dev.yml`) and in CI for integration tests.
- Migrations are forward-only; mistakes are fixed with a new migration, never by editing applied ones.
