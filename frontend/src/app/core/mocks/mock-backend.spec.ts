import { TestBed } from '@angular/core/testing';
import { Account, Asset, Member, CategoryRule, Space, DashboardOverview, RecurringReport, Trip, TripExpense, Goal, Projection, MonthSummary, PaymentRecord, ProblemDetail, ScheduledPayment, Transaction, TrendPoint } from '../models';
import { MockBackend, csvCell } from './mock-backend';

describe('MockBackend', () => {
  let backend: MockBackend;
  const get = (path: string, params: Record<string, string> = {}) =>
    backend.handle({ method: 'GET', path, params, body: null });

  beforeEach(() => {
    backend = TestBed.inject(MockBackend);
    backend.reset(new Date(2026, 11, 15)); // 15 Dec 2026
  });

  it('only exposes synthetic demo data', () => {
    expect(get('/me').body).toEqual({
      id: 1,
      name: 'Demo User',
      email: 'demo@example.com',
      displayName: 'Demo User',
      avatarUrl: null,
      baseCurrency: 'BRL',
    });
    const accounts = get('/spaces/1/accounts').body as { name: string }[];
    expect(accounts.filter((a) => a.name.includes('4000')).every((a) => a.name.includes('4000 XXXX XXXX 0000'))).toBe(true);
  });

  it('has no real login: the demo user is always logged in, logout is a no-op', () => {
    expect(get('/auth/providers').body).toEqual({ google: false, devLogin: false, demo: true });
    expect(backend.handle({ method: 'POST', path: '/auth/logout', params: {}, body: null }).status).toBe(204);
    expect(get('/me').status).toBe(200);
  });

  it('derives a consistent month summary', () => {
    const s = get('/spaces/1/dashboard/month', { month: '2026-12' }).body as MonthSummary;
    expect(s.month).toBe('2026-12');
    expect(s.balance).toBeCloseTo(s.income - s.expenses, 1);
    expect(s.budgets.every((b) => b.expectedPct === 0.48)).toBe(true); // 15/31
    const past = get('/spaces/1/dashboard/month', { month: '2026-10' }).body as MonthSummary;
    expect(past.budgets[0].expectedPct).toBe(1);
  });

  it('returns a 12-month trend whose parts add up', () => {
    const trend = get('/spaces/1/dashboard/trend', { months: '12' }).body as TrendPoint[];
    expect(trend).toHaveLength(12);
    expect(trend.at(-1)?.month).toBe('2026-12');
    for (const p of trend) {
      expect(p.total).toBeCloseTo(p.installmentsPrevious + p.installmentsNew + p.upfront, 1);
    }
  });

  it('filters transactions and patches categories', () => {
    const list = get('/spaces/1/transactions', { from: '2026-12-01', category: 'GROCERIES' }).body as Transaction[];
    expect(list.length).toBeGreaterThan(0);
    expect(list.every((t) => t.category === 'GROCERIES' && t.date >= '2026-12-01')).toBe(true);

    const res = backend.handle({ method: 'PATCH', path: `/spaces/1/transactions/${list[0].id}`, params: {}, body: { category: 'OTHER' } });
    expect((res.body as Transaction).category).toBe('OTHER');
  });

  it('rejects unknown PDF layouts with 422 problem details', () => {
    const form = new FormData();
    form.append('file', new File(['x'], 'unsupported.pdf'));
    form.append('institution', 'NUBANK');
    form.append('accountId', '2');
    const res = backend.handle({ method: 'POST', path: '/spaces/1/statements/import', params: {}, body: form });
    expect(res.status).toBe(422);
    expect((res.body as ProblemDetail).title).toBe('Unsupported statement layout');
  });

  it('derives a consistent "normal month" overview', () => {
    const o = get('/spaces/1/dashboard/overview', { months: '4' }).body as DashboardOverview;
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
    expect(o.kpis.reserveMonths).toBeCloseTo(o.kpis.liquidAssets! / o.normalMonth.expenses, 2);
    expect((get('/spaces/1/dashboard/overview', { months: '12' }).body as DashboardOverview).period.months).toBe(12);
  });

  it('supports CRUD on assets and reflects it in net worth', () => {
    const before = (get('/spaces/1/dashboard/overview').body as DashboardOverview).kpis.netWorth;
    const created = backend.handle({
      method: 'POST',
      path: '/spaces/1/assets',
      params: {},
      body: { name: 'Demo', type: 'CASH', currency: 'BRL', value: 1000, liquidity: 'HIGH' },
    });
    expect(created.status).toBe(201);
    const id = (created.body as Asset).id;
    expect((get('/spaces/1/dashboard/overview').body as DashboardOverview).kpis.netWorth).toBeCloseTo(before! + 1000, 2);
    const updated = backend.handle({ method: 'PUT', path: `/spaces/1/assets/${id}`, params: {}, body: { name: 'Demo 2', type: 'CASH', currency: 'BRL', value: 10, liquidity: 'HIGH' } });
    expect((updated.body as Asset).name).toBe('Demo 2');
    expect(backend.handle({ method: 'DELETE', path: `/spaces/1/assets/${id}`, params: {}, body: null }).status).toBe(204);
    const assets = get('/spaces/1/assets').body as Asset[];
    expect(assets.some((a) => a.id === id)).toBe(false);
    expect(assets.filter((a) => a.type === 'DEBT').every((a) => a.value < 0)).toBe(true);
  });

  it('exposes a synthetic payment register and paidThisMonth', () => {
    const dec = get('/spaces/1/payment-records').body as PaymentRecord[];
    expect(dec.length).toBeGreaterThan(0);
    expect(dec.every((r) => r.period === '2026-12' && r.paidOn <= '2026-12-15')).toBe(true);
    expect((get('/spaces/1/payment-records', { month: '2026-11' }).body as PaymentRecord[]).length).toBe(9);
    const payments = get('/spaces/1/scheduled-payments').body as ScheduledPayment[];
    const salary = payments.find((p) => p.id === 1)!;
    expect(salary.paidThisMonth).toEqual({ recordId: dec.find((r) => r.scheduledPaymentId === 1)!.id, paidOn: '2026-12-05' });
    expect(payments.find((p) => p.name === 'Condominio')!.paidThisMonth).toBeNull();
    expect(payments.find((p) => p.id === 6)!.paidThisMonth).toBeNull(); // due on the 18th
  });

  it('marks as paid, adjusts the asset, rejects duplicates and reverts on DELETE', () => {
    const asset = () => (get('/spaces/1/assets').body as Asset[]).find((a) => a.id === 2)!; // USD savings
    const before = asset().value;
    const res = backend.handle({
      method: 'POST',
      path: '/spaces/1/scheduled-payments/6/pay',
      params: {},
      body: { paidOn: '2026-12-14', amount: 252.5, fromAssetId: 2, note: ' ok ' },
    });
    expect(res.status).toBe(201);
    const rec = res.body as PaymentRecord;
    expect(rec).toMatchObject({ scheduledPaymentId: 6, name: 'Luz', period: '2026-12', amount: 252.5, currency: 'BRL', fromAssetId: 2, note: 'ok' });
    expect(asset().value).toBeCloseTo(before - 50, 2); // 252.5 BRL / 5.05
    expect((get('/spaces/1/scheduled-payments').body as ScheduledPayment[]).find((p) => p.id === 6)!.paidThisMonth?.recordId).toBe(rec.id);

    const dup = backend.handle({ method: 'POST', path: '/spaces/1/scheduled-payments/6/pay', params: {}, body: {} });
    expect(dup.status).toBe(409);

    expect(backend.handle({ method: 'DELETE', path: `/spaces/1/payment-records/${rec.id}`, params: {}, body: null }).status).toBe(204);
    expect(asset().value).toBeCloseTo(before, 2);
    expect(backend.handle({ method: 'DELETE', path: `/spaces/1/payment-records/${rec.id}`, params: {}, body: null }).status).toBe(404);
  });

  it('defaults the pay body and increases the asset for income', () => {
    const before = (get('/spaces/1/assets').body as Asset[]).find((a) => a.id === 1)!.value;
    const res = backend.handle({ method: 'POST', path: '/spaces/1/scheduled-payments/9/pay', params: {}, body: { fromAssetId: 1 } });
    expect(res.body).toMatchObject({ paidOn: '2026-12-15', period: '2026-12', amount: 250, currency: 'USD', note: null });
    expect((get('/spaces/1/assets').body as Asset[]).find((a) => a.id === 1)!.value).toBeCloseTo(before + 250 * 5.05, 2);
    expect(backend.handle({ method: 'POST', path: '/spaces/1/scheduled-payments/999/pay', params: {}, body: {} }).status).toBe(404);
  });

  it('exports the register as CSV, newest first', () => {
    const csv = get('/spaces/1/payment-records/export.csv').body as string;
    const lines = csv.trim().split('\n');
    expect(lines[0]).toBe('period,paid_on,name,type,amount,currency');
    expect(lines[1]).toMatch(/^2026-12,2026-12-\d\d,/);
    expect(lines).toContain('2026-11,2026-11-28,Freelance Demo (Ecuador),INCOME,250.00,USD');
    const dates = lines.slice(1).map((l) => l.split(',')[1]);
    expect([...dates].sort().reverse()).toEqual(dates);
  });

  it('neutralizes spreadsheet formulas in CSV text cells, like the backend', () => {
    expect(csvCell('=HYPERLINK("https://x.example")')).toBe(`"'=HYPERLINK(""https://x.example"")"`);
    expect(['+1', '-1', '@A', '\tT'].map(csvCell)).toEqual(["'+1", "'-1", "'@A", "'\tT"]);
    expect(csvCell('Luz, agua')).toBe('"Luz, agua"');
    expect(csvCell('Arriendo')).toBe('Arriendo');
  });

  it('returns 404 for unknown routes', () => {
    expect(get('/spaces/1/nope').status).toBe(404);
  });

  it('computes goals like the API and accepts manual contributions', () => {
    const goals = get('/spaces/1/goals').body as Goal[];
    expect(goals.map((g) => g.savedSource)).toEqual(['LIQUID_ASSETS', 'MANUAL', 'MANUAL']);
    const emergency = goals[0];
    expect(emergency.target).toBeCloseTo((emergency.monthlyExpenses ?? 0) * 3, 1);
    const trip = goals[1];
    expect(trip.targetDate).toBe('2027-05-01');
    expect(trip.monthsLeft).toBe(5);
    expect(trip.monthlyNeeded).toBeCloseTo((1800 - 540) / 5, 2);
    const after = backend.handle({ method: 'POST', path: '/spaces/1/goals/2/contributions', params: {}, body: { amount: 60 } });
    expect((after.body as Goal).saved).toBe(600);
    expect(backend.handle({ method: 'POST', path: '/spaces/1/goals/1/contributions', params: {}, body: { amount: 1 } }).status).toBe(400);
  });

  it('creates, updates and deletes goals', () => {
    const created = backend.handle({ method: 'POST', path: '/spaces/1/goals', params: {}, body: { name: 'Auto', kind: 'SAVINGS', currency: 'BRL', targetAmount: 5000, targetDate: '2027-06-15', savedAmount: 1000 } });
    expect(created.status).toBe(201);
    const goal = created.body as Goal;
    expect(goal.progress).toBe(0.2);
    expect(goal.monthsLeft).toBe(6);
    const updated = backend.handle({ method: 'PUT', path: `/spaces/1/goals/${goal.id}`, params: {}, body: { name: 'Auto', kind: 'SAVINGS', currency: 'BRL', targetAmount: 4000 } });
    expect((updated.body as Goal).progress).toBe(0.25);
    expect(backend.handle({ method: 'DELETE', path: `/spaces/1/goals/${goal.id}`, params: {}, body: null }).status).toBe(204);
  });

  it('projects the liquid balance from unpaid scheduled payments', () => {
    const p = get('/spaces/1/dashboard/projection', { days: '45' }).body as Projection;
    expect(p.points).toHaveLength(45);
    expect(p.points[0].date).toBe('2026-12-15');
    // "Condominio" (day 10) is left unpaid in the demo register: counted today as overdue.
    const condo = p.events.find((e) => e.name === 'Condominio' && e.overdue);
    expect(condo?.date).toBe('2026-12-15');
    // Rent (day 10) was paid this month, so it only appears in January.
    expect(p.events.filter((e) => e.name === 'Arriendo').map((e) => e.date)).toEqual(['2027-01-10']);
    const net = p.events.reduce((s, e) => s + e.amountBase, 0);
    expect(p.endBalance).toBeCloseTo(p.startBalance + net, 1);
    expect(p.lowest.balance).toBe(Math.min(...p.points.map((pt) => pt.balance)));
  });

  it('keeps the current month in the review inbox and confirms in bulk', () => {
    const count = () => (get('/spaces/1/transactions/review/count').body as { pending: number }).pending;
    const pending = get('/spaces/1/transactions', { reviewed: 'false' }).body as Transaction[];
    expect(pending.length).toBeGreaterThan(0);
    expect(count()).toBe(pending.length);
    expect(pending.every((t) => t.date.startsWith('2026-12') && t.kind !== 'PAYMENT')).toBe(true);
    const [first, second] = pending;
    const done = backend.handle({ method: 'POST', path: '/spaces/1/transactions/review', params: {}, body: { ids: [first.id, second.id], category: 'GROCERIES', createRule: true } });
    expect((done.body as Transaction[]).every((t) => t.reviewed && t.category === 'GROCERIES')).toBe(true);
    expect(count()).toBe(pending.length - 2);
    const rules = get('/spaces/1/category-rules').body as CategoryRule[];
    expect(rules.some((r) => r.category === 'GROCERIES' && r.priority === 200)).toBe(true);
    expect(backend.handle({ method: 'POST', path: '/spaces/1/transactions/review', params: {}, body: { ids: [] } }).status).toBe(400);
    expect(backend.handle({ method: 'POST', path: '/spaces/1/transactions/review', params: {}, body: { ids: [999999] } }).status).toBe(404);
  });

  it('deletes a category rule and answers 404 for an unknown one (critique M3)', () => {
    const [rule] = get('/spaces/1/category-rules').body as CategoryRule[];
    expect(backend.handle({ method: 'DELETE', path: `/spaces/1/category-rules/${rule.id}`, params: {}, body: null }).status).toBe(204);
    expect((get('/spaces/1/category-rules').body as CategoryRule[]).some((r) => r.id === rule.id)).toBe(false);
    expect(backend.handle({ method: 'DELETE', path: `/spaces/1/category-rules/${rule.id}`, params: {}, body: null }).status).toBe(404);
  });

  it('detects the demo subscriptions, the price increase and the cancelled one', () => {
    const r = get('/spaces/1/recurring', { months: '6' }).body as RecurringReport;
    expect(r.charges.map((c) => c.key)).toEqual(expect.arrayContaining(['ACADEMIA EXEMPLO', 'TELEFONIA DEMO MOVEL', 'STREAMING FICTICIO', 'MUSICA EXEMPLO', 'NUVEM DEMO']));
    expect(r.charges.at(-1)?.key).toBe('NUVEM DEMO'); // missing ones go last
    const byKey = new Map(r.charges.map((c) => [c.key, c]));
    expect(byKey.get('STREAMING FICTICIO')?.priceChange).toBeCloseTo(0.1253, 4);
    expect(byKey.get('STREAMING FICTICIO')?.missing).toBe(false);
    expect(byKey.get('NUVEM DEMO')?.missing).toBe(true);
    expect(byKey.get('ACADEMIA EXEMPLO')?.amount).toBe(119.9);
    expect(r.priceIncreases).toBeGreaterThanOrEqual(1);
    const active = r.charges.filter((c) => !c.missing);
    expect(r.monthlyTotal).toBeCloseTo(active.reduce((s, c) => s + c.amountBase, 0), 2);
  });

  it('applies recurring decisions to the planned month', () => {
    const before = get('/spaces/1/recurring').body as RecurringReport;
    expect(before.plannedSavings).toBe(0);
    expect(before.budgetLimit).toBe(250);
    const streaming = before.charges.find((c) => c.key === 'STREAMING FICTICIO')!;
    expect(streaming.hint).toBe('PRICE_UP');
    backend.handle({ method: 'PUT', path: '/spaces/1/recurring/decisions', params: {}, body: { key: 'STREAMING FICTICIO', currency: 'BRL', decision: 'DOWNGRADE', newAmount: 19.9 } });
    backend.handle({ method: 'PUT', path: '/spaces/1/recurring/decisions', params: {}, body: { key: 'ACADEMIA EXEMPLO', currency: 'BRL', decision: 'CANCEL' } });
    const after = get('/spaces/1/recurring').body as RecurringReport;
    expect(after.plannedSavings).toBeCloseTo(44.9 - 19.9 + 119.9, 2);
    // Charged on day 2, decided on the 15th: not "still charged after cancelling" yet.
    expect(after.charges.find((c) => c.key === 'ACADEMIA EXEMPLO')!.hint).toBeNull();
    expect(after.charges.find((c) => c.key === 'ACADEMIA EXEMPLO')!.decision?.decision).toBe('CANCEL');
    expect(backend.handle({ method: 'PUT', path: '/spaces/1/recurring/decisions', params: {}, body: { key: 'X', currency: 'BRL', decision: 'DOWNGRADE' } }).status).toBe(400);
    backend.handle({ method: 'DELETE', path: '/spaces/1/recurring/decisions', params: { key: 'ACADEMIA EXEMPLO', currency: 'BRL' }, body: null });
    expect((get('/spaces/1/recurring').body as RecurringReport).charges.find((c) => c.key === 'ACADEMIA EXEMPLO')!.decision).toBeNull();
  });

  it('tracks a trip, its pace and its expenses', () => {
    const [trip] = get('/spaces/1/trips').body as Trip[];
    expect(trip.status).toBe('ONGOING');
    expect(trip.day).toBe(6);
    expect(trip.totalDays).toBe(16);
    expect(trip.lines.find((l) => l.name === 'Regalos')!.overPace).toBe(true);
    const updated = backend.handle({ method: 'POST', path: `/spaces/1/trips/${trip.id}/expenses`, params: {}, body: { lineId: trip.lines[1].id, date: '2026-12-15', description: 'Taxi', amount: 20 } }).body as Trip;
    expect(updated.spent).toBeCloseTo(trip.spent + 20, 2);
    const list = get(`/spaces/1/trips/${trip.id}/expenses`).body as TripExpense[];
    expect(list[0].description).toBe('Taxi');
    expect(list[0].lineName).toBe('Transporte');
    const back = backend.handle({ method: 'DELETE', path: `/spaces/1/trips/${trip.id}/expenses/${list[0].id}`, params: {}, body: null }).body as Trip;
    expect(back.spent).toBeCloseTo(trip.spent, 2);
    const created = backend.handle({ method: 'POST', path: '/spaces/1/trips', params: {}, body: { name: 'Otro', startDate: '2027-02-01', endDate: '2027-02-03', currency: 'BRL', lines: [{ name: 'A', limit: 100 }] } });
    expect(created.status).toBe(201);
    expect((created.body as Trip).status).toBe('UPCOMING');
  });

  describe('spaces', () => {
    it('lists the two demo spaces, personal first', () => {
      const spaces = get('/spaces').body as Space[];
      expect(spaces.map((s) => [s.id, s.name, s.personal])).toEqual([
        [1, 'Personal', true],
        [2, 'Casa (compartido)', false],
      ]);
    });

    it('keeps distinct data per space', () => {
      const personal = (get('/spaces/1/accounts').body as Account[]).map((a) => a.name);
      const household = (get('/spaces/2/accounts').body as Account[]).map((a) => a.name);
      expect(household).toContain('Cuenta conjunta Demo');
      expect(personal.some((n) => household.includes(n))).toBe(false);
      const householdTx = get('/spaces/2/transactions').body as Transaction[];
      expect(householdTx.length).toBeGreaterThan(0);
      expect(householdTx.every((t) => t.accountId === 1 || t.accountId === 2)).toBe(true);
      expect(householdTx.some((t) => t.accountId === 2)).toBe(true); // the joint account pays by debit

      backend.handle({ method: 'POST', path: '/spaces/2/assets', params: {}, body: { name: 'Solo en casa', type: 'CASH', currency: 'BRL', value: 1, liquidity: 'HIGH' } });
      expect((get('/spaces/2/assets').body as Asset[]).some((a) => a.name === 'Solo en casa')).toBe(true);
      expect((get('/spaces/1/assets').body as Asset[]).some((a) => a.name === 'Solo en casa')).toBe(false);
    });

    it('answers 404 for unknown spaces and unprefixed data routes', () => {
      expect(get('/spaces/999/accounts').status).toBe(404);
      expect(get('/accounts').status).toBe(404);
    });

    it('creates, renames and deletes a shared space (never the personal one)', () => {
      const created = backend.handle({ method: 'POST', path: '/spaces', params: {}, body: { name: ' Viaje ', baseCurrency: 'USD' } });
      expect(created.status).toBe(201);
      const space = created.body as Space;
      expect(space).toMatchObject({ name: 'Viaje', personal: false, role: 'OWNER' });
      expect(get(`/spaces/${space.id}/accounts`).body).toEqual([]);

      const renamed = backend.handle({ method: 'PATCH', path: `/spaces/${space.id}`, params: {}, body: { name: 'Viaje 2027' } });
      expect((renamed.body as Space).name).toBe('Viaje 2027');
      expect(backend.handle({ method: 'DELETE', path: `/spaces/${space.id}`, params: {}, body: null }).status).toBe(204);
      expect(get(`/spaces/${space.id}`).status).toBe(404);
      expect(backend.handle({ method: 'DELETE', path: '/spaces/1', params: {}, body: null }).status).toBe(409);
    });
  });

  describe('members and permissions (v1.8)', () => {
    const send = (method: string, path: string, body: unknown = null) => backend.handle({ method, path, params: {}, body });

    it('lists invented members of the shared space, the demo user as owner', () => {
      const members = get('/spaces/2/members').body as Member[];
      expect(members.map((m) => [m.displayName, m.role])).toEqual([
        ['Demo User', 'OWNER'],
        ['Ana Ejemplo', 'EDITOR'],
        ['Bruno Ejemplo', 'VIEWER'],
      ]);
      expect(members[1]).toMatchObject({ accountScope: 'SELECTED', accountIds: [2] });
      expect(members[2].effective.PAYMENTS).toBe('EDIT');
      expect(members.every((m) => m.email?.endsWith('@example.com'))).toBe(true);
      expect(get('/spaces/2/me').body).toMatchObject({ role: 'OWNER', accountScope: 'ALL', effective: { MEMBERS: 'EDIT' } });
    });

    it('saves a level change and keeps the invariants', () => {
      const updated = send('PATCH', '/spaces/2/members/23', { overrides: { PAYMENTS: 'VIEW', ASSETS: 'NONE' } });
      expect(updated.status).toBe(200);
      expect((updated.body as Member).overrides).toEqual({ ASSETS: 'NONE' }); // PAYMENTS VIEW is the VIEWER default
      expect(send('PATCH', '/spaces/2/members/21', { role: 'ADMIN' }).status).toBe(409); // last owner
      expect(send('DELETE', '/spaces/2/members/21').status).toBe(409);
      expect(send('PATCH', '/spaces/2/members/23', { overrides: { MEMBERS: 'EDIT' } }).status).toBe(400);
      expect(send('PATCH', '/spaces/2/members/22', { accountScope: 'SELECTED', accountIds: [999] }).status).toBe(404);
    });

    it('can answer as another member: the same rules as the backend', () => {
      backend.actAs(2, 23); // Bruno: VIEWER with PAYMENTS = EDIT
      expect(get('/spaces/2/me').body).toMatchObject({ role: 'VIEWER', effective: { PAYMENTS: 'EDIT', IMPORT: 'NONE' } });
      expect(get('/spaces/2/members').status).toBe(403);
      expect(get('/spaces/2/transactions').status).toBe(200);
      expect(send('POST', '/spaces/2/transactions/review', { ids: [1] }).status).toBe(403);
      expect(send('POST', '/spaces/2/assets', { name: 'x' }).status).toBe(403);
      const payment = (get('/spaces/2/scheduled-payments').body as ScheduledPayment[])[0];
      expect(send('POST', `/spaces/2/scheduled-payments/${payment.id}/pay`, {}).status).not.toBe(403);
      expect(get('/spaces').body).toEqual(expect.arrayContaining([expect.objectContaining({ id: 2, role: 'VIEWER' })]));

      backend.actAs(2, 22); // Ana: EDITOR limited to the joint account
      expect((get('/spaces/2/accounts').body as Account[]).map((a) => a.id)).toEqual([2]);
      expect((get('/spaces/2/transactions').body as Transaction[]).every((t) => t.accountId === 2)).toBe(true);
      expect(send('PATCH', '/spaces/2', { name: 'x' }).status).toBe(403);

      backend.actAs(2, null);
      expect(get('/spaces/2/me').body).toMatchObject({ role: 'OWNER' });
    });

    it('hides asset figures without ASSETS VIEW and needs ASSETS EDIT to pay from an asset (security review #3, #4)', () => {
      const asset = (get('/spaces/2/assets').body as Asset[]).find((a) => a.type !== 'DEBT')!;
      const payment = (get('/spaces/2/scheduled-payments').body as ScheduledPayment[])[0];
      backend.actAs(2, 23); // Bruno: VIEWER with PAYMENTS = EDIT, ASSETS = VIEW
      expect(send('POST', `/spaces/2/scheduled-payments/${payment.id}/pay`, { period: '2031-01', fromAssetId: asset.id }).status).toBe(403);
      expect(send('POST', `/spaces/2/scheduled-payments/${payment.id}/pay`, { period: '2031-01' }).status).toBe(201);
      expect((get('/spaces/2/assets').body as Asset[]).find((a) => a.id === asset.id)!.value).toBe(asset.value);

      backend.actAs(2, null);
      expect(send('PATCH', '/spaces/2/members/23', { overrides: { PAYMENTS: 'EDIT', ASSETS: 'NONE' } }).status).toBe(200);
      backend.actAs(2, 23);
      expect(get('/spaces/2/assets').status).toBe(403);
      const kpis = (get('/spaces/2/dashboard/overview').body as DashboardOverview).kpis;
      expect([kpis.netWorth, kpis.liquidAssets, kpis.reserveMonths]).toEqual([null, null, null]);
      const projection = get('/spaces/2/dashboard/projection').body as Projection;
      expect(projection.includesAssets).toBe(false);
      expect(projection.startBalance).toBe(0);
    });

    it('a member who leaves no longer sees the space', () => {
      backend.actAs(2, 22);
      expect(send('DELETE', '/spaces/2/members/22').status).toBe(204);
      // back to the demo user, who no longer sees Ana in the list
      expect((get('/spaces/2/members').body as Member[]).map((m) => m.memberId)).toEqual([21, 23]);
    });
  });

  describe('demo personas', () => {
    const send = (method: string, path: string, body: unknown = null) => backend.handle({ method, path, params: {}, body });

    it('answers /me, /spaces and /spaces/{id}/me as the persona', () => {
      backend.setPersona('viewer');
      expect(get('/me').body).toMatchObject({ id: 3, displayName: 'Bruno Ejemplo', email: 'bruno.ejemplo@example.com' });
      // Bruno only belongs to the shared space: the personal space of the demo user does not exist for him
      expect(get('/spaces').body).toEqual([expect.objectContaining({ id: 2, name: 'Casa (compartido)', role: 'VIEWER' })]);
      expect(get('/spaces/1/accounts').status).toBe(404);
      expect(get('/spaces/2/me').body).toMatchObject({ memberId: 23, role: 'VIEWER', effective: { PAYMENTS: 'EDIT', IMPORT: 'NONE', MEMBERS: 'NONE' } });

      backend.setPersona('owner');
      expect(get('/me').body).toMatchObject({ id: 1, displayName: 'Demo User' });
      expect((get('/spaces').body as Space[]).map((s) => s.id)).toEqual([1, 2]);
    });

    it('rejects writes without EDIT with 403, per persona', () => {
      backend.setPersona('viewer');
      expect(send('POST', '/spaces/2/transactions/review', { ids: [1] }).status).toBe(403);
      expect(send('PUT', '/spaces/2/budgets/GROCERIES', { monthlyLimit: 1 }).status).toBe(403);
      expect(send('PATCH', '/spaces/2/members/22', { role: 'VIEWER' }).status).toBe(403);
      const payment = (get('/spaces/2/scheduled-payments').body as ScheduledPayment[])[0];
      expect(send('POST', `/spaces/2/scheduled-payments/${payment.id}/pay`, {}).status).not.toBe(403);

      backend.setPersona('editor');
      expect(send('PUT', '/spaces/2/budgets/GROCERIES', { monthlyLimit: 1 }).status).toBe(200);
      expect(send('POST', '/spaces/2/assets', { name: 'x' }).status).toBe(403); // ASSETS: VIEW for an editor
      expect(get('/spaces/2/members').status).toBe(403);
    });

    it('filters every account-linked read by the visible accounts of the persona', () => {
      const month = '2026-12';
      const owner = {
        month: get('/spaces/2/dashboard/month', { month }).body as MonthSummary,
        statements: get('/spaces/2/statements').body as { accountId: number }[],
        recurring: get('/spaces/2/recurring').body as RecurringReport,
      };
      backend.setPersona('editor'); // Ana: only account 2
      const txs = get('/spaces/2/transactions').body as Transaction[];
      expect(txs.length).toBeGreaterThan(0);
      expect(txs.every((t) => t.accountId === 2)).toBe(true);
      const pending = txs.filter((t) => !t.reviewed).length;
      expect(get('/spaces/2/transactions/review/count').body).toEqual({ pending });
      const statements = get('/spaces/2/statements').body as { accountId: number }[];
      expect(statements.every((s) => s.accountId === 2)).toBe(true);
      expect(statements.length).toBeLessThanOrEqual(owner.statements.length);

      const summary = get('/spaces/2/dashboard/month', { month }).body as MonthSummary;
      const expenses = txs
        .filter((t) => t.date.startsWith(month))
        .reduce((sum, t) => sum + (['PURCHASE', 'INSTALLMENT', 'NEW_INSTALLMENT_PURCHASE', 'FEE', 'INTEREST'].includes(t.kind) ? t.amount : t.kind === 'REFUND' ? -t.amount : 0), 0);
      expect(summary.expenses).toBeCloseTo(expenses, 1);
      expect(summary.expenses).toBeLessThan(owner.month.expenses);

      const keys = (r: RecurringReport) => r.charges.map((c) => c.key);
      expect(keys(owner.recurring)).toEqual(expect.arrayContaining(['STREAMING CASA DEMO', 'INTERNET CASA DEMO']));
      const recurring = get('/spaces/2/recurring').body as RecurringReport;
      expect(keys(recurring)).toContain('INTERNET CASA DEMO');
      expect(keys(recurring)).not.toContain('STREAMING CASA DEMO'); // charged to the card Ana does not see
    });

    it('a persona who creates a space owns it', () => {
      backend.setPersona('editor');
      const created = send('POST', '/spaces', { name: 'De Ana', baseCurrency: 'BRL' }).body as Space;
      expect(get(`/spaces/${created.id}/me`).body).toMatchObject({ role: 'OWNER' });
      expect((get(`/spaces/${created.id}/members`).body as Member[])[0]).toMatchObject({ displayName: 'Ana Ejemplo' });
      backend.setPersona('owner');
      expect(get(`/spaces/${created.id}`).status).toBe(404);
    });
  });
});
