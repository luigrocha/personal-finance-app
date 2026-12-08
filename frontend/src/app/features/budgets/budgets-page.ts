import { PercentPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormControl, FormRecord, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { finalize, forkJoin } from 'rxjs';
import { BudgetsApi } from '../../core/api/budgets.api';
import { DashboardApi } from '../../core/api/dashboard.api';
import { Budget, CATEGORIES, Category } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { ProgressBar } from '../../shared/components/progress-bar/progress-bar';
import { CategoryLabelPipe } from '../../shared/pipes/category-label.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { currentYearMonth } from '../../shared/utils/format';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService } from '../../core/services/space.service';

export interface BudgetRow {
  category: Category;
  limit: number | null;
  spent: number;
}

@Component({
  selector: 'app-budgets-page',
  imports: [
    PercentPipe,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    ProgressBar,
    CategoryLabelPipe,
    MoneyPipe,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './budgets-page.html',
  styleUrl: './budgets-page.scss',
})
export class BudgetsPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly budgetsApi = inject(BudgetsApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly dashboardApi = inject(DashboardApi);
  private readonly notifications = inject(NotificationService);

  readonly budgets = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.budgetsApi.list(), defaultValue: [] as Budget[] });
  readonly month = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.dashboardApi.month(currentYearMonth()) });

  /** One numeric control per category, keyed by the enum value. */
  readonly form = new FormRecord<FormControl<number | null>>(
    Object.fromEntries(
      CATEGORIES.map((c) => [c, new FormControl<number | null>(null, [Validators.min(0), Validators.max(1_000_000)])]),
    ),
  );

  readonly saving = signal(false);
  /** Bumped after form changes so computed signals re-read form state. */
  private readonly formVersion = signal(0);

  readonly expectedPct = computed(() => (this.month.hasValue() ? (this.month.value()?.budgets[0]?.expectedPct ?? null) : null));

  /** No cap set yet (loaded): a short tip on where to start. */
  readonly firstUse = computed(() => !this.budgets.isLoading() && this.budgets.hasValue() && this.budgets.value().length === 0);

  readonly rows = computed<BudgetRow[]>(() => {
    const limits = new Map(this.budgets.value().map((b) => [b.category, b.monthlyLimit]));
    const spent = new Map((this.month.hasValue() ? (this.month.value()?.byCategory ?? []) : []).map((c) => [c.category, c.amount]));
    return CATEGORIES.map((category) => ({
      category,
      limit: limits.get(category) ?? null,
      spent: spent.get(category) ?? 0,
    })).sort((a, b) => Number(b.limit !== null) - Number(a.limit !== null) || b.spent - a.spent);
  });

  /** Categories with no cap and no spending this month fold away until asked for. */
  readonly showAll = signal(false);
  isIdle(row: BudgetRow): boolean {
    return row.limit === null && row.spent === 0 && !this.control(row.category).dirty;
  }
  readonly idleCount = computed(() => this.rows().filter((r) => r.limit === null && r.spent === 0).length);

  readonly totalLimit = computed(() => this.rows().reduce((s, r) => s + (r.limit ?? 0), 0));
  readonly totalSpentBudgeted = computed(() => this.rows().reduce((s, r) => s + (r.limit !== null ? r.spent : 0), 0));
  readonly dirtyCount = computed(() => {
    this.formVersion();
    return this.dirtyCategories().length;
  });

  constructor() {
    // Seed the form whenever the server list (re)loads.
    effect(() => {
      const budgets = this.budgets.value();
      const values: Record<string, number | null> = Object.fromEntries(CATEGORIES.map((c) => [c, null]));
      for (const b of budgets) values[b.category] = b.monthlyLimit;
      this.form.reset(values);
      this.formVersion.update((v) => v + 1);
    });
    this.form.valueChanges.subscribe(() => this.formVersion.update((v) => v + 1));
    // Read-only for members without BUDGETS = EDIT (the backend answers 403 anyway).
    effect(() => {
      const editable = this.permissions.canEdit('BUDGETS');
      untracked(() => (editable ? this.form.enable({ emitEvent: false }) : this.form.disable({ emitEvent: false })));
    });
  }

  control(category: Category): FormControl<number | null> {
    return this.form.controls[category];
  }

  save(): void {
    const dirty = this.dirtyCategories();
    if (!dirty.length || this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    forkJoin(dirty.map((c) => this.budgetsApi.upsert(c, this.control(c).value ?? 0)))
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (saved) => {
          this.notifications.success($localize`:@@budgets.saved:${saved.length}:count: presupuesto(s) guardado(s)`);
          this.budgets.reload();
          this.month.reload();
        },
        error: () => undefined,
      });
  }

  discard(): void {
    this.budgets.reload();
  }

  private dirtyCategories(): Category[] {
    return CATEGORIES.filter((c) => this.control(c).dirty && this.control(c).value !== null);
  }
}
