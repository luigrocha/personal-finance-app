import { DashboardOverview, FlowKind, FlowLine } from '../../core/models';
import { KpiTone } from '../../shared/components/kpi-card/kpi-card';
import { brlToUsd, formatMoney, formatMoneyWhole } from '../../shared/utils/format';

/** Goals used to colour the "normal month" KPIs (good / bad). */
export const OVERVIEW_GOALS = {
  balance: 2000,
  savingsRate: 0.2,
  futureInstallments: 0,
  reserveMonths: 3,
} as const;

export const OVERVIEW_MONTH_OPTIONS = [3, 4, 6, 12] as const;

export interface OverviewKpi {
  id: 'balance' | 'savingsRate' | 'onlineShopping' | 'futureInstallments' | 'reserveMonths' | 'netWorth';
  label: string;
  icon: string;
  value: string;
  secondary: string;
  goal: string;
  tone: KpiTone;
}

const percentFmt = new Intl.NumberFormat('es', { style: 'percent', maximumFractionDigits: 1 }); // same as the app's percent pipe: "21,3 %" (critique M14)
const decimalFmt = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });

const goodBad = (good: boolean): KpiTone => (good ? 'positive' : 'negative');
const approxUsd = (brl: number, fx: number) => `≈ ${formatMoney(brlToUsd(brl, fx), 'USD')}`;

/** The KPI tiles of the "normal month" view (six, or four without ASSETS VIEW). `onlineCap` = ONLINE_SHOPPING budget, if any. */
/** Display order: the monthly balance and the reserve first, since they decide how safe the month is. */
export const OVERVIEW_KPI_ORDER: OverviewKpi['id'][] = ['balance', 'reserveMonths', 'savingsRate', 'onlineShopping', 'futureInstallments', 'netWorth'];

export function buildOverviewKpis(o: DashboardOverview, onlineCap: number | null | undefined): OverviewKpi[] {
  const { normalMonth: m, kpis: k, fxUsd: fx } = o;
  const list: OverviewKpi[] = [
    {
      id: 'balance',
      label: $localize`:@@ov.kpi.balance:Saldo mensual (Brasil + Ecuador)`,
      icon: 'account_balance',
      value: formatMoney(m.balance),
      secondary: approxUsd(m.balance, fx),
      goal: $localize`:@@ov.goal.balance:Meta: +${formatMoneyWhole(OVERVIEW_GOALS.balance)}:goal:`,
      tone: goodBad(m.balance >= OVERVIEW_GOALS.balance),
    },
    {
      id: 'savingsRate',
      label: $localize`:@@ov.kpi.savingsRate:Tasa de ahorro`,
      icon: 'savings',
      value: percentFmt.format(m.savingsRate),
      secondary: $localize`:@@ov.kpi.income:Ingresos ${formatMoneyWhole(m.income)}:income:`,
      goal: $localize`:@@ov.goal.savingsRate:Meta: ${percentFmt.format(OVERVIEW_GOALS.savingsRate)}:goal:`,
      tone: goodBad(m.savingsRate >= OVERVIEW_GOALS.savingsRate),
    },
    {
      id: 'onlineShopping',
      label: $localize`:@@ov.kpi.online:Compras online por mes`,
      icon: 'shopping_cart',
      value: formatMoney(k.onlineShoppingAvg),
      secondary: approxUsd(k.onlineShoppingAvg, fx),
      goal:
        onlineCap == null
          ? $localize`:@@ov.goal.noCap:Sin tope definido`
          : $localize`:@@ov.goal.cap:Tope: ${formatMoneyWhole(onlineCap)}:cap:`,
      tone: onlineCap == null ? 'neutral' : goodBad(k.onlineShoppingAvg <= onlineCap),
    },
    {
      id: 'futureInstallments',
      label: $localize`:@@ov.kpi.future:Cuotas futuras en la tarjeta`,
      icon: 'credit_score',
      value: formatMoney(k.futureInstallments),
      secondary: approxUsd(k.futureInstallments, fx),
      goal: $localize`:@@ov.goal.future:Meta: ${formatMoneyWhole(OVERVIEW_GOALS.futureInstallments)}:goal:`,
      tone: goodBad(k.futureInstallments <= OVERVIEW_GOALS.futureInstallments),
    },
  ];
  // Asset figures are null for members without ASSETS VIEW (ADR 0011): those tiles are left out.
  if (k.reserveMonths !== null && k.liquidAssets !== null) {
    list.push({
      id: 'reserveMonths',
      label: $localize`:@@ov.kpi.reserve:Meses de gasto que cubre la reserva`,
      icon: 'shield',
      value: $localize`:@@ov.kpi.months:${decimalFmt.format(k.reserveMonths)}:n: meses`,
      secondary: $localize`:@@ov.kpi.liquid:Reserva líquida ${formatMoneyWhole(k.liquidAssets)}:liquid:`,
      goal: $localize`:@@ov.goal.reserve:Meta: ${OVERVIEW_GOALS.reserveMonths}:goal: meses`,
      tone: goodBad(k.reserveMonths >= OVERVIEW_GOALS.reserveMonths),
    });
  }
  if (k.netWorth !== null) {
    list.push({
      id: 'netWorth',
      label: $localize`:@@ov.kpi.netWorth:Patrimonio neto (R$)`,
      icon: 'account_balance_wallet',
      value: formatMoney(k.netWorth),
      secondary: approxUsd(k.netWorth, fx),
      goal: $localize`:@@ov.goal.netWorth:Activos menos deudas`,
      tone: goodBad(k.netWorth >= 0),
    });
  }
  return OVERVIEW_KPI_ORDER.flatMap((id) => list.filter((kpi) => kpi.id === id));
}

/** How the normal month stands against the balance goal; the lead's colour and icon follow it (critique N6). */
export type LeadTone = 'negative' | 'short' | 'positive';

export function leadTone(o: DashboardOverview): LeadTone {
  const balance = o.normalMonth.balance;
  if (balance < 0) return 'negative';
  return balance < OVERVIEW_GOALS.balance ? 'short' : 'positive';
}

/** One-line verdict on the normal month, keyed to the same goal as the "Saldo mensual" tile. */
export function leadSentence(o: DashboardOverview): string {
  const balance = formatMoneyWhole(o.normalMonth.balance);
  switch (leadTone(o)) {
    case 'negative':
      return $localize`:@@ov.lead.negative:Un mes normal hoy cierra en ${balance}:balance:: los gastos superan lo que entra.`;
    case 'short':
      return $localize`:@@ov.lead.short:Un mes normal hoy deja ${balance}:balance: libres: cubre los gastos, pero queda por debajo de la meta de +${formatMoneyWhole(OVERVIEW_GOALS.balance)}:goal:.`;
    case 'positive':
      return $localize`:@@ov.lead.positive:Un mes normal hoy deja ${balance}:balance: libres: lo que entra cubre los gastos.`;
  }
}

/** Summary under the "Dónde dejar de gastar" table. */
export function cutBackSentence(o: DashboardOverview): string {
  const { totalSavings, balanceWithCaps } = o.cutBack;
  const from = formatMoneyWhole(o.normalMonth.balance);
  const to = formatMoneyWhole(balanceWithCaps);
  const usd = formatMoneyWhole(brlToUsd(totalSavings, o.fxUsd), 'USD');
  const saved = formatMoneyWhole(totalSavings);
  return balanceWithCaps >= 0
    ? $localize`:@@ov.cut.positive:Bajando estos rubros a su tope liberas ${saved}:saved: (${usd}:usd:) al mes: el mes pasa de ${from}:from: a dejar ${to}:to:.`
    : $localize`:@@ov.cut.negative:Bajando estos rubros a su tope liberas ${saved}:saved: (${usd}:usd:) al mes: el mes pasa de ${from}:from: a cerrar en ${to}:to:.`;
}

/** US$ value of a flow line: the original amount when it is in USD, otherwise converted. */
export function flowUsd(line: FlowLine, fxUsd: number): number {
  return line.currency === 'USD' ? line.amountOriginal : brlToUsd(line.amountBase, fxUsd);
}

export interface FlowRow {
  concept: string;
  currency: FlowLine['currency'];
  brl: number;
  usd: number;
}

export interface FlowGroup {
  kind: FlowKind;
  label: string;
  rows: FlowRow[];
  brl: number;
  usd: number;
}

const FLOW_GROUP_LABELS: Record<FlowKind, string> = {
  INCOME: $localize`:@@ov.flow.income:Ingresos`,
  FIXED: $localize`:@@ov.flow.fixed:Gastos fijos`,
  CARD: $localize`:@@ov.flow.card:Tarjetas (promedio por factura)`,
};

const round2 = (n: number) => Math.round(n * 100) / 100;

/** Groups the flow into income / fixed / cards with subtotals (empty groups are dropped). */
export function flowGroups(o: DashboardOverview): FlowGroup[] {
  return (['INCOME', 'FIXED', 'CARD'] as const)
    .map((kind) => {
      const rows = o.flow
        .filter((l) => l.kind === kind)
        .map((l) => ({ concept: l.concept, currency: l.currency, brl: l.amountBase, usd: flowUsd(l, o.fxUsd) }));
      return {
        kind,
        label: FLOW_GROUP_LABELS[kind],
        rows,
        brl: round2(rows.reduce((s, r) => s + r.brl, 0)),
        usd: round2(rows.reduce((s, r) => s + r.usd, 0)),
      };
    })
    .filter((g) => g.rows.length > 0);
}

/** Net result of the flow (should equal `normalMonth.balance`). */
export function flowTotal(groups: FlowGroup[]): { brl: number; usd: number } {
  return {
    brl: round2(groups.reduce((s, g) => s + g.brl, 0)),
    usd: round2(groups.reduce((s, g) => s + g.usd, 0)),
  };
}
