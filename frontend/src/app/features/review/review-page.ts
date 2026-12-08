import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { TransactionsApi } from '../../core/api/transactions.api';
import { CATEGORIES, Category, Transaction } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { CategoryLabelPipe } from '../../shared/pipes/category-label.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService } from '../../core/services/space.service';

/** Imported purchases wait here until confirmed; a corrected category can become a rule. */
@Component({
  selector: 'app-review-page',
  imports: [FormsModule, RouterLink, MatButtonModule, MatCheckboxModule, MatIconModule, EmptyState, MatSelectModule, CategoryLabelPipe, MoneyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="page-header">
      <h1 i18n="@@review.title">Por revisar</h1>
    </header>
    @if (permissions.canEdit('TRANSACTIONS')) {
      <p class="muted intro" i18n="@@review.intro">
        Lo que importas llega aquí con la categoría que le puso la app. Confírmalo o corrígelo: al corregir puedes guardar una regla para que la próxima vez salga bien.
      </p>
    } @else {
      <!-- A viewer cannot confirm: say so instead of asking him to (critique M13). -->
      <p class="muted intro" data-testid="review-read-only" i18n="@@review.readOnly">
        Lo importado que aún no se revisó, con la categoría que le puso la app. Solo lectura: quien edita Movimientos lo confirma o corrige.
      </p>
    }

    @if (pending.error()) {
      <div class="card">
        <app-empty-state kind="error" icon="cloud_off" title="No se pudieron cargar los movimientos por revisar" i18n-title="@@review.loadError" text="Revisa tu conexión y vuelve a intentarlo." i18n-text="@@common.retryText">
          <button mat-stroked-button type="button" (click)="pending.reload()" i18n="@@common.retry">Reintentar</button>
        </app-empty-state>
      </div>
    } @else if (pending.isLoading() && !list().length) {
      <div class="card skeleton-card" aria-busy="true" aria-label="Cargando" i18n-aria-label="@@common.loadingLabel"><span class="skeleton line"></span><span class="skeleton line short"></span><span class="skeleton line"></span><span class="skeleton line short"></span></div>
    } @else if (!list().length) {
      <div class="card" data-testid="review-empty">
        <app-empty-state icon="task_alt" title="Todo revisado" i18n-title="@@review.emptyTitle" text="Cuando importes un extracto, sus compras llegarán aquí para que confirmes la categoría." i18n-text="@@review.empty">
          @if (permissions.canEdit('IMPORT')) {
            <a mat-stroked-button routerLink="/import" i18n="@@review.goImport">Importar extracto</a>
          }
        </app-empty-state>
      </div>
    } @else {
      @if (permissions.canEdit('TRANSACTIONS')) {
      <section class="card toolbar" aria-label="Acciones en bloque" i18n-aria-label="@@review.bulk">
        <mat-checkbox
          [checked]="allSelected()"
          [indeterminate]="someSelected()"
          (change)="toggleAll($event.checked)"
          data-testid="select-all"
          i18n="@@review.selectAll"
          >{{ selected().size }} de {{ list().length }} seleccionados</mat-checkbox
        >
        <span class="spacer"></span>
        <mat-select class="bulk-category" [(ngModel)]="bulkCategory" placeholder="Cambiar categoría…" i18n-placeholder="@@review.changeTo" aria-label="Categoría para los seleccionados" i18n-aria-label="@@review.bulkCategory" data-testid="bulk-category">
          <mat-option [value]="null" i18n="@@review.keep">Mantener la categoría</mat-option>
          @for (c of categories; track c) {
            <mat-option [value]="c">{{ c | categoryLabel }}</mat-option>
          }
        </mat-select>
        <mat-checkbox [(ngModel)]="learn" [disabled]="!bulkCategory" data-testid="learn" i18n="@@review.learn">Crear regla</mat-checkbox>
        <button mat-flat-button type="button" [disabled]="!selected().size || saving()" (click)="confirmSelected()" data-testid="confirm-selected">
          <mat-icon>done_all</mat-icon>
          <span i18n="@@review.confirm">Confirmar</span>
        </button>
      </section>
      } @else {
        <p class="card muted" data-testid="read-only" i18n="@@review.readOnly">Puedes ver lo que está por revisar, pero no confirmarlo ni cambiar categorías en este espacio.</p>
      }

      <section class="card list">
        <div class="totals muted" data-testid="review-total" i18n="@@review.total">{{ list().length }} movimientos · {{ total() | money }}</div>
        <ul>
          @for (t of list(); track t.id) {
            <li [attr.data-tx]="t.id">
              @if (permissions.canEdit('TRANSACTIONS')) {
                <mat-checkbox [checked]="selected().has(t.id)" (change)="toggle(t.id, $event.checked)" [aria-label]="'Seleccionar ' + t.description" />
              }
              <div class="what">
                <span class="desc">{{ t.description }}</span>
                <span class="meta muted">{{ t.date.slice(8, 10) }}/{{ t.date.slice(5, 7) }}@if (t.installment) { · cuota {{ t.installment.number }}/{{ t.installment.total }} }</span>
              </div>
              @if (permissions.canEdit('TRANSACTIONS')) {
                <mat-select class="row-category" [value]="t.category" (selectionChange)="recategorize(t, $event.value)" [aria-label]="'Categoría de ' + t.description">
                  @for (c of categories; track c) {
                    <mat-option [value]="c">{{ c | categoryLabel }}</mat-option>
                  }
                </mat-select>
              } @else {
                <span class="row-category">{{ t.category | categoryLabel }}</span>
              }
              <span class="amount">{{ t.amount | money: t.currency }}</span>
              @if (permissions.canEdit('TRANSACTIONS')) {
                <button mat-icon-button type="button" (click)="confirm([t.id])" [attr.aria-label]="'Confirmar ' + t.description" data-testid="confirm-one">
                  <mat-icon>check</mat-icon>
                </button>
              }
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    .intro { margin: 0 0 16px; max-width: 70ch; }
    .loading { display: flex; justify-content: center; padding: 48px 0; }
    .toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin-bottom: 12px; position: sticky; top: 64px; z-index: 2; }
    .spacer { flex: 1; }
    .bulk-category { width: 220px; }
    .totals { font: var(--mat-sys-body-small); margin-bottom: 8px; }
    ul { list-style: none; margin: 0; padding: 0; }
    li {
      display: grid;
      grid-template-columns: auto 1fr minmax(140px, 200px) auto auto;
      align-items: center;
      gap: 8px 12px;
      padding: 8px 0;
      border-bottom: 1px solid var(--mat-sys-outline-variant);
      @media (max-width: 600px) {
        grid-template-columns: auto 1fr auto;
        .row-category { grid-column: 2 / 4; grid-row: 2; }
      }
    }
    .what { display: flex; flex-direction: column; min-width: 0; }
    .desc { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .meta { font: var(--mat-sys-body-small); }
    .amount { font-variant-numeric: tabular-nums; text-align: right; }
  `,
})
export class ReviewPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly api = inject(TransactionsApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly notifications = inject(NotificationService);

  protected readonly categories = CATEGORIES;

  readonly pending = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.api.list({ reviewed: false }), defaultValue: [] as Transaction[] });
  readonly list = computed(() => (this.pending.hasValue() ? this.pending.value() : []));
  /** BRL total of the inbox; refunds subtract. */
  readonly total = computed(() =>
    this.list().reduce((s, t) => s + (t.currency === 'BRL' ? (t.kind === 'REFUND' ? -t.amount : t.amount) : 0), 0),
  );

  readonly selected = signal<ReadonlySet<number>>(new Set());
  readonly allSelected = computed(() => this.list().length > 0 && this.selected().size === this.list().length);
  readonly someSelected = computed(() => this.selected().size > 0 && !this.allSelected());
  readonly saving = signal(false);

  bulkCategory: Category | null = null;
  learn = true;

  toggle(id: number, on: boolean): void {
    const next = new Set(this.selected());
    if (on) next.add(id);
    else next.delete(id);
    this.selected.set(next);
  }

  toggleAll(on: boolean): void {
    this.selected.set(on ? new Set(this.list().map((t) => t.id)) : new Set());
  }

  confirmSelected(): void {
    this.confirm([...this.selected()], this.bulkCategory, this.bulkCategory ? this.learn : false);
  }

  confirm(ids: number[], category: Category | null = null, createRule = false): void {
    if (!ids.length) return;
    this.saving.set(true);
    this.api.review({ ids, category, createRule }).subscribe({
      next: (done) => {
        this.saving.set(false);
        this.removeFromList(done.map((t) => t.id));
        this.bulkCategory = null;
        const n = done.length;
        this.notifications.success(
          createRule
            ? $localize`:@@review.doneRule:${n}:n: confirmados y regla guardada`
            : $localize`:@@review.done:${n}:n: confirmados`,
        );
      },
      error: () => this.saving.set(false),
    });
  }

  /** Changing one row's category confirms it and learns a rule for that description. */
  recategorize(t: Transaction, category: Category): void {
    this.confirm([t.id], category, true);
  }

  private removeFromList(ids: number[]): void {
    const gone = new Set(ids);
    this.pending.set(this.list().filter((t) => !gone.has(t.id)));
    const next = new Set([...this.selected()].filter((id) => !gone.has(id)));
    this.selected.set(next);
  }
}
