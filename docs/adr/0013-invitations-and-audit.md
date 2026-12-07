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
- **Preview** `POST /api/v1/invitations/preview {token}` and **accept** `POST /api/v1/invitations/accept {token}`
  (token in the body since the second review, N6; first `GET /invitations/{token}` and `POST …/{token}/accept`) are outside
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

When `app.security.allowed-emails` restricts sign-ups (security review #9), an invitation lets a person who is not
on the list create an account **only while they follow that invitation's link** (second review, N1, below). The first
version let in any verified email with *some* pending invitation, which any user could create (see N1).

## Second security review (2026-12-07)

An independent second review of the invitation feature found two Medium and four Low issues; none broke isolation
between spaces. Fixed as follows (ADR 0012 has the summary table):

- **N1 — the allow-list could be bypassed through invitations** (proven: any user creates a shared space, invites
  anyone, the invitee signs up, revoking leaves a permanent account that can do the same). `InvitedEmailSignUpPolicy`
  is gone. `InvitationLinkSignUpPolicy` allows a new account only when the login carries the invitation being followed:
  the SPA turns `/invitacion/{token}` into `/invitacion` (token in the tab's `sessionStorage`) and, right before the
  Google redirect or the dev login, sends `POST /api/v1/auth/pending-invitation {token}` (public, CSRF, strict rate
  limit). The server keeps only `SHA-256(token)` in the HTTP session (`PendingInvitationSession`); Spring changes the
  session id at login and keeps attributes, so the login callback reads it. The invitation must be pending and
  unexpired, sent to exactly the verified login email, and its inviter must still be able to grant it (N2).
  *Considered:* a `GET /oauth2/authorization/google?invitation=…` filter (the token would be in a URL again, N6) and
  creating the user only on acceptance (bigger change to the login flow; the account cannot exist without having been
  invited by an allowed member through that link, which is the property the allow-list needs). After the login the
  user lands on `/invitacion` and accepts explicitly. The hash is removed from the session on acceptance.
- **N2 — pending invitations outlived the inviter's rights** (proven: an admin invites an alias as `ADMIN`, is
  restricted and removed, the alias joins as a full `ADMIN`). `MemberService.couldGrant(space, user, role, scope,
  accounts)` (space module; invitation → space only, no cycle) re-checks an inviter: still a member, `MEMBERS EDIT`,
  `canGrantRole`, and every selected account that still exists visible to them (or an unrestricted scope for "all
  accounts"); an owner always passes. (a) Preview and accept answer `410 INVITER_NO_LONGER_ALLOWED`; accept revokes
  the invitation in its own committed transaction (`TransactionTemplate`), then joins in a second one that re-checks.
  (b) `InviterRightsListener` listens to `MemberUpdated` / `MemberRemoved` (published by the space module) and revokes,
  in the same transaction, the member's pending invitations they could no longer create. Automatic revocations are
  audit entries `INVITATION_REVOKED` with `reason` and no actor (a system action).
- **N3 — the audit log showed activity on hidden accounts.** `AuditService.list` drops entries whose details name an
  account (`accountId`, today `STATEMENT_IMPORTED`) the reader cannot see (`CurrentSpace.visibleAccountIds`), and
  fills the page from older entries.
- **N4 — invitation email.** The subject is generic ("Te invitaron a un espacio en Finanzas personales"); the space
  and inviter names lose control (C0, C1, DEL) and invisible format characters and are cut to 80 characters. Daily
  caps: 20 invitations per space and 50 per inviting user in 24 hours → `429` problem+json with `reason` and
  `Retry-After` (V14 adds an index on `created_by, created_at`; the per-user count is an explicit ArchUnit exception
  to space scoping: it only counts the caller's own rows).
- **N5 — trusted proxies** (ADR 0012): loopback only by default; compose trusts nginx's fixed address.
- **N6 — tokens in access logs and history.** API calls carry the token in a POST body; nginx serves `/invitacion/`
  without access log and with `Referrer-Policy: no-referrer`; the SPA replaces the URL so the token does not stay in
  the address bar or history. The token is still in the email and in the `201` response to the inviter (by design).
