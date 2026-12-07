import { AuditAction, AuditEvent, Invitation, InvitationCreate, InvitationPreview, MyPermissions, SpaceRole } from '../models';
import { grantableRoles } from '../permissions/permission-model';
import { DEMO_USER } from './fixtures';
import { problem } from './mock-permissions';

/** Link of the invented pending invitation of the shared demo space: `/invitacion/demo-token` shows its preview. */
export const DEMO_INVITATION_TOKEN = 'demo-token';
/** An invented invitation that expired: `/invitacion/demo-expired` shows the "expired" state. */
export const DEMO_EXPIRED_TOKEN = 'demo-expired';

const DAY = 86_400_000;
const ROLE_NAMES: Record<SpaceRole, string> = { OWNER: 'Propietario', ADMIN: 'Administrador', EDITOR: 'Editor', VIEWER: 'Lector' };
const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;

type Stored = Invitation & { token: string };

/** What the in-space routes need to know about the caller and the space. */
export interface InvitationContext {
  actor: MyPermissions;
  actorName: string;
  personal: boolean;
  /** Emails of the current members (lower-case). */
  memberEmails: string[];
  spaceAccountIds: number[];
}

interface Result {
  status: number;
  body: unknown;
}

/**
 * Invitations and audit log of one mock space (ADR 0013), with the backend's rules: personal spaces are not shared,
 * nobody grants a role whose defaults exceed their own levels, a new invitation to the same email replaces the
 * pending one. Only invented people (example.com). Accepting in the demo is simulated: the invitation is marked
 * accepted and nobody is added.
 */
export class MockInvitations {
  private invitations: Stored[] = [];
  private events: AuditEvent[] = [];
  private nextId: number;
  private nextEventId: number;

  constructor(
    spaceId: number,
    private readonly spaceName: () => string,
    private readonly today: Date,
  ) {
    this.nextId = spaceId * 100 + 1;
    this.nextEventId = spaceId * 1000 + 1;
    if (spaceId === 2) this.seedSharedSpace();
  }

  handle(method: string, rest: string, params: Record<string, string | null>, body: unknown, ctx: InvitationContext): Result {
    if (rest === '/audit' && method === 'GET') {
      return this.audit(Number(params['limit'] ?? 50), params['before'] ? Number(params['before']) : undefined);
    }
    if (rest === '/invitations' && method === 'GET') return ok(this.list());
    if (rest === '/invitations' && method === 'POST') return this.create(body as InvitationCreate, ctx);
    const one = /^\/invitations\/(\d+)$/.exec(rest);
    if (one && method === 'DELETE') return this.revoke(Number(one[1]), ctx);
    return problem(404, 'Not Found', `Mock: no handler for ${rest}`);
  }

  /** The invitation with this token, if it belongs to this space. */
  has(token: string): boolean {
    return this.invitations.some((i) => i.token === token);
  }

  preview(token: string): Result {
    const found = this.usable(token);
    if ('status' in found) return found;
    const { email, role, expiresAt, invitedBy } = found.invitation;
    const preview: InvitationPreview = { spaceName: this.spaceName(), invitedBy, role, email: mask(email), expiresAt, status: 'PENDING' };
    return ok(preview);
  }

  /** Simulated: marks the invitation accepted and answers the space (the demo user is already a member). */
  accept(token: string, space: { id: number; name: string; personal: boolean; baseCurrency: string }): Result {
    const found = this.usable(token);
    if ('status' in found) return found;
    found.invitation.status = 'ACCEPTED';
    found.invitation.acceptedAt = new Date(this.today).toISOString();
    return ok({ ...space, role: found.invitation.role });
  }

  private list(): Invitation[] {
    return [...this.invitations].sort((a, b) => b.id - a.id).map((i) => ({ ...dto(i), status: this.statusOf(i), link: null }));
  }

  private create(body: InvitationCreate, ctx: InvitationContext): Result {
    if (ctx.personal) return problem(409, 'Conflict', 'A personal space cannot be shared: create a shared space and invite there');
    const email = String(body?.email ?? '').trim().toLowerCase();
    if (!EMAIL.test(email) || !body?.role) return problem(400, 'Bad Request', 'A valid email and a role are required');
    if (!grantableRoles(ctx.actor.role, ctx.actor.effective).includes(body.role)) {
      return problem(403, 'Forbidden', `You cannot grant the ${body.role} role: its default levels exceed your own`);
    }
    const scope = body.accountScope ?? 'ALL';
    const accountIds = scope === 'SELECTED' ? [...new Set(body.accountIds ?? [])] : [];
    if (scope === 'SELECTED') {
      if (body.role === 'OWNER') return problem(400, 'Bad Request', 'An owner always has full access: no account selection');
      if (!accountIds.length) return problem(400, 'Bad Request', 'Select at least one account');
      const hidden = accountIds.find((id) => !ctx.spaceAccountIds.includes(id) || (ctx.actor.accountScope === 'SELECTED' && !ctx.actor.accountIds.includes(id)));
      if (hidden !== undefined) return problem(404, 'Not Found', `Account ${hidden} not found`);
    } else if (ctx.actor.accountScope !== 'ALL') {
      return problem(403, 'Forbidden', 'You cannot grant access to every account');
    }
    if (ctx.memberEmails.includes(email)) return problem(409, 'Conflict', 'This person is already a member of the space');
    for (const previous of this.invitations.filter((i) => i.email === email && this.statusOf(i) === 'PENDING')) {
      previous.status = 'REVOKED';
      this.record(ctx.actorName, 'INVITATION_REVOKED', previous.id, `Revocó la invitación a ${mask(email)}`);
    }
    const now = this.today.getTime();
    const id = this.nextId++;
    const token = `demo-${id}-${Math.random().toString(36).slice(2, 10)}`;
    const invitation: Stored = {
      id, email, role: body.role, accountScope: scope, accountIds, status: 'PENDING', invitedBy: ctx.actorName,
      createdAt: new Date(now).toISOString(), expiresAt: new Date(now + 7 * DAY).toISOString(), acceptedAt: null, link: null, token,
    };
    this.invitations.push(invitation);
    this.record(ctx.actorName, 'INVITATION_CREATED', id, `Invitó a ${mask(email)} como ${ROLE_NAMES[body.role]}`);
    return { status: 201, body: { ...dto(invitation), link: linkFor(token) } };
  }

  private revoke(id: number, ctx: InvitationContext): Result {
    const invitation = this.invitations.find((i) => i.id === id);
    if (!invitation) return problem(404, 'Not Found', `Invitation ${id} not found`);
    if (this.statusOf(invitation) !== 'PENDING') return problem(409, 'Conflict', 'This invitation is no longer pending');
    if (!grantableRoles(ctx.actor.role, ctx.actor.effective).includes(invitation.role)) {
      return problem(403, 'Forbidden', `You cannot revoke an invitation as ${invitation.role}`);
    }
    invitation.status = 'REVOKED';
    this.record(ctx.actorName, 'INVITATION_REVOKED', id, `Revocó la invitación a ${mask(invitation.email)}`);
    return { status: 204, body: null };
  }

  private audit(limit: number, before?: number): Result {
    const size = Math.min(Math.max(Number.isFinite(limit) ? limit : 50, 1), 100);
    const newestFirst = [...this.events].sort((a, b) => b.id - a.id).filter((e) => before === undefined || e.id < before);
    return ok(newestFirst.slice(0, size));
  }

  private usable(token: string): { invitation: Stored } | Result {
    const invitation = this.invitations.find((i) => i.token === token);
    const status = invitation ? this.statusOf(invitation) : 'REVOKED';
    if (!invitation || status === 'REVOKED') return problem(404, 'Not Found', 'Invitation link not found');
    if (status === 'EXPIRED') return gone('This invitation has expired: ask for a new one', 'EXPIRED');
    if (status === 'ACCEPTED') return gone('This invitation has already been used', 'ACCEPTED');
    return { invitation };
  }

  private statusOf(i: Invitation): Invitation['status'] {
    return i.status === 'PENDING' && new Date(i.expiresAt).getTime() <= this.today.getTime() ? 'EXPIRED' : i.status;
  }

  private record(actorName: string, action: AuditAction, targetId: number, summary: string, at = this.today.getTime(), userId: number | null = DEMO_USER.id): void {
    this.events.push({
      id: this.nextEventId++, at: new Date(at).toISOString(), actor: { userId, displayName: actorName },
      action, targetType: action.startsWith('INVITATION') ? 'INVITATION' : 'MEMBER', targetId, summary,
    });
  }

  /** Invented history of "Casa (compartido)" and one pending invitation to an invented person. */
  private seedSharedSpace(): void {
    const now = this.today.getTime();
    const owner = DEMO_USER.displayName ?? 'Demo User';
    const iso = (days: number) => new Date(now + days * DAY).toISOString();
    this.invitations.push(
      { id: 201, email: 'ana.ejemplo@example.com', role: 'EDITOR', accountScope: 'SELECTED', accountIds: [2], status: 'ACCEPTED', invitedBy: owner, createdAt: iso(-21), expiresAt: iso(-14), acceptedAt: iso(-20), link: null, token: 'demo-accepted-ana' },
      { id: 202, email: 'diego@example.com', role: 'VIEWER', accountScope: 'ALL', accountIds: [], status: 'PENDING', invitedBy: owner, createdAt: iso(-12), expiresAt: iso(-5), acceptedAt: null, link: null, token: DEMO_EXPIRED_TOKEN },
      { id: 203, email: 'carla@example.com', role: 'VIEWER', accountScope: 'ALL', accountIds: [], status: 'PENDING', invitedBy: owner, createdAt: iso(-2), expiresAt: iso(5), acceptedAt: null, link: null, token: DEMO_INVITATION_TOKEN },
    );
    this.nextId = 204;
    this.record(owner, 'INVITATION_CREATED', 201, 'Invitó a a***@example.com como Editor', now - 21 * DAY);
    this.record('Ana Ejemplo', 'INVITATION_ACCEPTED', 201, 'Aceptó la invitación y se unió como Editor', now - 20 * DAY, 2);
    this.record(owner, 'MEMBER_ACCOUNTS_CHANGED', 22, 'Cambió las cuentas visibles de Ana Ejemplo', now - 20 * DAY + 3_600_000);
    this.record(owner, 'MEMBER_PERMISSIONS_CHANGED', 23, 'Cambió los permisos por sección de Bruno Ejemplo', now - 15 * DAY);
    this.record(owner, 'INVITATION_CREATED', 202, 'Invitó a d***@example.com como Lector', now - 12 * DAY);
    this.events.push({ id: this.nextEventId++, at: iso(-6), actor: { userId: 2, displayName: 'Ana Ejemplo' }, action: 'STATEMENT_IMPORTED', targetType: 'STATEMENT', targetId: 7, summary: 'Importó una factura con 12 movimientos' });
    this.events.push({ id: this.nextEventId++, at: iso(-4), actor: { userId: 2, displayName: 'Ana Ejemplo' }, action: 'TRIP_DELETED', targetType: 'TRIP', targetId: 3, summary: 'Eliminó un viaje (#3)' });
    this.record(owner, 'INVITATION_CREATED', 203, 'Invitó a c***@example.com como Lector', now - 2 * DAY);
  }
}

/** The API shape: everything but the token (never returned, only its hash would be stored). */
function dto(stored: Stored): Invitation {
  const copy: Partial<Stored> = { ...stored };
  delete copy.token;
  return copy as Invitation;
}

export function mask(email: string): string {
  const at = email.indexOf('@');
  return at < 1 ? '***' : `${email[0]}***${email.slice(at)}`;
}

function linkFor(token: string): string {
  const base = globalThis.document?.baseURI ?? 'http://localhost:4200/';
  return new URL(`invitacion/${token}`, base).href;
}

function ok(body: unknown): Result {
  return { status: 200, body };
}

function gone(detail: string, reason: string): Result {
  return { status: 410, body: { type: 'about:blank', title: 'Gone', status: 410, detail, reason } };
}
