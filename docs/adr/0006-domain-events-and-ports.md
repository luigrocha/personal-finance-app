# 6. Domain events and ports between modules

Date: 2026-12-06

## Status

Accepted

## Context

`schedule` showed "paid this month" by reading `payment`'s repository, and `payment` read
`schedule`'s repository: a cycle. Deleting a scheduled payment relied on the foreign key cascade, so
the records disappeared **without reverting the asset adjustments** they had made — a data bug.
The payment service also wrote `registro_pagos.csv` itself through a manual transaction synchronization.

## Decision

- **Dependency inversion**: `schedule` defines the port `PaymentStatusLookup`; `payment` implements it.
  `payment` → `schedule` is the only allowed direction.
- **`ScheduledPaymentDeleted`** is published by `schedule` before deleting. `payment` listens with a
  plain `@EventListener` (same transaction) and undoes each record, reverting its asset delta.
- **`PaymentRegisterChanged`** is published on pay/undo. A `@TransactionalEventListener(AFTER_COMMIT)`
  writes the CSV in a new read-only transaction.
- Events are in-process Spring application events; no broker.

## Consequences

- The cycle is gone (checked by ArchUnit) and the asset bug is fixed, with unit tests for both.
- Events are not persisted: if the process dies right after commit, the CSV is rewritten on the next
  change. Acceptable because the file is a derived export, not a source of truth.
