import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { API_BASE_URL } from './core/config/api-base-url';
import { CurrentUser } from './core/models';

const USER: CurrentUser = {
  id: 1,
  name: 'Ana Example',
  email: 'ana@example.com',
  displayName: 'Ana Example',
  avatarUrl: null,
  baseCurrency: 'BRL',
};

describe('App shell', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: API_BASE_URL, useValue: '/api' }],
    });
    http = TestBed.inject(HttpTestingController);
  });

  /** The shell asks who is logged in before loading the review badge. */
  async function login(): Promise<void> {
    http.match('/api/me').forEach((r) => r.flush(USER));
    await new Promise((resolve) => setTimeout(resolve));
  }

  it('renders the navigation grouped by section, with the review badge', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await login();
    http.match('/api/transactions/review/count').forEach((r) => r.flush({ pending: 7 }));
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const groups = Array.from(el.querySelectorAll('.nav-group')).map((g) => g.textContent?.trim());
    expect(groups).toEqual(['Día a día', 'Planificar', 'Datos']);
    const text = el.textContent ?? '';
    for (const label of ['Resumen', 'Movimientos', 'Por revisar', 'Pagos', 'Presupuestos', 'Recurrentes', 'Metas', 'Viajes', 'Importar', 'Patrimonio', 'Reglas']) {
      expect(text).toContain(label);
    }
    expect(el.querySelector('[data-testid="nav-review-badge"]')!.textContent).toBe('7');
  });

  it('hides the badge when nothing is pending', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await login();
    http.match('/api/transactions/review/count').forEach((r) => r.flush({ pending: 0 }));
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid="nav-review-badge"]')).toBeNull();
  });

  it('shows the account button with the initials once logged in', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await login();
    await fixture.whenStable();
    fixture.detectChanges();
    const button = (fixture.nativeElement as HTMLElement).querySelector('[data-testid="user-menu"]');
    expect(button?.textContent?.trim()).toBe('AE');
  });

  it('does not load the badge without a session', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    http.match('/api/me').forEach((r) => r.flush(null, { status: 401, statusText: 'Unauthorized' }));
    await new Promise((resolve) => setTimeout(resolve));
    http.expectNone('/api/transactions/review/count');
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid="user-menu"]')).toBeNull();
  });
});
