import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { API_BASE_URL } from './core/config/api-base-url';
import { Space } from './core/models';
import { TEST_SPACE } from '../testing/space';

const SHARED: Space = { id: 2, name: 'Casa (test)', personal: false, baseCurrency: 'BRL', role: 'OWNER' };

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

  /** The shell loads the spaces first; data requests only start once a space is active. */
  async function start(spaces: Space[], pending = 0) {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    expect(http.match((r) => r.url.includes('/transactions/'))).toHaveLength(0);
    http.expectOne('/api/spaces').flush(spaces);
    fixture.detectChanges();
    await Promise.resolve();
    http.match('/api/spaces/1/transactions/review/count').forEach((r) => r.flush({ pending }));
    await fixture.whenStable();
    return fixture;
  }

  it('renders the navigation grouped by section, with the review badge', async () => {
    const fixture = await start([TEST_SPACE], 7);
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
    await Promise.resolve();
    http.expectOne('/api/spaces/2/transactions/review/count').flush({ pending: 0 });
    await fixture.whenStable();
    expect(localStorage.getItem('pf.space')).toBe('2');
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid="nav-review-badge"]')).toBeNull();
  });
});
