import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import type { EChartsCoreOption } from 'echarts/core';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import { ThemeService } from '../../../core/services/theme.service';

/**
 * Thin wrapper around ngx-echarts that applies app-wide styling (transparent
 * background, theme-aware text colours) so feature components only describe data.
 */
@Component({
  selector: 'app-chart',
  imports: [NgxEchartsDirective],
  // Here, not in app.config: charts only render in lazy @defer blocks, so ngx-echarts stays out of the initial bundle.
  providers: [provideEchartsCore({ echarts: () => import('../../../core/config/echarts').then((m) => m.default) })],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<div echarts class="chart" [options]="styledOptions()" [style.height.px]="height()"></div>`,
  styles: `:host { display: block; } .chart { width: 100%; }`,
})
export class Chart {
  private readonly theme = inject(ThemeService);

  readonly options = input.required<EChartsCoreOption>();
  readonly height = input(280);

  protected readonly styledOptions = computed<EChartsCoreOption>(() => {
    this.theme.mode(); // re-style when the theme changes
    const dark = this.theme.isDark();
    const text = dark ? '#e3e2e6' : '#1b1b1f';
    const muted = dark ? '#c4c6cf' : '#44474e';
    const options = this.options() as Record<string, unknown>;
    const axis = (value: unknown) =>
      value && typeof value === 'object' ? { ...value, axisLabel: { color: muted, ...(value as { axisLabel?: object }).axisLabel } } : value;
    return {
      backgroundColor: 'transparent',
      textStyle: { color: text, fontFamily: 'Roboto, sans-serif' },
      ...options,
      ...(options['legend'] ? { legend: { textStyle: { color: text }, ...(options['legend'] as object) } } : {}),
      xAxis: axis(options['xAxis']),
      yAxis: axis(options['yAxis']),
    };
  });
}
