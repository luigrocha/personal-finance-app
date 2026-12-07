import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { API_BASE_URL } from './core/config/api-base-url';
import { CurrentUser, MyPermissions, Space } from './core/models';
import { ROLE_DEFAULTS } from './core/permissions/permission-model';
import { TEST_SPACE } from '../testing/space';

const USER: CurrentUser = {
  id: 1,
  name: 'Ana Example',
  email: 'ana@example.com',
  displayName: 'Ana Example',
  avatarUrl: null,
  baseCurrency: 'BRL',
};

const SHARED: Space = { id: 2, name: 'Casa (test)', personal: false, baseCurrency: 'BRL', role: 'OWNER' };

const tick = () => new Promise((resolve) => setTimeout(resolve));

const owner = (): MyPermissions => ({ memberId: 1, role: 'OWNER', effective: ROLE_DEFAULTS.OWNER, accountScope: 'ALL', accountIds: [] });

describe('App shell', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    try {
      localStorage.removeItem('pf.space');
    } catch {
      /* no storage */
    }
    TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: API_BASE_URL, useValue: '/api' }],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  /** The shell asks who is logged in, then loads the spaces; data requests only start once a space is active. */
  async function start(spaces: Space[], pending = 0, permissions: MyPermissions = owner()) {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    expect(http.match((r) => r.url.includes('/transactions/'))).toHaveLength(0);
    http.expectOne('/api/me').flush(USER);
    await tick();
    fixture.detectChanges();
    http.expectOne('/api/spaces').flush(spaces);
    fixture.detectChanges();
    await tick();
    http.expectOne('/api/spaces/1/me').flush(permissions);
    fixture.detectChanges();
    await tick();
    http.match('/api/spaces/1/transactions/review/count').forEach((r) => r.flush({ pending }));
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  it('renders the navigation grouped by section, with the review badge', async () => {
    const fixture = await start([TEST_SPACE], 7);
    const el = fixture.nativeElement as HTMLElement;
    const groups = Array.from(el.querySelectorAll('.nav-group')).map((g) => g.textContent?.trim());
    expect(groups).toEqual(['Día a día', 'Planificar', 'Datos']);
    const text = el.textContent ?? '';
    for (const label of ['Resumen', 'Movimientos', 'Por revisar', 'Pagos', 'Presupuestos', 'Recurrentes', 'Metas', 'Viajes', 'Importar', 'Patrimonio', 'Reglas', 'Miembros']) {
      expect(text).toContain(label);
    }
    expect(el.querySelector('[data-testid="nav-review-badge"]')!.textContent).toBe('7');
  });

  it('hides the sections the member cannot see', async () => {
    const viewer: MyPermissions = {
      memberId: 3,
      role: 'VIEWER',
      effective: { ...ROLE_DEFAULTS.VIEWER, PLANNING: 'NONE' },
      accountScope: 'ALL',
      accountIds: [],
    };
    const fixture = await start([{ ...TEST_SPACE, role: 'VIEWER' }], 2, viewer);
    const el = fixture.nativeElement as HTMLElement;
    const links = Array.from(el.querySelectorAll('.side-nav a')).map((a) => a.textContent?.trim());
    expect(links).toHaveLength(8);
    for (const label of ['Resumen', 'Movimientos', 'Por revisar', 'Pagos', 'Presupuestos', 'Metas', 'Patrimonio', 'Reglas']) {
      expect(links.join()).toContain(label);
    }
    expect(links.join()).not.toContain('Importar');
    expect(links.join()).not.toContain('Miembros');
    expect(links.join()).not.toContain('Viajes');
    expect(links.join()).not.toContain('Recurrentes');
  });

  it('does not ask for the review count when movements are hidden', async () => {
    const noTransactions: MyPermissions = { ...owner(), role: 'VIEWER', effective: { ...ROLE_DEFAULTS.VIEWER, TRANSACTIONS: 'NONE', DASHBOARD: 'NONE' } };
    const fixture = await start([{ ...TEST_SPACE, role: 'VIEWER' }], 0, noTransactions);
    const text = (fixture.nativeElement as HTMLElement).querySelector('.side-nav')?.textContent ?? '';
    expect(text).not.toContain('Movimientos');
    expect(text).not.toContain('Resumen');
    expect(text).toContain('Pagos');
  });

  it('hides the badge when nothing is pending', async () => {
    const fixture = await start([TEST_SPACE], 0);
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid="nav-review-badge"]')).toBeNull();
  });

  it('shows no space switcher with a single space', async () => {
    const fixture = await start([TEST_SPACE]);
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid="space-switcher"]')).toBeNull();
  });

  it('switches space from the toolbar and reloads the badge for the new space', async () => {
    const fixture = await start([TEST_SPACE, SHARED], 3);
    const select = (fixture.nativeElement as HTMLElement).querySelector<HTMLSelectElement>('[data-testid="space-switcher"]')!;
    expect(Array.from(select.options).map((o) => o.textContent?.trim())).toEqual(['Personal', 'Casa (test)']);
    expect(select.value).toBe('1');

    select.value = '2';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    await tick();
    http.expectOne('/api/spaces/2/me').flush(owner());
    fixture.detectChanges();
    await tick();
    http.match('/api/spaces/2/transactions/review/count').forEach((r) => r.flush({ pending: 0 }));
    await fixture.whenStable();
    expect(localStorage.getItem('pf.space')).toBe('2');
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid="nav-review-badge"]')).toBeNull();
  });

  it('shows the account button with the initials once logged in', async () => {
    const fixture = await start([TEST_SPACE]);
    const button = (fixture.nativeElement as HTMLElement).querySelector('[data-testid="user-menu"]');
    expect(button?.textContent?.trim()).toBe('AE');
  });

  it('loads neither spaces nor the badge without a session', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    http.expectOne('/api/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    await tick();
    fixture.detectChanges();
    http.expectNone('/api/spaces');
    http.expectNone((r) => r.url.includes('/review/count'));
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid="user-menu"]')).toBeNull();
  });
});
