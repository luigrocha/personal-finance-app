import { Projection } from '../../core/models';
import { projectionSentence, upcomingEvents } from './projection-view';

const P: Projection = {
  start: '2026-12-06', days: 30, currency: 'BRL', fxUsd: 5, startBalance: 1000, endBalance: 2500, includesAssets: true,
  lowest: { date: '2026-12-10', balance: 300 }, firstNegative: null,
  points: [
    { date: '2026-12-06', balance: 1000 },
    { date: '2026-12-10', balance: 300 },
    { date: '2026-12-11', balance: 2500 },
  ],
  events: [
    { date: '2026-12-10', scheduledPaymentId: 1, name: 'Aluguel', type: 'RENT', currency: 'BRL', amountOriginal: 700, amountBase: -700, overdue: false },
    { date: '2026-12-11', scheduledPaymentId: 2, name: 'Salário', type: 'INCOME', currency: 'BRL', amountOriginal: 2200, amountBase: 2200, overdue: false },
  ],
};

describe('projection view', () => {
  it('describes the lowest point and the end balance', () => {
    expect(projectionSentence(P)).toBe('Tu punto más bajo será R$ 300,00 el 10 dic. En 30 días terminas con R$ 2.500,00.');
  });

  it('warns when the balance goes negative', () => {
    expect(projectionSentence({ ...P, firstNegative: '2026-12-10', lowest: { date: '2026-12-10', balance: -50 } }))
      .toContain('queda en negativo el 10 dic');
  });

  it('limits the upcoming list', () => {
    expect(upcomingEvents(P, 1)).toHaveLength(1);
  });
});
