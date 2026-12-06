import { Asset, DashboardOverview, MonthSummary } from '../app/core/models';

/** Small synthetic month used across component specs. */
export function aMonthSummary(overrides: Partial<MonthSummary> = {}): MonthSummary {
  return {
    month: '2026-12',
    currency: 'BRL',
    fxUsd: 5,
    income: 10000,
    expenses: 12000,
    balance: -2000,
    savingsRate: -0.2,
    budgets: [
      { category: 'ONLINE_SHOPPING', spent: 600, limit: 300, pctUsed: 2, expectedPct: 0.5 },
      { category: 'GROCERIES', spent: 400, limit: 1000, pctUsed: 0.4, expectedPct: 0.5 },
    ],
    byCategory: [
      { category: 'ONLINE_SHOPPING', amount: 600 },
      { category: 'GROCERIES', amount: 400 },
    ],
    futureInstallments: 3500,
    ...overrides,
  };
}

/** Synthetic "normal month" overview (fxUsd 5 keeps the arithmetic readable). */
export function anOverview(overrides: Partial<DashboardOverview> = {}): DashboardOverview {
  return {
    period: { from: '2026-09', to: '2026-12', months: 4 },
    currency: 'BRL',
    fxUsd: 5,
    normalMonth: { income: 10000, fixedExpenses: 4000, cardSpending: 8048, expenses: 12048, balance: -2048, savingsRate: -0.2048 },
    flow: [
      { concept: 'Salario Demo', kind: 'INCOME', currency: 'BRL', amountOriginal: 9000, amountBase: 9000 },
      { concept: 'Freelance Demo', kind: 'INCOME', currency: 'USD', amountOriginal: 200, amountBase: 1000 },
      { concept: 'Arriendo', kind: 'FIXED', currency: 'BRL', amountOriginal: -4000, amountBase: -4000 },
      { concept: 'Tarjeta Demo (promedio 4 facturas)', kind: 'CARD', currency: 'BRL', amountOriginal: -8048, amountBase: -8048 },
    ],
    cutBack: {
      items: [
        { category: 'ONLINE_SHOPPING', avgSpent: 1800, limit: 300, savings: 1500 },
        { category: 'DINING_OUT', avgSpent: 900, limit: 600, savings: 300 },
      ],
      totalSavings: 1800,
      balanceWithCaps: -248,
    },
    kpis: { onlineShoppingAvg: 1800, futureInstallments: 3500, netWorth: 50000, liquidAssets: 24096, reserveMonths: 2 },
    ...overrides,
  };
}

export function someAssets(): Asset[] {
  return [
    { id: 1, name: 'Reserva Demo', type: 'CASH', currency: 'BRL', value: 20000, liquidity: 'HIGH', updatedAt: '2026-12-01' },
    { id: 2, name: 'Ahorro USD Demo', type: 'SAVINGS', currency: 'USD', value: 1000, liquidity: 'HIGH', updatedAt: '2026-12-01' },
    { id: 3, name: 'Préstamo Demo', type: 'DEBT', currency: 'USD', value: -400, liquidity: 'DEBT', updatedAt: '2026-12-01' },
  ];
}
