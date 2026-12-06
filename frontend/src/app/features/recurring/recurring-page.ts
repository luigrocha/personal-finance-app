import { DecimalPipe, PercentPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { RecurringApi } from '../../core/api/recurring.api';
import { RecurringCharge } from '../../core/models';
import { CategoryLabelPipe } from '../../shared/pipes/category-label.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { formatMoney } from '../../shared/utils/format';

/** Sentence at the top: total per month and per year, and how many went up. */
export function recurringLead(monthly: number, annual: number, active: number, increases: number, fxUsd: number): string {
  const m = formatMoney(monthly);
  const usd = formatMoney(monthly / fxUsd, 'USD');
  const y = formatMoney(annual);
  const base = $localize`:@@rec.lead:Pagas ${m}:monthly: al mes (≈ ${usd}:usd:) en ${active}:count: cobros que se repiten: ${y}:annual: al año.`;
  return increases > 0 ? `${base} ${$localize`:@@rec.leadUp:${increases}:n: subieron de precio este mes.`}` : base;
}

@Component({
  selector: 'app-recurring-page',
  imports: [DecimalPipe, PercentPipe, MatButtonModule, MatIconModule, MatProgressSpinnerModule, CategoryLabelPipe, MoneyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="page-header">
      <h1 i18n="@@rec.title">Cobros recurrentes</h1>
    </header>

    @if (report.error()) {
      <div class="card empty-state" role="alert">
        <mat-icon>cloud_off</mat-icon>
        <p i18n="@@rec.loadError">No se pudieron calcular los cobros recurrentes.</p>
        <button mat-stroked-button type="button" (click)="report.reload()" i18n="@@common.retry">Reintentar</button>
      </div>
    } @else if (report.isLoading() && !report.hasValue()) {
      <div class="loading"><mat-spinner diameter="40" /></div>
    } @else if (report.hasValue()) {
      @let r = report.value();
      @if (!r.charges.length) {
        <div class="card empty-state">
          <mat-icon>autorenew</mat-icon>
          <p i18n="@@rec.empty">Aún no hay cobros que se repitan en 3 meses o más. Importa más facturas para detectarlos.</p>
        </div>
      } @else {
        <p class="card lead" data-testid="rec-lead">{{ lead() }}</p>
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
                  @if (c.missing) {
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
      grid-template-columns: 1fr auto auto 72px;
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
    li.missing { opacity: 0.6; }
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
  `,
})
export class RecurringPage {
  private readonly api = inject(RecurringApi);

  readonly report = rxResource({ stream: () => this.api.report(6) });
  readonly lead = computed(() => {
    if (!this.report.hasValue()) return '';
    const r = this.report.value();
    return recurringLead(r.monthlyTotal, r.annualTotal, r.charges.filter((c) => !c.missing).length, r.priceIncreases, r.fxUsd);
  });

  protected bar(c: RecurringCharge, amount: number): number {
    const max = Math.max(...c.history.map((h) => h.amount));
    return max ? Math.max(8, (amount / max) * 100) : 0;
  }
}
