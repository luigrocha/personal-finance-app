import { Projection } from '../../core/models';
import { buildProjectionOptions, projectionSentence, upcomingEvents } from './projection-view';

const P: Projection = {
  start: '2026-12-06', days: 30, currency: 'BRL', fxUsd: 5, startBalance: 1000, endBalance: 2500,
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

  it('marks the lowest point and the zero line on the chart', () => {
    const o = buildProjectionOptions(P, false) as { series: { markPoint: { data: { coord: number[] }[] }; markLine: { data: { yAxis: number }[] }; data: number[] }[] };
    expect(o.series[0].data).toEqual([1000, 300, 2500]);
    expect(o.series[0].markPoint.data[0].coord).toEqual([1, 300]);
    expect(o.series[0].markLine.data[0].yAxis).toBe(0);
  });
});
