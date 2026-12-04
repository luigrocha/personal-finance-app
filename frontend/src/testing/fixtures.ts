import { MonthSummary } from '../app/core/models';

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
