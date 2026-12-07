import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Account, AuditEvent, Invitation, Member, Space } from '../../core/models';
import { effectiveLevels } from '../../core/permissions/permission-model';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { NotificationService } from '../../core/services/notification.service';
import { TestPermissions } from '../../../testing/permissions';
import { provideActiveSpace } from '../../../testing/space';
import { InviteDialogData } from './invite-dialog';
import { MembersPage } from './members-page';

const SHARED: Space = { id: 5, name: 'Casa (test)', personal: false, baseCurrency: 'BRL', role: 'OWNER' };
const MEMBERS: Member[] = [
  { memberId: 1, userId: 1, displayName: 'Demo User', email: 'demo@example.com', avatarUrl: null, role: 'OWNER', overrides: {}, accountScope: 'ALL', accountIds: [], effective: effectiveLevels('OWNER') },
];
const ACCOUNTS: Account[] = [
  { id: 7, name: 'Cuenta conjunta (test)', type: 'CHECKING', institution: 'OTHER', currency: 'BRL', owner: 'SELF' },
  { id: 8, name: 'Tarjeta (test)', type: 'CREDIT_CARD', institution: 'NUBANK', currency: 'BRL', owner: 'SELF' },
];
const invitation = (id: number, email: string, status: Invitation['status'], role: Invitation['role'] = 'VIEWER'): Invitation => ({
  id, email, role, accountScope: 'ALL', accountIds: [], status, invitedBy: 'Demo User',
  createdAt: '2030-01-01T10:00:00Z', expiresAt: '2030-01-08T10:00:00Z', acceptedAt: null, link: null,
});
const event = (id: number, summary: string): AuditEvent => ({
  id, at: '2030-01-01T10:00:00Z', actor: { userId: 1, displayName: 'Demo User' }, action: 'INVITATION_CREATED', targetType: 'INVITATION', targetId: id, summary,
});

describe('MembersPage invitations and history', () => {
  let fixture: ComponentFixture<MembersPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const notifications = { success: vi.fn(), error: vi.fn() };
  const dialog = { open: vi.fn() };

  /** The page loads invitations and history asynchronously: wait for the request instead of racing it (slow CI). */
  async function soon(url: string) {
    return vi.waitFor(() => {
      fixture.detectChanges();
      return http.expectOne((r) => r.url === url);
    });
  }

  async function render(space: Space = SHARED, setUp?: (p: TestPermissions) => void, history: AuditEvent[] = []) {
    TestBed.configureTestingModule({
      imports: [MembersPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace([space]),
        { provide: NotificationService, useValue: notifications },
        { provide: MatDialog, useValue: dialog },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    setUp?.(TestBed.inject(PermissionsService) as unknown as TestPermissions);
    fixture = TestBed.createComponent(MembersPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    const base = `/api/spaces/${space.id}`;
    http.expectOne(`${base}/members`).flush(MEMBERS);
    http.expectOne(`${base}/accounts`).flush(ACCOUNTS);
    if (!space.personal) {
      http.expectOne(`${base}/invitations`).flush([invitation(3, 'carla@example.com', 'PENDING'), invitation(2, 'dora@example.com', 'EXPIRED')]);
      fixture.detectChanges();
      http.expectOne((r) => r.url === `${base}/audit` && r.params.get('limit') === '20' && !r.params.has('before')).flush(history);
    }
    await fixture.whenStable();
    fixture.detectChanges();
  }

  afterEach(() => {
    http.verify();
    vi.clearAllMocks();
  });

  it('lists pending and recent invitations and the history of a shared space', async () => {
    await render(SHARED, undefined, [event(9, 'Invitó a c***@example.com como Lector')]);
    expect(el.querySelector('[data-testid="invite-button"]')).not.toBeNull();
    const pending = el.querySelectorAll('[data-testid="pending-invitation"]');
    expect(pending.length).toBe(1);
    expect(pending[0].textContent).toContain('carla@example.com');
    expect(pending[0].textContent).toContain('Lector');
    expect(pending[0].textContent).toContain('08/01');
    expect(el.querySelector('[data-testid="recent-invitation"]')!.textContent).toContain('Expirada');
    expect(el.querySelector('[data-testid="audit-event"]')!.textContent).toContain('Demo User · Invitó a c***@example.com como Lector');
    expect(el.querySelector('[data-testid="audit-more"]')).toBeNull();
  });

  it('loads older history entries with "Ver más"', async () => {
    const page = Array.from({ length: 20 }, (_, i) => event(100 - i, `Entrada ${100 - i}`));
    await render(SHARED, undefined, page);
    el.querySelector<HTMLButtonElement>('[data-testid="audit-more"]')!.click();
    http.expectOne((r) => r.url === '/api/spaces/5/audit' && r.params.get('before') === '81').flush([event(80, 'Entrada 80')]);
    fixture.detectChanges();
    expect(el.querySelectorAll('[data-testid="audit-event"]').length).toBe(21);
    expect(el.querySelector('[data-testid="audit-more"]')).toBeNull();
  });

  it('revokes a pending invitation after confirming', async () => {
    await render();
    dialog.open.mockReturnValueOnce({ afterClosed: () => of(true) });
    el.querySelector<HTMLButtonElement>('[data-testid="revoke-3"]')!.click();
    http.expectOne({ method: 'DELETE', url: '/api/spaces/5/invitations/3' }).flush(null);
    fixture.detectChanges();
    http.expectOne('/api/spaces/5/invitations').flush([invitation(3, 'carla@example.com', 'REVOKED')]);
    fixture.detectChanges();
    http.expectOne((r) => r.url === '/api/spaces/5/audit').flush([]);
    expect(notifications.success).toHaveBeenCalledWith('Invitación revocada');
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelectorAll('[data-testid="pending-invitation"]').length).toBe(0);
  });

  it('opens the invite dialog with the roles the member may grant', async () => {
    await render(SHARED, (p) => p.setLevels({ ASSETS: 'VIEW' }, 'ADMIN'));
    dialog.open.mockReturnValueOnce({ afterClosed: () => of(undefined) });
    el.querySelector<HTMLButtonElement>('[data-testid="invite-button"]')!.click();
    await vi.waitFor(() => expect(dialog.open).toHaveBeenCalled());
    const data = dialog.open.mock.calls[0][1].data as InviteDialogData;
    expect(data.roles).toEqual(['EDITOR', 'VIEWER']);
    expect(data.canGrantAll).toBe(true);
    expect(data.accounts.length).toBe(2);
    (await soon('/api/spaces/5/invitations')).flush([]);
    (await soon('/api/spaces/5/audit')).flush([]);
  });

  it('a member limited to some accounts only shares those', async () => {
    await render(SHARED, (p) => {
      p.setRole('ADMIN');
      p.mine.set({ memberId: 1, accountScope: 'SELECTED', accountIds: [8] });
    });
    dialog.open.mockReturnValueOnce({ afterClosed: () => of(undefined) });
    el.querySelector<HTMLButtonElement>('[data-testid="invite-button"]')!.click();
    await vi.waitFor(() => expect(dialog.open).toHaveBeenCalled());
    const data = dialog.open.mock.calls[0][1].data as InviteDialogData;
    expect(data.canGrantAll).toBe(false);
    expect(data.accounts.map((a) => a.id)).toEqual([8]);
    (await soon('/api/spaces/5/invitations')).flush([]);
    (await soon('/api/spaces/5/audit')).flush([]);
  });

  it('hides invitations and history in a personal space', async () => {
    await render({ ...SHARED, personal: true, name: 'Personal' });
    expect(el.querySelector('[data-testid="invite-button"]')).toBeNull();
    expect(el.querySelector('[data-testid="invitations"]')).toBeNull();
    expect(el.textContent).toContain('Tu espacio personal no se comparte');
  });

  it('members without MEMBERS edit see the invitations but cannot invite or revoke', async () => {
    await render(SHARED, (p) => p.setLevels({ MEMBERS: 'VIEW' }, 'EDITOR'));
    expect(el.querySelector('[data-testid="invite-button"]')).toBeNull();
    expect(el.querySelector('[data-testid="revoke-3"]')).toBeNull();
  });
});
