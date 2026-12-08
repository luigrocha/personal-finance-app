import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApplicationRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { API_BASE_URL } from '../config/api-base-url';
import { MyPermissions, Space } from '../models';
import { NotificationService } from '../services/notification.service';
import { SpaceService } from '../services/space.service';
import { permissionGuard } from './permission.guard';
import { ROLE_DEFAULTS, effectiveLevels, normalizeOverrides } from './permission-model';
import { PermissionsService } from './permissions.service';

const PERSONAL: Space = { id: 1, name: 'Personal', personal: true, baseCurrency: 'BRL', role: 'OWNER' };
const SHARED: Space = { id: 2, name: 'Casa (test)', personal: false, baseCurrency: 'BRL', role: 'VIEWER' };

const viewerWithPayments: MyPermissions = {
  memberId: 23,
  role: 'VIEWER',
  effective: effectiveLevels('VIEWER', { PAYMENTS: 'EDIT' }),
  accountScope: 'ALL',
  accountIds: [],
};

describe('permission model', () => {
  it('matches the role table of ADR 0011', () => {
    expect(ROLE_DEFAULTS.EDITOR).toMatchObject({ ASSETS: 'VIEW', ACCOUNTS: 'NONE', MEMBERS: 'NONE', PAYMENTS: 'EDIT' });
    expect(ROLE_DEFAULTS.VIEWER).toMatchObject({ IMPORT: 'NONE', TRANSACTIONS: 'VIEW', DASHBOARD: 'VIEW' });
    expect(ROLE_DEFAULTS.ADMIN.MEMBERS).toBe('EDIT');
  });

  it('applies overrides on data sections only and drops the ones equal to the role', () => {
    expect(effectiveLevels('VIEWER', { PAYMENTS: 'EDIT', MEMBERS: 'EDIT' })).toMatchObject({ PAYMENTS: 'EDIT', MEMBERS: 'NONE' });
    expect(normalizeOverrides('EDITOR', { BUDGETS: 'EDIT', PLANNING: 'NONE' })).toEqual({ PLANNING: 'NONE' });
  });
});

describe('PermissionsService and permissionGuard', () => {
  let http: HttpTestingController;
  let spaces: SpaceService;
  let permissions: PermissionsService;

  beforeEach(() => {
    try {
      localStorage.removeItem('pf.space');
      localStorage.removeItem('pf.session');
    } catch {
      /* no storage */
    }
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: API_BASE_URL, useValue: '/api' }],
    });
    http = TestBed.inject(HttpTestingController);
    spaces = TestBed.inject(SpaceService);
    permissions = TestBed.inject(PermissionsService);
  });

  afterEach(() => http.verify());

  const settle = async () => {
    TestBed.inject(ApplicationRef).tick();
    await new Promise((resolve) => setTimeout(resolve));
  };

  it('hides nothing before any space is known', () => {
    expect(permissions.canEdit('MEMBERS')).toBe(true);
    expect(permissions.ready()).toBe(false);
  });

  it('uses the role of the space list until /me answers, then the effective levels', async () => {
    spaces.setSpaces([PERSONAL, SHARED]);
    spaces.select(2);
    await settle();
    // VIEWER defaults while loading
    expect(permissions.canEdit('PAYMENTS')).toBe(false);
    expect(permissions.canView('IMPORT')).toBe(false);
    http.expectOne('/api/spaces/2/me').flush(viewerWithPayments);
    await settle();
    expect(permissions.ready()).toBe(true);
    expect(permissions.canEdit('PAYMENTS')).toBe(true);
    expect(permissions.canEdit('TRANSACTIONS')).toBe(false);
    expect(permissions.level('MEMBERS')).toBe('NONE');
    expect(permissions.me()?.memberId).toBe(23);
  });

  it('reloads when the active space changes', async () => {
    spaces.setSpaces([PERSONAL, SHARED]);
    await settle();
    http.expectOne('/api/spaces/1/me').flush({ memberId: 1, role: 'OWNER', effective: ROLE_DEFAULTS.OWNER, accountScope: 'ALL', accountIds: [] });
    await settle();
    expect(permissions.canEdit('MEMBERS')).toBe(true);

    spaces.select(2);
    await settle();
    expect(permissions.me()).toBeUndefined(); // the old space's answer is not reused
    http.expectOne('/api/spaces/2/me').flush(viewerWithPayments);
    await settle();
    expect(permissions.canView('MEMBERS')).toBe(false);
  });

  it('the guard lets a visible section through and redirects a hidden one', async () => {
    spaces.setSpaces([SHARED]);
    await settle();
    http.expectOne('/api/spaces/2/me').flush(viewerWithPayments);
    await settle();
    const run = (section: Parameters<typeof permissionGuard>[0], url: string) =>
      TestBed.runInInjectionContext(() => permissionGuard(section)({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot)) as Promise<boolean | UrlTree>;

    expect(await run('PAYMENTS', '/payments')).toBe(true);
    const info = vi.spyOn(TestBed.inject(NotificationService), 'info').mockImplementation(() => undefined);
    const redirect = await run('MEMBERS', '/miembros');
    expect(redirect).toBeInstanceOf(UrlTree);
    expect(info).toHaveBeenCalledWith(expect.stringContaining('No tienes acceso a «Miembros»'));
    expect(TestBed.inject(Router).serializeUrl(redirect as UrlTree)).toBe('/');
  });

  it('sends a member without the dashboard to the first section they can see', async () => {
    spaces.setSpaces([SHARED]);
    await settle();
    http.expectOne('/api/spaces/2/me').flush({ ...viewerWithPayments, effective: { ...viewerWithPayments.effective, DASHBOARD: 'NONE', TRANSACTIONS: 'NONE' } });
    await settle();
    vi.spyOn(TestBed.inject(NotificationService), 'info').mockImplementation(() => undefined);
    const result = (await TestBed.runInInjectionContext(() =>
      permissionGuard('DASHBOARD')({} as ActivatedRouteSnapshot, { url: '/' } as RouterStateSnapshot),
    )) as UrlTree;
    expect(TestBed.inject(Router).serializeUrl(result)).toBe('/payments');
  });
});
