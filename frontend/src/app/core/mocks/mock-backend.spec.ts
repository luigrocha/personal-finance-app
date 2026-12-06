import { TestBed } from '@angular/core/testing';
import { Asset, DashboardOverview, MonthSummary, ProblemDetail, Transaction, TrendPoint } from '../models';
import { MockBackend } from './mock-backend';

describe('MockBackend', () => {
  let backend: MockBackend;
  const get = (path: string, params: Record<string, string> = {}) =>
    backend.handle({ method: 'GET', path, params, body: null });

  beforeEach(() => {
    backend = TestBed.inject(MockBackend);
    backend.reset(new Date(2026, 11, 15)); // 15 Dec 2026
  });

  it('only exposes synthetic demo data', () => {
    expect(get('/me').body).toEqual({ id: 1, name: 'Demo User', baseCurrency: 'BRL' });
    const accounts = get('/accounts').body as { name: string }[];
    expect(accounts.filter((a) => a.name.includes('4000')).every((a) => a.name.includes('4000 XXXX XXXX 0000'))).toBe(true);
  });

  it('derives a consistent month summary', () => {
    const s = get('/dashboard/month', { month: '2026-12' }).body as MonthSummary;
    expect(s.month).toBe('2026-12');
    expect(s.balance).toBeCloseTo(s.income - s.expenses, 1);
    expect(s.budgets.every((b) => b.expectedPct === 0.48)).toBe(true); // 15/31
    const past = get('/dashboard/month', { month: '2026-10' }).body as MonthSummary;
    expect(past.budgets[0].expectedPct).toBe(1);
  });

  it('returns a 12-month trend whose parts add up', () => {
    const trend = get('/dashboard/trend', { months: '12' }).body as TrendPoint[];
    expect(trend).toHaveLength(12);
    expect(trend.at(-1)?.month).toBe('2026-12');
    for (const p of trend) {
      expect(p.total).toBeCloseTo(p.installmentsPrevious + p.installmentsNew + p.upfront, 1);
    }
  });

  it('filters transactions and patches categories', () => {
    const list = get('/transactions', { from: '2026-12-01', category: 'GROCERIES' }).body as Transaction[];
    expect(list.length).toBeGreaterThan(0);
    expect(list.every((t) => t.category === 'GROCERIES' && t.date >= '2026-12-01')).toBe(true);

    const res = backend.handle({ method: 'PATCH', path: `/transactions/${list[0].id}`, params: {}, body: { category: 'OTHER' } });
    expect((res.body as Transaction).category).toBe('OTHER');
  });

  it('rejects unknown PDF layouts with 422 problem details', () => {
    const form = new FormData();
    form.append('file', new File(['x'], 'unsupported.pdf'));
    form.append('institution', 'NUBANK');
    form.append('accountId', '2');
    const res = backend.handle({ method: 'POST', path: '/statements/import', params: {}, body: form });
    expect(res.status).toBe(422);
    expect((res.body as ProblemDetail).title).toBe('Unsupported statement layout');
  });

  it('derives a consistent "normal month" overview', () => {
    const o = get('/dashboard/overview', { months: '4' }).body as DashboardOverview;
    expect(o.period).toEqual({ from: '2026-08', to: '2026-11', months: 4 });
    const sum = (kind: string) => o.flow.filter((l) => l.kind === kind).reduce((s, l) => s + l.amountBase, 0);
    expect(o.normalMonth.income).toBeCloseTo(sum('INCOME'), 1);
    expect(o.normalMonth.fixedExpenses).toBeCloseTo(-sum('FIXED'), 1);
    expect(o.normalMonth.cardSpending).toBeCloseTo(-sum('CARD'), 1);
    expect(o.normalMonth.balance).toBeCloseTo(o.normalMonth.income - o.normalMonth.expenses, 1);
    const usdIncome = o.flow.find((l) => l.currency === 'USD' && l.kind === 'INCOME')!;
    expect(usdIncome.amountBase).toBeCloseTo(usdIncome.amountOriginal * o.fxUsd, 2);
    expect(o.cutBack.items.length).toBeGreaterThan(0);
    for (const i of o.cutBack.items) {
      expect(i.savings).toBeGreaterThan(0);
      expect(i.savings).toBeCloseTo(i.avgSpent - i.limit, 2);
    }
    expect(o.cutBack.balanceWithCaps).toBeCloseTo(o.normalMonth.balance + o.cutBack.totalSavings, 1);
    expect(o.kpis.reserveMonths).toBeCloseTo(o.kpis.liquidAssets / o.normalMonth.expenses, 2);
    expect((get('/dashboard/overview', { months: '12' }).body as DashboardOverview).period.months).toBe(12);
  });

  it('supports CRUD on assets and reflects it in net worth', () => {
    const before = (get('/dashboard/overview').body as DashboardOverview).kpis.netWorth;
    const created = backend.handle({
      method: 'POST',
      path: '/assets',
      params: {},
      body: { name: 'Demo', type: 'CASH', currency: 'BRL', value: 1000, liquidity: 'HIGH' },
    });
    expect(created.status).toBe(201);
    const id = (created.body as Asset).id;
    expect((get('/dashboard/overview').body as DashboardOverview).kpis.netWorth).toBeCloseTo(before + 1000, 2);
    const updated = backend.handle({ method: 'PUT', path: `/assets/${id}`, params: {}, body: { name: 'Demo 2', type: 'CASH', currency: 'BRL', value: 10, liquidity: 'HIGH' } });
    expect((updated.body as Asset).name).toBe('Demo 2');
    expect(backend.handle({ method: 'DELETE', path: `/assets/${id}`, params: {}, body: null }).status).toBe(204);
    const assets = get('/assets').body as Asset[];
    expect(assets.some((a) => a.id === id)).toBe(false);
    expect(assets.filter((a) => a.type === 'DEBT').every((a) => a.value < 0)).toBe(true);
  });

  it('returns 404 for unknown routes', () => {
    expect(get('/nope').status).toBe(404);
  });
});
