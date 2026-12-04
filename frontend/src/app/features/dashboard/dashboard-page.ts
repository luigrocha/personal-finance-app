import { PercentPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { DashboardApi } from '../../core/api/dashboard.api';
import { MonthSummary } from '../../core/models';
import { ThemeService } from '../../core/services/theme.service';
import { Chart } from '../../shared/components/chart/chart';
import { KpiCard } from '../../shared/components/kpi-card/kpi-card';
import { MonthPicker } from '../../shared/components/month-picker/month-picker';
import { ProgressBar } from '../../shared/components/progress-bar/progress-bar';
import { CategoryLabelPipe } from '../../shared/pipes/category-label.pipe';
import { DualMoneyPipe } from '../../shared/pipes/dual-money.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { currentYearMonth } from '../../shared/utils/format';
import { buildCategoryOptions, buildTrendOptions } from './dashboard-charts';

@Component({
  selector: 'app-dashboard-page',
  imports: [
    PercentPipe,
    RouterLink,
    MatButtonModule,
    MatIconModule,
    MatProgressSpinnerModule,
    Chart,
    KpiCard,
    MonthPicker,
    ProgressBar,
    MoneyPipe,
    DualMoneyPipe,
    CategoryLabelPipe,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard-page.html',
  styleUrl: './dashboard-page.scss',
})
export class DashboardPage {
  private readonly api = inject(DashboardApi);
  private readonly theme = inject(ThemeService);

  readonly month = signal(currentYearMonth());

  readonly summary = rxResource({
    params: () => this.month(),
    stream: ({ params }) => this.api.month(params),
  });

  readonly trend = rxResource({
    stream: () => this.api.trend(12),
    defaultValue: [],
  });

  /** Safe accessor: `resource.value()` throws while in error state. */
  readonly data = computed<MonthSummary | undefined>(() => (this.summary.hasValue() ? this.summary.value() : undefined));

  readonly onlineShopping = computed(() => this.data()?.budgets.find((b) => b.category === 'ONLINE_SHOPPING'));

  /** Budgets sorted by how far ahead of pace they are (worst first). */
  readonly budgetRows = computed(() =>
    [...(this.data()?.budgets ?? [])].sort((a, b) => b.pctUsed - b.expectedPct - (a.pctUsed - a.expectedPct)),
  );

  readonly isCurrentMonth = computed(() => this.month() === currentYearMonth());

  private readonly dark = computed(() => {
    this.theme.mode();
    return this.theme.isDark();
  });

  readonly trendOptions = computed(() =>
    buildTrendOptions(this.trend.hasValue() ? this.trend.value() : [], this.dark()),
  );

  readonly categoryOptions = computed(() => buildCategoryOptions(this.data()?.byCategory ?? [], this.dark()));

  readonly categoryChartHeight = computed(() => Math.max(160, (this.data()?.byCategory.length ?? 0) * 32 + 16));
}
