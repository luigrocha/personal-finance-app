import { MockBackend } from './mock-backend';
import { DEMO_EXPIRED_TOKEN, DEMO_INVITATION_TOKEN, mask } from './mock-invitations';
import { grantableRoles } from '../permissions/permission-model';
import { ROLE_DEFAULTS } from '../permissions/permission-model';
import { AuditEvent, Invitation } from '../models';

describe('Mock invitations and audit log', () => {
  let backend: MockBackend;
  const call = (method: string, path: string, body: unknown = null, params: Record<string, string | null> = {}) =>
    backend.handle({ method, path, params, body });

  beforeEach(() => {
    backend = new MockBackend();
    backend.reset(new Date(2030, 0, 15, 12));
  });

  it('has an invented pending invitation in the shared space, previewable by its demo link', () => {
    const list = call('GET', '/spaces/2/invitations').body as Invitation[];
    expect(list.find((i) => i.status === 'PENDING')!.email).toBe('carla@example.com');
    expect(list.every((i) => i.email.endsWith('@example.com') && i.link === null)).toBe(true);
    const preview = call('POST', '/invitations/preview', { token: DEMO_INVITATION_TOKEN });
    expect(preview.status).toBe(200);
    expect(preview.body).toMatchObject({ spaceName: 'Casa (compartido)', invitedBy: 'Demo User', role: 'VIEWER', email: 'c***@example.com' });
    expect(call('POST', '/invitations/preview', { token: DEMO_EXPIRED_TOKEN })).toMatchObject({ status: 410, body: { reason: 'EXPIRED' } });
    expect(call('POST', '/invitations/preview', { token: 'nope' }).status).toBe(404);
    // the token never travels in a URL any more (security review 2, N6)
    expect(call('GET', `/invitations/${DEMO_INVITATION_TOKEN}`).status).toBe(404);
    expect(call('POST', '/auth/pending-invitation', { token: DEMO_INVITATION_TOKEN }).status).toBe(204);
  });

  it('accepting in the demo only marks the invitation as used', () => {
    const members = call('GET', '/spaces/2/members').body as unknown[];
    expect(call('POST', '/invitations/accept', { token: DEMO_INVITATION_TOKEN })).toMatchObject({ status: 200, body: { id: 2 } });
    expect((call('GET', '/spaces/2/members').body as unknown[]).length).toBe(members.length);
    expect(call('POST', '/invitations/accept', { token: DEMO_INVITATION_TOKEN })).toMatchObject({ status: 410, body: { reason: 'ACCEPTED' } });
  });

  it('creates, replaces and revokes invitations with the backend rules', () => {
    const created = call('POST', '/spaces/2/invitations', { email: ' Eva@Example.com ', role: 'VIEWER' });
    expect(created.status).toBe(201);
    const inv = created.body as Invitation;
    expect(inv.email).toBe('eva@example.com');
    expect(inv.link).toMatch(/\/invitacion\/demo-/);
    const token = inv.link!.split('/invitacion/')[1];
    expect(call('POST', '/invitations/preview', { token }).status).toBe(200);

    expect(call('POST', '/spaces/2/invitations', { email: 'ana.ejemplo@example.com', role: 'VIEWER' }).status).toBe(409);
    expect(call('POST', '/spaces/1/invitations', { email: 'eva@example.com', role: 'VIEWER' }).status).toBe(409);
    expect(call('POST', '/spaces/2/invitations', { email: 'bad', role: 'VIEWER' }).status).toBe(400);
    expect(call('POST', '/spaces/2/invitations', { email: 'eva@example.com', role: 'VIEWER', accountScope: 'SELECTED', accountIds: [999] }).status).toBe(404);

    const again = call('POST', '/spaces/2/invitations', { email: 'eva@example.com', role: 'EDITOR' }).body as Invitation;
    expect(call('POST', '/invitations/preview', { token }).status).toBe(404); // replaced
    expect(call('DELETE', `/spaces/2/invitations/${again.id}`).status).toBe(204);
    expect(call('DELETE', `/spaces/2/invitations/${again.id}`).status).toBe(409);

    const audit = call('GET', '/spaces/2/audit', null, { limit: '3' }).body as AuditEvent[];
    expect(audit.map((e) => e.summary)).toEqual([
      'Revocó la invitación a e***@example.com',
      'Invitó a e***@example.com como Editor',
      'Revocó la invitación a e***@example.com',
    ]);
    const older = call('GET', '/spaces/2/audit', null, { limit: '50', before: String(audit[2].id) }).body as AuditEvent[];
    expect(older[0].summary).toBe('Invitó a e***@example.com como Lector');
  });

  it('a viewer cannot invite or read the history', () => {
    backend.actAs(2, 23); // Bruno Ejemplo, VIEWER
    expect(call('POST', '/spaces/2/invitations', { email: 'eva@example.com', role: 'VIEWER' }).status).toBe(403);
    expect(call('GET', '/spaces/2/audit').status).toBe(403);
  });

  it('masks emails and applies the grant rule', () => {
    expect(mask('carla@example.com')).toBe('c***@example.com');
    expect(grantableRoles('OWNER', ROLE_DEFAULTS.OWNER)).toEqual(['OWNER', 'ADMIN', 'EDITOR', 'VIEWER']);
    expect(grantableRoles('ADMIN', ROLE_DEFAULTS.ADMIN)).toEqual(['ADMIN', 'EDITOR', 'VIEWER']);
    expect(grantableRoles('ADMIN', { ...ROLE_DEFAULTS.ADMIN, ASSETS: 'VIEW' })).toEqual(['EDITOR', 'VIEWER']);
    expect(grantableRoles('ADMIN', { ...ROLE_DEFAULTS.ADMIN, IMPORT: 'NONE' })).toEqual(['VIEWER']);
  });
});

describe('Mock members: security review #2', () => {
  it('an admin cannot edit itself nor leave someone above its own levels', () => {
    const backend = new MockBackend();
    const call = (method: string, path: string, body: unknown = null) => backend.handle({ method, path, params: {}, body });
    expect(call('PATCH', '/spaces/2/members/23', { role: 'ADMIN', overrides: {} }).status).toBe(200); // owner makes Bruno admin
    expect(call('PATCH', '/spaces/2/members/23', { overrides: { ASSETS: 'NONE' } }).status).toBe(200);
    backend.actAs(2, 23);
    expect(call('PATCH', '/spaces/2/members/23', { overrides: {} }).status).toBe(403);
    expect(call('PATCH', '/spaces/2/members/22', { overrides: { ASSETS: 'VIEW' } }).status).toBe(403); // EDITOR default ASSETS VIEW > NONE
  });
});
