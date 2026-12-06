import { Injectable } from '@angular/core';
import {
  Asset,
  AssetInput,
  Budget,
  BudgetStatus,
  Category,
  CategoryAmount,
  CategoryRule,
  CutBackItem,
  DashboardOverview,
  FlowLine,
  Goal,
  GoalInput,
  ImportableInstitution,
  MonthSummary,
  PayInput,
  PaymentRecord,
  Projection,
  ProjectionEvent,
  ProblemDetail,
  ReviewInput,
  ScheduledPayment,
  ScheduledPaymentType,
  StatementSummary,
  Transaction,
  TrendPoint,
} from '../models';
import {
  DEMO_ACCOUNTS,
  DEMO_ASSETS,
  DEMO_BUDGETS,
  DEMO_FX_USD,
  DEMO_GOALS,
  DEMO_SUBSCRIPTIONS,
  DEMO_INSTALLMENT_PLANS,
  DEMO_MERCHANTS,
  DEMO_RULES,
  DEMO_SCHEDULED_PAYMENTS,
  DEMO_STATEMENTS,
  DEMO_USER,
  DemoGoal,
  demoPaymentRecords,
} from './fixtures';
import { detectRecurring } from './recurring-detect';

export interface MockRequest {
  method: string;
  /** Path relative to the API base URL, e.g. `/transactions/12`. */
  path: string;
  params: Record<string, string | null>;
  body: unknown;
}

export interface MockResponse {
  status: number;
  body: unknown;
}

const EXPENSE_KINDS = new Set(['PURCHASE', 'INSTALLMENT', 'NEW_INSTALLMENT_PURCHASE', 'FEE', 'INTEREST']);
const MONTHLY_INCOME = 12000;

/** Category a non-card scheduled payment counts against when comparing with budgets. */
const FIXED_PAYMENT_CATEGORY: Partial<Record<ScheduledPaymentType, Category>> = {
  RENT: 'RENT',
  UTILITY: 'UTILITIES',
  SUBSCRIPTION: 'SUBSCRIPTIONS',
};

/** Deterministic PRNG so the demo looks the same on every reload. */
function mulberry32(seed: number): () => number {
  let a = seed;
  return () => {
    a |= 0;
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const round2 = (n: number) => Math.round(n * 100) / 100;
const pad = (n: number) => String(n).padStart(2, '0');

function addMonths(year: number, month0: number, delta: number): { year: number; month0: number } {
  const d = new Date(year, month0 + delta, 1);
  return { year: d.getFullYear(), month0: d.getMonth() };
}

function ym(year: number, month0: number): string {
  return `${year}-${pad(month0 + 1)}`;
}

function daysInMonth(year: number, month0: number): number {
  return new Date(year, month0 + 1, 0).getDate();
}

/**
 * In-memory fake of the Spring Boot API used by `mockBackendInterceptor`.
 * Generates ~12 months of synthetic card transactions and derives the
 * dashboard aggregates from them, so every screen is consistent.
 */
@Injectable({ providedIn: 'root' })
export class MockBackend {
  private today = new Date();
  private transactions: Transaction[] = [];
  private budgets: Budget[] = structuredClone(DEMO_BUDGETS);
  private rules: CategoryRule[] = structuredClone(DEMO_RULES);
  private payments: ScheduledPayment[] = structuredClone(DEMO_SCHEDULED_PAYMENTS);
  private statements: StatementSummary[] = structuredClone(DEMO_STATEMENTS);
  private assets: Asset[] = structuredClone(DEMO_ASSETS);
  private records: PaymentRecord[] = [];
  private goals: DemoGoal[] = structuredClone(DEMO_GOALS);
  /** Explicit target dates set through the API (goal id -> ISO date). */
  private goalDates = new Map<number, string | null>();
  /** Asset adjustment made by each record, so DELETE can revert it. */
  private adjustments = new Map<number, { assetId: number; delta: number }>();
  private nextId = 10_000;

  constructor() {
    this.reset(new Date());
  }

  /** Regenerates the data set relative to `today` (useful in tests). */
  reset(today: Date): void {
    this.today = today;
    this.transactions = this.generateTransactions();
    this.budgets = structuredClone(DEMO_BUDGETS);
    this.rules = structuredClone(DEMO_RULES);
    this.payments = structuredClone(DEMO_SCHEDULED_PAYMENTS);
    this.statements = structuredClone(DEMO_STATEMENTS);
    this.assets = structuredClone(DEMO_ASSETS);
    this.records = demoPaymentRecords(today, this.payments);
    this.goals = structuredClone(DEMO_GOALS);
    this.goalDates.clear();
    this.adjustments.clear();
  }

  handle(req: MockRequest): MockResponse {
    const { method, path } = req;
    const idMatch = /^\/(transactions|scheduled-payments|assets|payment-records|goals)\/(\d+)$/.exec(path);
    const payMatch = /^\/scheduled-payments\/(\d+)\/pay$/.exec(path);
    const budgetMatch = /^\/budgets\/([A-Z_]+)$/.exec(path);
    const contributionMatch = /^\/goals\/(\d+)\/contributions$/.exec(path);

    if (method === 'GET') {
      switch (path) {
        case '/me':
          return ok(DEMO_USER);
        case '/accounts':
          return ok(DEMO_ACCOUNTS);
        case '/statements':
          return ok(this.listStatements(req.params['accountId']));
        case '/transactions':
          return ok(this.listTransactions(req.params));
        case '/category-rules':
          return ok([...this.rules].sort((a, b) => a.priority - b.priority));
        case '/budgets':
          return ok(this.budgets);
        case '/scheduled-payments':
          return ok(this.listPayments());
        case '/payment-records': {
          const month = req.params['month'] || ym(this.today.getFullYear(), this.today.getMonth());
          return ok(this.records.filter((r) => r.period === month).map((r) => ({ ...r })));
        }
        case '/payment-records/export.csv':
          return ok(this.exportCsv());
        case '/dashboard/month':
          return ok(this.monthSummary(req.params['month'] ?? ym(this.today.getFullYear(), this.today.getMonth())));
        case '/assets':
          return ok(this.assets.map((a) => ({ ...a })));
        case '/dashboard/overview':
          return ok(this.overview(Number(req.params['months'] ?? 4)));
        case '/dashboard/trend':
          return ok(this.trend(Number(req.params['months'] ?? 12)));
        case '/dashboard/projection':
          return ok(this.projection(Number(req.params['days'] ?? 90)));
        case '/goals':
          return ok(this.goals.map((g) => this.goalDto(g)));
        case '/recurring':
          return ok(detectRecurring(this.transactions, this.today, Number(req.params['months'] ?? 6), DEMO_FX_USD));
        case '/transactions/review/count':
          return ok({ pending: this.transactions.filter((t) => !t.reviewed).length });
      }
    }
    if (method === 'POST' && path === '/statements/import') {
      return this.importStatement(req.body);
    }
    if (method === 'POST' && path === '/category-rules') {
      const rule = { ...(req.body as Omit<CategoryRule, 'id'>), id: this.nextId++ };
      this.rules.push(rule);
      return { status: 201, body: rule };
    }
    if (method === 'POST' && path === '/scheduled-payments') {
      const payment = { ...(req.body as Omit<ScheduledPayment, 'id'>), id: this.nextId++ };
      this.payments.push(payment);
      return { status: 201, body: payment };
    }
    if (method === 'POST' && payMatch) {
      return this.pay(Number(payMatch[1]), (req.body ?? {}) as PayInput);
    }
    if (method === 'POST' && path === '/assets') {
      const asset: Asset = { ...(req.body as AssetInput), id: this.nextId++, updatedAt: toIso(this.today) };
      this.assets.push(asset);
      return { status: 201, body: asset };
    }
    if (method === 'POST' && path === '/transactions/review') {
      return this.review(req.body as ReviewInput);
    }
    if (method === 'POST' && path === '/goals') {
      const goal = this.storeGoal(this.nextId++, req.body as GoalInput, 0);
      this.goals.push(goal);
      return { status: 201, body: this.goalDto(goal) };
    }
    if (method === 'POST' && contributionMatch) {
      const goal = this.goals.find((g) => g.id === Number(contributionMatch[1]));
      if (!goal) return notFound(path);
      if (goal.assetId !== null || goal.kind === 'EMERGENCY') {
        const problem: ProblemDetail = { type: 'about:blank', title: 'Bad Request', status: 400, detail: 'Esta meta sigue el valor de un activo; actualiza el activo.' };
        return { status: 400, body: problem };
      }
      goal.savedAmount = Math.max(0, round2(goal.savedAmount + Number((req.body as { amount: number }).amount)));
      return ok(this.goalDto(goal));
    }
    if (method === 'PUT' && budgetMatch) {
      return ok(this.upsertBudget(budgetMatch[1] as Category, (req.body as { monthlyLimit: number }).monthlyLimit));
    }
    if (idMatch) {
      const [, resource, rawId] = idMatch;
      const id = Number(rawId);
      if (resource === 'transactions' && method === 'PATCH') {
        const tx = this.transactions.find((t) => t.id === id);
        if (!tx) return notFound(path);
        tx.category = (req.body as { category: Category }).category;
        tx.reviewed = true;
        return ok({ ...tx });
      }
      if (resource === 'assets') {
        const index = this.assets.findIndex((a) => a.id === id);
        if (index < 0) return notFound(path);
        if (method === 'PUT') {
          this.assets[index] = { ...(req.body as AssetInput), id, updatedAt: toIso(this.today) };
          return ok(this.assets[index]);
        }
        if (method === 'DELETE') {
          this.assets.splice(index, 1);
          return { status: 204, body: null };
        }
      }
      if (resource === 'goals') {
        const index = this.goals.findIndex((g) => g.id === id);
        if (index < 0) return notFound(path);
        if (method === 'PUT') {
          const body = req.body as GoalInput;
          this.goals[index] = this.storeGoal(id, body, body.savedAmount ?? this.goals[index].savedAmount);
          return ok(this.goalDto(this.goals[index]));
        }
        if (method === 'DELETE') {
          this.goals.splice(index, 1);
          return { status: 204, body: null };
        }
      }
      if (resource === 'payment-records' && method === 'DELETE') {
        return this.deleteRecord(id, path);
      }
      if (resource === 'scheduled-payments') {
        const index = this.payments.findIndex((p) => p.id === id);
        if (index < 0) return notFound(path);
        if (method === 'PUT') {
          this.payments[index] = { ...(req.body as ScheduledPayment), id };
          return ok(this.payments[index]);
        }
        if (method === 'DELETE') {
          this.payments.splice(index, 1);
          return { status: 204, body: null };
        }
      }
    }
    return notFound(path);
  }

  private review(body: ReviewInput): MockResponse {
    const ids = [...new Set(body.ids ?? [])];
    if (!ids.length) {
      const problem: ProblemDetail = { type: 'about:blank', title: 'Bad Request', status: 400, detail: 'ids: no debe estar vacío' };
      return { status: 400, body: problem };
    }
    const found = ids.map((id) => this.transactions.find((t) => t.id === id));
    const missing = ids.find((_, i) => !found[i]);
    if (missing !== undefined) return notFound(`/transactions/${missing}`);
    const learned = new Set<string>();
    for (const tx of found as Transaction[]) {
      if (body.category) {
        tx.category = body.category;
        const description = tx.description.trim();
        if (body.createRule && !learned.has(description)) {
          learned.add(description);
          this.rules.push({ id: this.nextId++, pattern: description.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), category: body.category, priority: 200 });
        }
      }
      tx.reviewed = true;
    }
    return ok((found as Transaction[]).sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id).map((t) => ({ ...t })));
  }

  private storeGoal(id: number, body: GoalInput, saved: number): DemoGoal {
    const emergency = body.kind === 'EMERGENCY';
    this.goalDates.set(id, body.targetDate ?? null);
    return {
      id,
      name: body.name.trim(),
      kind: body.kind,
      currency: emergency ? 'BRL' : body.currency,
      targetAmount: emergency ? null : (body.targetAmount ?? 0),
      targetMonths: emergency ? (body.targetMonths ?? 3) : null,
      targetInMonths: null,
      assetId: body.assetId ?? null,
      savedAmount: body.assetId ? 0 : (body.savedAmount ?? saved),
    };
  }

  private goalDto(g: DemoGoal): Goal {
    const toCur = (amount: number, from: string, to: string) =>
      from === to ? amount : from === 'USD' ? amount * DEMO_FX_USD : amount / DEMO_FX_USD;
    const asset = g.assetId === null ? undefined : this.assets.find((a) => a.id === g.assetId);
    const monthlyExpenses = g.kind === 'EMERGENCY' ? round2(this.overview(3).normalMonth.expenses) : null;
    const target = round2(g.kind === 'EMERGENCY' ? (monthlyExpenses ?? 0) * (g.targetMonths ?? 0) : (g.targetAmount ?? 0));
    const liquid = this.assets.filter((a) => a.liquidity === 'HIGH').reduce((s, a) => s + toCur(a.value, a.currency, 'BRL'), 0);
    const saved = round2(Math.max(0, asset ? toCur(asset.value, asset.currency, g.currency) : g.kind === 'EMERGENCY' ? liquid : g.savedAmount));
    const remaining = round2(Math.max(0, target - saved));
    let targetDate = this.goalDates.has(g.id) ? (this.goalDates.get(g.id) ?? null) : null;
    if (!this.goalDates.has(g.id) && g.targetInMonths !== null) {
      const { year, month0 } = addMonths(this.today.getFullYear(), this.today.getMonth(), g.targetInMonths);
      targetDate = `${ym(year, month0)}-01`;
    }
    let monthsLeft: number | null = null;
    if (targetDate) {
      const [y, m] = targetDate.split('-').map(Number);
      monthsLeft = Math.max(1, (y - this.today.getFullYear()) * 12 + (m - 1 - this.today.getMonth()));
    }
    return {
      id: g.id,
      name: g.name,
      kind: g.kind,
      currency: g.currency,
      target,
      saved,
      remaining,
      progress: target === 0 ? 1 : Math.min(1, Math.round((saved / target) * 10000) / 10000),
      targetMonths: g.targetMonths,
      targetDate,
      monthsLeft,
      monthlyNeeded: monthsLeft ? Math.ceil((remaining / monthsLeft) * 100) / 100 : null,
      assetId: g.assetId,
      assetName: asset?.name ?? null,
      savedSource: asset ? 'ASSET' : g.kind === 'EMERGENCY' ? 'LIQUID_ASSETS' : 'MANUAL',
      monthlyExpenses,
    };
  }

  /** Same rules as the API: liquid assets + unpaid scheduled payments, day by day. */
  private projection(days: number): Projection {
    const n = Math.max(7, Math.min(365, Math.floor(days) || 90));
    const pad = (x: number) => String(x).padStart(2, '0');
    const iso = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
    const today = new Date(this.today.getFullYear(), this.today.getMonth(), this.today.getDate());
    const end = new Date(today.getFullYear(), today.getMonth(), today.getDate() + n - 1);
    const current = ym(today.getFullYear(), today.getMonth());
    const paid = new Set(this.records.filter((r) => r.period === current).map((r) => r.scheduledPaymentId));
    const events: ProjectionEvent[] = [];
    for (const p of this.payments) {
      for (let k = 0; ; k++) {
        const { year, month0 } = addMonths(today.getFullYear(), today.getMonth(), k);
        if (new Date(year, month0, 1) > end) break;
        if (k === 0 && paid.has(p.id)) continue;
        const due = new Date(year, month0, Math.min(p.dayOfMonth, daysInMonth(year, month0)));
        const overdue = due < today;
        const on = overdue ? today : due;
        if (on > end) continue;
        const base = round2(p.currency === 'USD' ? p.amount * DEMO_FX_USD : p.amount);
        events.push({
          date: iso(on),
          scheduledPaymentId: p.id,
          name: p.name,
          type: p.type,
          currency: p.currency,
          amountOriginal: p.amount,
          amountBase: p.type === 'INCOME' ? base : -base,
          overdue,
        });
      }
    }
    events.sort((a, b) => a.date.localeCompare(b.date) || Number(a.amountBase < 0) - Number(b.amountBase < 0) || a.name.localeCompare(b.name));
    const startBalance = round2(this.assets.filter((a) => a.liquidity === 'HIGH').reduce((s, a) => s + (a.currency === 'USD' ? a.value * DEMO_FX_USD : a.value), 0));
    const points: Projection['points'] = [];
    let balance = startBalance;
    let i = 0;
    let firstNegative: string | null = null;
    for (let d = 0; d < n; d++) {
      const date = iso(new Date(today.getFullYear(), today.getMonth(), today.getDate() + d));
      while (i < events.length && events[i].date === date) balance = round2(balance + events[i++].amountBase);
      points.push({ date, balance });
      if (firstNegative === null && balance < 0) firstNegative = date;
    }
    const lowest = points.reduce((lo, p) => (p.balance < lo.balance ? p : lo), points[0]);
    return { start: points[0].date, days: n, currency: 'BRL', fxUsd: DEMO_FX_USD, startBalance, endBalance: balance, lowest, firstNegative, points, events };
  }

  private listPayments(): ScheduledPayment[] {
    const month = ym(this.today.getFullYear(), this.today.getMonth());
    return [...this.payments]
      .sort((a, b) => a.dayOfMonth - b.dayOfMonth)
      .map((p) => {
        const record = this.records.find((r) => r.scheduledPaymentId === p.id && r.period === month);
        return { ...p, paidThisMonth: record ? { recordId: record.id, paidOn: record.paidOn } : null };
      });
  }

  private pay(id: number, body: PayInput): MockResponse {
    const payment = this.payments.find((p) => p.id === id);
    if (!payment) return notFound(`/scheduled-payments/${id}`);
    const paidOn = body.paidOn || toIso(this.today);
    const period = body.period || paidOn.slice(0, 7);
    if (this.records.some((r) => r.scheduledPaymentId === id && r.period === period)) {
      const problem: ProblemDetail = {
        type: 'about:blank',
        title: 'Conflict',
        status: 409,
        detail: `"${payment.name}" ya está marcado como pagado en ${period}.`,
      };
      return { status: 409, body: problem };
    }
    const record: PaymentRecord = {
      id: this.nextId++,
      scheduledPaymentId: id,
      name: payment.name,
      period,
      paidOn,
      amount: round2(body.amount ?? payment.amount),
      currency: payment.currency,
      fromAssetId: body.fromAssetId ?? null,
      note: body.note?.trim() || null,
    };
    if (record.fromAssetId !== null) {
      const asset = this.assets.find((a) => a.id === record.fromAssetId);
      if (!asset) return notFound(`/assets/${record.fromAssetId}`);
      const converted = record.currency === asset.currency ? record.amount : record.currency === 'USD' ? record.amount * DEMO_FX_USD : record.amount / DEMO_FX_USD;
      const delta = round2(payment.type === 'INCOME' ? converted : -converted);
      asset.value = round2(asset.value + delta);
      asset.updatedAt = toIso(this.today);
      this.adjustments.set(record.id, { assetId: asset.id, delta });
    }
    this.records.push(record);
    return { status: 201, body: { ...record } };
  }

  private deleteRecord(id: number, path: string): MockResponse {
    const index = this.records.findIndex((r) => r.id === id);
    if (index < 0) return notFound(path);
    const adjustment = this.adjustments.get(id);
    const asset = adjustment && this.assets.find((a) => a.id === adjustment.assetId);
    if (adjustment && asset) {
      asset.value = round2(asset.value - adjustment.delta);
      asset.updatedAt = toIso(this.today);
    }
    this.adjustments.delete(id);
    this.records.splice(index, 1);
    return { status: 204, body: null };
  }

  private exportCsv(): string {
    const typeOf = (r: PaymentRecord) => this.payments.find((p) => p.id === r.scheduledPaymentId)?.type ?? 'OTHER';
    const rows = [...this.records]
      .sort((a, b) => b.paidOn.localeCompare(a.paidOn) || b.id - a.id)
      .map((r) => [r.period, r.paidOn, csvCell(r.name), typeOf(r), r.amount.toFixed(2), r.currency].join(','));
    return ['period,paid_on,name,type,amount,currency', ...rows].join('\n') + '\n';
  }

  private listStatements(accountId: string | null | undefined): StatementSummary[] {
    const list = accountId ? this.statements.filter((s) => s.accountId === Number(accountId)) : this.statements;
    return [...list].sort((a, b) => b.dueDate.localeCompare(a.dueDate));
  }

  private listTransactions(params: Record<string, string | null>): Transaction[] {
    const { from, to, accountId, category, reviewed } = params;
    return this.transactions
      .filter(
        (t) =>
          (!from || t.date >= from) &&
          (!to || t.date <= to) &&
          (!accountId || t.accountId === Number(accountId)) &&
          (!category || t.category === category) &&
          (reviewed == null || reviewed === '' || String(t.reviewed) === reviewed),
      )
      .sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id)
      .map((t) => ({ ...t }));
  }

  private upsertBudget(category: Category, monthlyLimit: number): Budget {
    const existing = this.budgets.find((b) => b.category === category);
    if (existing) {
      existing.monthlyLimit = monthlyLimit;
      return { ...existing };
    }
    const created: Budget = { id: this.nextId++, category, monthlyLimit, currency: 'BRL' };
    this.budgets.push(created);
    return created;
  }

  private importStatement(body: unknown): MockResponse {
    const form = body as FormData;
    const file = form.get('file') as File | null;
    const institution = form.get('institution') as ImportableInstitution;
    const accountId = Number(form.get('accountId'));
    if (!file || /unsupported|desconocido/i.test(file.name)) {
      const problem: ProblemDetail = {
        type: 'about:blank',
        title: 'Unsupported statement layout',
        status: 422,
        detail: `El formato del PDF "${file?.name ?? '?'}" no es reconocido para ${institution}.`,
      };
      return { status: 422, body: problem };
    }
    const rnd = mulberry32(file.size + accountId);
    const closing = new Date(this.today.getFullYear(), this.today.getMonth(), 0);
    const due = new Date(this.today.getFullYear(), this.today.getMonth(), 7);
    const reconciled = institution !== 'DINERS_EC';
    const summary: StatementSummary = {
      id: this.nextId++,
      accountId,
      institution,
      closingDate: toIso(closing),
      dueDate: toIso(due),
      total: round2(1500 + rnd() * 6000),
      currency: institution === 'DINERS_EC' ? 'USD' : 'BRL',
      transactionCount: 15 + Math.floor(rnd() * 30),
      reconciled,
      warnings: reconciled ? [] : ['Saldo anterior + movimientos ≠ total (diferencia de 0,37). Revisar manualmente.'],
    };
    this.statements.unshift(summary);
    return { status: 201, body: summary };
  }

  private monthSummary(month: string): MonthSummary {
    const txs = this.transactions.filter((t) => t.date.startsWith(month));
    const byCat = new Map<Category, number>();
    let expenses = 0;
    for (const t of txs) {
      if (EXPENSE_KINDS.has(t.kind)) {
        expenses += t.amount;
        byCat.set(t.category, (byCat.get(t.category) ?? 0) + t.amount);
      } else if (t.kind === 'REFUND') {
        expenses -= t.amount;
      }
    }
    const [year, mon] = month.split('-').map(Number);
    const isCurrent = year === this.today.getFullYear() && mon - 1 === this.today.getMonth();
    const isFuture = new Date(year, mon - 1, 1) > this.today;
    const expectedPct = isFuture ? 0 : isCurrent ? round2(this.today.getDate() / daysInMonth(year, mon - 1)) : 1;
    const income = txs.length ? MONTHLY_INCOME + (mon % 3) * 121.88 : 0;

    const byCategory: CategoryAmount[] = [...byCat.entries()]
      .map(([category, amount]) => ({ category, amount: round2(amount) }))
      .sort((a, b) => b.amount - a.amount);
    const budgets: BudgetStatus[] = this.budgets.map((b) => {
      const spent = round2(byCat.get(b.category) ?? 0);
      return { category: b.category, spent, limit: b.monthlyLimit, pctUsed: round2(b.monthlyLimit ? spent / b.monthlyLimit : 0), expectedPct };
    });
    const futureInstallments = txs
      .filter((t) => t.installment)
      .reduce((sum, t) => sum + t.amount * (t.installment!.total - t.installment!.number), 0);
    const balance = income - expenses;
    return {
      month,
      currency: 'BRL',
      fxUsd: DEMO_FX_USD,
      income: round2(income),
      expenses: round2(expenses),
      balance: round2(balance),
      savingsRate: income ? Math.round((balance / income) * 1000) / 1000 : 0,
      budgets,
      byCategory,
      futureInstallments: round2(futureInstallments),
    };
  }

  /**
   * "Normal month" over the last `months` closed months (the demo treats the
   * transaction month as the statement due month), following the v1.1 rules.
   */
  private overview(months: number): DashboardOverview {
    const n = Math.max(1, Math.min(24, Math.floor(months) || 4));
    const periodMonths: string[] = [];
    for (let i = n; i >= 1; i--) {
      const { year, month0 } = addMonths(this.today.getFullYear(), this.today.getMonth(), -i);
      periodMonths.push(ym(year, month0));
    }
    const inPeriod = new Set(periodMonths);
    const toBrl = (amount: number, currency: string) => (currency === 'USD' ? amount * DEMO_FX_USD : amount);
    const signed = (t: Transaction) => (EXPENSE_KINDS.has(t.kind) ? t.amount : t.kind === 'REFUND' ? -t.amount : 0);
    const txs = this.transactions.filter((t) => inPeriod.has(t.date.slice(0, 7)) && t.kind !== 'PAYMENT');

    const flow: FlowLine[] = [];
    const fixedByCategory = new Map<Category, number>();
    const sortedPayments = [...this.payments].sort((a, b) => a.dayOfMonth - b.dayOfMonth);
    for (const p of sortedPayments.filter((p) => p.type === 'INCOME')) {
      flow.push({ concept: p.name, kind: 'INCOME', currency: p.currency, amountOriginal: p.amount, amountBase: round2(toBrl(p.amount, p.currency)) });
    }
    for (const p of sortedPayments.filter((p) => p.type !== 'INCOME' && p.type !== 'CARD_BILL')) {
      const base = round2(toBrl(p.amount, p.currency));
      flow.push({ concept: p.name, kind: 'FIXED', currency: p.currency, amountOriginal: -p.amount, amountBase: -base });
      const category = FIXED_PAYMENT_CATEGORY[p.type];
      if (category) fixedByCategory.set(category, (fixedByCategory.get(category) ?? 0) + base);
    }
    for (const account of DEMO_ACCOUNTS.filter((a) => a.type === 'CREDIT_CARD')) {
      const own = txs.filter((t) => t.accountId === account.id);
      const statementMonths = new Set(own.map((t) => t.date.slice(0, 7))).size;
      if (!statementMonths) continue;
      const avg = round2(own.reduce((s, t) => s + signed(t), 0) / statementMonths);
      flow.push({
        concept: `${account.name} (promedio ${statementMonths} facturas)`,
        kind: 'CARD',
        currency: account.currency,
        amountOriginal: account.currency === 'USD' ? -round2(avg / DEMO_FX_USD) : -avg,
        amountBase: -avg,
      });
    }

    const sumKind = (kind: FlowLine['kind']) => flow.filter((l) => l.kind === kind).reduce((s, l) => s + l.amountBase, 0);
    const income = round2(sumKind('INCOME'));
    const fixedExpenses = round2(-sumKind('FIXED'));
    const cardSpending = round2(-sumKind('CARD'));
    const expenses = round2(fixedExpenses + cardSpending);
    const balance = round2(income - expenses);

    const categoryAvg = (category: Category) =>
      round2(txs.filter((t) => t.category === category).reduce((s, t) => s + signed(t), 0) / n + (fixedByCategory.get(category) ?? 0));
    const items: CutBackItem[] = this.budgets
      .map((b) => {
        const avgSpent = categoryAvg(b.category);
        return { category: b.category, avgSpent, limit: b.monthlyLimit, savings: round2(avgSpent - b.monthlyLimit) };
      })
      .filter((i) => i.savings > 0)
      .sort((a, b) => b.savings - a.savings);
    const totalSavings = round2(items.reduce((s, i) => s + i.savings, 0));

    const netWorth = round2(this.assets.reduce((s, a) => s + toBrl(a.value, a.currency), 0));
    const liquidAssets = round2(this.assets.filter((a) => a.liquidity === 'HIGH').reduce((s, a) => s + toBrl(a.value, a.currency), 0));
    const latest = this.monthSummary(ym(this.today.getFullYear(), this.today.getMonth()));

    return {
      period: { from: periodMonths[0], to: periodMonths[periodMonths.length - 1], months: n },
      currency: 'BRL',
      fxUsd: DEMO_FX_USD,
      normalMonth: { income, fixedExpenses, cardSpending, expenses, balance, savingsRate: income ? Math.round((balance / income) * 1000) / 1000 : 0 },
      flow,
      cutBack: { items, totalSavings, balanceWithCaps: round2(balance + totalSavings) },
      kpis: {
        onlineShoppingAvg: categoryAvg('ONLINE_SHOPPING'),
        futureInstallments: latest.futureInstallments,
        netWorth,
        liquidAssets,
        reserveMonths: expenses ? round2(liquidAssets / expenses) : 0,
      },
    };
  }

  private trend(months: number): TrendPoint[] {
    const points: TrendPoint[] = [];
    for (let i = months - 1; i >= 0; i--) {
      const { year, month0 } = addMonths(this.today.getFullYear(), this.today.getMonth(), -i);
      const month = ym(year, month0);
      const txs = this.transactions.filter((t) => t.date.startsWith(month) && EXPENSE_KINDS.has(t.kind));
      const sum = (pred: (t: Transaction) => boolean) => round2(txs.filter(pred).reduce((s, t) => s + t.amount, 0));
      const installmentsPrevious = sum((t) => t.kind === 'INSTALLMENT');
      const installmentsNew = sum((t) => t.kind === 'NEW_INSTALLMENT_PURCHASE');
      const upfront = sum((t) => t.kind !== 'INSTALLMENT' && t.kind !== 'NEW_INSTALLMENT_PURCHASE');
      points.push({ month, total: round2(installmentsPrevious + installmentsNew + upfront), installmentsPrevious, installmentsNew, upfront });
    }
    return points;
  }

  private generateTransactions(): Transaction[] {
    const txs: Transaction[] = [];
    let id = 1;
    const rnd = mulberry32(42);
    const cardIds = [1, 2];
    for (let offset = -11; offset <= 0; offset++) {
      const { year, month0 } = addMonths(this.today.getFullYear(), this.today.getMonth(), offset);
      const lastDay = offset === 0 ? this.today.getDate() : daysInMonth(year, month0);
      const date = (day: number) => `${year}-${pad(month0 + 1)}-${pad(Math.min(day, lastDay))}`;
      const statementId = offset === 0 ? null : 100 + offset;

      for (const [category, spec] of Object.entries(DEMO_MERCHANTS) as [Category, NonNullable<(typeof DEMO_MERCHANTS)[Category]>][]) {
        const count = Math.max(0, Math.round(spec.perMonth * (0.6 + rnd() * 0.8) * (lastDay / 30)));
        for (let i = 0; i < count; i++) {
          const [min, max] = spec.range;
          txs.push({
            id: id++,
            accountId: cardIds[Math.floor(rnd() * cardIds.length)],
            statementId,
            date: date(1 + Math.floor(rnd() * lastDay)),
            description: spec.names[Math.floor(rnd() * spec.names.length)],
            amount: round2(min + rnd() * (max - min)),
            currency: 'BRL',
            category,
            installment: null,
            kind: 'PURCHASE',
            reviewed: offset !== 0,
          });
        }
      }

      for (const sub of DEMO_SUBSCRIPTIONS) {
        if (sub.day > lastDay || (offset >= -1 && sub.cancelledLastMonth)) continue;
        txs.push({
          id: id++,
          accountId: sub.accountId,
          statementId,
          date: date(sub.day),
          description: sub.description,
          amount: offset === 0 ? sub.currentAmount : sub.amount,
          currency: 'BRL',
          category: 'SUBSCRIPTIONS',
          installment: null,
          kind: 'PURCHASE',
          reviewed: offset !== 0,
        });
      }

      for (const plan of DEMO_INSTALLMENT_PLANS) {
        const number = offset - plan.startOffset + 1;
        if (number < 1 || number > plan.parts) continue;
        txs.push({
          id: id++,
          accountId: 1,
          statementId,
          date: date(3 + (plan.parts % 20)),
          description: plan.description,
          amount: round2(plan.total / plan.parts),
          currency: 'BRL',
          category: plan.category,
          installment: { number, total: plan.parts },
          kind: number === 1 ? 'NEW_INSTALLMENT_PURCHASE' : 'INSTALLMENT',
          reviewed: offset !== 0,
        });
      }

      txs.push({ id: id++, accountId: 1, statementId, date: date(2), description: 'ANUIDADE DIFERENCIADA', amount: 39.9, currency: 'BRL', category: 'FEES_INTEREST', installment: null, kind: 'FEE', reviewed: offset !== 0 });
      if (offset % 4 === 0) {
        txs.push({ id: id++, accountId: 2, statementId, date: date(9), description: 'ESTORNO LOJA ONLINE ACME', amount: 59.9, currency: 'BRL', category: 'ONLINE_SHOPPING', installment: null, kind: 'REFUND', reviewed: offset !== 0 });
      }
      txs.push({ id: id++, accountId: 1, statementId, date: date(7), description: 'PAGAMENTO DE FATURA', amount: 5200, currency: 'BRL', category: 'OTHER', installment: null, kind: 'PAYMENT', reviewed: true });
    }
    return txs;
  }
}

function ok(body: unknown): MockResponse {
  return { status: 200, body };
}

function notFound(path: string): MockResponse {
  const problem: ProblemDetail = { type: 'about:blank', title: 'Not Found', status: 404, detail: `Mock: no handler for ${path}` };
  return { status: 404, body: problem };
}

function csvCell(value: string): string {
  return /[",\n]/.test(value) ? `"${value.replace(/"/g, '""')}"` : value;
}

function toIso(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}
