import { ScheduledPayment } from '../../core/models';

export interface PaymentGroup {
  label: string;
  from: number;
  to: number;
  payments: ScheduledPayment[];
  /** Sum of outgoing payments (everything except INCOME), in BRL. */
  outgoing: number;
  income: number;
}

const RANGES: [number, number][] = [
  [1, 10],
  [11, 20],
  [21, 31],
];

/** Groups payments into the 1–10 / 11–20 / 21–31 windows used to plan cash flow. */
export function groupPayments(payments: ScheduledPayment[], fxUsd: number): PaymentGroup[] {
  return RANGES.map(([from, to]) => {
    const inRange = payments
      .filter((p) => p.dayOfMonth >= from && p.dayOfMonth <= to)
      .sort((a, b) => a.dayOfMonth - b.dayOfMonth || a.name.localeCompare(b.name));
    const toBrl = (p: ScheduledPayment) => (p.currency === 'USD' ? p.amount * fxUsd : p.amount);
    return {
      label: $localize`:@@payments.range:Días ${from}:from:–${to}:to:`,
      from,
      to,
      payments: inRange,
      outgoing: inRange.filter((p) => p.type !== 'INCOME').reduce((s, p) => s + toBrl(p), 0),
      income: inRange.filter((p) => p.type === 'INCOME').reduce((s, p) => s + toBrl(p), 0),
    };
  });
}
