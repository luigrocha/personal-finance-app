import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';
import { filter, switchMap } from 'rxjs';
import { AccountsApi } from '../../core/api/accounts.api';
import { AssetsApi } from '../../core/api/assets.api';
import { DashboardApi } from '../../core/api/dashboard.api';
import { PaymentRecordsApi } from '../../core/api/payment-records.api';
import { ScheduledPaymentsApi } from '../../core/api/scheduled-payments.api';
import {
  Account,
  Asset,
  PAYMENT_TYPE_LABELS,
  PayInput,
  PaymentRecord,
  ScheduledPayment,
  ScheduledPaymentInput,
} from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/components/confirm-dialog/confirm-dialog';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { MonthPicker } from '../../shared/components/month-picker/month-picker';
import { ConvertPipe } from '../../shared/pipes/convert.pipe';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { currentYearMonth } from '../../shared/utils/format';
import { groupPayments } from './payment-groups';
import { PaymentDialog, PaymentDialogData } from './payment-dialog';
import { PayDialog, PayDialogData } from './pay-dialog';
import { PaymentStatus, isIncome, monthTotals, paymentStatus } from '../../shared/utils/payment-status';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService, inSpace } from '../../core/services/space.service';

const TYPE_ICONS: Record<ScheduledPayment['type'], string> = {
  CARD_BILL: 'credit_card',
  RENT: 'home',
  UTILITY: 'bolt',
  SUBSCRIPTION: 'subscriptions',
  INCOME: 'trending_up',
  OTHER: 'event',
};

@Component({
  selector: 'app-payments-page',
  imports: [MatButtonModule, MatIconModule, MatMenuModule, MatTooltipModule, MonthPicker, MoneyPipe, ConvertPipe, EmptyState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './payments-page.html',
  styleUrl: './payments-page.scss',
})
export class PaymentsPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly api = inject(ScheduledPaymentsApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly accountsApi = inject(AccountsApi);
  private readonly recordsApi = inject(PaymentRecordsApi);
  private readonly assetsApi = inject(AssetsApi);
  private readonly dashboardApi = inject(DashboardApi);
  private readonly dialog = inject(MatDialog);
  private readonly notifications = inject(NotificationService);

  protected readonly typeLabels = PAYMENT_TYPE_LABELS;
  protected readonly typeIcons = TYPE_ICONS;
  /** Days of the selected month, laid out Monday-first with the right offset (critique M6). */
  protected readonly daysInMonth = computed(() => {
    const [y, m] = this.month().split('-').map(Number);
    return new Date(y, m, 0).getDate();
  });
  protected readonly days = computed(() => Array.from({ length: this.daysInMonth() }, (_, i) => i + 1));
  protected readonly leadingBlanks = computed(() => {
    const [y, m] = this.month().split('-').map(Number);
    return Array.from({ length: (new Date(y, m - 1, 1).getDay() + 6) % 7 });
  });
  protected readonly weekdays = [
    $localize`:@@weekday.mon:L`,
    $localize`:@@weekday.tue:M`,
    $localize`:@@weekday.wed:X`,
    $localize`:@@weekday.thu:J`,
    $localize`:@@weekday.fri:V`,
    $localize`:@@weekday.sat:S`,
    $localize`:@@weekday.sun:D`,
  ];
  protected readonly todayNumber = new Date().getDate();
  /** A payment on the 31st falls on the month's last day in shorter months. */
  protected dueDay(dayOfMonth: number): number {
    return Math.min(dayOfMonth, this.daysInMonth());
  }
  /** Plain link target (the click downloads through the API); empty until a space is active. */
  protected readonly exportUrl = computed(() => (this.activeSpace.activeId() === undefined ? '' : this.recordsApi.exportUrl()));
  protected readonly isIncome = isIncome;

  readonly payments = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.api.list(), defaultValue: [] as ScheduledPayment[] });
  readonly accounts = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.accountsApi.list(), defaultValue: [] as Account[] });
  /**
   * Assets for "pay from an asset": only loaded with ASSETS EDIT, which the backend requires to move money in or out
   * of an asset (ADR 0011, security review #3/#4). Without it the dialog has no asset selector.
   */
  readonly assets = rxResource({
    params: () => inSpace(this.activeSpace.activeId(), this.permissions.canEdit('ASSETS') ? true : undefined),
    stream: () => this.assetsApi.list(),
    defaultValue: [] as Asset[],
  });

  /** Month whose paid / pending status is shown (`YYYY-MM`), current month by default. */
  readonly month = signal(currentYearMonth());
  readonly isCurrentMonth = computed(() => this.month() === currentYearMonth());

  readonly records = rxResource({
    params: () => inSpace(this.activeSpace.activeId(), this.month()),
    stream: ({ params }) => this.recordsApi.list(params.value),
    defaultValue: [] as PaymentRecord[],
  });

  /** BRL per 1 USD, taken from the current month summary. */
  private readonly summary = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.dashboardApi.month(currentYearMonth()) });
  readonly fxUsd = computed(() => (this.summary.hasValue() ? this.summary.value().fxUsd : 0));

  private readonly recordList = computed(() => (this.records.hasValue() ? this.records.value() : []));

  readonly statuses = computed(() => {
    const records = this.recordList();
    return new Map<number, PaymentStatus>(this.payments.value().map((p) => [p.id, paymentStatus(p, records)]));
  });

  readonly totals = computed(() => monthTotals(this.payments.value(), this.recordList(), this.fxUsd() || 1));

  readonly selectedDay = signal<number | null>(null);

  /** Nothing scheduled yet (loaded): the calendar of zeros gives way to the first step. */
  readonly firstUse = computed(() => !this.payments.isLoading() && this.payments.hasValue() && this.payments.value().length === 0);

  readonly groups = computed(() => groupPayments(this.payments.value(), this.fxUsd() || 1));
  readonly totalOutgoing = computed(() => this.groups().reduce((s, g) => s + g.outgoing, 0));
  readonly totalIncome = computed(() => this.groups().reduce((s, g) => s + g.income, 0));

  /** Outgoing amount per day of month, for the calendar heat strip. */
  readonly byDay = computed(() => {
    const map = new Map<number, { outgoing: number; income: number; count: number; paid: number }>();
    const statuses = this.statuses();
    for (const p of this.payments.value()) {
      const day = this.dueDay(p.dayOfMonth);
      const entry = map.get(day) ?? { outgoing: 0, income: 0, count: 0, paid: 0 };
      if (p.type === 'INCOME') entry.income += p.amount;
      else entry.outgoing += p.amount;
      entry.count++;
      if (statuses.get(p.id)?.tone === 'paid') entry.paid++;
      map.set(day, entry);
    }
    return map;
  });

  toggleDay(day: number): void {
    this.selectedDay.update((d) => (d === day ? null : day));
  }

  open(payment: ScheduledPayment | null = null): void {
    this.dialog
      .open<PaymentDialog, PaymentDialogData, ScheduledPaymentInput>(PaymentDialog, {
        data: { payment, accounts: this.accounts.value() },
        width: '520px',
        maxWidth: '96vw',
        autoFocus: 'first-tabbable',
      })
      .afterClosed()
      .pipe(
        filter((value): value is ScheduledPaymentInput => !!value),
        switchMap((value) => (payment ? this.api.update(payment.id, value) : this.api.create(value))),
      )
      .subscribe({
        next: () => {
          this.notifications.success($localize`:@@payments.saved:Pago guardado`);
          this.payments.reload();
        },
        error: () => undefined,
      });
  }

  remove(payment: ScheduledPayment): void {
    this.dialog
      .open<ConfirmDialog, ConfirmDialogData, boolean>(ConfirmDialog, {
        data: {
          title: $localize`:@@payments.deleteTitle:Eliminar pago`,
          message: $localize`:@@payments.deleteMsg:¿Eliminar "${payment.name}:name:" del calendario?`,
          confirmLabel: $localize`:@@common.delete:Eliminar`,
        },
      })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => this.api.delete(payment.id)),
      )
      .subscribe({
        next: () => {
          this.notifications.success($localize`:@@payments.deleted:Pago eliminado`);
          this.payments.reload();
        },
        error: () => undefined,
      });
  }

  /** "Marcar como pagado / recibido" for the selected month. */
  markPaid(payment: ScheduledPayment): void {
    this.dialog
      .open<PayDialog, PayDialogData, PayInput>(PayDialog, {
        data: { payment, assets: this.assets.value(), period: this.month() },
        width: '480px',
        maxWidth: '96vw',
        autoFocus: 'first-tabbable',
      })
      .afterClosed()
      .pipe(
        filter((value): value is PayInput => !!value),
        switchMap((value) => this.recordsApi.pay(payment.id, value)),
      )
      .subscribe({
        next: (record) => {
          this.notifications.success(
            isIncome(payment)
              ? $localize`:@@payments.markedReceived:"${payment.name}:name:" marcado como recibido`
              : $localize`:@@payments.markedPaid:"${payment.name}:name:" marcado como pagado`,
          );
          this.afterRecordChange(record.fromAssetId !== null);
        },
        error: () => undefined,
      });
  }

  /** Undoes the payment record after confirmation (the backend reverts the asset adjustment). */
  undo(payment: ScheduledPayment, record: PaymentRecord): void {
    this.dialog
      .open<ConfirmDialog, ConfirmDialogData, boolean>(ConfirmDialog, {
        data: {
          title: $localize`:@@payments.undoTitle:Deshacer registro`,
          message: isIncome(payment)
            ? $localize`:@@payments.undoMsgIncome:¿Volver a marcar "${payment.name}:name:" como pendiente de recibir?`
            : $localize`:@@payments.undoMsg:¿Volver a marcar "${payment.name}:name:" como pendiente de pago?`,
          confirmLabel: $localize`:@@payments.undo:Deshacer`,
        },
      })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => this.recordsApi.delete(record.id)),
      )
      .subscribe({
        next: () => {
          this.notifications.success($localize`:@@payments.undone:Registro deshecho`);
          this.afterRecordChange(record.fromAssetId !== null);
        },
        error: () => undefined,
      });
  }

  /** Downloads the CSV register through HttpClient (works with the mock backend and auth too). */
  downloadCsv(event: Event): void {
    event.preventDefault();
    this.recordsApi.exportCsv().subscribe({
      next: (csv) => {
        const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }));
        const link = document.createElement('a');
        link.href = url;
        link.download = 'registro_pagos.csv';
        link.click();
        setTimeout(() => URL.revokeObjectURL(url));
      },
      error: () => undefined,
    });
  }

  private afterRecordChange(assetTouched: boolean): void {
    this.records.reload();
    if (assetTouched) this.assets.reload();
  }
}
