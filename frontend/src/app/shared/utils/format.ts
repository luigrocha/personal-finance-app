import { CurrencyCode } from '../../core/models';

/**
 * Money is always formatted with Brazilian conventions (users live in Brazil):
 * `R$ 1.234,56` and `US$ 244,47`.
 */
export const MONEY_LOCALE = 'pt-BR';

const formatters = new Map<string, Intl.NumberFormat>();

export function formatMoney(value: number | null | undefined, currency: CurrencyCode = 'BRL', compact = false): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—';
  }
  const key = `${currency}|${compact}`;
  let fmt = formatters.get(key);
  if (!fmt) {
    fmt = new Intl.NumberFormat(MONEY_LOCALE, {
      style: 'currency',
      currency,
      ...(compact ? { notation: 'compact', maximumFractionDigits: 1 } : { minimumFractionDigits: 2, maximumFractionDigits: 2 }),
    });
    formatters.set(key, fmt);
  }
  // Intl uses a non-breaking space between symbol and amount; normalise for predictable output.
  return fmt.format(value).replace(/[\u00a0\u202f]/g, ' ');
}

/** Converts BRL to USD with `fxUsd` = BRL per 1 USD. */
export function brlToUsd(value: number, fxUsd: number): number {
  return fxUsd > 0 ? value / fxUsd : NaN;
}

/** Current month as `YYYY-MM` in local time. */
export function currentYearMonth(today = new Date()): string {
  return `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}`;
}

/** Shifts a `YYYY-MM` month by `delta` months. */
export function shiftYearMonth(month: string, delta: number): string {
  const [y, m] = month.split('-').map(Number);
  const d = new Date(y, m - 1 + delta, 1);
  return currentYearMonth(d);
}

/** Local ISO date `YYYY-MM-DD`. */
export function toIsoDate(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
