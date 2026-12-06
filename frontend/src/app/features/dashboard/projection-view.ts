import type { EChartsCoreOption } from 'echarts/core';
import { Projection, ProjectionEvent } from '../../core/models';
import { seriesColors } from '../../shared/utils/chart-palette';
import { formatMoney } from '../../shared/utils/format';

const dayMonth = new Intl.DateTimeFormat('es', { day: '2-digit', month: 'short' });

export function shortDate(iso: string): string {
  return dayMonth.format(new Date(`${iso}T12:00:00`)).replace('.', '');
}

/** "Tu saldo baja a R$ 1.234 el 15 dic y termina en R$ 5.678 en 90 días." */
export function projectionSentence(p: Projection): string {
  const lowest = formatMoney(p.lowest.balance);
  const when = shortDate(p.lowest.date);
  const end = formatMoney(p.endBalance);
  if (p.firstNegative) {
    const neg = shortDate(p.firstNegative);
    return $localize`:@@proj.negative:Atención: tu saldo queda en negativo el ${neg}:date: y llega a ${lowest}:lowest: el ${when}:when:. En ${p.days}:days: días termina en ${end}:end:.`;
  }
  return $localize`:@@proj.sentence:Tu punto más bajo será ${lowest}:lowest: el ${when}:when:. En ${p.days}:days: días terminas con ${end}:end:.`;
}

/** Next few events from today (overdue first), for the list under the chart. */
export function upcomingEvents(p: Projection, max = 5): ProjectionEvent[] {
  return p.events.slice(0, max);
}

/** Line of the expected liquid balance with the lowest point and a zero line. */
export function buildProjectionOptions(p: Projection, dark: boolean): EChartsCoreOption {
  const colors = seriesColors(dark);
  const gridLine = dark ? '#3a3a3f' : '#e4e4e7';
  const negative = dark ? '#ffb4ab' : '#ba1a1a';
  const eventsByDate = new Map<string, ProjectionEvent[]>();
  for (const e of p.events) eventsByDate.set(e.date, [...(eventsByDate.get(e.date) ?? []), e]);
  return {
    color: [colors[0]],
    tooltip: {
      trigger: 'axis',
      formatter: (params: { dataIndex: number }[]) => {
        const point = p.points[params[0]?.dataIndex ?? 0];
        if (!point) return '';
        const events = (eventsByDate.get(point.date) ?? [])
          .map((e) => `${e.name}: <b>${e.amountBase > 0 ? '+' : ''}${formatMoney(e.amountBase)}</b>`)
          .join('<br>');
        return `${shortDate(point.date)}<br>Saldo: <b>${formatMoney(point.balance)}</b>${events ? '<br>' + events : ''}`;
      },
    },
    grid: { left: 8, right: 16, top: 24, bottom: 8, containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: p.points.map((pt) => shortDate(pt.date)),
      axisTick: { show: false },
      axisLine: { lineStyle: { color: gridLine } },
      axisLabel: { interval: Math.max(0, Math.floor(p.points.length / 6) - 1) },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: gridLine } },
      axisLabel: { formatter: (v: number) => formatMoney(v, 'BRL', true) },
    },
    series: [
      {
        type: 'line',
        name: $localize`:@@proj.series:Saldo esperado`,
        step: 'end',
        showSymbol: false,
        lineStyle: { width: 2 },
        areaStyle: { opacity: 0.08 },
        data: p.points.map((pt) => pt.balance),
        markLine: {
          silent: true,
          symbol: 'none',
          lineStyle: { color: negative, type: 'dashed', width: 1 },
          label: { show: false },
          data: [{ yAxis: 0 }],
        },
        markPoint: {
          symbol: 'circle',
          symbolSize: 8,
          itemStyle: { color: p.lowest.balance < 0 ? negative : colors[0] },
          label: {
            show: true,
            position: 'bottom',
            color: dark ? '#e3e2e6' : '#1b1b1f',
            formatter: () => `${formatMoney(p.lowest.balance, 'BRL', true)} · ${shortDate(p.lowest.date)}`,
          },
          data: [{ coord: [p.points.findIndex((pt) => pt.date === p.lowest.date), p.lowest.balance] }],
        },
      },
    ],
  };
}
