/**
 * TypeScript mirror of the REST contract (docs/api-contract.md).
 * Keep field names and enum values in sync with the backend.
 */

export type CurrencyCode = 'BRL' | 'USD';
/** ISO date `YYYY-MM-DD`. */
export type IsoDate = string;
/** Month `YYYY-MM`. */
export type YearMonth = string;

export const CATEGORIES = [
  'ONLINE_SHOPPING',
  'GROCERIES',
  'CLOTHING',
  'DINING_OUT',
  'TRANSPORT',
  'SUBSCRIPTIONS',
  'UTILITIES',
  'HEALTH',
  'RENT',
  'CONDO',
  'TRAVEL',
  'EDUCATION',
  'PERSONAL_CARE',
  'INSTALLMENT_PLAN',
  'FEES_INTEREST',
  'OTHER',
] as const;
export type Category = (typeof CATEGORIES)[number];

export type AccountType = 'CHECKING' | 'SAVINGS' | 'CREDIT_CARD' | 'INVESTMENT';
export type Institution = 'SANTANDER' | 'NUBANK' | 'DINERS_EC' | 'MERCADO_PAGO' | 'OTHER';
export type AccountOwner = 'SELF' | 'PARTNER';

/** Institutions whose PDF statements can be imported. */
export const IMPORTABLE_INSTITUTIONS = ['SANTANDER', 'NUBANK', 'DINERS_EC'] as const;
export type ImportableInstitution = (typeof IMPORTABLE_INSTITUTIONS)[number];

export interface CurrentUser {
  id: number;
  name: string;
  email: string | null;
  /** Name to show (Google name, else `name`). */
  displayName: string;
  avatarUrl: string | null;
  baseCurrency: CurrencyCode;
}

/** `GET /auth/providers`: login methods the server offers. */
export interface AuthProviders {
  google: boolean;
  devLogin: boolean;
  /** No real login: every request is the demo user (demo build, or a backend in permit-all mode). */
  demo: boolean;
}

/** Role of a member inside a space (ADR 0011). */
export type SpaceRole = 'OWNER' | 'ADMIN' | 'EDITOR' | 'VIEWER';

/** Areas of a space a member may see or change (ADR 0011). MEMBERS follows the role only. */
export type Section = 'DASHBOARD' | 'TRANSACTIONS' | 'IMPORT' | 'BUDGETS' | 'PAYMENTS' | 'ASSETS' | 'PLANNING' | 'ACCOUNTS' | 'MEMBERS';

/** `NONE < VIEW < EDIT`. */
export type AccessLevel = 'NONE' | 'VIEW' | 'EDIT';

/** Which accounts of the space a member sees. */
export type AccountScope = 'ALL' | 'SELECTED';

export type SectionLevels = Record<Section, AccessLevel>;

/** `GET /spaces/{id}/me` (v1.8): the caller's own permissions in a space. */
export interface MyPermissions {
  memberId: number | null;
  role: SpaceRole;
  effective: SectionLevels;
  accountScope: AccountScope;
  /** Selected accounts when `accountScope` is SELECTED, else empty. */
  accountIds: number[];
}

/** `GET /spaces/{id}/members` (v1.8). */
export interface Member {
  memberId: number;
  userId: number;
  displayName: string | null;
  email: string | null;
  avatarUrl: string | null;
  role: SpaceRole;
  /** Only the levels that differ from the role's defaults. */
  overrides: Partial<SectionLevels>;
  accountScope: AccountScope;
  accountIds: number[];
  effective: SectionLevels;
}

/** `PATCH /spaces/{id}/members/{memberId}`: absent fields stay; `overrides` replaces all of them. */
export interface MemberUpdate {
  role?: SpaceRole;
  overrides?: Partial<SectionLevels>;
  accountScope?: AccountScope;
  accountIds?: number[];
}

/** A space ("espacio") is the boundary of the data: every account, budget, payment... belongs to one. */
export interface Space {
  id: number;
  name: string;
  personal: boolean;
  baseCurrency: CurrencyCode;
  role: SpaceRole;
}

export interface Account {
  id: number;
  name: string;
  type: AccountType;
  institution: Institution;
  currency: CurrencyCode;
  owner: AccountOwner;
}

/** Body of `POST /accounts` (ACCOUNTS EDIT); `owner` defaults to SELF. */
export type AccountInput = Omit<Account, 'id' | 'owner'> & { owner?: AccountOwner };

export interface StatementSummary {
  id: number;
  accountId: number;
  institution: Institution;
  dueDate: IsoDate;
  closingDate: IsoDate;
  total: number;
  currency: CurrencyCode;
  transactionCount: number;
  reconciled: boolean;
  warnings: string[];
}

export type TransactionKind =
  | 'PURCHASE'
  | 'INSTALLMENT'
  | 'NEW_INSTALLMENT_PURCHASE'
  | 'FEE'
  | 'INTEREST'
  | 'PAYMENT'
  | 'REFUND';

export interface Installment {
  number: number;
  total: number;
}

export interface Transaction {
  id: number;
  accountId: number;
  statementId: number | null;
  date: IsoDate;
  description: string;
  amount: number;
  currency: CurrencyCode;
  category: Category;
  installment: Installment | null;
  kind: TransactionKind;
  /** False while it waits in the "Por revisar" inbox (v1.4). */
  reviewed: boolean;
}

export interface TransactionFilter {
  from?: IsoDate | null;
  to?: IsoDate | null;
  accountId?: number | null;
  category?: Category | null;
  reviewed?: boolean | null;
}

/** Body of `POST /transactions/review`: confirm in bulk, optionally setting a category and learning a rule. */
export interface ReviewInput {
  ids: number[];
  category?: Category | null;
  createRule?: boolean;
}

export interface ReviewCount {
  pending: number;
}

export interface CategoryRule {
  id: number;
  pattern: string;
  category: Category;
  priority: number;
}
export type NewCategoryRule = Omit<CategoryRule, 'id'>;

export interface Budget {
  id: number;
  category: Category;
  monthlyLimit: number;
  currency: CurrencyCode;
}

export interface BudgetStatus {
  category: Category;
  spent: number;
  limit: number;
  /** spent / limit (1.0 = 100 %). */
  pctUsed: number;
  /** Fraction of the month elapsed (1.0 for past months). */
  expectedPct: number;
}

export interface CategoryAmount {
  category: Category;
  amount: number;
}

export interface MonthSummary {
  month: YearMonth;
  currency: CurrencyCode;
  /** BRL per 1 USD. */
  fxUsd: number;
  income: number;
  expenses: number;
  balance: number;
  /** Fraction, may be negative. */
  savingsRate: number;
  budgets: BudgetStatus[];
  byCategory: CategoryAmount[];
  futureInstallments: number;
}

export interface TrendPoint {
  month: YearMonth;
  total: number;
  installmentsPrevious: number;
  installmentsNew: number;
  upfront: number;
}

export type ScheduledPaymentType = 'CARD_BILL' | 'RENT' | 'UTILITY' | 'SUBSCRIPTION' | 'INCOME' | 'OTHER';

export interface ScheduledPayment {
  id: number;
  name: string;
  dayOfMonth: number;
  amount: number;
  currency: CurrencyCode;
  accountId: number | null;
  type: ScheduledPaymentType;
  /** v1.2: payment record of the current month, `null` while pending. */
  paidThisMonth?: PaidThisMonth | null;
}
export type ScheduledPaymentInput = Omit<ScheduledPayment, 'id' | 'paidThisMonth'>;

// ---- v1.2: "mark as paid" and payment register ------------------------------

export interface PaidThisMonth {
  recordId: number;
  paidOn: IsoDate;
}

/** Says that a scheduled payment was paid (or an income received) for a month. */
export interface PaymentRecord {
  id: number;
  scheduledPaymentId: number;
  name: string;
  period: YearMonth;
  paidOn: IsoDate;
  amount: number;
  currency: CurrencyCode;
  fromAssetId: number | null;
  note: string | null;
}

/** Body of `POST /scheduled-payments/{id}/pay`; every field is optional. */
export interface PayInput {
  paidOn?: IsoDate;
  amount?: number;
  period?: YearMonth;
  fromAssetId?: number | null;
  note?: string | null;
}

// ---- v1.1: net worth and "normal month" overview ---------------------------

export const ASSET_TYPES = ['CASH', 'SAVINGS', 'RETIREMENT', 'INVESTMENT', 'DEBT'] as const;
export type AssetType = (typeof ASSET_TYPES)[number];
export const LIQUIDITIES = ['HIGH', 'MEDIUM', 'LOW', 'VESTING', 'DEBT'] as const;
export type Liquidity = (typeof LIQUIDITIES)[number];

/** Asset or debt. Debts are stored with a NEGATIVE `value`. */
export interface Asset {
  id: number;
  name: string;
  type: AssetType;
  currency: CurrencyCode;
  value: number;
  liquidity: Liquidity;
  /** Set by the server. */
  updatedAt: IsoDate;
}
export type AssetInput = Omit<Asset, 'id' | 'updatedAt'>;

export type FlowKind = 'INCOME' | 'FIXED' | 'CARD';

/** One line of the "normal month" cash flow. Expenses are negative. */
export interface FlowLine {
  concept: string;
  kind: FlowKind;
  currency: CurrencyCode;
  amountOriginal: number;
  /** Amount in base currency (BRL). */
  amountBase: number;
}

export interface NormalMonth {
  income: number;
  fixedExpenses: number;
  cardSpending: number;
  expenses: number;
  balance: number;
  /** Fraction, may be negative. */
  savingsRate: number;
}

export interface CutBackItem {
  category: Category;
  avgSpent: number;
  limit: number;
  savings: number;
}

export interface CutBack {
  items: CutBackItem[];
  totalSavings: number;
  balanceWithCaps: number;
}

export interface OverviewKpis {
  onlineShoppingAvg: number;
  futureInstallments: number;
  /** null without ASSETS VIEW (ADR 0011): the dashboard hides these KPIs. */
  netWorth: number | null;
  liquidAssets: number | null;
  reserveMonths: number | null;
}

export interface DashboardOverview {
  period: { from: YearMonth; to: YearMonth; months: number };
  currency: CurrencyCode;
  /** BRL per 1 USD. */
  fxUsd: number;
  normalMonth: NormalMonth;
  flow: FlowLine[];
  cutBack: CutBack;
  kpis: OverviewKpis;
}

/** RFC 7807 problem details returned by the backend on errors. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  /** Machine-readable cause on some problems (e.g. 410 EXPIRED, 429 SPACE_DAILY_LIMIT). */
  reason?: string;
}

// ---------------------------------------------------------------------------
// v1.3: savings goals and balance projection
// ---------------------------------------------------------------------------

/** EMERGENCY: target = N months of a normal month's expenses (always BRL). SAVINGS: a fixed amount. */
export type GoalKind = 'EMERGENCY' | 'SAVINGS';

/** Where `saved` comes from: the linked asset, the HIGH-liquidity assets (EMERGENCY) or manual contributions. */
export type GoalSavedSource = 'ASSET' | 'LIQUID_ASSETS' | 'MANUAL';

export interface Goal {
  id: number;
  name: string;
  kind: GoalKind;
  currency: CurrencyCode;
  target: number;
  saved: number;
  remaining: number;
  /** 0..1, capped. */
  progress: number;
  targetMonths: number | null;
  targetDate: string | null;
  monthsLeft: number | null;
  monthlyNeeded: number | null;
  assetId: number | null;
  assetName: string | null;
  savedSource: GoalSavedSource;
  /** EMERGENCY only: expenses of a normal month used for the target. */
  monthlyExpenses: number | null;
}

export interface GoalInput {
  name: string;
  kind: GoalKind;
  currency: CurrencyCode;
  targetAmount?: number | null;
  targetMonths?: number | null;
  targetDate?: string | null;
  assetId?: number | null;
  savedAmount?: number | null;
}

export interface ProjectionPoint {
  date: string;
  balance: number;
}

export interface ProjectionEvent {
  date: string;
  scheduledPaymentId: number;
  name: string;
  type: ScheduledPaymentType;
  currency: CurrencyCode;
  amountOriginal: number;
  /** Signed, in BRL: income positive. */
  amountBase: number;
  /** Due earlier this month and not marked as paid: counted today. */
  overdue: boolean;
}

/** Expected liquid balance (HIGH-liquidity assets) day by day, in BRL. */
export interface Projection {
  start: string;
  days: number;
  currency: CurrencyCode;
  fxUsd: number;
  startBalance: number;
  endBalance: number;
  lowest: ProjectionPoint;
  firstNegative: string | null;
  points: ProjectionPoint[];
  events: ProjectionEvent[];
  /** False without ASSETS VIEW: the balance starts at 0 and only shows the scheduled flows. */
  includesAssets: boolean;
}

// ---------------------------------------------------------------------------
// v1.5: recurring charges
// ---------------------------------------------------------------------------

export interface RecurringMonthAmount {
  month: YearMonth;
  amount: number;
}

/** A charge that repeats every month (subscription, membership, phone bill). */
export interface RecurringCharge {
  /** Normalized description used to group charges, e.g. "NETFLIX". */
  key: string;
  name: string;
  category: Category;
  currency: CurrencyCode;
  /** Months it appeared in. */
  months: number;
  lastDate: IsoDate;
  /** Latest month's amount (several charges in a month are added up). */
  amount: number;
  previousAmount: number;
  /** (amount - previous) / previous when it moved 5% or more; null otherwise. */
  priceChange: number | null;
  /** Not charged when expected: cancelled or late. */
  missing: boolean;
  amountBase: number;
  annualBase: number;
  history: RecurringMonthAmount[];
  /** What the user decided; null = not decided yet (v1.6). */
  decision: RecurringDecision | null;
  /** PRICE_UP, STOPPED or CANCEL_PENDING (decided CANCEL but still charged). */
  hint: RecurringHint | null;
  /** Monthly cost in BRL after the decision (CANCEL = 0, DOWNGRADE = new price). */
  plannedBase: number;
}

export type DecisionKind = 'KEEP' | 'CANCEL' | 'DOWNGRADE';
export type RecurringHint = 'PRICE_UP' | 'STOPPED' | 'CANCEL_PENDING';

export interface RecurringDecision {
  decision: DecisionKind;
  newAmount: number | null;
  note: string | null;
  decidedOn: IsoDate;
}

export interface DecisionInput {
  key: string;
  currency: CurrencyCode;
  decision: DecisionKind;
  newAmount?: number | null;
  note?: string | null;
}

export interface RecurringReport {
  from: YearMonth;
  to: YearMonth;
  currency: CurrencyCode;
  fxUsd: number;
  monthlyTotal: number;
  annualTotal: number;
  priceIncreases: number;
  /** Monthly total of the active charges after the user's decisions. */
  plannedMonthly: number;
  plannedSavings: number;
  /** Monthly limit of the SUBSCRIPTIONS budget in BRL; null when there is none. */
  budgetLimit: number | null;
  charges: RecurringCharge[];
}

// ---------------------------------------------------------------------------
// v1.6: trips
// ---------------------------------------------------------------------------

export type TripStatus = 'UPCOMING' | 'ONGOING' | 'FINISHED';

export interface TripLine {
  id: number;
  name: string;
  limit: number;
  spent: number;
  remaining: number;
  /** spent / limit */
  share: number;
  /** Above the elapsed share of the trip + 10 points, or over the limit. */
  overPace: boolean;
}

export interface Trip {
  id: number;
  name: string;
  startDate: IsoDate;
  endDate: IsoDate;
  currency: CurrencyCode;
  status: TripStatus;
  /** Day of the trip today: 0 before it starts. */
  day: number;
  totalDays: number;
  /** day / totalDays */
  expectedShare: number;
  limit: number;
  spent: number;
  remaining: number;
  baseLimit: number;
  baseSpent: number;
  lines: TripLine[];
}

export interface TripInput {
  name: string;
  startDate: IsoDate;
  endDate: IsoDate;
  currency: CurrencyCode;
  lines: { id?: number | null; name: string; limit: number }[];
}

export interface TripExpense {
  id: number;
  lineId: number;
  lineName: string;
  date: IsoDate;
  description: string;
  amount: number;
}

export interface TripExpenseInput {
  lineId: number;
  date: IsoDate;
  description: string;
  amount: number;
}

// ---------------------------------------------------------------------------
// v1.9: invitations and audit log (ADR 0013)
// ---------------------------------------------------------------------------

export type InvitationStatus = 'PENDING' | 'ACCEPTED' | 'REVOKED' | 'EXPIRED';

/** `POST /spaces/{id}/invitations`. */
export interface InvitationCreate {
  email: string;
  role: SpaceRole;
  accountScope?: AccountScope;
  accountIds?: number[];
}

/** An invitation as the space's managers see it. `link` is only present in the response that creates it. */
export interface Invitation {
  id: number;
  email: string;
  role: SpaceRole;
  accountScope: AccountScope;
  accountIds: number[];
  status: InvitationStatus;
  invitedBy: string | null;
  createdAt: string;
  expiresAt: string;
  acceptedAt: string | null;
  link: string | null;
}

/** `GET /invitations/{token}`: what the holder of a link sees (email masked like `c***@example.com`). */
export interface InvitationPreview {
  spaceName: string;
  invitedBy: string | null;
  role: SpaceRole;
  email: string;
  expiresAt: string;
  status: InvitationStatus;
}

export type AuditAction =
  | 'MEMBER_ROLE_CHANGED'
  | 'MEMBER_PERMISSIONS_CHANGED'
  | 'MEMBER_ACCOUNTS_CHANGED'
  | 'MEMBER_REMOVED'
  | 'MEMBER_LEFT'
  | 'INVITATION_CREATED'
  | 'INVITATION_REVOKED'
  | 'INVITATION_ACCEPTED'
  | 'SPACE_RENAMED'
  | 'STATEMENT_IMPORTED'
  | 'SCHEDULED_PAYMENT_DELETED'
  | 'TRIP_DELETED';

/** `GET /spaces/{id}/audit`: newest first; `summary` is a Spanish sentence written by the server. */
export interface AuditEvent {
  id: number;
  at: string;
  actor: { userId: number | null; displayName: string | null };
  action: AuditAction;
  targetType: string | null;
  targetId: number | null;
  summary: string;
}
