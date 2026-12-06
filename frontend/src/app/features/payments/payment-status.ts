import { PaymentRecord, ScheduledPayment } from '../../core/models';
import { convertAmount } from '../../shared/utils/format';

export type PaymentStatusTone = 'paid' | 'pending';

export interface PaymentStatus {
  tone: PaymentStatusTone;
  /** "✓ Pagado 06/12", "✓ Recibido 05/12" or "Pendiente". */
  label: string;
  record: PaymentRecord | null;
}

export const isIncome = (p: Pick<ScheduledPayment, 'type'>): boolean => p.type === 'INCOME';

/** `2026-12-06` → `06/12`. */
export function shortDate(iso: string): string {
  const [, m, d] = iso.split('-');
  return `${d}/${m}`;
}

/** Record of `payment` among the records of one month, if any. */
export function findRecord(payment: ScheduledPayment, records: readonly PaymentRecord[]): PaymentRecord | null {
  return records.find((r) => r.scheduledPaymentId === payment.id) ?? null;
}

/** Status chip of a scheduled payment for the month the records belong to. */
export function paymentStatus(payment: ScheduledPayment, records: readonly PaymentRecord[]): PaymentStatus {
  const record = findRecord(payment, records);
  if (!record) {
    return { tone: 'pending', label: $localize`:@@payments.status.pending:Pendiente`, record };
  }
  const date = shortDate(record.paidOn);
  const label = isIncome(payment)
    ? $localize`:@@payments.status.received:✓ Recibido ${date}:date:`
    : $localize`:@@payments.status.paid:✓ Pagado ${date}:date:`;
  return { tone: 'paid', label, record };
}

export interface MonthPaymentTotals {
  /** Outgoing payments already paid (recorded amounts), in BRL. */
  paid: number;
  /** Outgoing payments still pending (scheduled amounts), in BRL. */
  pending: number;
  /** Income already received, in BRL. */
  received: number;
  /** Income still to receive, in BRL. */
  toReceive: number;
  paidCount: number;
  /** Number of outgoing payments. */
  outgoingCount: number;
}

const round2 = (n: number) => Math.round(n * 100) / 100;

/** Paid vs pending totals for one month, in BRL (`fxUsd` = BRL per 1 USD). */
export function monthTotals(payments: readonly ScheduledPayment[], records: readonly PaymentRecord[], fxUsd: number): MonthPaymentTotals {
  const totals: MonthPaymentTotals = { paid: 0, pending: 0, received: 0, toReceive: 0, paidCount: 0, outgoingCount: 0 };
  for (const p of payments) {
    const record = findRecord(p, records);
    const brl = record
      ? convertAmount(record.amount, record.currency, 'BRL', fxUsd)
      : convertAmount(p.amount, p.currency, 'BRL', fxUsd);
    if (isIncome(p)) {
      if (record) totals.received += brl;
      else totals.toReceive += brl;
    } else {
      totals.outgoingCount++;
      if (record) {
        totals.paid += brl;
        totals.paidCount++;
      } else {
        totals.pending += brl;
      }
    }
  }
  return {
    ...totals,
    paid: round2(totals.paid),
    pending: round2(totals.pending),
    received: round2(totals.received),
    toReceive: round2(totals.toReceive),
  };
}

/** "X de Y pagados" for the current month, from `paidThisMonth` (outgoing payments only). */
export function paidThisMonthCount(payments: readonly ScheduledPayment[]): { paid: number; total: number } {
  const outgoing = payments.filter((p) => !isIncome(p));
  return { paid: outgoing.filter((p) => !!p.paidThisMonth).length, total: outgoing.length };
}
