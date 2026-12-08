import { DecimalPipe, PercentPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { RouterLink } from '@angular/router';
import { RecurringApi } from '../../core/api/recurring.api';
import { DecisionKind, RecurringCharge, RecurringReport } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { DowngradeDialog } from './downgrade-dialog';
import { filter } from 'rxjs';
import { CategoryLabelPipe } from '../../shared/pipes/category-label.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { formatMoney } from '../../shared/utils/format';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService } from '../../core/services/space.service';

/** Sentence at the top: total per month and per year, and how many went up. */
export function recurringLead(monthly: number, annual: number, active: number, increases: number, fxUsd: number): string {
  const m = formatMoney(monthly);
  const usd = formatMoney(monthly / fxUsd, 'USD');
  const y = formatMoney(annual);
  const base =
    active === 1
      ? $localize`:@@rec.leadOne:Pagas ${m}:monthly: al mes (≈ ${usd}:usd:) en 1 cobro que se repite: ${y}:annual: al año.`
      : $localize`:@@rec.lead:Pagas ${m}:monthly: al mes (≈ ${usd}:usd:) en ${active}:count: cobros que se repiten: ${y}:annual: al año.`;
  if (increases <= 0) return base;
  const up = increases === 1 ? $localize`:@@rec.leadUpOne:1 subió de precio este mes.` : $localize`:@@rec.leadUp:${increases}:n: subieron de precio este mes.`;
  return `${base} ${up}`;
}

/** "Con tus decisiones pagarías R$ 695/mes: ahorras R$ 266 (R$ 3.192 al año). Quedas dentro del tope de R$ 700." */
export function planSentence(r: RecurringReport): string | null {
  if (!r.charges.some((c) => c.decision)) return null;
  const planned = formatMoney(r.plannedMonthly);
  const save = formatMoney(r.plannedSavings);
  const year = formatMoney(r.plannedSavings * 12);
  let text = $localize`:@@rec.plan:Con tus decisiones pagarías ${planned}:planned: al mes: ahorras ${save}:save: (${year}:year: al año).`;
  if (r.budgetLimit != null) {
    const limit = formatMoney(r.budgetLimit);
    const over = r.plannedMonthly - r.budgetLimit;
    text +=
      over > 0.005
        ? ' ' + $localize`:@@rec.planOver:Todavía te pasas del tope de ${limit}:limit: por ${formatMoney(over)}:over:.`
        : ' ' + $localize`:@@rec.planOk:Quedas dentro del tope de ${limit}:limit:.`;
  }
  return text;
}

@Component({
  selector: 'app-recurring-page',
  imports: [DecimalPipe, PercentPipe, MatButtonModule, MatIconModule, MatMenuModule, EmptyState, RouterLink, CategoryLabelPipe, MoneyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="page-header">
      <h1 i18n="@@rec.title">Cobros recurrentes</h1>
    </header>

    @if (report.error()) {
<div class="card">
        <app-empty-state kind="error" icon="cloud_off" title="No se pudieron calcular los cobros recurrentes" i18n-title="@@rec.loadError" text="Revisa tu conexión y vuelve a intentarlo." i18n-text="@@common.retryText">
          <button mat-stroked-button type="button" (click)="report.reload()" i18n="@@common.retry">Reintentar</button>
        </app-empty-state>
      </div>
    } @else if (report.isLoading() && !report.hasValue()) {
<div class="card skeleton-card" aria-busy="true" aria-label="Cargando" i18n-aria-label="@@common.loadingLabel"><span class="skeleton line short"></span><span class="skeleton line big"></span><span class="skeleton line"></span><span class="skeleton line short"></span></div>
    } @else if (report.hasValue()) {
      @let r = report.value();
      @if (!r.charges.length) {
        <div class="card" data-testid="rec-first-use">
          <app-empty-state icon="autorenew" title="Aún no hay cobros que se repitan" i18n-title="@@rec.emptyTitle" text="Las suscripciones y membresías se detectan solas cuando un cobro parecido aparece en 3 extractos o más." i18n-text="@@rec.empty">
            @if (canImport()) {
              <a mat-stroked-button routerLink="/import" i18n="@@rec.emptyAction">Importar extractos</a>
            }
          </app-empty-state>
        </div>
      } @else {
        <p class="card lead" data-testid="rec-lead">{{ lead() }}</p>
        @if (plan(); as p) {
          <p class="card plan" data-testid="rec-plan" [class.over]="overBudget()">
            <mat-icon aria-hidden="true">{{ overBudget() ? 'warning' : 'savings' }}</mat-icon>
            <span>{{ p }}</span>
          </p>
        } @else {
          <p class="muted hint-line" i18n="@@rec.decideHint">Marca qué hacer con cada cobro (mantener, cancelar o bajar de plan) y te digo cuánto ahorras.</p>
        }
        <section class="card">
          <ul class="list">
            @for (c of r.charges; track c.key + c.currency) {
              <li [attr.data-rec]="c.key" [class.missing]="c.missing">
                <div class="what">
                  <span class="name">{{ c.name }}</span>
                  <span class="muted small">
                    {{ c.category | categoryLabel }} ·
                    <ng-container i18n="@@rec.months">{{ c.months }} meses</ng-container> ·
                    <ng-container i18n="@@rec.yearly">{{ c.annualBase | money }} al año</ng-container>
                  </span>
                </div>
                <div class="badges">
                  @if (c.hint === 'CANCEL_PENDING') {
                    <span class="badge up" data-testid="badge-cancel-pending" i18n="@@rec.cancelPending">Marcaste cancelar, pero se volvió a cobrar</span>
                  } @else if (c.missing && c.decision?.decision === 'CANCEL') {
                    <span class="badge down" data-testid="badge-cancelled" i18n="@@rec.cancelled">✓ Cancelada</span>
                  } @else if (c.missing) {
                    <span class="badge quiet" data-testid="badge-missing" i18n="@@rec.missing">No apareció este mes</span>
                  } @else if (c.priceChange !== null && c.priceChange > 0) {
                    <span class="badge up" data-testid="badge-up">
                      <ng-container i18n="@@rec.up">Subió {{ c.priceChange | percent: '1.0-1' }}</ng-container>
                      ({{ c.previousAmount | money: c.currency }} → {{ c.amount | money: c.currency }})
                    </span>
                  } @else if (c.priceChange !== null && c.priceChange < 0) {
                    <span class="badge down" i18n="@@rec.down">Bajó {{ -c.priceChange | percent: '1.0-1' }}</span>
                  }
                </div>
                <div class="amount">
                  <span>{{ c.amount | money: c.currency }}</span>
                  @if (c.currency === 'USD') {
                    <span class="muted small">≈ {{ c.amountBase | money }}</span>
                  } @else {
                    <span class="muted small">≈ {{ c.amountBase / r.fxUsd | money: 'USD' }}</span>
                  }
                </div>
                <div class="decide">
                  @if (permissions.canEdit('PLANNING')) {
                  <button mat-stroked-button type="button" [matMenuTriggerFor]="menu" [class.decided]="!!c.decision" data-testid="decide">
                    {{ decisionLabel(c) }}
                    <mat-icon iconPositionEnd>expand_more</mat-icon>
                  </button>
                  <mat-menu #menu="matMenu">
                    <button mat-menu-item type="button" (click)="decide(c, 'KEEP')" data-testid="decide-keep"><mat-icon>check</mat-icon><span i18n="@@rec.keep">Mantener</span></button>
                    <button mat-menu-item type="button" (click)="decide(c, 'CANCEL')" data-testid="decide-cancel"><mat-icon>block</mat-icon><span i18n="@@rec.cancel">Cancelar</span></button>
                    <button mat-menu-item type="button" (click)="downgrade(c)" data-testid="decide-downgrade"><mat-icon>trending_down</mat-icon><span i18n="@@rec.downgrade">Bajar de plan…</span></button>
                    @if (c.decision) {
                      <button mat-menu-item type="button" (click)="undecide(c)"><mat-icon>undo</mat-icon><span i18n="@@rec.undecide">Quitar decisión</span></button>
                    }
                  </mat-menu>
                  } @else if (c.decision) {
                    <span class="muted small">{{ decisionLabel(c) }}</span>
                  }
                </div>
                <div class="spark" aria-hidden="true">
                  @for (h of c.history; track h.month) {
                    <i [style.height.%]="bar(c, h.amount)" [title]="h.month + ': ' + (h.amount | number: '1.2-2')"></i>
                  }
                </div>
              </li>
            }
          </ul>
          <p class="muted small note" i18n="@@rec.note">
            Se detectan con las compras de los últimos 6 meses que se repiten al menos 3 meses con un monto parecido. Las cuotas no cuentan.
          </p>
        </section>
      }
    }
  `,
  styles: `
    .loading { display: flex; justify-content: center; padding: 48px 0; }
    .lead { margin: 0 0 16px; font: var(--mat-sys-body-large); }
    .list { list-style: none; margin: 0; padding: 0; }
    li {
      display: grid;
      grid-template-columns: 1fr auto auto auto 72px;
      align-items: center;
      gap: 8px 16px;
      padding: 10px 0;
      border-bottom: 1px solid var(--mat-sys-outline-variant);
      @media (max-width: 600px) {
        grid-template-columns: 1fr auto;
        .badges { grid-column: 1 / -1; grid-row: 2; }
        .spark { display: none; }
      }
    }
    /* "No apareció este mes": marked without opacity (it pushed text below WCAG AA contrast). */
    li.missing { background: color-mix(in srgb, var(--mat-sys-on-surface) 4%, transparent); }
    li.missing .name { color: var(--mat-sys-on-surface-variant); font-style: italic; }
    .what { display: flex; flex-direction: column; min-width: 0; }
    .name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-weight: 500; }
    .small { font: var(--mat-sys-body-small); }
    .amount { display: flex; flex-direction: column; align-items: flex-end; font-variant-numeric: tabular-nums; }
    .badge { font: var(--mat-sys-label-medium); padding: 2px 8px; border-radius: 999px; white-space: nowrap; }
    .badge.up { color: var(--pf-negative); background: color-mix(in srgb, var(--pf-negative) 12%, transparent); }
    .badge.down { color: var(--pf-positive); background: color-mix(in srgb, var(--pf-positive) 12%, transparent); }
    .badge.quiet { color: var(--mat-sys-on-surface-variant); background: color-mix(in srgb, var(--mat-sys-on-surface) 8%, transparent); }
    .spark { display: flex; align-items: flex-end; gap: 2px; height: 28px; i { flex: 1; background: var(--mat-sys-primary); opacity: 0.5; border-radius: 1px; min-height: 2px; } }
    .note { margin: 12px 0 0; }
    .plan { display: flex; align-items: center; gap: 12px; margin: 0 0 16px; mat-icon { color: var(--pf-positive); } }
    .plan.over mat-icon { color: var(--pf-negative); }
    .hint-line { margin: 0 0 16px; }
    .decide button { white-space: nowrap; }
    .decide button.decided { border-color: var(--mat-sys-primary); color: var(--mat-sys-primary); }
    @media (max-width: 600px) { .decide { grid-column: 1 / -1; } }
  `,
})
export class RecurringPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly api = inject(RecurringApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly dialog = inject(MatDialog);
  private readonly notifications = inject(NotificationService);

  readonly report = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.api.report(6) });
  protected readonly canImport = computed(() => this.permissions.canEdit('IMPORT'));
  readonly lead = computed(() => {
    if (!this.report.hasValue()) return '';
    const r = this.report.value();
    return recurringLead(r.monthlyTotal, r.annualTotal, r.charges.filter((c) => !c.missing).length, r.priceIncreases, r.fxUsd);
  });

  readonly plan = computed(() => (this.report.hasValue() ? planSentence(this.report.value()) : null));
  readonly overBudget = computed(() => {
    if (!this.report.hasValue()) return false;
    const r = this.report.value();
    return r.budgetLimit != null && r.plannedMonthly > r.budgetLimit + 0.005;
  });

  protected decisionLabel(c: RecurringCharge): string {
    switch (c.decision?.decision) {
      case 'KEEP':
        return $localize`:@@rec.labelKeep:Mantener`;
      case 'CANCEL':
        return $localize`:@@rec.labelCancel:Cancelar`;
      case 'DOWNGRADE':
        return $localize`:@@rec.labelDowngrade:Bajar a ${formatMoney(c.decision.newAmount ?? 0, c.currency)}:amount:`;
      default:
        return $localize`:@@rec.labelDecide:Decidir`;
    }
  }

  decide(c: RecurringCharge, decision: DecisionKind, newAmount: number | null = null, note: string | null = null): void {
    this.api.decide({ key: c.key, currency: c.currency, decision, newAmount, note }).subscribe({
      next: () => {
        this.notifications.success($localize`:@@rec.saved:Decisión guardada`);
        this.report.reload();
      },
      error: () => undefined,
    });
  }

  downgrade(c: RecurringCharge): void {
    this.dialog
      .open<DowngradeDialog, RecurringCharge, { newAmount: number; note: string | null }>(DowngradeDialog, { data: c, width: '420px', maxWidth: '96vw' })
      .afterClosed()
      .pipe(filter((v): v is { newAmount: number; note: string | null } => !!v))
      .subscribe((v) => this.decide(c, 'DOWNGRADE', v.newAmount, v.note));
  }

  undecide(c: RecurringCharge): void {
    this.api.undecide(c.key, c.currency).subscribe({ next: () => this.report.reload(), error: () => undefined });
  }

  protected bar(c: RecurringCharge, amount: number): number {
    const max = Math.max(...c.history.map((h) => h.amount));
    return max ? Math.max(8, (amount / max) * 100) : 0;
  }
}
