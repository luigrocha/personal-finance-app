# 13. Invitations and audit log

Date: 2026-12-07

## Status

Accepted (phase 4 of the multi-user plan). Closes the role-grant gap noted in ADR 0011.

## Context

Phases 2–3 made shared spaces, roles and per-section permissions possible, but members could only be added by
tests. Sharing a space needs a way to invite someone safely, and members of a shared space need to know who changed
what (members, permissions, deletions). ADR 0011 also left a gap: an `ADMIN` whose own levels were lowered by
overrides could still grant the full `ADMIN` role, because role grants compared roles, not levels.

## Decision

**Invitations** (module `invitation`, Flyway V12 `space_invitation` + `invitation_account`):

- Created by a member with `MEMBERS EDIT` for an email (stored lower-cased), a role and optionally some accounts.
  **Personal spaces are never shared** (`409`): sharing means creating a shared space, so the personal space stays
  private by construction.
- **Token**: 32 bytes from `SecureRandom`, base64url (43 chars). Only `SHA-256(token)` (hex, `CHAR(64)`, unique)
  is stored; the raw token appears once, in the `201` response as `link = ${app.frontend-url}/invitacion/{token}`.
  A plain hash is enough because the token has 256 bits of entropy (nothing to brute force); a database leak gives
  no usable link. Lookups are by hash; malformed tokens are rejected before any query.
- Valid **7 days**, **single use**. Status `PENDING → ACCEPTED | REVOKED | EXPIRED` (expired is computed from
  `expires_at`). Inviting the same email again revokes the pending invitation (the link is only shown once, so
  re-inviting is how to get a new one).
- **Preview** `GET /api/v1/invitations/{token}` and **accept** `POST …/accept` are outside
  `/api/v1/spaces/{spaceId}` (the invitee is not a member): any logged-in user holding the link. Unknown or revoked:
  `404`; expired / used: `410` with a `reason`; neither reveals the space. Both are in the strict rate-limit bucket
  (20/min per IP) with the login endpoints.
- **Accept** requires the caller's **verified** email (Google `email_verified`, or the dev-login email; none in
  `permit-all`) to equal the invited one, else `403 EMAIL_MISMATCH`. Already a member: `409`. Race-safe: a
  conditional `UPDATE … SET status='ACCEPTED' WHERE id=? AND status='PENDING' AND expires_at > now` — the row lock
  serialises concurrent requests and the loser changes 0 rows (`410`); `space_member (space_id, user_id)` is unique
  as a second barrier. The new member gets the invited role and account selection (accounts deleted meanwhile are
  dropped).
- **Email** is optional: `app.mail.enabled=true` + `spring.mail.host` send a plain-text message after commit
  (`spring-boot-starter-mail`, no template engine). Failures are logged, never fail the request. Default: off, the
  inviter copies the link.
- ArchUnit: `invitation` is a data module; `InvitationRepository.findByTokenHash` and `InvitationController` are the
  only, explicitly listed, exceptions to the space-scoping rules.

**Role-grant rule** (fixes ADR 0011's gap): `EffectivePermissions.canGrantRole` — an `OWNER` grants anything;
anyone else never `OWNER`, and only a role whose **default level in every section is ≤ their own effective level**.
Used for role changes, invitations and revoking an invitation. The frontend offers only those roles.

**Member edits checked on the result** (security review, finding #2 — proven exploit): `replaceOverrides` only
checked the overrides sent and then replaced all of them, so an admin restricted by an owner could send
`{"overrides": {}}` for itself and get its full rights back, or raise others above itself by removing overrides or
changing a role. Now (a) only an `OWNER` may change its own member (role, overrides, accounts); anyone else can only
leave; (b) after any change by a non-owner, **every** section of the target's resulting effective level must be
within the actor's own level (`MemberService.requireWithinActor`, `403` otherwise), whatever the request touched;
(c) role changes and invitations use `canGrantRole` above.

**Last owner under concurrency** (finding #11): the "at least one owner" check locks the space's owner rows
(`SpaceMemberRepository.lockBySpaceIdAndRole`, `PESSIMISTIC_WRITE` = `SELECT … FOR UPDATE`) before counting, so two
owners demoting or removing each other at the same moment are serialised and the second gets `409`.

**Audit log** (module `audit`, table `audit_event`): synchronous listeners in the publishing transaction (an action
that rolls back leaves no entry) record `MEMBER_ROLE_CHANGED / PERMISSIONS_CHANGED / ACCOUNTS_CHANGED / REMOVED /
LEFT`, `INVITATION_CREATED / REVOKED / ACCEPTED`, `SPACE_RENAMED`, `STATEMENT_IMPORTED` (count only),
`SCHEDULED_PAYMENT_DELETED`, `TRIP_DELETED` (ids only), with the current user as actor. New events
`MemberUpdated`, `MemberRemoved`, `SpaceRenamed`, `StatementImported`, `TripDeleted` are published where those
things happen. `details` is a small JSON of metadata (ids, roles, counts, a masked email): **never amounts,
descriptions or full emails**. `GET /spaces/{id}/audit` (`MEMBERS VIEW`) pages by id (`before`), newest first, with
a Spanish `summary` generated by the server (one place, consistent for every client).

**Retention**: invitations and audit entries are deleted with their space (`ON DELETE CASCADE`). Keeping a log of a
deleted space would only keep personal data that nobody can read any more; so "space deleted" is not an audit
entry (accounts have no delete operation today, so no account-deletion entry either).

**RLS**: V13 (PostgreSQL only) enables and forces the V11 policy on `space_invitation`, `audit_event` and (through
its parent) `invitation_account`. The invitee endpoints run with `app.space_id` unset, so they are not narrowed.

## Consequences

- Sharing is self-service and safe by default: a leaked link only works for the invited, verified email, once,
  for 7 days, and a database leak exposes no link.
- No "decline" endpoint: "Rechazar" just leaves the page; the invitation expires.
- `permit-all` mode (no login) cannot accept invitations (no verified email).
- The audit log is per space and append-only in the API; it is not a security log of logins (out of scope).
- Demo build: the mock backend has an invented pending invitation (`/invitacion/demo-token`), an expired one and
  invented history; accepting there only marks the invitation used.

## Invitations and the sign-up allow-list

When `app.security.allowed-emails` restricts sign-ups (security review #9), `InvitedEmailSignUpPolicy` still lets in a
person whose **verified** email has a pending, unexpired invitation: being invited by a member is the permission.
The lookup only answers yes/no for that email and is an explicit ArchUnit exception to the space-scoping rule.
