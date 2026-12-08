import { BreakpointObserver } from '@angular/cdk/layout';
import { DatePipe, NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectChange, MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { debounceTime, map } from 'rxjs';
import { AccountsApi } from '../../core/api/accounts.api';
import { TransactionsApi } from '../../core/api/transactions.api';
import {
  Account,
  CATEGORIES,
  Category,
  TRANSACTION_KIND_LABELS,
  Transaction,
  TransactionFilter,
} from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { CategoryLabelPipe } from '../../shared/pipes/category-label.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { RouterLink } from '@angular/router';
import { toIsoDate } from '../../shared/utils/format';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService, inSpace } from '../../core/services/space.service';

const CREDIT_KINDS = new Set(['PAYMENT', 'REFUND']);

@Component({
  selector: 'app-transactions-page',
  imports: [
    DatePipe,
    NgTemplateOutlet,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatSelectModule,
    MatTableModule,
    MatTooltipModule,
    CategoryLabelPipe,
    MoneyPipe,
    EmptyState,
    RouterLink,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './transactions-page.html',
  styleUrl: './transactions-page.scss',
})
export class TransactionsPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly api = inject(TransactionsApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly accountsApi = inject(AccountsApi);
  private readonly notifications = inject(NotificationService);

  protected readonly categories = CATEGORIES;

  readonly filters = new FormGroup({
    from: new FormControl<string | null>(toIsoDate(new Date(new Date().getFullYear(), new Date().getMonth(), 1))),
    to: new FormControl<string | null>(null),
    accountId: new FormControl<number | null>(null),
    category: new FormControl<Category | null>(null),
  });

  private readonly filter = toSignal(this.filters.valueChanges.pipe(debounceTime(250)), {
    initialValue: this.filters.getRawValue(),
  });

  /** Phones: the filters fold behind a "Filtros" button so the list is on the first screen (design critique N15). */
  readonly filtersOpen = signal(false);
  /** Filters in use besides the default "this month" start, shown on the phone button. */
  readonly activeFilterCount = computed(() => {
    const f = this.filter();
    return [f.to, f.accountId, f.category].filter((v) => v !== null && v !== undefined).length;
  });

  /** No account yet (a newcomer): only the empty state, without filters or column headers (critique Q8). */
  readonly firstUse = computed(() => this.accounts.hasValue() && !this.accounts.isLoading() && !this.accounts.value().length);

  readonly accounts = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.accountsApi.list(), defaultValue: [] as Account[] });
  readonly transactionsResource = rxResource({
    params: () => inSpace(this.activeSpace.activeId(), this.filter() as TransactionFilter),
    stream: ({ params }) => this.api.list(params.value),
  });

  /** Local, editable copy of the server list (reset on every reload). */
  readonly rows = linkedSignal<Transaction[]>(() =>
    this.transactionsResource.hasValue() ? this.transactionsResource.value() : [],
  );

  readonly totals = computed(() => {
    let debit = 0;
    let credit = 0;
    for (const t of this.rows()) {
      if (CREDIT_KINDS.has(t.kind)) credit += t.amount;
      else debit += t.amount;
    }
    return { debit, credit, count: this.rows().length };
  });

  readonly accountName = computed(() => {
    const names = new Map(this.accounts.value().map((a) => [a.id, a.name]));
    return (id: number) => names.get(id) ?? '';
  });

  protected readonly compact = toSignal(
    inject(BreakpointObserver)
      .observe('(max-width: 719.98px)')
      .pipe(map((s) => s.matches)),
    { initialValue: false },
  );

  readonly columns = computed(() =>
    this.compact() ? ['description', 'amount'] : ['date', 'description', 'account', 'category', 'amount'],
  );

  kindLabel(t: Transaction): string {
    return TRANSACTION_KIND_LABELS[t.kind] ?? t.kind;
  }

  isCredit(t: Transaction): boolean {
    return CREDIT_KINDS.has(t.kind);
  }

  clearFilters(): void {
    this.filters.reset({ from: null, to: null, accountId: null, category: null });
  }

  changeCategory(tx: Transaction, event: MatSelectChange<Category>): void {
    const previous = tx.category;
    const category = event.value;
    // Optimistic update, rolled back on error.
    this.patchRow(tx.id, { category });
    this.api.updateCategory(tx.id, category).subscribe({
      next: (updated) => {
        this.patchRow(tx.id, updated);
        this.notifications.success($localize`:@@transactions.updated:Categoría actualizada`);
      },
      error: () => this.patchRow(tx.id, { category: previous }),
    });
  }

  private patchRow(id: number, patch: Partial<Transaction>): void {
    this.rows.update((rows) => rows.map((r) => (r.id === id ? { ...r, ...patch } : r)));
  }
}
