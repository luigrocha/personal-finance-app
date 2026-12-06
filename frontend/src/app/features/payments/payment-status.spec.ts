import { PaymentRecord, ScheduledPayment } from '../../core/models';
import { monthTotals, paidThisMonthCount, paymentStatus, shortDate } from './payment-status';

const p = (id: number, type: ScheduledPayment['type'], amount: number, currency: ScheduledPayment['currency'] = 'BRL'): ScheduledPayment => ({
  id,
  name: `P${id}`,
  dayOfMonth: id,
  amount,
  currency,
  accountId: null,
  type,
});
const r = (scheduledPaymentId: number, amount: number, paidOn = '2026-12-06', currency: PaymentRecord['currency'] = 'BRL'): PaymentRecord => ({
  id: 100 + scheduledPaymentId,
  scheduledPaymentId,
  name: `P${scheduledPaymentId}`,
  period: paidOn.slice(0, 7),
  paidOn,
  amount,
  currency,
  fromAssetId: null,
  note: null,
});

describe('payment status', () => {
  it('formats dd/MM', () => {
    expect(shortDate('2026-12-06')).toBe('06/12');
  });

  it('labels paid, received and pending payments', () => {
    const records = [r(1, 100), r(2, 5000, '2026-12-05')];
    expect(paymentStatus(p(1, 'RENT', 100), records)).toMatchObject({ tone: 'paid', label: '✓ Pagado 06/12', record: { id: 101 } });
    expect(paymentStatus(p(2, 'INCOME', 5000), records).label).toBe('✓ Recibido 05/12');
    expect(paymentStatus(p(3, 'UTILITY', 50), records)).toEqual({ tone: 'pending', label: 'Pendiente', record: null });
  });

  it('totals paid (recorded amount) vs pending (scheduled amount) in BRL, income apart', () => {
    const payments = [p(1, 'RENT', 1000), p(2, 'CARD_BILL', 500), p(3, 'SUBSCRIPTION', 10, 'USD'), p(4, 'INCOME', 100, 'USD'), p(5, 'INCOME', 2000)];
    const totals = monthTotals(payments, [r(1, 990), r(5, 2000)], 5);
    expect(totals).toEqual({ paid: 990, pending: 550, received: 2000, toReceive: 500, paidCount: 1, outgoingCount: 3 });
    expect(monthTotals(payments, [r(3, 12, '2026-12-01', 'USD')], 5).paid).toBe(60);
  });

  it('counts outgoing payments paid this month', () => {
    const payments: ScheduledPayment[] = [
      { ...p(1, 'INCOME', 1), paidThisMonth: { recordId: 1, paidOn: '2026-12-05' } },
      { ...p(2, 'RENT', 1), paidThisMonth: { recordId: 2, paidOn: '2026-12-06' } },
      { ...p(3, 'RENT', 1), paidThisMonth: null },
      p(4, 'OTHER', 1),
    ];
    expect(paidThisMonthCount(payments)).toEqual({ paid: 1, total: 3 });
  });
});
