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
  baseCurrency: CurrencyCode;
}

export interface Account {
  id: number;
  name: string;
  type: AccountType;
  institution: Institution;
  currency: CurrencyCode;
  owner: AccountOwner;
}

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
}

export interface TransactionFilter {
  from?: IsoDate | null;
  to?: IsoDate | null;
  accountId?: number | null;
  category?: Category | null;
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
}
export type ScheduledPaymentInput = Omit<ScheduledPayment, 'id'>;

/** RFC 7807 problem details returned by the backend on errors. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
}
