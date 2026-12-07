# 10. Spaces: the tenancy boundary of the data

Date: 2026-12-06

## Status

Accepted (phase 2 of the multi-user plan; login is phase 1, roles phase 3)

## Context

Every data row was owned by a `user_id` and every service filtered by `CurrentUser.id()`. Sharing a
household budget with a partner, or keeping a trip apart, does not fit "one user = one data set".

## Decision

- A **space** ("espacio") is the boundary of the data. Accounts, budgets, scheduled payments, assets,
  payment records, goals, recurring decisions, trips and categorization rules carry a `space_id`;
  statements and transactions hang from an account, budget lines and expenses from a trip.
- **Every user has a personal space**, created when the user signs up (`UserSignedUp` →
  `SpaceService.personalSpaceOf`) and by Flyway V9 for existing users. Users create **shared spaces**;
  the creator is a member with role `OWNER`. Roles (`OWNER | ADMIN | EDITOR | VIEWER`) are stored now and
  enforced in phase 3; today only "only the owner deletes, owners/admins rename" is checked.
- **The active space travels in the URL**: every data route is `/api/v1/spaces/{spaceId}/...`.
  Only `/api/v1/me`, `/api/v1/auth/**` and `/api/v1/spaces` itself live outside.
- **Non-members get 404, not 403**, for the space and for anything inside it, so a space id never
  reveals that the space exists. 403 is only used inside a space the caller can see (e.g. a non-owner
  deleting it).
- **Resolution** (`space` module): `SpaceAccessInterceptor` (a `HandlerInterceptor` registered by
  `SpaceWebConfig` on `/api/v1/spaces/*` and `/api/v1/spaces/*/**`) reads the `{spaceId}` URI template
  variable, asks `SpaceAccess` for the current user's membership (one indexed lookup on
  `space_member (space_id, user_id)`) and stores the `SpaceMembership` as a request attribute.
  `CurrentSpace` (singleton) reads it back: services call `currentSpace.id()` to scope every query and
  `currentUser.id()` only to stamp the creator. Outside a space-scoped request `CurrentSpace` throws
  instead of guessing. An interceptor (rather than a servlet filter) runs after the handler mapping,
  so the path variable is already parsed and exceptions go through `GlobalExceptionHandler`.
- **`user_id` columns are kept** (no destructive migration) and mapped as `createdBy`: who created the
  row, never used for access control.
- **Deleting a space** (owner only, never the personal one) publishes `SpaceDeleting` inside the
  transaction; each data module deletes its rows in a listener ordered by foreign keys
  (`@Order`: leaves → transactions → statements → scheduled payments → accounts/assets), then the
  members and the space go. If any step fails, nothing is deleted. `space` never depends on the data
  modules (no cycle); they depend on `space`.
- **Categorization rules are per space**: V9 moves the old global rules to the first user's personal
  space, and every new space gets a copy of the defaults (`SpaceCreated` → `DefaultCategoryRules`).
- **Enforced by ArchUnit**: repository query methods of data modules must name `SpaceId` or a
  space-scoped parent (`AccountId`, `StatementId`, `TripId`, `ScheduledPaymentId`); data modules never
  call the unscoped inherited finders (`findById`, `findAll()`, `count()`...); data controllers must be
  mapped under `/api/v1/spaces/{spaceId}`.
- **Frontend**: `SpaceService` keeps the list and the active space (personal by default, remembered in
  localStorage) and builds every data URL; resources use the active space id as params, so they wait
  for it and reload on a switch. The active space is not part of the frontend routes (deliberate
  simplification).

## Consequences

- A cross-space test suite (`CrossSpaceAccessIntegrationTest`) calls every endpoint as a non-member
  and with ids of another space: all 404, and lists never leak.
- One extra query per request (membership); acceptable at this scale, cacheable later.
- Ids are still global (sequences), so a child id from another space is rejected by the scoped lookup,
  not by the URL shape.
- The payment register file export (`APP_EXPORT_DIR`) writes the register of the space that changed.
