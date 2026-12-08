import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core';
import { ComponentFixture, DeferBlockState, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { Projection } from '../../core/models';
import { aMonthSummary, anOverview, someAssets } from '../../../testing/fixtures';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Chart } from '../../shared/components/chart/chart';
import { currentYearMonth, shiftYearMonth } from '../../shared/utils/format';
import { ScheduledPayment } from '../../core/models';
import { DashboardPage } from './dashboard-page';
import { provideActiveSpace } from '../../../testing/space';
import { TestPermissions } from '../../../testing/permissions';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { PrerenderState } from '../../core/services/prerender-state';

const scheduled = (id: number, type: ScheduledPayment['type'], paid: boolean): ScheduledPayment => ({
  id,
  name: `P${id}`,
  dayOfMonth: id,
  amount: 100,
  currency: 'BRL',
  accountId: null,
  type,
  paidThisMonth: paid ? { recordId: id, paidOn: '2026-12-01' } : null,
});
const SCHEDULED = [scheduled(1, 'INCOME', true), scheduled(2, 'RENT', true), scheduled(3, 'UTILITY', false), scheduled(4, 'CARD_BILL', false)];

/** Canvas-free stand-in for the ECharts wrapper (jsdom has no canvas). */
@Component({ selector: 'app-chart', template: '', changeDetection: ChangeDetectionStrategy.OnPush })
class ChartStub {
  readonly options = input<unknown>();
  readonly height = input<number>();
}

describe('DashboardPage', () => {
  let fixture: ComponentFixture<DashboardPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const month = currentYearMonth();
  const prerenderRefresh = signal(0);

  beforeAll(() => {
    // jsdom has no IntersectionObserver; @defer (on viewport) needs one.
    globalThis.IntersectionObserver ??= class {
      observe = vi.fn();
      unobserve = vi.fn();
      disconnect = vi.fn();
      takeRecords = vi.fn(() => []);
    } as unknown as typeof IntersectionObserver;
  });

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [DashboardPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace(), { provide: PrerenderState, useValue: { refresh: prerenderRefresh.asReadonly() } }],
    });
    prerenderRefresh.set(0);
    TestBed.overrideComponent(DashboardPage, { remove: { imports: [Chart] }, add: { imports: [ChartStub] } });
    await TestBed.compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DashboardPage);
    el = fixture.nativeElement;
    // Pending requests keep the app "unstable", so render synchronously and flush first.
    fixture.detectChanges();
  });

  afterEach(() => {
    // The first-run guide (its own chunk) counts the space's setup data; tests about other parts don't assert on it.
    http.match((r) => /\/(accounts|statements|budgets|scheduled-payments)$/.test(r.url) && r.method === 'GET').forEach((r) => {
      if (!r.cancelled) r.flush([]);
    });
    http.verify();
  });

  async function flushInitial() {
    http.expectOne(`/api/spaces/1/dashboard/month?month=${month}`).flush(aMonthSummary({ month }));
    http.expectOne('/api/spaces/1/dashboard/overview?months=4').flush(anOverview());
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    http.expectOne('/api/spaces/1/scheduled-payments').flush(SCHEDULED);
    http.expectOne('/api/spaces/1/dashboard/projection?days=90').flush(PROJECTION);
    http.expectOne('/api/spaces/1/transactions/review/count').flush({ pending: 7 });
    http.expectOne('/api/spaces/1/dashboard/trend?months=12').flush([
      { month, total: 100, installmentsPrevious: 50, installmentsNew: 20, upfront: 30 },
    ]);
    await fixture.whenStable();
    await renderDeferred();
  }

  /** Charts sit in @defer blocks (on viewport / idle): render them so the tests can see the stubs. */
  async function renderDeferred() {
    for (const block of await fixture.getDeferBlocks()) {
      await block.render(DeferBlockState.Complete);
    }
    fixture.detectChanges();
  }

  /** Clicks a mode toggle. Switching to "normal" issues requests, so the caller flushes and awaits. */
  async function selectMode(mode: 'normal' | 'month') {
    el.querySelector<HTMLButtonElement>(`[data-testid="mode-${mode}"]`)!.click();
    fixture.detectChanges();
    if (mode === 'month') await fixture.whenStable();
  }

  describe('"Mes normal" mode (default)', () => {
    it('renders the six overview KPIs with ≈ US$ and goals', async () => {
      await flushInitial();
      expect(fixture.componentInstance.mode()).toBe('normal');
      const kpis = Array.from(el.querySelectorAll<HTMLElement>('app-kpi-card[data-kpi]'));
      expect(kpis.map((k) => k.dataset['kpi'])).toEqual([
        'balance',
        'reserveMonths',
        'savingsRate',
        'onlineShopping',
        'futureInstallments',
        'netWorth',
      ]);
      expect(kpis[0].textContent).toContain('Saldo mensual (Brasil + Ecuador)');
      expect(kpis[0].textContent).toContain('-R$ 2.048,00');
      expect(kpis[0].textContent).toContain('≈ -US$ 409,60');
      expect(kpis[0].getAttribute('data-tone')).toBe('negative');
      expect(kpis[3].textContent).toContain('Tope: R$ 300'); // cap from the ONLINE_SHOPPING budget
      expect(kpis[5].getAttribute('data-tone')).toBe('positive');
    });

    it('shows the lead sentence, the cut-back table and the monthly flow', async () => {
      await flushInitial();
      expect(el.querySelector('[data-testid="lead"]')?.textContent).toContain(
        'Un mes normal hoy cierra en −R$ 2.048: los gastos superan lo que entra.',
      );
      const cut = Array.from(el.querySelectorAll('[data-testid="cut-row"]')).map((r) => r.textContent);
      expect(cut).toHaveLength(2);
      expect(cut[0]).toContain('Compras online');
      expect(cut[0]).not.toContain('US$'); // the US$ total is in the sentence below the table (critique M4)
      expect(el.querySelector('[data-testid="cut-back-text"]')?.textContent).toContain('liberas R$ 1.800 (US$ 360) al mes');

      const flow = el.querySelector('[data-testid="flow"]')!;
      expect(flow.querySelectorAll('[data-testid="flow-row"]')).toHaveLength(4);
      expect(Array.from(flow.querySelectorAll('tbody')).map((b) => b.getAttribute('data-group'))).toEqual(['INCOME', 'FIXED', 'CARD']);
      const freelance = flow.querySelectorAll('[data-testid="flow-row"]')[1].textContent ?? '';
      expect(freelance).toContain('US$ 200,00');
      expect(flow.querySelector('[data-testid="flow-total"]')?.textContent).toContain('-R$ 2.048,00');
    });

    it('keeps the budgets card and adds the net-worth table', async () => {
      await flushInitial();
      expect(el.textContent).toContain('Este mes: gasto vs. tope');
      expect(el.querySelectorAll('[data-testid="budget-row"]')).toHaveLength(2);
      const netWorth = el.querySelector('[data-testid="net-worth"]')!;
      expect(netWorth.querySelectorAll('[data-testid="asset-row"]')).toHaveLength(3);
      expect(netWorth.querySelector('[data-testid="net-worth-row"]')?.textContent).toContain('R$ 23.000,00');
    });

    it('requests a new average when N changes', async () => {
      await flushInitial();
      const options = Array.from(el.querySelectorAll<HTMLElement>('[data-testid="months-toggle"] button'));
      expect(options.map((o) => o.textContent?.trim())).toEqual(['3', '4', '6', '12']);
      (options[3] as HTMLButtonElement).click();
      fixture.detectChanges();
      http.expectOne('/api/spaces/1/dashboard/overview?months=12').flush(anOverview({ period: { from: '2026-01', to: '2026-12', months: 12 } }));
      await fixture.whenStable();
      expect(fixture.componentInstance.months()).toBe(12);
      expect(options[3].getAttribute('aria-checked')).toBe('true');
    });
  });

  it('switches between "Mes normal" and "Mes específico"', async () => {
    await flushInitial();
    await selectMode('month');
    expect(el.querySelector('[data-testid="lead"]')).toBeNull();
    expect(el.querySelector('[data-testid="net-worth"]')).toBeNull();
    expect(el.querySelector('app-month-picker')).not.toBeNull();
    expect(el.querySelectorAll('app-kpi-card[data-kpi]')).toHaveLength(0);

    await selectMode('normal');
    http.expectOne('/api/spaces/1/dashboard/overview?months=4').flush(anOverview());
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    http.expectOne('/api/spaces/1/dashboard/projection?days=90').flush(PROJECTION);
    await fixture.whenStable();
    expect(el.querySelector('[data-testid="lead"]')).not.toBeNull();
    expect(el.querySelector('app-month-picker')).toBeNull();
  });

  it('without ASSETS VIEW: no asset request, no net worth, a projection from zero (security review #3)', async () => {
    // Start again with the permissions set before the first render.
    fixture.destroy();
    http.match(() => true);
    (TestBed.inject(PermissionsService) as unknown as TestPermissions).setLevels({ ASSETS: 'NONE' }, 'EDITOR');
    fixture = TestBed.createComponent(DashboardPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    const o = anOverview();
    http.expectOne(`/api/spaces/1/dashboard/month?month=${month}`).flush(aMonthSummary({ month }));
    http.expectOne('/api/spaces/1/dashboard/overview?months=4').flush({ ...o, kpis: { ...o.kpis, netWorth: null, liquidAssets: null, reserveMonths: null } });
    http.expectNone('/api/spaces/1/assets');
    http.expectOne('/api/spaces/1/scheduled-payments').flush(SCHEDULED);
    http.expectOne('/api/spaces/1/dashboard/projection?days=90').flush({ ...PROJECTION, startBalance: 0, includesAssets: false });
    http.expectOne('/api/spaces/1/transactions/review/count').flush({ pending: 0 });
    http.expectOne('/api/spaces/1/dashboard/trend?months=12').flush([]);
    await fixture.whenStable();
    await renderDeferred();
    const kpis = Array.from(el.querySelectorAll<HTMLElement>('app-kpi-card[data-kpi]')).map((k) => k.dataset['kpi']);
    expect(kpis).not.toContain('netWorth');
    expect(kpis).not.toContain('reserveMonths');
    expect(el.querySelector('[data-testid="net-worth"]')).toBeNull();
    expect(el.querySelector('[data-testid="projection-no-assets"]')).not.toBeNull();
  });

  it('renders month KPI cards with BRL and USD values in "Mes específico"', async () => {
    await flushInitial();
    await selectMode('month');
    const values = Array.from(el.querySelectorAll('[data-testid="kpi-value"]')).map((v) => v.textContent?.trim());
    expect(values[0]).toBe('-R$ 2.000,00');
    expect(el.textContent).toContain('-US$ 400,00'); // balance / fxUsd 5
    expect(values).toContain('R$ 3.500,00'); // future installments
    expect(values).toContain('R$ 600,00'); // online shopping spent
    expect(el.textContent).toContain('Tope R$ 300,00');
  });

  it('lists budgets worst-first and marks the ones over pace', async () => {
    await flushInitial();
    await selectMode('month');
    const rows = Array.from(el.querySelectorAll<HTMLElement>('[data-testid="budget-row"]'));
    expect(rows).toHaveLength(2);
    expect(rows[0].textContent).toContain('Compras online');
    expect(rows[0].classList).toContain('over');
    expect(rows[1].textContent).toContain('Supermercado');
    expect(rows[1].classList).not.toContain('over');
    expect(rows[0].querySelector('app-progress-bar')?.getAttribute('data-status')).toBe('over-limit');
  });

  it('shows "Pagos de este mes: X de Y pagados" (outgoing only) linking to /payments', async () => {
    await flushInitial();
    const line = el.querySelector('[data-testid="paid-line"]')!;
    expect(line.textContent).toContain('Pagos de este mes: 1 de 3 pagados');
    expect(line.querySelector('a')?.getAttribute('href')).toBe('/payments');
  });

  it('builds a stacked trend chart with three series', async () => {
    await flushInitial();
    const options = fixture.componentInstance.trendOptions() as { series: { name: string; stack: string; data: number[] }[] };
    expect(options.series).toHaveLength(3);
    expect(options.series.map((s) => s.name)).toEqual(['Cuotas de compras anteriores', '1.ª cuota de compras nuevas', 'Al contado']);
    expect(options.series.every((s) => s.stack === 'total')).toBe(true);
    expect(options.series.map((s) => s.data[0])).toEqual([50, 20, 30]);
  });

  it('reloads the summary when the month changes', async () => {
    await flushInitial();
    await selectMode('month');
    (el.querySelector('app-month-picker button') as HTMLButtonElement).click();
    fixture.detectChanges();
    const previous = shiftYearMonth(month, -1);
    http.expectOne(`/api/spaces/1/dashboard/month?month=${previous}`).flush(aMonthSummary({ month: previous, budgets: [] }));
    await fixture.whenStable();
    await renderDeferred();
    expect(el.querySelectorAll('[data-testid="budget-row"]')).toHaveLength(0);
    expect(el.textContent).toContain('Aún no hay presupuestos');
  });

  it('shows a retry state on error', async () => {
    http.expectOne(`/api/spaces/1/dashboard/month?month=${month}`).flush({ title: 'Boom' }, { status: 500, statusText: 'Error' });
    http.expectOne('/api/spaces/1/dashboard/overview?months=4').flush({ title: 'Boom' }, { status: 500, statusText: 'Error' });
    http.expectOne('/api/spaces/1/assets').flush([]);
    http.expectOne('/api/spaces/1/scheduled-payments').flush([]);
    http.expectOne('/api/spaces/1/dashboard/projection?days=90').flush({ title: 'Boom' }, { status: 500, statusText: 'Error' });
    http.expectOne('/api/spaces/1/transactions/review/count').flush({ title: 'Boom' }, { status: 500, statusText: 'Error' });
    http.expectOne('/api/spaces/1/dashboard/trend?months=12').flush([]);
    await fixture.whenStable();
    const alerts = Array.from(el.querySelectorAll('[role="alert"]')).map((a) => a.textContent);
    expect(alerts.some((t) => t?.includes('No se pudo cargar el mes normal'))).toBe(true);
    expect(alerts.some((t) => t?.includes('No se pudo cargar el resumen del mes'))).toBe(true);
    expect(el.querySelector('[data-testid="paid-line"]')).toBeNull();
  });

  it('links to the review inbox when there are pending movements', async () => {
    await flushInitial();
    const line = el.querySelector('[data-testid="review-line"] a')!;
    expect(line.textContent).toContain('7 movimientos por revisar');
    expect(line.getAttribute('href')).toBe('/revisar');
  });

  it('summarises the 90-day projection with the lowest point and next movements', async () => {
    await flushInitial();
    const section = el.querySelector('[data-testid="projection"]')!;
    expect(section.querySelector('[data-testid="projection-lead"]')!.textContent).toContain('Tu punto más bajo será R$ 800,00');
    const items = Array.from(section.querySelectorAll('.proj-events li')).map((li) => li.textContent);
    expect(items[0]).toContain('Atrasado');
    expect(items[0]).toContain('Luz');
    expect(items[1]).toContain('Salario');
  });

  it('warns when the projection goes negative', async () => {
    http.expectOne(`/api/spaces/1/dashboard/month?month=${month}`).flush(aMonthSummary({ month }));
    http.expectOne('/api/spaces/1/dashboard/overview?months=4').flush(anOverview());
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    http.expectOne('/api/spaces/1/scheduled-payments').flush(SCHEDULED);
    http.expectOne('/api/spaces/1/dashboard/projection?days=90').flush({
      ...PROJECTION,
      firstNegative: '2026-12-07',
      lowest: { date: '2026-12-07', balance: -50 },
    });
    http.expectOne('/api/spaces/1/transactions/review/count').flush({ pending: 0 });
    http.expectOne('/api/spaces/1/dashboard/trend?months=12').flush([]);
    await fixture.whenStable();
    const lead = el.querySelector('[data-testid="projection-lead"]')!;
    expect(lead.classList).toContain('is-negative');
    expect(lead.textContent).toContain('queda en negativo');
    expect(el.querySelector('[data-testid="review-line"]')).toBeNull(); // 0 pending
  });

  it('prerendered demo from another day: reloads every figure in place, without going back to the skeleton', async () => {
    await flushInitial();
    prerenderRefresh.set(1);
    fixture.detectChanges();
    await Promise.resolve();
    expect(el.querySelector('[data-testid="lead"]')).not.toBeNull();
    expect(el.querySelector('[data-testid="kpi-skeleton"]')).toBeNull();
    const fresh = anOverview();
    fresh.normalMonth.balance = -1;
    http.expectOne('/api/spaces/1/dashboard/overview?months=4').flush(fresh);
    http.expectOne(`/api/spaces/1/dashboard/month?month=${month}`).flush(aMonthSummary({ month }));
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    http.expectOne('/api/spaces/1/scheduled-payments').flush(SCHEDULED);
    http.expectOne('/api/spaces/1/dashboard/projection?days=90').flush(PROJECTION);
    http.expectOne('/api/spaces/1/transactions/review/count').flush({ pending: 7 });
    http.expectOne('/api/spaces/1/dashboard/trend?months=12').flush([]);
    await fixture.whenStable();
    expect(el.querySelector('[data-testid="lead"]')!.classList).toContain('is-negative');
  });
});

const PROJECTION: Projection = {
  start: '2026-12-06',
  days: 90,
  currency: 'BRL',
  fxUsd: 5,
  startBalance: 1000,
  includesAssets: true,
  endBalance: 4000,
  lowest: { date: '2026-12-06', balance: 800 },
  firstNegative: null,
  points: [
    { date: '2026-12-06', balance: 800 },
    { date: '2026-12-07', balance: 4000 },
  ],
  events: [
    { date: '2026-12-06', scheduledPaymentId: 6, name: 'Luz', type: 'UTILITY', currency: 'BRL', amountOriginal: 200, amountBase: -200, overdue: true },
    { date: '2026-12-07', scheduledPaymentId: 1, name: 'Salario', type: 'INCOME', currency: 'BRL', amountOriginal: 3200, amountBase: 3200, overdue: false },
  ],
};
