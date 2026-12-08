import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Account, Member } from '../../core/models';
import { effectiveLevels } from '../../core/permissions/permission-model';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { NotificationService } from '../../core/services/notification.service';
import { TestPermissions } from '../../../testing/permissions';
import { provideActiveSpace } from '../../../testing/space';
import { MembersPage } from './members-page';

const member = (memberId: number, displayName: string, role: Member['role'], extra: Partial<Member> = {}): Member => ({
  memberId,
  userId: memberId,
  displayName,
  email: `${displayName.split(' ')[0].toLowerCase()}@example.com`,
  avatarUrl: null,
  role,
  overrides: {},
  accountScope: 'ALL',
  accountIds: [],
  effective: effectiveLevels(role, extra.overrides ?? {}),
  ...extra,
});

const MEMBERS: Member[] = [
  member(1, 'Demo User', 'OWNER'),
  member(2, 'Ana Ejemplo', 'EDITOR', { accountScope: 'SELECTED', accountIds: [7] }),
  member(3, 'Bruno Ejemplo', 'VIEWER', { overrides: { PAYMENTS: 'EDIT' } }),
];
const ACCOUNTS: Account[] = [
  { id: 7, name: 'Cuenta conjunta (test)', type: 'CHECKING', institution: 'OTHER', currency: 'BRL', owner: 'SELF' },
  { id: 8, name: 'Tarjeta (test)', type: 'CREDIT_CARD', institution: 'NUBANK', currency: 'BRL', owner: 'SELF' },
];

describe('MembersPage', () => {
  let fixture: ComponentFixture<MembersPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  let permissions: TestPermissions;
  const notifications = { success: vi.fn(), error: vi.fn() };
  const dialog = { open: vi.fn() };

  async function render(setUp?: (p: TestPermissions) => void) {
    TestBed.configureTestingModule({
      imports: [MembersPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace(),
        { provide: NotificationService, useValue: notifications },
        { provide: MatDialog, useValue: dialog },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    permissions = TestBed.inject(PermissionsService) as unknown as TestPermissions;
    setUp?.(permissions);
    fixture = TestBed.createComponent(MembersPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/spaces/1/members').flush(MEMBERS);
    http.expectOne('/api/spaces/1/accounts').flush(ACCOUNTS);
    await fixture.whenStable();
    fixture.detectChanges();
  }

  afterEach(() => http.verify());

  const rows = () => Array.from(el.querySelectorAll<HTMLElement>('[data-testid="member-row"]'));
  const click = async (selector: string) => {
    el.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  };

  it('lists members with initials, email, role and account scope', async () => {
    await render();
    expect(rows()).toHaveLength(3);
    const ana = rows()[1].textContent ?? '';
    expect(ana).toContain('Ana Ejemplo');
    expect(ana).toContain('ana@example.com');
    expect(ana).toContain('Editor');
    expect(ana).toContain('Solo: Cuenta conjunta (test)');
    expect(rows()[1].querySelector('.avatar')?.textContent?.trim()).toBe('AE');
    expect(rows()[0].textContent).toContain('(tú)');
    // Personal space: nothing to leave, and no "hand it over" hint either (critique M12).
    expect(rows()[0].querySelector('[data-testid="leave-space"]')).toBeNull();
    expect(rows()[0].querySelector('[data-testid="sole-owner-hint"]')).toBeNull();
    // The sole owner of a shared space gets the hint instead of a button that would fail (409).
    expect(fixture.componentInstance.isSoleOwner(MEMBERS[0])).toBe(true);
    expect(fixture.componentInstance.isSoleOwner(MEMBERS[1])).toBe(false);
  });

  it('edits a section level and saves only what differs from the role', async () => {
    await render();
    await click('[data-testid="edit-member-3"]');
    const row = el.querySelector<HTMLElement>('[data-testid="perm-PAYMENTS"]')!;
    expect(row.textContent).toContain('Personalizado');
    expect(row.querySelector('[aria-checked="true"]')?.textContent?.trim()).toBe('Editar');

    await click('[data-testid="level-ASSETS-NONE"]');
    expect(el.querySelector('[data-testid="perm-ASSETS"]')?.textContent).toContain('Personalizado');
    await click('[data-testid="save-member"]');

    const req = http.expectOne('/api/spaces/1/members/3');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ overrides: { PAYMENTS: 'EDIT', ASSETS: 'NONE' } });
    req.flush(member(3, 'Bruno Ejemplo', 'VIEWER', { overrides: { PAYMENTS: 'EDIT', ASSETS: 'NONE' } }));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(notifications.success).toHaveBeenCalled();
    expect(el.querySelector('app-member-editor')).toBeNull();
  });

  it('limits a member to some accounts', async () => {
    await render();
    await click('[data-testid="edit-member-3"]');
    await click('[data-testid="scope-SELECTED"]');
    el.querySelector<HTMLInputElement>('[data-testid="account-8"] input')!.click();
    fixture.detectChanges();
    await click('[data-testid="save-member"]');
    const req = http.expectOne('/api/spaces/1/members/3');
    expect(req.request.body).toEqual({ overrides: { PAYMENTS: 'EDIT' }, accountScope: 'SELECTED', accountIds: [8] });
    req.flush(member(3, 'Bruno Ejemplo', 'VIEWER', { overrides: { PAYMENTS: 'EDIT' }, accountScope: 'SELECTED', accountIds: [8] }));
    await fixture.whenStable();
  });

  it('never offers more than the editor has', async () => {
    await render((p) => p.setLevels({ ASSETS: 'VIEW' }, 'ADMIN'));
    // an admin does not touch the owner
    expect(el.querySelector('[data-testid="edit-member-1"]')).toBeNull();
    expect(el.querySelector('[data-testid="remove-member-1"]')).toBeNull();
    await click('[data-testid="edit-member-2"]');
    expect(el.querySelector('[data-testid="level-ASSETS-EDIT"]')).toBeNull();
    expect(el.querySelector('[data-testid="level-ASSETS-VIEW"]')).not.toBeNull();
    const roles = Array.from(el.querySelectorAll<HTMLOptionElement>('[data-testid="role-select"] option')).map((o) => o.value);
    // ADR 0013: with ASSETS lowered to VIEW an admin can no longer hand out ADMIN (whose default is EDIT)
    expect(roles).toEqual(['EDITOR', 'VIEWER']);
  });

  it('shows the list read-only to members without MEMBERS edit', async () => {
    await render((p) => {
      p.setLevels({ MEMBERS: 'VIEW' }, 'EDITOR');
      p.mine.set({ memberId: 2, accountScope: 'ALL', accountIds: [] });
    });
    expect(el.querySelector('[data-testid^="edit-member-"]')).toBeNull();
    expect(el.querySelector('[data-testid^="remove-member-"]')).toBeNull();
    expect(rows()[1].querySelector('[data-testid="leave-space"]')).not.toBeNull();
  });

  it('removes a member after confirming', async () => {
    dialog.open.mockReturnValueOnce({ afterClosed: () => of(true) });
    await render();
    await click('[data-testid="remove-member-2"]');
    const req = http.expectOne('/api/spaces/1/members/2');
    expect(req.request.method).toBe('DELETE');
    req.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(rows()).toHaveLength(2);
  });
});
