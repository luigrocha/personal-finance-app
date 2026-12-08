import { PercentPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Segmented, SegmentOption } from '../../shared/components/segmented/segmented';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { AssetsApi } from '../../core/api/assets.api';
import { DashboardApi } from '../../core/api/dashboard.api';
import { ScheduledPaymentsApi } from '../../core/api/scheduled-payments.api';
import { TransactionsApi } from '../../core/api/transactions.api';
import { Asset, DashboardOverview, MonthSummary } from '../../core/models';
import { ThemeService } from '../../core/services/theme.service';
import { AssetsTable } from '../../shared/components/assets-table/assets-table';
import { Chart } from '../../shared/components/chart/chart';
import { KpiCard } from '../../shared/components/kpi-card/kpi-card';
import { MonthPicker } from '../../shared/components/month-picker/month-picker';
import { ProgressBar } from '../../shared/components/progress-bar/progress-bar';
import { CategoryLabelPipe } from '../../shared/pipes/category-label.pipe';
import { DualMoneyPipe } from '../../shared/pipes/dual-money.pipe';
import { ConvertPipe } from '../../shared/pipes/convert.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { currentYearMonth } from '../../shared/utils/format';
import { paidThisMonthCount } from '../../shared/utils/payment-status';
import { buildCategoryOptions, buildTrendOptions, monthAxisLabel } from './dashboard-charts';
import { FirstRunCard, OnboardingChecklist } from './onboarding-checklist';
import { readOnboardingFlag } from './onboarding-flag';
import { ProjectionChart } from './projection-chart';
import { projectionSentence, shortDate, upcomingEvents } from './projection-view';
import {
  OVERVIEW_MONTH_OPTIONS,
  buildOverviewKpis,
  cutBackSentence,
  flowGroups,
  flowTotal,
  leadSentence,
  leadTone,
} from './overview-view';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { PrerenderState } from '../../core/services/prerender-state';
import { AuthService } from '../../core/auth/auth.service';
import { SpaceService, inSpace } from '../../core/services/space.service';

export type DashboardMode = 'normal' | 'month';

@Component({
  selector: 'app-dashboard-page',
  imports: [
    PercentPipe,
    RouterLink,
    MatButtonModule,
    Segmented,
    ProjectionChart,
    OnboardingChecklist,
    FirstRunCard,
    MatIconModule,
    MatProgressSpinnerModule,
    AssetsTable,
    Chart,
    KpiCard,
    MonthPicker,
    ProgressBar,
    MoneyPipe,
    DualMoneyPipe,
    ConvertPipe,
    CategoryLabelPipe,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard-page.html',
  styleUrl: './dashboard-page.scss',
})
export class DashboardPage {
  private readonly api = inject(DashboardApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly assetsApi = inject(AssetsApi);
  private readonly permissions = inject(PermissionsService);
  /** Net worth and asset values need ASSETS VIEW (ADR 0011): without it the section is hidden and not requested. */
  readonly canSeeAssets = computed(() => this.permissions.canView('ASSETS'));
  private readonly theme = inject(ThemeService);
  private readonly paymentsApi = inject(ScheduledPaymentsApi);
  private readonly transactionsApi = inject(TransactionsApi);

  protected readonly monthChoices: readonly SegmentOption<number>[] = OVERVIEW_MONTH_OPTIONS.map((n) => ({
    value: n,
    label: String(n),
  }));

  /** "Mes normal" (averages, default) or "Mes específico" (one calendar month). */
  readonly mode = signal<DashboardMode>('normal');
  /** Number of billing months averaged in "normal" mode. */
  readonly months = signal<number>(4);
  protected readonly modeOptions = computed<readonly SegmentOption<DashboardMode>[]>(() => [
    {
      value: 'normal',
      label: $localize`:@@dashboard.modeNormal:Mes normal`,
      testId: 'mode-normal',
    },
    { value: 'month', label: $localize`:@@dashboard.modeMonth:Mes específico`, testId: 'mode-month' },
  ]);
  readonly month = signal(currentYearMonth());

  /** In normal mode the budgets card always shows the current month. */
  readonly summaryMonth = computed(() => (this.mode() === 'normal' ? currentYearMonth() : this.month()));

  readonly summary = rxResource({
    params: () => inSpace(this.activeSpace.activeId(), this.summaryMonth()),
    stream: ({ params }) => this.api.month(params.value),
  });

  readonly overview = rxResource({
    params: () => inSpace(this.activeSpace.activeId(), this.mode() === 'normal' ? this.months() : undefined),
    stream: ({ params }) => this.api.overview(params.value),
  });

  readonly assets = rxResource({
    params: () => inSpace(this.activeSpace.activeId(), this.mode() === 'normal' && this.canSeeAssets() ? true : undefined),
    stream: () => this.assetsApi.list(),
  });

  /** Scheduled payments with their `paidThisMonth` status (v1.2). */
  readonly scheduled = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.paymentsApi.list() });

  /** "Pagos de este mes: X de Y pagados"; null until loaded or when there are no outgoing payments. */
  readonly paidCount = computed(() => {
    if (!this.scheduled.hasValue()) return null;
    const count = paidThisMonthCount(this.scheduled.value());
    return count.total ? count : null;
  });

  /** Expected liquid balance for the next 90 days (v1.3). */
  readonly projection = rxResource({
    params: () => inSpace(this.activeSpace.activeId(), this.mode() === 'normal' ? 90 : undefined),
    stream: ({ params }) => this.api.projection(params.value),
  });
  readonly proj = computed(() => (this.mode() === 'normal' && this.projection.hasValue() ? this.projection.value() : undefined));
  readonly projectionText = computed(() => {
    const p = this.proj();
    return p ? projectionSentence(p) : '';
  });
  readonly projectionEvents = computed(() => {
    const p = this.proj();
    return p ? upcomingEvents(p) : [];
  });
  protected readonly shortDate = shortDate;

  /** Transactions waiting in the "Por revisar" inbox (v1.4); 0 hides the link. */
  readonly reviewCount = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.transactionsApi.reviewCount() });
  readonly toReview = computed(() => (this.reviewCount.hasValue() ? this.reviewCount.value().pending : 0));

  readonly trend = rxResource({
    params: () => this.activeSpace.activeId(),
    stream: () => this.api.trend(12),
    defaultValue: [],
  });

  /** Safe accessor: `resource.value()` throws while in error state. */
  readonly data = computed<MonthSummary | undefined>(() => (this.summary.hasValue() ? this.summary.value() : undefined));

  readonly ov = computed<DashboardOverview | undefined>(() =>
    this.mode() === 'normal' && this.overview.hasValue() ? this.overview.value() : undefined,
  );
  /**
   * In "Mes normal" the month cards wait for the overview: they sit below it, so showing them first would push
   * them down when the overview arrives (layout shift). An overview error must not hide them.
   */
  readonly summaryReady = computed(() => this.mode() === 'month' || !!this.ov() || !!this.overview.error());
  readonly assetList = computed<Asset[]>(() => (this.assets.hasValue() ? this.assets.value() : []));

  /** ONLINE_SHOPPING cap, taken from the budgets of the current month. */
  readonly onlineCap = computed(() => this.onlineShopping()?.limit ?? null);

  readonly overviewKpis = computed(() => {
    const o = this.ov();
    return o ? buildOverviewKpis(o, this.onlineCap()) : [];
  });
  readonly lead = computed(() => {
    const o = this.ov();
    return o ? leadSentence(o) : '';
  });
  readonly leadTone = computed(() => {
    const o = this.ov();
    return o ? leadTone(o) : 'positive';
  });
  readonly leadIcon = computed(() => ({ negative: 'trending_down', short: 'trending_flat', positive: 'trending_up' })[this.leadTone()]);
  readonly cutBackText = computed(() => {
    const o = this.ov();
    return o ? cutBackSentence(o) : '';
  });
  readonly flow = computed(() => {
    const o = this.ov();
    return o ? flowGroups(o) : [];
  });
  readonly flowNet = computed(() => flowTotal(this.flow()));
  readonly cutBackTotals = computed(() => {
    const items = this.ov()?.cutBack.items ?? [];
    return {
      avgSpent: items.reduce((s, i) => s + i.avgSpent, 0),
      limit: items.reduce((s, i) => s + i.limit, 0),
    };
  });

  setMonths(value: number): void {
    this.months.set(Number(value));
  }

  readonly onlineShopping = computed(() => this.data()?.budgets.find((b) => b.category === 'ONLINE_SHOPPING'));

  /** Budgets sorted by how far ahead of pace they are (worst first). */
  readonly budgetRows = computed(() =>
    [...(this.data()?.budgets ?? [])].sort((a, b) => b.pctUsed - b.expectedPct - (a.pctUsed - a.expectedPct)),
  );

  readonly isCurrentMonth = computed(() => this.summaryMonth() === currentYearMonth());

  protected readonly periodLabel = monthAxisLabel;

  private readonly dark = computed(() => {
    this.theme.mode();
    return this.theme.isDark();
  });

  readonly trendOptions = computed(() =>
    buildTrendOptions(this.trend.hasValue() ? this.trend.value() : [], this.dark()),
  );

  readonly categoryOptions = computed(() => buildCategoryOptions(this.data()?.byCategory ?? [], this.dark()));

  /** Can start an import (the first-run card links to it). */
  readonly canImport = computed(() => this.permissions.canEdit('IMPORT'));

  /** No card history in 12 months (trend loaded and all zero). */
  private readonly noHistory = computed(() => this.trend.hasValue() && !this.trend.isLoading() && this.trend.value().every((p) => p.total === 0));

  /**
   * Fresh space: no card history, nothing scheduled and nothing spent this month. Resumen then shows the guide and
   * what will appear here instead of a page of zeros. False until the data is known (and always for a set-up space,
   * so the prerendered demo is unchanged).
   */
  readonly firstRun = computed(() => {
    const month = this.data();
    return (
      this.noHistory() &&
      this.scheduled.hasValue() &&
      this.scheduled.value().length === 0 &&
      !!month &&
      month.byCategory.length === 0 &&
      month.expenses === 0
    );
  });

  /** Some setup step is visibly missing (history, budgets or scheduled payments). */
  private readonly setupPending = computed(() => {
    const month = this.data();
    if (!this.scheduled.hasValue() || !month || !this.trend.hasValue()) return false;
    return this.noHistory() || this.scheduled.value().length === 0 || month.budgets.length === 0;
  });

  /** Hidden by the member in this page (it also remembers it per user and space). */
  readonly guideHidden = signal(false);
  private readonly auth = inject(AuthService);
  /** The first-run guide: for members who can set something up, while the space is unfinished (or to say it is done). */
  readonly showGuide = computed(() => {
    if (this.guideHidden()) return false;
    const flag = readOnboardingFlag(this.auth.user()?.id, this.activeSpace.activeId());
    if (flag === 'dismissed') return false;
    const canSetUp = (['ACCOUNTS', 'IMPORT', 'BUDGETS', 'PAYMENTS'] as const).some((s) => this.permissions.canEdit(s));
    return canSetUp && (this.setupPending() || flag === 'started');
  });

  readonly categoryChartHeight = computed(() => Math.max(160, (this.data()?.byCategory.length ?? 0) * 32 + 16));

  constructor() {
    // Prerendered demo built on another day: reload in place (values kept while loading, so nothing moves).
    const prerender = inject(PrerenderState);
    effect(() => {
      if (prerender.refresh()) untracked(() => this.reloadAll());
    });
  }

  private reloadAll(): void {
    for (const r of [this.summary, this.overview, this.assets, this.scheduled, this.projection, this.reviewCount, this.trend]) {
      r.reload();
    }
  }
}
