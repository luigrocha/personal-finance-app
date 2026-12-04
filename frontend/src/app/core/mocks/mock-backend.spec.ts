import { TestBed } from '@angular/core/testing';
import { MonthSummary, ProblemDetail, Transaction, TrendPoint } from '../models';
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

  it('returns 404 for unknown routes', () => {
    expect(get('/nope').status).toBe(404);
  });
});
