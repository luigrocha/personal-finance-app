import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ASSET_TYPE_LABELS, Asset, LIQUIDITY_LABELS } from '../../../core/models';
import { ConvertPipe } from '../../pipes/convert.pipe';
import { MoneyPipe } from '../../pipes/money.pipe';
import { assetTotals, isDebt, sortAssets } from '../../utils/assets';

/** "Patrimonio y deudas" table: activo | moneda | valor | en R$ | en US$ | liquidez. Debts in red. */
@Component({
  selector: 'app-assets-table',
  imports: [MatButtonModule, MatIconModule, ConvertPipe, MoneyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="table-scroll">
      <table class="data-table">
        <thead>
          <tr>
            <th scope="col" i18n="@@assets.col.name">Activo</th>
            <th scope="col" i18n="@@assets.col.currency">Moneda</th>
            <th scope="col" class="r" i18n="@@assets.col.value">Valor</th>
            <th scope="col" class="r" i18n="@@assets.col.brl">En R$</th>
            <th scope="col" class="r" i18n="@@assets.col.usd">En US$</th>
            <th scope="col" i18n="@@assets.col.liquidity">Liquidez</th>
            @if (editable()) {
              <th scope="col"><span class="visually-hidden" i18n="@@common.actions">Acciones</span></th>
            }
          </tr>
        </thead>
        <tbody>
          @for (a of rows(); track a.id) {
            <tr data-testid="asset-row" [class.debt]="debt(a)">
              <th scope="row">
                <span class="name">{{ a.name }}</span>
                <span class="muted small">{{ typeLabels[a.type] }}</span>
              </th>
              <td>{{ a.currency }}</td>
              <td class="num r">{{ a.value | money: a.currency }}</td>
              <td class="num r">{{ a.value | convert: a.currency : 'BRL' : fxUsd() }}</td>
              <td class="num r">{{ a.value | convert: a.currency : 'USD' : fxUsd() }}</td>
              <td><span class="badge" [class.warn]="debt(a)">{{ liquidityLabels[a.liquidity] }}</span></td>
              @if (editable()) {
                <td class="actions">
                  <button mat-icon-button type="button" (click)="edit.emit(a)" [attr.aria-label]="'Editar ' + a.name">
                    <mat-icon>edit</mat-icon>
                  </button>
                  <button mat-icon-button type="button" (click)="remove.emit(a)" [attr.aria-label]="'Eliminar ' + a.name">
                    <mat-icon>delete</mat-icon>
                  </button>
                </td>
              }
            </tr>
          }
        </tbody>
        <tfoot>
          <tr class="total" data-testid="net-worth-row">
            <th scope="row" colspan="3" i18n="@@assets.netWorth">Patrimonio neto</th>
            <td class="num r" [class.negative]="totals().netWorth < 0">{{ totals().netWorth | money }}</td>
            <td class="num r" [class.negative]="totals().netWorth < 0">{{ totals().netWorth | convert: 'BRL' : 'USD' : fxUsd() }}</td>
            <td [attr.colspan]="editable() ? 2 : 1"></td>
          </tr>
          <tr class="sub" data-testid="liquid-row">
            <th scope="row" colspan="3" i18n="@@assets.liquid">Disponible (liquidez alta)</th>
            <td class="num r">{{ totals().liquid | money }}</td>
            <td class="num r">{{ totals().liquid | convert: 'BRL' : 'USD' : fxUsd() }}</td>
            <td [attr.colspan]="editable() ? 2 : 1"></td>
          </tr>
        </tfoot>
      </table>
    </div>
  `,
  styles: `
    :host { display: block; }
    th[scope='row'] { font-weight: 500; }
    .name { display: block; }
    .small { font: var(--mat-sys-body-small); }
    .debt th, .debt td.num { color: var(--pf-negative); }
    .actions { white-space: nowrap; text-align: right; padding-block: 0; }
  `,
})
export class AssetsTable {
  readonly assets = input.required<Asset[]>();
  readonly fxUsd = input<number | null>(null);
  readonly editable = input(false);

  readonly edit = output<Asset>();
  readonly remove = output<Asset>();

  protected readonly typeLabels = ASSET_TYPE_LABELS;
  protected readonly liquidityLabels = LIQUIDITY_LABELS;
  protected readonly debt = isDebt;

  readonly rows = computed(() => sortAssets(this.assets()));
  readonly totals = computed(() => assetTotals(this.assets(), this.fxUsd()));
}
