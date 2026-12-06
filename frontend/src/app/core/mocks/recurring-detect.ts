import { RecurringCharge, RecurringDecision, RecurringHint, RecurringReport, Transaction } from '../models';

/**
 * Same rules as the API's RecurringService: group purchases by normalized description, keep the ones seen in 3+
 * months with stable amounts (15% around the median, latest month excluded), flag price moves of 5%+ and charges
 * that did not show up when expected (3 days of grace).
 */
const NOISE = new Set(['COM', 'BR', 'WWW', 'LTDA', 'SA', 'PAG', 'PGT', 'DEB', 'AUT', 'PENDING', 'MEMBERSHIP', 'SUBSCRIPTION', 'SUB']);
const round2 = (n: number) => Math.round(n * 100) / 100;
const pad = (n: number) => String(n).padStart(2, '0');

export function normalizeDescription(description: string): string {
  const letters = description
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toUpperCase()
    .replace(/[.*]/g, ' ')
    .replace(/[^A-Z ]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  return [...new Set(letters.split(' ').filter((w) => w.length > 1 && !NOISE.has(w)))].slice(0, 3).join(' ');
}

export function isStable(amounts: number[]): boolean {
  if (!amounts.length) return false;
  const sorted = [...amounts].sort((a, b) => a - b);
  const median = sorted[Math.floor(sorted.length / 2)];
  return sorted.every((a) => Math.abs(a - median) <= median * 0.15 + 1e-9);
}

/** Decisions keyed by `${key}|${currency}`. */
export function detectRecurring(
  txs: Transaction[],
  today: Date,
  months: number,
  fxUsd: number,
  decisions: ReadonlyMap<string, RecurringDecision> = new Map(),
  budgetLimit: number | null = null,
): RecurringReport {
  const n = Math.max(3, Math.min(24, Math.floor(months) || 6));
  const toYm = `${today.getFullYear()}-${pad(today.getMonth() + 1)}`;
  const fromDate = new Date(today.getFullYear(), today.getMonth() - (n - 1), 1);
  const fromYm = `${fromDate.getFullYear()}-${pad(fromDate.getMonth() + 1)}`;

  const groups = new Map<string, Transaction[]>();
  for (const t of txs) {
    if (t.kind !== 'PURCHASE' && t.kind !== 'REFUND') continue;
    const ym = t.date.slice(0, 7);
    if (ym < fromYm || ym > toYm) continue;
    const key = normalizeDescription(t.description);
    if (!key) continue;
    const k = `${key}|${t.currency}`;
    groups.set(k, [...(groups.get(k) ?? []), t]);
  }

  const charges: RecurringCharge[] = [];
  for (const [k, list] of groups) {
    const perMonth = new Map<string, number>();
    for (const t of list) {
      const ym = t.date.slice(0, 7);
      perMonth.set(ym, (perMonth.get(ym) ?? 0) + (t.kind === 'REFUND' ? -t.amount : t.amount));
    }
    const months = [...perMonth.entries()].filter(([, v]) => v > 0).sort(([a], [b]) => a.localeCompare(b));
    if (months.length < 3) continue;
    const before = months.slice(0, -1).map(([, v]) => v);
    if (!isStable(before)) continue;
    const amount = months[months.length - 1][1];
    const previous = before[before.length - 1];
    const change = Math.round(((amount - previous) / previous) * 10000) / 10000;
    const latest = list.reduce((a, b) => (b.date > a.date ? b : a));
    const lastDay = Number(latest.date.slice(8, 10));
    const lastYm = latest.date.slice(0, 7);
    const prevYm = (() => {
      const d = new Date(today.getFullYear(), today.getMonth() - 1, 1);
      return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`;
    })();
    const missing = lastYm < toYm && (lastYm < prevYm || today.getDate() > lastDay + 3);
    const base = round2(latest.currency === 'USD' ? amount * fxUsd : amount);
    const decision = decisions.get(k) ?? null;
    const planned =
      decision?.decision === 'CANCEL' ? 0 : decision?.decision === 'DOWNGRADE' ? round2((decision.newAmount ?? 0) * (latest.currency === 'USD' ? fxUsd : 1)) : base;
    let hint: RecurringHint | null = null;
    if (decision?.decision === 'CANCEL' && !missing && latest.date >= decision.decidedOn) hint = 'CANCEL_PENDING';
    else if (missing) hint = 'STOPPED';
    else if (Math.abs(change) >= 0.05 && change > 0 && !decision) hint = 'PRICE_UP';
    charges.push({
      key: k.split('|')[0],
      name: latest.description.trim(),
      category: latest.category,
      currency: latest.currency,
      months: months.length,
      lastDate: latest.date,
      amount: round2(amount),
      previousAmount: round2(previous),
      priceChange: Math.abs(change) >= 0.05 ? change : null,
      missing,
      amountBase: base,
      annualBase: round2(base * 12),
      history: months.map(([month, v]) => ({ month, amount: round2(v) })),
      decision,
      hint,
      plannedBase: planned,
    });
  }
  charges.sort((a, b) => Number(a.missing) - Number(b.missing) || b.amountBase - a.amountBase);
  const active = charges.filter((c) => !c.missing);
  const monthlyTotal = round2(active.reduce((s, c) => s + c.amountBase, 0));
  const plannedMonthly = round2(active.reduce((s, c) => s + c.plannedBase, 0));
  return {
    from: fromYm,
    to: toYm,
    currency: 'BRL',
    fxUsd,
    monthlyTotal,
    annualTotal: round2(monthlyTotal * 12),
    priceIncreases: active.filter((c) => (c.priceChange ?? 0) > 0).length,
    plannedMonthly,
    plannedSavings: round2(monthlyTotal - plannedMonthly),
    budgetLimit,
    charges,
  };
}
