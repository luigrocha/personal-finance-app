import { anOverview } from '../../../testing/fixtures';
import { buildOverviewKpis, cutBackSentence, flowGroups, flowTotal, flowUsd, leadSentence, leadTone } from './overview-view';

describe('overview view helpers', () => {
  describe('buildOverviewKpis', () => {
    it('builds six KPIs with BRL value, ≈ US$ and goal', () => {
      const kpis = buildOverviewKpis(anOverview(), 300);
      expect(kpis.map((k) => k.id)).toEqual(['balance', 'reserveMonths', 'savingsRate', 'onlineShopping', 'futureInstallments', 'netWorth']);
      const balance = kpis[0];
      expect(balance.label).toBe('Saldo mensual (Brasil + Ecuador)');
      expect(balance.value).toBe('-R$ 2.048,00');
      expect(balance.secondary).toBe('≈ -US$ 409,60');
      expect(balance.goal).toBe('Meta: +R$ 2.000');
      expect(kpis[3].goal).toBe('Tope: R$ 300');
      expect(kpis[1].value).toBe('2 meses');
      expect(kpis[5].value).toBe('R$ 50.000,00');
    });

    it('leaves out the asset KPIs when the member cannot see the assets (null figures)', () => {
      const o = anOverview();
      const kpis = buildOverviewKpis({ ...o, kpis: { ...o.kpis, netWorth: null, liquidAssets: null, reserveMonths: null } }, 300);
      expect(kpis.map((k) => k.id)).toEqual(['balance', 'savingsRate', 'onlineShopping', 'futureInstallments']);
    });

    it('colours each KPI good/bad against its goal', () => {
      const tones = (o = anOverview(), cap: number | null = 300) =>
        Object.fromEntries(buildOverviewKpis(o, cap).map((k) => [k.id, k.tone]));
      expect(tones()).toEqual({
        balance: 'negative',
        savingsRate: 'negative',
        onlineShopping: 'negative',
        futureInstallments: 'negative',
        reserveMonths: 'negative',
        netWorth: 'positive',
      });
      const good = anOverview({
        normalMonth: { income: 10000, fixedExpenses: 3000, cardSpending: 4000, expenses: 7000, balance: 3000, savingsRate: 0.3 },
        kpis: { onlineShoppingAvg: 250, futureInstallments: 0, netWorth: 1, liquidAssets: 21000, reserveMonths: 3 },
      });
      expect(Object.values(tones(good)).every((t) => t === 'positive')).toBe(true);
      expect(tones(anOverview(), null)['onlineShopping']).toBe('neutral');
    });
  });

  it('writes the lead sentence for negative and positive months', () => {
    expect(leadSentence(anOverview())).toBe('Un mes normal hoy cierra en −R$ 2.048: los gastos superan lo que entra.');
    const positive = anOverview();
    positive.normalMonth = { ...positive.normalMonth, balance: 2234.6 };
    expect(leadSentence(positive)).toBe('Un mes normal hoy deja R$ 2.235 libres: lo que entra cubre los gastos.');
    expect(leadTone(positive)).toBe('positive');
    // Below the goal the lead must not cheer while the "Saldo mensual" tile is red (critique N6).
    const short = anOverview();
    short.normalMonth = { ...short.normalMonth, balance: 1234.6 };
    expect(leadSentence(short)).toBe('Un mes normal hoy deja R$ 1.235 libres: cubre los gastos, pero queda por debajo de la meta de +R$ 2.000.');
    expect(leadTone(short)).toBe('short');
    expect(leadTone(anOverview())).toBe('negative');
  });

  it('summarises the cut-back savings', () => {
    expect(cutBackSentence(anOverview())).toBe(
      'Bajando estos rubros a su tope liberas R$ 1.800 (US$ 360) al mes: el mes pasa de −R$ 2.048 a cerrar en −R$ 248.',
    );
    const o = anOverview();
    o.cutBack = { ...o.cutBack, balanceWithCaps: 500 };
    expect(cutBackSentence(o)).toContain('a dejar R$ 500.');
  });

  it('uses the original amount for USD lines and converts BRL lines', () => {
    const o = anOverview();
    expect(flowUsd(o.flow[1], 5)).toBe(200);
    expect(flowUsd(o.flow[0], 5)).toBe(1800);
  });

  it('groups the flow into income / fixed / cards with subtotals', () => {
    const groups = flowGroups(anOverview());
    expect(groups.map((g) => [g.kind, g.label, g.rows.length, g.brl])).toEqual([
      ['INCOME', 'Ingresos', 2, 10000],
      ['FIXED', 'Gastos fijos', 1, -4000],
      ['CARD', 'Tarjetas (promedio por factura)', 1, -8048],
    ]);
    expect(groups[0].usd).toBe(2000);
    expect(flowTotal(groups)).toEqual({ brl: -2048, usd: -409.6 });
    expect(flowGroups(anOverview({ flow: [] }))).toEqual([]);
  });
});
