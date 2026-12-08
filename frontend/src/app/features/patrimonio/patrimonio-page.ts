import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { filter, switchMap } from 'rxjs';
import { AssetsApi } from '../../core/api/assets.api';
import { DashboardApi } from '../../core/api/dashboard.api';
import { Asset, AssetInput } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { AssetsTable } from '../../shared/components/assets-table/assets-table';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/components/confirm-dialog/confirm-dialog';
import { KpiCard } from '../../shared/components/kpi-card/kpi-card';
import { DualMoneyPipe } from '../../shared/pipes/dual-money.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { assetTotals } from '../../shared/utils/assets';
import { currentYearMonth } from '../../shared/utils/format';
import { AssetDialog, AssetDialogData } from './asset-dialog';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService } from '../../core/services/space.service';

@Component({
  selector: 'app-patrimonio-page',
  imports: [MatButtonModule, MatIconModule, EmptyState, AssetsTable, KpiCard, MoneyPipe, DualMoneyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="page-header">
      <h1 i18n="@@patrimonio.title">Patrimonio y deudas</h1>
      @if (permissions.canEdit('ASSETS') && list().length) {
        <button mat-flat-button type="button" (click)="open()" data-testid="add-asset">
          <mat-icon>add</mat-icon>
          <span i18n="@@patrimonio.add">Agregar activo</span>
        </button>
      }
    </header>

    @if (assets.error()) {
      <div class="card">
        <app-empty-state kind="error" icon="cloud_off" title="No se pudo cargar el patrimonio" i18n-title="@@patrimonio.loadError" text="Revisa tu conexión y vuelve a intentarlo." i18n-text="@@common.retryText">
          <button mat-stroked-button type="button" (click)="assets.reload()" i18n="@@common.retry">Reintentar</button>
        </app-empty-state>
      </div>
    } @else if (assets.isLoading() && !list().length) {
      <div class="card skeleton-card" aria-busy="true" aria-label="Cargando" i18n-aria-label="@@common.loadingLabel"><span class="skeleton line short"></span><span class="skeleton line big"></span><span class="skeleton line"></span><span class="skeleton line short"></span></div>
    } @else if (!list().length) {
      <div class="card" data-testid="patrimonio-first-use">
        <app-empty-state icon="account_balance" title="Registra lo que tienes y lo que debes" i18n-title="@@patrimonio.emptyTitle" text="Ahorros, inversiones y deudas, en R$ o US$. Con la liquidez de cada uno, Resumen calcula cuántos meses te cubre la reserva." i18n-text="@@patrimonio.empty">
          @if (permissions.canEdit('ASSETS')) {
            <button mat-flat-button type="button" (click)="open()" i18n="@@patrimonio.emptyAction">Agregar el primer activo</button>
          }
        </app-empty-state>
      </div>
    } @else {
      <section class="kpis" aria-label="Totales" i18n-aria-label="@@patrimonio.totals">
        <app-kpi-card
          label="Patrimonio neto"
          i18n-label="@@patrimonio.netWorth"
          icon="account_balance_wallet"
          [value]="totals().netWorth | money"
          [secondary]="'≈ ' + (totals().netWorth | dualMoney: fx() : 'usd')"
          [tone]="totals().netWorth >= 0 ? 'positive' : 'negative'"
        />
        <app-kpi-card
          label="Disponible (liquidez alta)"
          i18n-label="@@patrimonio.liquid"
          icon="water_drop"
          [value]="totals().liquid | money"
          [secondary]="'≈ ' + (totals().liquid | dualMoney: fx() : 'usd')"
        />
        <app-kpi-card
          label="Deudas"
          i18n-label="@@patrimonio.debts"
          icon="money_off"
          [value]="totals().debts | money"
          [secondary]="'≈ ' + (totals().debts | dualMoney: fx() : 'usd')"
          [tone]="totals().debts < 0 ? 'negative' : 'neutral'"
        />
      </section>

      <section class="card">
        <app-assets-table [assets]="list()" [fxUsd]="fx()" [editable]="permissions.canEdit('ASSETS')" (edit)="open($event)" (remove)="remove($event)" />
        @if (!fx()) {
          <p class="muted small" i18n="@@patrimonio.noFx">Sin tipo de cambio: las conversiones no están disponibles.</p>
        }
      </section>
    }
  `,
  styles: `
    .kpis {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: var(--pf-gap);
      margin-bottom: 16px;
      > :first-child { grid-column: span 2; }
      @media (min-width: 720px) {
        grid-template-columns: repeat(3, minmax(0, 1fr));
        > :first-child { grid-column: auto; }
      }
    }
    .small { font: var(--mat-sys-body-small); margin: 8px 0 0; }
  `,
})
export class PatrimonioPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly api = inject(AssetsApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly dashboardApi = inject(DashboardApi);
  private readonly dialog = inject(MatDialog);
  private readonly notifications = inject(NotificationService);

  readonly assets = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.api.list(), defaultValue: [] as Asset[] });
  /** Only used for the BRL/USD rate. */
  private readonly month = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.dashboardApi.month(currentYearMonth()) });

  readonly list = computed(() => (this.assets.hasValue() ? this.assets.value() : []));
  readonly fx = computed(() => (this.month.hasValue() ? this.month.value().fxUsd : null));
  readonly totals = computed(() => assetTotals(this.list(), this.fx()));

  open(asset: Asset | null = null): void {
    this.dialog
      .open<AssetDialog, AssetDialogData, AssetInput>(AssetDialog, {
        data: { asset },
        width: '520px',
        maxWidth: '96vw',
        autoFocus: 'first-tabbable',
      })
      .afterClosed()
      .pipe(
        filter((value): value is AssetInput => !!value),
        switchMap((value) => (asset ? this.api.update(asset.id, value) : this.api.create(value))),
      )
      .subscribe({
        next: () => {
          this.notifications.success($localize`:@@patrimonio.saved:Activo guardado`);
          this.assets.reload();
        },
        error: () => undefined,
      });
  }

  remove(asset: Asset): void {
    this.dialog
      .open<ConfirmDialog, ConfirmDialogData, boolean>(ConfirmDialog, {
        data: {
          title: $localize`:@@patrimonio.deleteTitle:Eliminar activo`,
          message: $localize`:@@patrimonio.deleteMsg:¿Eliminar "${asset.name}:name:" del patrimonio? No se puede deshacer, y las metas que lo usan dejan de contarlo.`,
          confirmLabel: $localize`:@@common.delete:Eliminar`,
        },
      })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => this.api.delete(asset.id)),
      )
      .subscribe({
        next: () => {
          this.notifications.success($localize`:@@patrimonio.deleted:Activo eliminado`);
          this.assets.reload();
        },
        error: () => undefined,
      });
  }
}
