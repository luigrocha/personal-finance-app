import type { EChartsCoreOption } from 'echarts/core';
import { CATEGORY_LABELS, CategoryAmount, TrendPoint } from '../../core/models';
import { seriesColors } from '../../shared/utils/chart-palette';
import { formatMoney } from '../../shared/utils/format';

const monthShort = new Intl.DateTimeFormat('es', { month: 'short', year: '2-digit' });

export function monthAxisLabel(month: string): string {
  const [y, m] = month.split('-').map(Number);
  return monthShort.format(new Date(y, m - 1, 1)).replace('.', '');
}

interface TooltipParam {
  axisValueLabel: string;
  marker: string;
  seriesName: string;
  value: number;
}

/** Stacked monthly card spending: previous installments / new installments / upfront. */
export function buildTrendOptions(points: TrendPoint[], dark: boolean): EChartsCoreOption {
  const colors = seriesColors(dark);
  const gridLine = dark ? '#3a3a3f' : '#e4e4e7';
  const surface = dark ? '#1b1b1f' : '#ffffff';
  const series = [
    { name: $localize`:@@trend.previous:Cuotas de compras anteriores`, key: 'installmentsPrevious' as const },
    { name: $localize`:@@trend.new:1.ª cuota de compras nuevas`, key: 'installmentsNew' as const },
    { name: $localize`:@@trend.upfront:Al contado`, key: 'upfront' as const },
  ];
  return {
    color: [...colors],
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params: TooltipParam[]) => {
        const total = params.reduce((s, p) => s + (p.value ?? 0), 0);
        const rows = params.map((p) => `${p.marker}${p.seriesName}: <b>${formatMoney(p.value)}</b>`).join('<br>');
        return `${params[0]?.axisValueLabel}<br>${rows}<br>Total: <b>${formatMoney(total)}</b>`;
      },
    },
    legend: { bottom: 0, icon: 'roundRect', itemWidth: 12, itemHeight: 12 },
    grid: { left: 8, right: 8, top: 16, bottom: 40, containLabel: true },
    xAxis: {
      type: 'category',
      data: points.map((p) => monthAxisLabel(p.month)),
      axisTick: { show: false },
      axisLine: { lineStyle: { color: gridLine } },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: gridLine } },
      axisLabel: { formatter: (v: number) => formatMoney(v, 'BRL', true) },
    },
    series: series.map((s, i) => ({
      name: s.name,
      type: 'bar',
      stack: 'total',
      barMaxWidth: 28,
      // 2px surface gap between stacked segments; round only the top end.
      itemStyle: { borderColor: surface, borderWidth: 1, borderRadius: i === series.length - 1 ? [4, 4, 0, 0] : 0 },
      emphasis: { focus: 'series' },
      data: points.map((p) => p[s.key]),
    })),
  };
}

/** Ranked horizontal bars of spending per category (single series, single hue). */
export function buildCategoryOptions(items: CategoryAmount[], dark: boolean): EChartsCoreOption {
  const sorted = [...items].sort((a, b) => a.amount - b.amount); // ECharts draws bottom-up
  const gridLine = dark ? '#3a3a3f' : '#e4e4e7';
  return {
    color: [seriesColors(dark)[0]],
    tooltip: {
      trigger: 'item',
      formatter: (p: { name: string; value: number }) => `${p.name}: <b>${formatMoney(p.value)}</b>`,
    },
    grid: { left: 8, right: 72, top: 8, bottom: 8, containLabel: true },
    xAxis: { type: 'value', show: false, splitLine: { lineStyle: { color: gridLine } } },
    yAxis: {
      type: 'category',
      data: sorted.map((i) => CATEGORY_LABELS[i.category] ?? i.category),
      axisTick: { show: false },
      axisLine: { show: false },
    },
    series: [
      {
        type: 'bar',
        name: $localize`:@@chart.spent:Gastado`,
        barMaxWidth: 18,
        itemStyle: { borderRadius: [0, 4, 4, 0] },
        label: { show: true, position: 'right', color: dark ? '#e3e2e6' : '#1b1b1f', textBorderWidth: 0, formatter: (p: { value: number }) => formatMoney(p.value, 'BRL', true) },
        data: sorted.map((i) => i.amount),
      },
    ],
  };
}
