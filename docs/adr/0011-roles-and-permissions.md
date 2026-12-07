# 11. Roles and permissions inside a space

Date: 2026-12-07

## Status

Accepted (phase 3 of the multi-user plan; invitations are phase 4)

## Context

Phase 2 made the space the boundary of the data and stored a role per member, but only "only the owner deletes,
owners and admins rename" was checked. A shared space needs finer rules: a partner who records payments but does
not touch the net worth, a relative who only sees one card, a read-only accountant.

## Decision

- **Effective permission = role defaults → per-section overrides → visible accounts.** Computed once per request,
  lazily, in `CurrentSpace.permissions()` (`EffectivePermissions`), and never cached across requests: a role change
  or a removal applies to the member's next request.
- **Sections** (`Section`): `DASHBOARD` (resumen y proyección), `TRANSACTIONS` (movimientos, "Por revisar"),
  `IMPORT`, `BUDGETS` (presupuestos y reglas), `PAYMENTS` (pagos programados y registro), `ASSETS` (patrimonio y
  metas), `PLANNING` (recurrentes y viajes), `ACCOUNTS` (crear/editar cuentas), `MEMBERS`. **Levels**
  (`AccessLevel`): `NONE < VIEW < EDIT`.
- **Role defaults** (`SpaceRole.defaultLevel`):

  | Section | OWNER | ADMIN | EDITOR | VIEWER |
  |---|---|---|---|---|
  | DASHBOARD | VIEW | VIEW | VIEW | VIEW |
  | TRANSACTIONS | EDIT | EDIT | EDIT | VIEW |
  | IMPORT | EDIT | EDIT | EDIT | NONE |
  | BUDGETS | EDIT | EDIT | EDIT | VIEW |
  | PAYMENTS | EDIT | EDIT | EDIT | VIEW |
  | ASSETS | EDIT | EDIT | VIEW | VIEW |
  | PLANNING | EDIT | EDIT | EDIT | VIEW |
  | ACCOUNTS | EDIT | EDIT | NONE | NONE |
  | MEMBERS | EDIT | EDIT | NONE | NONE |

- **Overrides** (`member_permission`, Flyway V10) change the level of one of the eight data sections for one member,
  up or down. `MEMBERS` is never overridden (it follows the role). An override equal to the role default is not
  stored.
- **Account scope** (`space_member.account_scope`: `ALL | SELECTED`, plus `member_account`). One place:
  `CurrentSpace.visibleAccountIds()` (`Optional<Set<Long>>`, empty = all). `AccountService.currentSpaceAccounts()`
  and `AccountService.require()` apply it, and every module that reads account-linked data starts from them
  (transactions, statements, dashboard month/trend/overview, recurring detection, budgets' spent amounts, review
  count). Scheduled payments charged to a hidden account are hidden too (list, pay, update, delete, projection,
  dashboard fixed costs and incomes, payment records and the CSV export). A write that names a hidden account is
  **404**, exactly like an id of another space. **Assets and goals are not filtered** (they are not accounts);
  a member who must not see them gets `ASSETS = NONE`, which hides them everywhere: the asset list, goals, the
  dashboard's net worth / liquid reserve KPIs (`null`) and the projection's starting balance (it starts at 0,
  `includesAssets: false`). Since the security review of 2026-12-07 (#3) there is no supporting read for assets.
- **Moving money in or out of an asset is an asset write**: paying a scheduled payment with `fromAssetId`, deleting a
  payment record that adjusted an asset, or deleting a scheduled payment whose records did, needs `ASSETS EDIT` on top
  of `PAYMENTS EDIT` (403 otherwise; checked in `PaymentRecordService` because it depends on the body). The payments
  page offers "pay from an asset" only with `ASSETS EDIT` (security review #4).
- **Enforcement**: `@RequiresPermission(section = {...}, level = ...)` on every space-scoped handler (any listed
  section at that level is enough), checked by `PermissionInterceptor`, registered right after
  `SpaceAccessInterceptor`. The member exists, so an insufficient level is **403** problem+json (404 stays for
  non-members). Handlers where membership alone is enough (read the space, read my permissions, leave the space,
  delete the space — the service checks ownership) carry `@RequiresMembership("why")`. A space-scoped handler with
  neither annotation is refused at runtime (fail closed) and rejected at build time by the ArchUnit rule
  `spaceHandlersDeclareTheirPermission`.
- **Supporting reads** are granted to the pages that need them, so a page never breaks because of a neighbouring
  section: the accounts list to any data section at VIEW (it feeds every filter, restricted to the visible accounts);
  scheduled payments and the review count to `DASHBOARD` too; dashboard aggregates to the pages that show them (`BUDGETS`, `PAYMENTS`, `ASSETS`).
- **Invariants** (`MemberService`): a space always keeps at least one `OWNER` (the last owner cannot step down or
  leave: 409); nobody grants more than they have (a role above their own, a level above their effective level, an
  account they cannot see or "all accounts" when they are restricted: 403/404); an `ADMIN` never modifies or removes
  an `OWNER` (403); an `OWNER` always has the full defaults (no overrides, every account: 400). Anyone may leave a
  space (`DELETE /members/{own id}`), unless they are its last owner.
- Space settings: rename needs `MEMBERS EDIT` (owners and admins); delete and transfer stay owner only.

## Consequences

- A parameterized matrix test (`PermissionMatrixIntegrationTest`) checks every role × section against a read and a
  write endpoint through the real filter chain; `MemberPermissionsIntegrationTest` covers overrides, account scope
  and the invariants.
- Two extra indexed lookups per request (overrides and selected accounts), only once the request needs the
  permissions; no cache to invalidate.
- `PATCH /transactions/{id}` with `createRule` and bulk review with a category also create category rules: that is
  part of `TRANSACTIONS EDIT`, not `BUDGETS`.
- An `ADMIN` with lowered overrides could still grant the `ADMIN` role (role grants compared roles, overrides compared
  levels). Fixed in [ADR 0013](0013-invitations-and-audit.md): a role is grantable only if its defaults are within
  the granter's effective levels.
- The frontend hides what the member cannot use, but the backend is the authority.
