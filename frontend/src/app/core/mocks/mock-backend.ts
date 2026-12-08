import { Injectable } from '@angular/core';
import {
  AccessLevel,
  Account,
  AccountInput,
  Asset,
  Space,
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
  MemberUpdate,
  MonthSummary,
  PayInput,
  PaymentRecord,
  Projection,
  RecurringDecision,
  DecisionInput,
  Trip,
  TripExpense,
  TripExpenseInput,
  TripInput,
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
  DEMO_FX_USD,
  DEMO_MEMBERS,
  DEMO_MERCHANTS,
  DEMO_SPACES,
  DemoDataset,
  DemoGoal,
  DemoTrip,
  EMPTY_DATASET,
  demoPaymentRecords,
} from './fixtures';
import { Persona, PersonaKey, PERSONAS, personaOf, personaUser, readPersona } from '../demo/personas';
import { MockInvitations } from './mock-invitations';
import { atLeast } from '../permissions/permission-model';
import { MockMembers, problem, requirementOf } from './mock-permissions';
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

/** Local calendar date as YYYY-MM-DD. */
function isoDate(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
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
 * In-memory fake of the Spring Boot API used by `MockHttpBackend`: the list of spaces plus one
 * {@link MockSpaceBackend} per space, so every space has its own data like in the real API
 * (`/spaces/{spaceId}/...`; unknown spaces are 404).
 */
@Injectable({ providedIn: 'root' })
export class MockBackend {
  private today = new Date();
  private spaces: Space[] = [];
  private readonly backends = new Map<number, MockSpaceBackend>();
  private readonly members = new Map<number, MockMembers>();
  /** Invitations and audit log per space (ADR 0013). */
  private readonly invitations = new Map<number, MockInvitations>();
  /** Member the demo acts as, per space (default: the persona's membership). Dev hook, see {@link actAs}. */
  private readonly acting = new Map<number, number>();
  /** Who is "logged in": the demo user (owner) or another demo persona (see core/demo/personas.ts). */
  private persona: Persona = PERSONAS[0];
  private nextSpaceId = 100;

  constructor() {
    this.reset(new Date());
    // The persona chosen in this tab survives a reload (the switcher stores it in sessionStorage).
    this.persona = readPersona();
  }

  /**
   * Answers as another demo persona from now on: `/me`, the spaces they belong to, their permissions (`/spaces/{id}/me`)
   * and their visible accounts. Called by the persona switcher (environments/demo-hooks.mock.ts).
   */
  setPersona(key: PersonaKey): void {
    this.persona = personaOf(key);
    this.acting.clear();
  }

  /** Regenerates every space relative to `today` (useful in tests). */
  reset(today: Date): void {
    this.today = today;
    this.spaces = DEMO_SPACES.map(({ id, name, personal, baseCurrency, role }) => ({ id, name, personal, baseCurrency, role }));
    this.backends.clear();
    this.members.clear();
    this.invitations.clear();
    this.acting.clear();
    this.persona = PERSONAS[0];
    for (const space of DEMO_SPACES) {
      this.backends.set(space.id, new MockSpaceBackend(space.dataset, today));
      this.members.set(space.id, new MockMembers(DEMO_MEMBERS[space.id] ?? [], space.id));
      this.addInvitations(space.id);
    }
  }

  /**
   * Dev hook: answer every request of a space as another member (`null` = back to the demo user). The demo user is
   * OWNER everywhere; acting as "Bruno Ejemplo" shows the demo as a VIEWER with PAYMENTS = EDIT, for instance.
   */
  actAs(spaceId: number, memberId: number | null): void {
    if (memberId === null) this.acting.delete(spaceId);
    else this.acting.set(spaceId, memberId);
  }

  /** The members of a space (for tests and the dev hook). */
  membersOf(spaceId: number): MockMembers | undefined {
    return this.members.get(spaceId);
  }

  private actingMember(spaceId: number): number | undefined {
    return this.acting.get(spaceId) ?? this.members.get(spaceId)?.memberOfUser(this.persona.userId);
  }

  handle(req: MockRequest): MockResponse {
    const { method, path } = req;
    if (method === 'GET' && path === '/me') {
      return ok(personaUser(this.persona));
    }
    if (method === 'GET' && path === '/auth/providers') {
      // The demo has no real login: the demo user is always "logged in".
      return ok({ google: false, devLogin: false, demo: true });
    }
    if (method === 'POST' && path === '/auth/logout') {
      return { status: 204, body: null };
    }
    if (path === '/spaces') {
      if (method === 'GET') {
        return ok(
          this.spaces
            .filter((s) => this.actingMember(s.id) !== undefined)
            .map((s) => ({ ...s, role: this.members.get(s.id)?.permissionsOf(this.actingMember(s.id)!)?.role ?? s.role })),
        );
      }
      if (method === 'POST') return this.createSpace(req.body as { name: string; baseCurrency: Space['baseCurrency'] });
    }
    if (method === 'POST' && path === '/auth/pending-invitation') {
      return { status: 204, body: null }; // the demo has no sign-up: nothing to remember
    }
    const invitationLink = /^\/invitations\/(preview|accept)$/.exec(path);
    if (invitationLink) {
      const token = String((req.body as { token?: unknown } | null)?.token ?? '');
      return this.invitationLink(method, token, invitationLink[1] === 'accept');
    }
    const match = /^\/spaces\/(\d+)(\/.*)?$/.exec(path);
    const space = match ? this.spaces.find((s) => s.id === Number(match[1])) : undefined;
    const backend = space ? this.backends.get(space.id) : undefined;
    const members = space ? this.members.get(space.id) : undefined;
    const me = space ? this.actingMember(space.id) : undefined;
    if (!match || !space || !backend || !members || me === undefined || !members.find(me)) {
      return notFound(path);
    }
    const rest = match[2];
    const mine = members.permissionsOf(me)!;
    if (!rest) {
      if (method === 'GET') return ok({ ...space, role: mine.role });
      if (method === 'PATCH') {
        if (!members.allows(me, { sections: ['MEMBERS'], level: 'EDIT' })) return forbidden();
        space.name = String((req.body as { name: string }).name).trim();
        return ok({ ...space });
      }
      if (method === 'DELETE') {
        if (mine.role !== 'OWNER') return problem(403, 'Forbidden', 'Only the owner can delete a space');
        if (space.personal) {
          const problem: ProblemDetail = { type: 'about:blank', title: 'Conflict', status: 409, detail: 'A personal space cannot be deleted' };
          return { status: 409, body: problem };
        }
        this.spaces = this.spaces.filter((s) => s.id !== space.id);
        this.backends.delete(space.id);
        this.members.delete(space.id);
        this.invitations.delete(space.id);
        return { status: 204, body: null };
      }
      return notFound(path);
    }
    const requirement = requirementOf(method, rest);
    if (requirement && !members.allows(me, requirement)) {
      return forbidden();
    }
    if (rest === '/me' && method === 'GET') return ok(mine);
    if (rest === '/members' && method === 'GET') return ok(members.list());
    const memberMatch = /^\/members\/(\d+)$/.exec(rest);
    if (memberMatch && method === 'PATCH') {
      return members.update(me, Number(memberMatch[1]), req.body as MemberUpdate, backend.accountIds());
    }
    if (memberMatch && method === 'DELETE') {
      const result = members.remove(me, Number(memberMatch[1]));
      if (result.status === 204 && Number(memberMatch[1]) === me) this.acting.delete(space.id);
      return result;
    }
    if (rest.startsWith('/invitations') || rest === '/audit') {
      const actor = members.list().find((m) => m.memberId === me);
      return this.invitations.get(space.id)!.handle(method, rest, req.params, req.body, {
        actor: mine,
        actorName: actor?.displayName ?? actor?.email ?? '',
        personal: space.personal,
        memberEmails: members.list().map((m) => (m.email ?? '').toLowerCase()),
        spaceAccountIds: backend.accountIds(),
      });
    }
    return backend.handle({ ...req, path: rest }, mine.accountScope === 'SELECTED' ? mine.accountIds : undefined, mine.effective.ASSETS);
  }

  /**
   * `POST /invitations/preview {token}` and `POST /invitations/accept {token}`: any logged-in user holding a link (not
   * under a space). The token travels in the body, never in the URL (security review 2, N6).
   */
  private invitationLink(method: string, token: string, accept: boolean): MockResponse {
    if (method !== 'POST') return notFound(accept ? '/invitations/accept' : '/invitations/preview');
    const entry = [...this.invitations.entries()].find(([, inv]) => inv.has(token));
    const space = entry ? this.spaces.find((s) => s.id === entry[0]) : undefined;
    if (!entry || !space) return problem(404, 'Not Found', 'Invitation link not found');
    return accept ? entry[1].accept(token, space) : entry[1].preview(token);
  }

  private addInvitations(spaceId: number): void {
    this.invitations.set(spaceId, new MockInvitations(spaceId, () => this.spaces.find((s) => s.id === spaceId)?.name ?? '', this.today));
  }

  private createSpace(body: { name: string; baseCurrency: Space['baseCurrency'] }): MockResponse {
    const space: Space = { id: this.nextSpaceId++, name: body.name.trim(), personal: false, baseCurrency: body.baseCurrency, role: 'OWNER' };
    this.spaces.push(space);
    this.backends.set(space.id, new MockSpaceBackend(EMPTY_DATASET, this.today));
    this.members.set(space.id, MockMembers.ownedByDemoUser(space.id, personaUser(this.persona)));
    this.addInvitations(space.id);
    return { status: 201, body: { ...space } };
  }
}

/** The data of one space, generated from a {@link DemoDataset} and derived like the API does. */
class MockSpaceBackend {
  private accounts: Account[];
  private transactions: Transaction[] = [];
  private budgets: Budget[];
  private rules: CategoryRule[];
  private payments: ScheduledPayment[];
  private statements: StatementSummary[];
  private assets: Asset[];
  private records: PaymentRecord[] = [];
  private goals: DemoGoal[];
  private decisions = new Map<string, RecurringDecision>();
  private trips: DemoTrip[] = [];
  private tripExpenses: (TripExpense & { tripId: number })[] = [];
  /** Explicit target dates set through the API (goal id -> ISO date). */
  private goalDates = new Map<number, string | null>();
  /** Asset adjustment made by each record, so DELETE can revert it. */
  private adjustments = new Map<number, { assetId: number; delta: number }>();
  private nextId = 10_000;
  /** ASSETS level of the member making the current request (see {@link handle}). */
  private assetsLevel: AccessLevel = 'EDIT';

  constructor(
    private readonly data: DemoDataset,
    private readonly today: Date,
  ) {
    this.accounts = structuredClone(data.accounts);
    this.transactions = this.generateTransactions();
    this.budgets = structuredClone(data.budgets);
    this.rules = structuredClone(data.rules);
    this.payments = structuredClone(data.scheduledPayments);
    this.statements = structuredClone(data.statements);
    this.assets = structuredClone(data.assets);
    this.records = demoPaymentRecords(today, this.payments);
    this.goals = structuredClone(data.goals);
    ({ trips: this.trips, expenses: this.tripExpenses } = data.trips(today));
  }

  /** Ids of this space's accounts (to validate a member's account selection). */
  accountIds(): number[] {
    return this.accounts.map((a) => a.id);
  }

  /**
   * @param visibleAccounts accounts the acting member may see (undefined = all). Like the backend (ADR 0011,
   *   "visible accounts"), the mock filters the account-linked reads by it: the accounts list, transactions, review
   *   count, statements, the month summary and recurring detection. (The backend also filters trend/overview and
   *   scheduled payments charged to hidden accounts; the demo data does not need it.)
   * @param assetsLevel the member's ASSETS level: below VIEW the overview and projection hide the asset figures, and
   *   paying from an asset (or undoing such a payment) needs EDIT, like the backend (security review #3, #4).
   */
  handle(req: MockRequest, visibleAccounts?: number[], assetsLevel: AccessLevel = 'EDIT'): MockResponse {
    const { method, path } = req;
    this.assetsLevel = assetsLevel;
    if (visibleAccounts && method === 'GET') {
      const visible = (accountId: number) => visibleAccounts.includes(accountId);
      switch (path) {
        case '/accounts':
          return ok(this.accounts.filter((a) => visible(a.id)));
        case '/transactions':
          return ok(this.listTransactions(req.params).filter((t) => visible(t.accountId)));
        case '/transactions/review/count':
          return ok({ pending: this.transactions.filter((t) => !t.reviewed && visible(t.accountId)).length });
        case '/statements':
          return ok(this.listStatements(req.params['accountId']).filter((s) => visible(s.accountId)));
        case '/dashboard/month':
          return ok(this.monthSummary(req.params['month'] ?? ym(this.today.getFullYear(), this.today.getMonth()), visible));
        case '/recurring':
          return ok(this.recurring(req.params, this.transactions.filter((t) => visible(t.accountId))));
      }
    }
    const idMatch = /^\/(transactions|scheduled-payments|assets|payment-records|goals|trips)\/(\d+)$/.exec(path);
    const payMatch = /^\/scheduled-payments\/(\d+)\/pay$/.exec(path);
    const budgetMatch = /^\/budgets\/([A-Z_]+)$/.exec(path);
    const contributionMatch = /^\/goals\/(\d+)\/contributions$/.exec(path);
    const tripExpensesMatch = /^\/trips\/(\d+)\/expenses$/.exec(path);
    const tripExpenseMatch = /^\/trips\/(\d+)\/expenses\/(\d+)$/.exec(path);

    if (method === 'GET') {
      switch (path) {
        case '/accounts':
          return ok(this.accounts.map((a) => ({ ...a })));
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
          return ok(this.recurring(req.params, this.transactions));
        case '/trips':
          return ok(this.trips.map((t) => this.tripDto(t)));
        case '/transactions/review/count':
          return ok({ pending: this.transactions.filter((t) => !t.reviewed).length });
      }
    }
    if (method === 'POST' && path === '/accounts') {
      return this.createAccount(req.body as AccountInput);
    }
    if (method === 'POST' && path === '/statements/import') {
      return this.importStatement(req.body);
    }
    if (method === 'POST' && path === '/category-rules') {
      const rule = { ...(req.body as Omit<CategoryRule, 'id'>), id: this.nextId++ };
      this.rules.push(rule);
      return { status: 201, body: rule };
    }
    const ruleMatch = /^\/category-rules\/(\d+)$/.exec(path);
    if (method === 'DELETE' && ruleMatch) {
      const index = this.rules.findIndex((r) => r.id === Number(ruleMatch[1]));
      if (index < 0) return { status: 404, body: { type: 'about:blank', title: 'Not Found', status: 404, detail: 'Category rule not found' } };
      this.rules.splice(index, 1);
      return { status: 204, body: null };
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
    if (method === 'PUT' && path === '/recurring/decisions') {
      const body = req.body as DecisionInput;
      if (body.decision === 'DOWNGRADE' && body.newAmount == null) {
        const problem: ProblemDetail = { type: 'about:blank', title: 'Bad Request', status: 400, detail: 'DOWNGRADE needs newAmount' };
        return { status: 400, body: problem };
      }
      const decision: RecurringDecision = {
        decision: body.decision,
        newAmount: body.decision === 'DOWNGRADE' ? (body.newAmount ?? null) : null,
        note: body.note?.trim() || null,
        decidedOn: isoDate(this.today),
      };
      this.decisions.set(`${body.key.trim().toUpperCase()}|${body.currency}`, decision);
      return ok(decision);
    }
    if (method === 'DELETE' && path === '/recurring/decisions') {
      this.decisions.delete(`${String(req.params['key']).toUpperCase()}|${req.params['currency']}`);
      return { status: 204, body: null };
    }
    if (method === 'POST' && path === '/trips') {
      const trip = this.storeTrip(this.nextId++, req.body as TripInput, null);
      this.trips.push(trip);
      return { status: 201, body: this.tripDto(trip) };
    }
    if (tripExpensesMatch) {
      const trip = this.trips.find((t) => t.id === Number(tripExpensesMatch[1]));
      if (!trip) return notFound(path);
      if (method === 'GET') {
        return ok(
          this.tripExpenses
            .filter((e) => e.tripId === trip.id)
            .sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id)
            .map((e) => ({ id: e.id, lineId: e.lineId, date: e.date, description: e.description, amount: e.amount, lineName: trip.lines.find((l) => l.id === e.lineId)?.name ?? '' })),
        );
      }
      if (method === 'POST') {
        const body = req.body as TripExpenseInput;
        if (!trip.lines.some((l) => l.id === body.lineId)) {
          const problem: ProblemDetail = { type: 'about:blank', title: 'Bad Request', status: 400, detail: "'lineId' is not a line of this trip" };
          return { status: 400, body: problem };
        }
        this.tripExpenses.push({ id: this.nextId++, tripId: trip.id, lineId: body.lineId, lineName: '', date: body.date, description: body.description.trim(), amount: round2(body.amount) });
        return ok(this.tripDto(trip));
      }
    }
    if (method === 'DELETE' && tripExpenseMatch) {
      const trip = this.trips.find((t) => t.id === Number(tripExpenseMatch[1]));
      const index = this.tripExpenses.findIndex((e) => e.id === Number(tripExpenseMatch[2]) && e.tripId === trip?.id);
      if (!trip || index < 0) return notFound(path);
      this.tripExpenses.splice(index, 1);
      return ok(this.tripDto(trip));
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
      if (resource === 'trips') {
        const index = this.trips.findIndex((t) => t.id === id);
        if (index < 0) return notFound(path);
        if (method === 'PUT') {
          this.trips[index] = this.storeTrip(id, req.body as TripInput, this.trips[index]);
          const lineIds = new Set(this.trips[index].lines.map((l) => l.id));
          this.tripExpenses = this.tripExpenses.filter((e) => e.tripId !== id || lineIds.has(e.lineId));
          return ok(this.tripDto(this.trips[index]));
        }
        if (method === 'DELETE') {
          this.trips.splice(index, 1);
          this.tripExpenses = this.tripExpenses.filter((e) => e.tripId !== id);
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

  private storeTrip(id: number, body: TripInput, previous: DemoTrip | null): DemoTrip {
    return {
      id,
      name: body.name.trim(),
      startDate: body.startDate,
      endDate: body.endDate,
      currency: body.currency,
      lines: body.lines.map((l) => ({
        id: l.id && previous?.lines.some((p) => p.id === l.id) ? l.id : this.nextId++,
        name: l.name.trim(),
        limit: round2(l.limit),
      })),
    };
  }

  /** Same rules as the API's TripService: pace = day / totalDays, a line is over pace 10 points above it. */
  private tripDto(t: DemoTrip): Trip {
    const dayMs = 864e5;
    const start = Date.parse(`${t.startDate}T12:00:00`);
    const end = Date.parse(`${t.endDate}T12:00:00`);
    const now = Date.parse(`${isoDate(this.today)}T12:00:00`);
    const totalDays = Math.round((end - start) / dayMs) + 1;
    const status = now < start ? 'UPCOMING' : now > end ? 'FINISHED' : 'ONGOING';
    const day = status === 'UPCOMING' ? 0 : status === 'FINISHED' ? totalDays : Math.round((now - start) / dayMs) + 1;
    const expectedShare = Math.round((day / totalDays) * 10000) / 10000;
    const lines = t.lines.map((l) => {
      const spent = round2(this.tripExpenses.filter((e) => e.tripId === t.id && e.lineId === l.id).reduce((s, e) => s + e.amount, 0));
      const share = l.limit ? Math.round((spent / l.limit) * 10000) / 10000 : 0;
      return { id: l.id, name: l.name, limit: l.limit, spent, remaining: round2(l.limit - spent), share, overPace: share > 1 || (day > 0 && share > expectedShare + 0.1) };
    });
    const limit = round2(lines.reduce((s, l) => s + l.limit, 0));
    const spent = round2(lines.reduce((s, l) => s + l.spent, 0));
    const toBase = (v: number) => round2(t.currency === 'USD' ? v * DEMO_FX_USD : v);
    return { id: t.id, name: t.name, startDate: t.startDate, endDate: t.endDate, currency: t.currency, status, day, totalDays, expectedShare, limit, spent, remaining: round2(limit - spent), baseLimit: toBase(limit), baseSpent: toBase(spent), lines };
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
    const includesAssets = atLeast(this.assetsLevel, 'VIEW');
    const startBalance = includesAssets
      ? round2(this.assets.filter((a) => a.liquidity === 'HIGH').reduce((s, a) => s + (a.currency === 'USD' ? a.value * DEMO_FX_USD : a.value), 0))
      : 0;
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
    return { start: points[0].date, days: n, currency: 'BRL', fxUsd: DEMO_FX_USD, startBalance, endBalance: balance, lowest, firstNegative, points, events, includesAssets };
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
      if (this.assetsLevel !== 'EDIT') return problem(403, 'Forbidden', 'Paying from an asset changes its value: that needs edit access to Patrimonio');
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
    if (adjustment && this.assetsLevel !== 'EDIT') return problem(403, 'Forbidden', 'Deleting this record gives the amount back to its asset');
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

  /** `POST /accounts`, validated like the backend's CreateAccountRequest (name 1..120, type, institution, currency). */
  private createAccount(body: AccountInput): MockResponse {
    const name = String(body?.name ?? '').trim();
    if (!name || name.length > 120 || !body.type || !body.institution || !body.currency) {
      return problem(400, 'Bad Request', 'name (1..120), type, institution and currency are required');
    }
    const account: Account = { id: this.nextId++, name, type: body.type, institution: body.institution, currency: body.currency, owner: body.owner ?? 'SELF' };
    this.accounts.push(account);
    return { status: 201, body: { ...account } };
  }

  /**
   * A space that started empty (the "Nuevo usuario" persona) gets the statement's purchases too, waiting in "Por
   * revisar", so the first import brings the app to life. The populated demo spaces keep their generated history.
   */
  private addImportedPurchases(summary: StatementSummary, rnd: () => number): void {
    const generated = this.data.cardIds.length > 0;
    if (generated) return;
    const closing = new Date(summary.closingDate + 'T00:00:00');
    const days = daysInMonth(closing.getFullYear(), closing.getMonth());
    const specs = Object.entries(DEMO_MERCHANTS) as [Category, NonNullable<DemoDataset['merchants'][Category]>][];
    const count = Math.min(summary.transactionCount, 14);
    let total = 0;
    for (let i = 0; i < count; i++) {
      const [category, spec] = specs[Math.floor(rnd() * specs.length)];
      const [min, max] = spec.range;
      const amount = round2(min + rnd() * (max - min));
      total += amount;
      this.transactions.push({
        id: this.nextId++,
        accountId: summary.accountId,
        statementId: summary.id,
        date: `${closing.getFullYear()}-${pad(closing.getMonth() + 1)}-${pad(1 + Math.floor(rnd() * days))}`,
        description: spec.names[Math.floor(rnd() * spec.names.length)],
        amount,
        currency: summary.currency,
        category,
        installment: null,
        kind: 'PURCHASE',
        reviewed: false,
      });
    }
    summary.total = round2(total);
    summary.transactionCount = count;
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
    this.addImportedPurchases(summary, rnd);
    this.statements.unshift(summary);
    return { status: 201, body: summary };
  }

  private recurring(params: Record<string, string | null>, transactions: Transaction[]) {
    const limit = this.budgets.find((b) => b.category === 'SUBSCRIPTIONS')?.monthlyLimit ?? null;
    return detectRecurring(transactions, this.today, Number(params['months'] ?? 6), DEMO_FX_USD, this.decisions, limit);
  }

  private monthSummary(month: string, visible: (accountId: number) => boolean = () => true): MonthSummary {
    const txs = this.transactions.filter((t) => t.date.startsWith(month) && visible(t.accountId));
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
    const income = txs.length ? this.data.monthlyIncome + (mon % 3) * 121.88 : 0;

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
    for (const account of this.accounts.filter((a) => a.type === 'CREDIT_CARD')) {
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

    const seesAssets = atLeast(this.assetsLevel, 'VIEW');
    const netWorth = seesAssets ? round2(this.assets.reduce((s, a) => s + toBrl(a.value, a.currency), 0)) : null;
    const liquidAssets = seesAssets ? round2(this.assets.filter((a) => a.liquidity === 'HIGH').reduce((s, a) => s + toBrl(a.value, a.currency), 0)) : null;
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
        reserveMonths: liquidAssets === null ? null : expenses ? round2(liquidAssets / expenses) : 0,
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
    const rnd = mulberry32(this.data.seed);
    const cardIds = this.data.cardIds;
    if (!cardIds.length) return txs;
    const [mainCard] = cardIds;
    const refundCard = cardIds[1] ?? mainCard;
    for (let offset = -11; offset <= 0; offset++) {
      const { year, month0 } = addMonths(this.today.getFullYear(), this.today.getMonth(), offset);
      const lastDay = offset === 0 ? this.today.getDate() : daysInMonth(year, month0);
      const date = (day: number) => `${year}-${pad(month0 + 1)}-${pad(Math.min(day, lastDay))}`;
      const statementId = offset === 0 ? null : 100 + offset;

      for (const [category, spec] of Object.entries(this.data.merchants) as [Category, NonNullable<DemoDataset['merchants'][Category]>][]) {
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

      for (const sub of this.data.subscriptions) {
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

      for (const plan of this.data.installmentPlans) {
        const number = offset - plan.startOffset + 1;
        if (number < 1 || number > plan.parts) continue;
        txs.push({
          id: id++,
          accountId: mainCard,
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

      txs.push({ id: id++, accountId: mainCard, statementId, date: date(2), description: 'ANUIDADE DIFERENCIADA', amount: 39.9, currency: 'BRL', category: 'FEES_INTEREST', installment: null, kind: 'FEE', reviewed: offset !== 0 });
      if (offset % 4 === 0) {
        txs.push({ id: id++, accountId: refundCard, statementId, date: date(9), description: 'ESTORNO LOJA ONLINE ACME', amount: 59.9, currency: 'BRL', category: 'ONLINE_SHOPPING', installment: null, kind: 'REFUND', reviewed: offset !== 0 });
      }
      txs.push({ id: id++, accountId: mainCard, statementId, date: date(7), description: 'PAGAMENTO DE FATURA', amount: this.data.billPayment, currency: 'BRL', category: 'OTHER', installment: null, kind: 'PAYMENT', reviewed: true });
    }
    return txs;
  }
}

function ok(body: unknown): MockResponse {
  return { status: 200, body };
}

function forbidden(): MockResponse {
  return problem(403, 'Forbidden', 'Your role in this space does not allow this');
}

function notFound(path: string): MockResponse {
  const problem: ProblemDetail = { type: 'about:blank', title: 'Not Found', status: 404, detail: `Mock: no handler for ${path}` };
  return { status: 404, body: problem };
}

/** A text cell like the backend writes it: formulas (= + - @ tab CR first) neutralized with ', then quoted (security review #10). */
export function csvCell(value: string): string {
  const cell = /^[=+\-@\t\r]/.test(value) ? `'${value}` : value;
  return /[",\n\r]/.test(cell) ? `"${cell.replace(/"/g, '""')}"` : cell;
}

function toIso(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}
