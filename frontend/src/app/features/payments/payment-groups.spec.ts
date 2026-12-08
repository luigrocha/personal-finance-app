import { ScheduledPayment } from '../../core/models';
import { groupPayments } from './payment-groups';

const p = (id: number, dayOfMonth: number, amount: number, type: ScheduledPayment['type'] = 'OTHER'): ScheduledPayment => ({
  id,
  name: `P${id}`,
  dayOfMonth,
  amount,
  currency: 'BRL',
  accountId: null,
  type,
});

describe('groupPayments', () => {
  it('splits into 1–10 / 11–20 / 21–31 with outgoing totals excluding income', () => {
    const groups = groupPayments([p(1, 7, 100), p(2, 5, 5000, 'INCOME'), p(3, 10, 50), p(4, 15, 20), p(5, 31, 1)], 5);
    expect(groups.map((g) => g.label)).toEqual(['Días 1–10', 'Días 11–20', 'Días 21–31']);
    expect(groups[0].payments.map((x) => x.id)).toEqual([2, 1, 3]);
    expect(groups[0].outgoing).toBe(150);
    expect(groups[0].income).toBe(5000);
    expect(groups[1].outgoing).toBe(20);
    expect(groups[2].outgoing).toBe(1);
  });

  it('converts US$ amounts to R$ before adding them (critique Q1)', () => {
    const usdIncome: ScheduledPayment = { ...p(6, 20, 250, 'INCOME'), currency: 'USD' };
    const [, mid] = groupPayments([p(7, 15, 12000, 'INCOME'), usdIncome], 5.05);
    expect(mid.income).toBeCloseTo(12000 + 250 * 5.05, 2);
  });
});
