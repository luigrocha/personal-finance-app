import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { aMonthSummary } from '../../../testing/fixtures';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Chart } from '../../shared/components/chart/chart';
import { currentYearMonth, shiftYearMonth } from '../../shared/utils/format';
import { DashboardPage } from './dashboard-page';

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

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [DashboardPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: API_BASE_URL, useValue: '/api' }],
    });
    TestBed.overrideComponent(DashboardPage, { remove: { imports: [Chart] }, add: { imports: [ChartStub] } });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DashboardPage);
    el = fixture.nativeElement;
    // Pending requests keep the app "unstable", so render synchronously and flush first.
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  async function flushInitial() {
    http.expectOne(`/api/dashboard/month?month=${month}`).flush(aMonthSummary({ month }));
    http.expectOne('/api/dashboard/trend?months=12').flush([
      { month, total: 100, installmentsPrevious: 50, installmentsNew: 20, upfront: 30 },
    ]);
    await fixture.whenStable();
  }

  it('renders KPI cards with BRL and USD values', async () => {
    await flushInitial();
    const values = Array.from(el.querySelectorAll('[data-testid="kpi-value"]')).map((v) => v.textContent?.trim());
    expect(values[0]).toBe('-R$ 2.000,00');
    expect(el.textContent).toContain('-US$ 400,00'); // balance / fxUsd 5
    expect(values).toContain('R$ 3.500,00'); // future installments
    expect(values).toContain('R$ 600,00'); // online shopping spent
    expect(el.textContent).toContain('Tope R$ 300,00');
  });

  it('lists budgets worst-first and marks the ones over pace', async () => {
    await flushInitial();
    const rows = Array.from(el.querySelectorAll<HTMLElement>('[data-testid="budget-row"]'));
    expect(rows).toHaveLength(2);
    expect(rows[0].textContent).toContain('Compras online');
    expect(rows[0].classList).toContain('over');
    expect(rows[1].textContent).toContain('Supermercado');
    expect(rows[1].classList).not.toContain('over');
    expect(rows[0].querySelector('app-progress-bar')?.getAttribute('data-status')).toBe('over-limit');
  });

  it('builds a stacked trend chart with three series', async () => {
    await flushInitial();
    const options = fixture.componentInstance.trendOptions() as { series: { stack: string; data: number[] }[] };
    expect(options.series).toHaveLength(3);
    expect(options.series.every((s) => s.stack === 'total')).toBe(true);
    expect(options.series.map((s) => s.data[0])).toEqual([50, 20, 30]);
  });

  it('reloads the summary when the month changes', async () => {
    await flushInitial();
    (el.querySelector('app-month-picker button') as HTMLButtonElement).click();
    fixture.detectChanges();
    const previous = shiftYearMonth(month, -1);
    http.expectOne(`/api/dashboard/month?month=${previous}`).flush(aMonthSummary({ month: previous, budgets: [] }));
    await fixture.whenStable();
    expect(el.querySelectorAll('[data-testid="budget-row"]')).toHaveLength(0);
    expect(el.textContent).toContain('Aún no hay presupuestos');
  });

  it('shows a retry state on error', async () => {
    http.expectOne(`/api/dashboard/month?month=${month}`).flush({ title: 'Boom' }, { status: 500, statusText: 'Error' });
    http.expectOne('/api/dashboard/trend?months=12').flush([]);
    await fixture.whenStable();
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('No se pudo cargar');
  });
});
