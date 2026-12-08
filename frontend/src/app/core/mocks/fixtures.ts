/**
 * SYNTHETIC demo data for mock mode. Every name, merchant and number here is
 * invented ("Demo User", card 4000 XXXX XXXX 0000) — never put real data here.
 */
import type { TripExpense } from '../models';
import {
  Account,
  AccountScope,
  Asset,
  Budget,
  Category,
  CategoryRule,
  CurrentUser,
  PaymentRecord,
  ScheduledPayment,
  SectionLevels,
  Space,
  StatementSummary,
} from '../models';

export const DEMO_USER: CurrentUser = {
  id: 1,
  name: 'Demo User',
  email: 'demo@example.com',
  displayName: 'Demo User',
  avatarUrl: null,
  baseCurrency: 'BRL',
};

export const DEMO_FX_USD = 5.05;

export const DEMO_ACCOUNTS: Account[] = [
  { id: 1, name: 'Santander Demo 4000 XXXX XXXX 0000', type: 'CREDIT_CARD', institution: 'SANTANDER', currency: 'BRL', owner: 'SELF' },
  { id: 2, name: 'Nubank Demo 4000 XXXX XXXX 0000', type: 'CREDIT_CARD', institution: 'NUBANK', currency: 'BRL', owner: 'PARTNER' },
  { id: 3, name: 'Diners Demo 4000 XXXX XXXX 0000', type: 'CREDIT_CARD', institution: 'DINERS_EC', currency: 'USD', owner: 'SELF' },
  { id: 4, name: 'Cuenta corriente Demo', type: 'CHECKING', institution: 'SANTANDER', currency: 'BRL', owner: 'SELF' },
];

/** Invented merchants per category with a typical [min, max] ticket in BRL. */
export const DEMO_MERCHANTS: Partial<Record<Category, { names: string[]; range: [number, number]; perMonth: number }>> = {
  ONLINE_SHOPPING: { names: ['LOJA ONLINE ACME', 'MARKETPLACE EXEMPLO', 'SHOPDEMO*PEDIDO'], range: [39, 420], perMonth: 6 },
  GROCERIES: { names: ['SUPERMERCADO BOA COMPRA', 'HORTIFRUTI DA ESQUINA', 'ATACADO FICTICIO'], range: [45, 380], perMonth: 7 },
  CLOTHING: { names: ['MODA FICTICIA LTDA', 'CALCADOS EXEMPLO'], range: [80, 350], perMonth: 1 },
  DINING_OUT: { names: ['CAFE DO DEMO', 'PIZZARIA FICTICIA', 'BAR EXEMPLO'], range: [25, 210], perMonth: 5 },
  TRANSPORT: { names: ['APP CORRIDA*VIAGEM', 'POSTO COMBUSTIVEL DEMO'], range: [12, 95], perMonth: 6 },
  UTILITIES: { names: ['ENERGIA EXEMPLO S.A.', 'GAS ENCANADO DEMO'], range: [90, 310], perMonth: 2 },
  HEALTH: { names: ['FARMACIA EXEMPLO', 'DROGARIA DEMO'], range: [20, 160], perMonth: 2 },
  PERSONAL_CARE: { names: ['SALAO DEMO', 'BARBEARIA FICTICIA'], range: [40, 150], perMonth: 1 },
  EDUCATION: { names: ['CURSO ONLINE EXEMPLO'], range: [60, 240], perMonth: 1 },
};

/** Purchases split in installments ("parcelado"); start offset in months from the current one. */
export const DEMO_INSTALLMENT_PLANS: { description: string; category: Category; total: number; parts: number; startOffset: number }[] = [
  { description: 'ELETRO FICTICIO GELADEIRA', category: 'ONLINE_SHOPPING', total: 3600, parts: 10, startOffset: -7 },
  { description: 'LOJA ONLINE ACME NOTEBOOK', category: 'ONLINE_SHOPPING', total: 5400, parts: 12, startOffset: -3 },
  { description: 'AEREA FICTICIA PASSAGENS', category: 'TRAVEL', total: 4200, parts: 6, startOffset: -1 },
  { description: 'MOVEIS EXEMPLO SOFA', category: 'OTHER', total: 2400, parts: 8, startOffset: 0 },
  { description: 'MODA FICTICIA LTDA', category: 'CLOTHING', total: 690, parts: 3, startOffset: -11 },
];

export const DEMO_BUDGETS: Budget[] = [
  { id: 1, category: 'ONLINE_SHOPPING', monthlyLimit: 300, currency: 'BRL' },
  { id: 2, category: 'GROCERIES', monthlyLimit: 1800, currency: 'BRL' },
  { id: 3, category: 'DINING_OUT', monthlyLimit: 600, currency: 'BRL' },
  { id: 4, category: 'TRANSPORT', monthlyLimit: 450, currency: 'BRL' },
  { id: 5, category: 'SUBSCRIPTIONS', monthlyLimit: 250, currency: 'BRL' },
  { id: 6, category: 'CLOTHING', monthlyLimit: 400, currency: 'BRL' },
  { id: 7, category: 'HEALTH', monthlyLimit: 300, currency: 'BRL' },
];

export const DEMO_RULES: CategoryRule[] = [
  { id: 1, pattern: 'ACME|MARKETPLACE|SHOPDEMO', category: 'ONLINE_SHOPPING', priority: 10 },
  { id: 2, pattern: 'SUPERMERCADO|HORTIFRUTI|ATACADO', category: 'GROCERIES', priority: 10 },
  { id: 3, pattern: 'APP CORRIDA|POSTO', category: 'TRANSPORT', priority: 20 },
  { id: 4, pattern: 'FARMACIA|DROGARIA', category: 'HEALTH', priority: 20 },
  { id: 5, pattern: 'STREAMING|TELEFONIA|MUSICA', category: 'SUBSCRIPTIONS', priority: 30 },
  { id: 6, pattern: 'ANUIDADE|IOF|JUROS', category: 'FEES_INTEREST', priority: 5 },
];

export const DEMO_SCHEDULED_PAYMENTS: ScheduledPayment[] = [
  { id: 1, name: 'Salario Demo', dayOfMonth: 5, amount: 12000, currency: 'BRL', accountId: 4, type: 'INCOME' },
  { id: 2, name: 'Tarjeta Santander Demo', dayOfMonth: 7, amount: 6150.4, currency: 'BRL', accountId: 1, type: 'CARD_BILL' },
  { id: 3, name: 'Arriendo', dayOfMonth: 10, amount: 3200, currency: 'BRL', accountId: 4, type: 'RENT' },
  { id: 4, name: 'Condominio', dayOfMonth: 10, amount: 780, currency: 'BRL', accountId: 4, type: 'OTHER' },
  { id: 5, name: 'Tarjeta Nubank Demo', dayOfMonth: 15, amount: 1890.75, currency: 'BRL', accountId: 2, type: 'CARD_BILL' },
  { id: 6, name: 'Luz', dayOfMonth: 18, amount: 210.3, currency: 'BRL', accountId: 4, type: 'UTILITY' },
  { id: 7, name: 'Internet + móvil', dayOfMonth: 20, amount: 159.9, currency: 'BRL', accountId: 4, type: 'SUBSCRIPTION' },
  { id: 8, name: 'Diners Demo', dayOfMonth: 25, amount: 1240, currency: 'BRL', accountId: 3, type: 'CARD_BILL' },
  { id: 9, name: 'Freelance Demo (Ecuador)', dayOfMonth: 28, amount: 250, currency: 'USD', accountId: null, type: 'INCOME' },
];

export const DEMO_STATEMENTS: StatementSummary[] = [
  { id: 1, accountId: 1, institution: 'SANTANDER', dueDate: '2026-11-07', closingDate: '2026-10-31', total: 5980.12, currency: 'BRL', transactionCount: 38, reconciled: true, warnings: [] },
  { id: 2, accountId: 2, institution: 'NUBANK', dueDate: '2026-11-15', closingDate: '2026-11-08', total: 1764.5, currency: 'BRL', transactionCount: 21, reconciled: true, warnings: [] },
  { id: 3, accountId: 3, institution: 'DINERS_EC', dueDate: '2026-11-25', closingDate: '2026-11-10', total: 245.6, currency: 'USD', transactionCount: 9, reconciled: false, warnings: ['Saldo anterior no encontrado; conciliación omitida (dato sintético).'] },
];

/** Invented assets and debts for the net-worth screen. Debts are negative. */
export const DEMO_ASSETS: Asset[] = [
  { id: 1, name: 'Reserva de emergencia (CDB Demo)', type: 'CASH', currency: 'BRL', value: 12000, liquidity: 'HIGH', updatedAt: '2026-12-01' },
  { id: 2, name: 'Cuenta de ahorro Ecuador Demo', type: 'SAVINGS', currency: 'USD', value: 3200, liquidity: 'HIGH', updatedAt: '2026-12-01' },
  { id: 3, name: 'Fondo indexado Demo', type: 'INVESTMENT', currency: 'USD', value: 9500, liquidity: 'MEDIUM', updatedAt: '2026-12-01' },
  { id: 4, name: 'Acciones de la empresa Demo (RSU)', type: 'INVESTMENT', currency: 'USD', value: 6000, liquidity: 'VESTING', updatedAt: '2026-12-01' },
  { id: 5, name: 'Previdência privada Demo', type: 'RETIREMENT', currency: 'BRL', value: 42000, liquidity: 'LOW', updatedAt: '2026-12-01' },
  { id: 6, name: 'Préstamo estudiantil Demo', type: 'DEBT', currency: 'USD', value: -4200, liquidity: 'DEBT', updatedAt: '2026-12-01' },
  { id: 7, name: 'Préstamo personal Demo', type: 'DEBT', currency: 'BRL', value: -6500, liquidity: 'DEBT', updatedAt: '2026-12-01' },
];

/**
 * Synthetic payment register relative to `today`: the two previous months are
 * fully paid and, in the current month, everything due up to today except the
 * "Condominio" (left pending on purpose so the demo shows both states).
 */
export function demoPaymentRecords(today: Date, payments: ScheduledPayment[]): PaymentRecord[] {
  const pad = (n: number) => String(n).padStart(2, '0');
  const records: PaymentRecord[] = [];
  let id = 1;
  for (let offset = -2; offset <= 0; offset++) {
    const first = new Date(today.getFullYear(), today.getMonth() + offset, 1);
    const year = first.getFullYear();
    const month = first.getMonth() + 1;
    const lastDay = new Date(year, month, 0).getDate();
    for (const p of [...payments].sort((a, b) => a.dayOfMonth - b.dayOfMonth || a.id - b.id)) {
      const day = Math.min(p.dayOfMonth, lastDay);
      if (offset === 0 && (day > today.getDate() || p.name === 'Condominio')) continue;
      records.push({
        id: id++,
        scheduledPaymentId: p.id,
        name: p.name,
        period: `${year}-${pad(month)}`,
        paidOn: `${year}-${pad(month)}-${pad(day)}`,
        amount: p.amount,
        currency: p.currency,
        fromAssetId: null,
        note: p.type === 'CARD_BILL' && offset === -1 ? 'Pago total de la factura (dato sintético)' : null,
      });
    }
  }
  return records;
}

/** Stored shape of a demo goal (progress is computed by the mock, like the API). */
export interface DemoGoal {
  id: number;
  name: string;
  kind: 'EMERGENCY' | 'SAVINGS';
  currency: 'BRL' | 'USD';
  targetAmount: number | null;
  targetMonths: number | null;
  /** Months from today to the target date (first day of that month); null = no date. */
  targetInMonths: number | null;
  assetId: number | null;
  savedAmount: number;
}

/** Invented goals: an emergency fund on liquid assets, a dated trip and a laptop linked to an asset. */
export const DEMO_GOALS: DemoGoal[] = [
  { id: 1, name: 'Reserva de emergencia', kind: 'EMERGENCY', currency: 'BRL', targetAmount: null, targetMonths: 3, targetInMonths: null, assetId: null, savedAmount: 0 },
  { id: 2, name: 'Viaje de vacaciones Demo', kind: 'SAVINGS', currency: 'USD', targetAmount: 1800, targetMonths: null, targetInMonths: 5, assetId: null, savedAmount: 540 },
  { id: 3, name: 'Notebook nuevo Demo', kind: 'SAVINGS', currency: 'BRL', targetAmount: 7000, targetMonths: null, targetInMonths: 9, assetId: null, savedAmount: 1500 },
];

/**
 * Fixed-price subscriptions charged every month, so the recurring-charge detector has something to find:
 * the streaming price goes up this month (charged on day 1, so it always shows) and the cloud storage was
 * cancelled last month (no charge last month or this one, so it shows as missing on any day).
 */
export const DEMO_SUBSCRIPTIONS: { day: number; description: string; amount: number; currentAmount: number; accountId: number; cancelledLastMonth: boolean }[] = [
  { day: 1, description: 'STREAMING FICTICIO', amount: 39.9, currentAmount: 44.9, accountId: 1, cancelledLastMonth: false },
  { day: 8, description: 'MUSICA EXEMPLO', amount: 21.9, currentAmount: 21.9, accountId: 2, cancelledLastMonth: false },
  { day: 2, description: 'ACADEMIA EXEMPLO', amount: 119.9, currentAmount: 119.9, accountId: 1, cancelledLastMonth: false },
  { day: 12, description: 'TELEFONIA DEMO MOVEL', amount: 59.9, currentAmount: 59.9, accountId: 2, cancelledLastMonth: false },
  { day: 1, description: 'NUVEM DEMO', amount: 9.9, currentAmount: 9.9, accountId: 1, cancelledLastMonth: true },
];

export interface DemoTrip {
  id: number;
  name: string;
  startDate: string;
  endDate: string;
  currency: 'BRL' | 'USD';
  lines: { id: number; name: string; limit: number }[];
}

/** An invented trip that started 5 days ago, with a few expenses (gifts already over pace). */
export function demoTrip(today: Date): { trips: DemoTrip[]; expenses: (TripExpense & { tripId: number })[] } {
  const iso = (offset: number) => {
    const d = new Date(today.getFullYear(), today.getMonth(), today.getDate() + offset);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  };
  const trip: DemoTrip = {
    id: 9001,
    name: 'Vacaciones en la playa (demo)',
    startDate: iso(-5),
    endDate: iso(10),
    currency: 'USD',
    lines: [
      { id: 9101, name: 'Comida y salidas', limit: 600 },
      { id: 9102, name: 'Transporte', limit: 200 },
      { id: 9103, name: 'Regalos', limit: 150 },
      { id: 9104, name: 'Imprevistos', limit: 100 },
    ],
  };
  const e = (id: number, lineId: number, offset: number, description: string, amount: number) => ({ id, tripId: 9001, lineId, lineName: '', date: iso(offset), description, amount });
  return {
    trips: [trip],
    expenses: [
      e(9201, 9101, -5, 'Cena (demo)', 48),
      e(9202, 9101, -3, 'Mercado (demo)', 62.5),
      e(9203, 9102, -4, 'Bus (demo)', 35),
      e(9204, 9103, -1, 'Recuerdos (demo)', 95),
    ],
  };
}

/** Invented merchants, ticket range and frequency of the random card purchases of a dataset. */
export type DemoMerchants = Partial<Record<Category, { names: string[]; range: [number, number]; perMonth: number }>>;
export type DemoInstallmentPlan = (typeof DEMO_INSTALLMENT_PLANS)[number];
export type DemoSubscription = (typeof DEMO_SUBSCRIPTIONS)[number];
export interface DemoTrips {
  trips: DemoTrip[];
  expenses: (TripExpense & { tripId: number })[];
}

/** Everything the mock backend needs to fake the data of one space. */
export interface DemoDataset {
  /** Seed of the deterministic random purchases. */
  seed: number;
  accounts: Account[];
  /**
   * Accounts that receive the random purchases (cards, or a checking account paying by debit); the first one also
   * gets installments, the annual fee and the bill payment.
   */
  cardIds: number[];
  /** Monthly card bill payment of the first card. */
  billPayment: number;
  merchants: DemoMerchants;
  installmentPlans: DemoInstallmentPlan[];
  subscriptions: DemoSubscription[];
  budgets: Budget[];
  rules: CategoryRule[];
  scheduledPayments: ScheduledPayment[];
  statements: StatementSummary[];
  assets: Asset[];
  goals: DemoGoal[];
  monthlyIncome: number;
  trips(today: Date): DemoTrips;
}

/** The demo user's personal space: the data set the demo always had. */
export const PERSONAL_DATASET: DemoDataset = {
  seed: 42,
  accounts: DEMO_ACCOUNTS,
  cardIds: [1, 2],
  billPayment: 5200,
  merchants: DEMO_MERCHANTS,
  installmentPlans: DEMO_INSTALLMENT_PLANS,
  subscriptions: DEMO_SUBSCRIPTIONS,
  budgets: DEMO_BUDGETS,
  rules: DEMO_RULES,
  scheduledPayments: DEMO_SCHEDULED_PAYMENTS,
  statements: DEMO_STATEMENTS,
  assets: DEMO_ASSETS,
  goals: DEMO_GOALS,
  monthlyIncome: 12000,
  trips: demoTrip,
};

/** A shared household space with its own, smaller invented data set. */
export const HOUSEHOLD_DATASET: DemoDataset = {
  seed: 7,
  accounts: [
    { id: 1, name: 'Tarjeta Casa Demo 5000 XXXX XXXX 1111', type: 'CREDIT_CARD', institution: 'NUBANK', currency: 'BRL', owner: 'SELF' },
    { id: 2, name: 'Cuenta conjunta Demo', type: 'CHECKING', institution: 'OTHER', currency: 'BRL', owner: 'SELF' },
  ],
  // The joint account (2) pays by debit too: it is the only account Ana Ejemplo sees (DEMO_MEMBERS).
  cardIds: [1, 2],
  billPayment: 2300,
  merchants: {
    GROCERIES: { names: ['MERCADO DO BAIRRO DEMO', 'FEIRA LIVRE EXEMPLO'], range: [60, 420], perMonth: 6 },
    UTILITIES: { names: ['AGUA E ESGOTO DEMO'], range: [80, 160], perMonth: 1 },
    DINING_OUT: { names: ['PADARIA DA CASA DEMO'], range: [15, 70], perMonth: 4 },
    OTHER: { names: ['PET SHOP EXEMPLO', 'FERRAGEM FICTICIA'], range: [30, 190], perMonth: 2 },
  },
  installmentPlans: [{ description: 'MOVEIS EXEMPLO MESA DE JANTAR', category: 'OTHER', total: 1800, parts: 6, startOffset: -2 }],
  subscriptions: [
    { day: 3, description: 'STREAMING CASA DEMO', amount: 29.9, currentAmount: 29.9, accountId: 1, cancelledLastMonth: false },
    { day: 12, description: 'INTERNET CASA DEMO', amount: 119.9, currentAmount: 119.9, accountId: 2, cancelledLastMonth: false },
  ],
  budgets: [
    { id: 1, category: 'GROCERIES', monthlyLimit: 2200, currency: 'BRL' },
    { id: 2, category: 'DINING_OUT', monthlyLimit: 250, currency: 'BRL' },
    { id: 3, category: 'UTILITIES', monthlyLimit: 200, currency: 'BRL' },
  ],
  rules: [
    { id: 1, pattern: 'MERCADO|FEIRA', category: 'GROCERIES', priority: 10 },
    { id: 2, pattern: 'PADARIA', category: 'DINING_OUT', priority: 10 },
  ],
  scheduledPayments: [
    { id: 1, name: 'Aporte común Demo', dayOfMonth: 1, amount: 6000, currency: 'BRL', accountId: 2, type: 'INCOME' },
    { id: 2, name: 'Alquiler Casa Demo', dayOfMonth: 5, amount: 3400, currency: 'BRL', accountId: 2, type: 'RENT' },
    { id: 3, name: 'Internet Casa Demo', dayOfMonth: 12, amount: 119.9, currency: 'BRL', accountId: 2, type: 'SUBSCRIPTION' },
    { id: 4, name: 'Tarjeta Casa Demo', dayOfMonth: 15, amount: 2300, currency: 'BRL', accountId: 1, type: 'CARD_BILL' },
  ],
  statements: [
    { id: 1, accountId: 1, institution: 'NUBANK', dueDate: '2026-11-15', closingDate: '2026-11-08', total: 2310.4, currency: 'BRL', transactionCount: 17, reconciled: true, warnings: [] },
  ],
  assets: [
    { id: 1, name: 'Fondo común de la casa Demo', type: 'CASH', currency: 'BRL', value: 8000, liquidity: 'HIGH', updatedAt: '2026-12-01' },
    { id: 2, name: 'Ahorro para la reforma Demo', type: 'SAVINGS', currency: 'BRL', value: 15000, liquidity: 'MEDIUM', updatedAt: '2026-12-01' },
  ],
  goals: [
    { id: 1, name: 'Reforma de la cocina (demo)', kind: 'SAVINGS', currency: 'BRL', targetAmount: 20000, targetMonths: null, targetInMonths: 10, assetId: null, savedAmount: 4500 },
  ],
  monthlyIncome: 6000,
  trips: () => ({ trips: [], expenses: [] }),
};

/** What a space created in the demo starts with: nothing. */
export const EMPTY_DATASET: DemoDataset = {
  seed: 1,
  accounts: [],
  cardIds: [],
  billPayment: 0,
  merchants: {},
  installmentPlans: [],
  subscriptions: [],
  budgets: [],
  rules: [],
  scheduledPayments: [],
  statements: [],
  assets: [],
  goals: [],
  monthlyIncome: 0,
  trips: () => ({ trips: [], expenses: [] }),
};

/** The demo spaces: personal plus a shared household (so the switcher shows up), and the new user's empty one. */
export const DEMO_SPACES: (Space & { dataset: DemoDataset })[] = [
  { id: 1, name: 'Personal', personal: true, baseCurrency: 'BRL', role: 'OWNER', dataset: PERSONAL_DATASET },
  { id: 2, name: 'Casa (compartido)', personal: false, baseCurrency: 'BRL', role: 'OWNER', dataset: HOUSEHOLD_DATASET },
  // The "Nuevo usuario" persona's personal space: no accounts, statements or plans yet (first-run onboarding).
  { id: 3, name: 'Personal', personal: true, baseCurrency: 'BRL', role: 'OWNER', dataset: EMPTY_DATASET },
];

/** A member of a demo space (invented people; the demo user is OWNER everywhere). */
export interface DemoMember {
  memberId: number;
  userId: number;
  displayName: string;
  email: string;
  role: Space['role'];
  overrides: Partial<SectionLevels>;
  accountScope: AccountScope;
  accountIds: number[];
}

/**
 * Members per demo space: the household has an EDITOR who only sees the joint account and a VIEWER who may mark
 * payments as paid (ADR 0011).
 */
export const DEMO_MEMBERS: Record<number, DemoMember[]> = {
  1: [{ memberId: 1, userId: 1, displayName: 'Demo User', email: 'demo@example.com', role: 'OWNER', overrides: {}, accountScope: 'ALL', accountIds: [] }],
  2: [
    { memberId: 21, userId: 1, displayName: 'Demo User', email: 'demo@example.com', role: 'OWNER', overrides: {}, accountScope: 'ALL', accountIds: [] },
    { memberId: 22, userId: 2, displayName: 'Ana Ejemplo', email: 'ana.ejemplo@example.com', role: 'EDITOR', overrides: {}, accountScope: 'SELECTED', accountIds: [2] },
    { memberId: 23, userId: 3, displayName: 'Bruno Ejemplo', email: 'bruno.ejemplo@example.com', role: 'VIEWER', overrides: { PAYMENTS: 'EDIT' }, accountScope: 'ALL', accountIds: [] },
  ],
  3: [{ memberId: 31, userId: 4, displayName: 'Nora Ejemplo', email: 'nora.ejemplo@example.com', role: 'OWNER', overrides: {}, accountScope: 'ALL', accountIds: [] }],
};
