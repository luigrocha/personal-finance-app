# 5. Modular monolith with rules enforced by the build

Date: 2026-12-06

## Status

Accepted

## Context

The backend grew to 15 packages. Reviews found two smells: one package cycle (`payment` ↔ `schedule`)
and several modules reading other modules' repositories directly (dashboard, recurring, projection,
statement import). Conventions written in a README erode; the next feature would add another one.
Microservices are out of scope for a single-user app.

## Decision

- Keep one deployable, organised as **modules = top-level packages**.
- A module exposes a small API (`*Service` for use cases, `*Queries` for reads used by other modules).
  Repositories are internal.
- Enforce it with **ArchUnit** tests that run in `mvn verify` (and CI): no cycles, repositories
  only inside their module, `common` independent, nothing depends on `demo`, thin controllers that
  return DTOs, no field injection.
- In the frontend, ESLint `no-restricted-imports` forbids feature → feature and core/shared → feature.

Spring Modulith was considered; it gives the same checks plus event publication registry, but adds
a dependency and conventions (`internal` sub-packages) that would mean moving most files. ArchUnit
covers what is needed with ~100 lines.

## Consequences

- A violation fails the build with a message that says how to fix it.
- Extracting a module later (e.g. statement import as a worker) is a change of transport, not of design.
- Small cost: each read another module needs is a method on a `*Queries` class.
