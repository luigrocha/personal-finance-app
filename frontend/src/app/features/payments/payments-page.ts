import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { filter, switchMap } from 'rxjs';
import { AccountsApi } from '../../core/api/accounts.api';
import { ScheduledPaymentsApi } from '../../core/api/scheduled-payments.api';
import { Account, PAYMENT_TYPE_LABELS, ScheduledPayment, ScheduledPaymentInput } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/components/confirm-dialog/confirm-dialog';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { groupPayments } from './payment-groups';
import { PaymentDialog, PaymentDialogData } from './payment-dialog';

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
  imports: [MatButtonModule, MatIconModule, MatTooltipModule, MoneyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './payments-page.html',
  styleUrl: './payments-page.scss',
})
export class PaymentsPage {
  private readonly api = inject(ScheduledPaymentsApi);
  private readonly accountsApi = inject(AccountsApi);
  private readonly dialog = inject(MatDialog);
  private readonly notifications = inject(NotificationService);

  protected readonly typeLabels = PAYMENT_TYPE_LABELS;
  protected readonly typeIcons = TYPE_ICONS;
  protected readonly days = Array.from({ length: 31 }, (_, i) => i + 1);
  protected readonly today = new Date().getDate();

  readonly payments = rxResource({ stream: () => this.api.list(), defaultValue: [] as ScheduledPayment[] });
  readonly accounts = rxResource({ stream: () => this.accountsApi.list(), defaultValue: [] as Account[] });

  readonly selectedDay = signal<number | null>(null);

  readonly groups = computed(() => groupPayments(this.payments.value()));
  readonly totalOutgoing = computed(() => this.groups().reduce((s, g) => s + g.outgoing, 0));
  readonly totalIncome = computed(() => this.groups().reduce((s, g) => s + g.income, 0));

  /** Outgoing amount per day of month, for the calendar heat strip. */
  readonly byDay = computed(() => {
    const map = new Map<number, { outgoing: number; income: number; count: number }>();
    for (const p of this.payments.value()) {
      const entry = map.get(p.dayOfMonth) ?? { outgoing: 0, income: 0, count: 0 };
      if (p.type === 'INCOME') entry.income += p.amount;
      else entry.outgoing += p.amount;
      entry.count++;
      map.set(p.dayOfMonth, entry);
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
}
