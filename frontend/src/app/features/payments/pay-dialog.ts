import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Asset, PayInput, ScheduledPayment, YearMonth } from '../../core/models';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { isDebt } from '../../shared/utils/assets';
import { toIsoDate } from '../../shared/utils/format';

export interface PayDialogData {
  payment: ScheduledPayment;
  /** From `GET /assets`; debts are not offered (the backend never touches them). */
  assets: Asset[];
  /** Month being marked (`YYYY-MM`). */
  period: YearMonth;
  /** Defaults to the current date; injectable for tests. */
  today?: Date;
}

/** "Marcar como pagado / recibido" dialog. Closes with the `POST …/pay` body. */
@Component({
  selector: 'app-pay-dialog',
  imports: [ReactiveFormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, MoneyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>
      @if (income) {
        <span i18n="@@pay.titleIncome">Marcar como recibido</span>
      } @else {
        <span i18n="@@pay.title">Marcar como pagado</span>
      }
    </h2>
    <form [formGroup]="form" (ngSubmit)="save()" id="pay-form">
      <mat-dialog-content class="fields">
        <p class="muted subtitle">{{ data.payment.name }} · {{ data.payment.amount | money: data.payment.currency }}</p>
        <div class="row">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@pay.date">Fecha</mat-label>
            <input matInput type="date" formControlName="paidOn" data-testid="pay-date" />
            @if (form.controls.paidOn.invalid) {
              <mat-error i18n="@@pay-dialog.required">Elige la fecha del pago</mat-error>
            }
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@pay.amount">Monto</mat-label>
            <span matTextPrefix>{{ data.payment.currency === 'USD' ? 'US$' : 'R$' }}&nbsp;</span>
            <input matInput type="number" inputmode="decimal" min="0" step="0.01" formControlName="amount" data-testid="pay-amount" />
            @if (form.controls.amount.invalid) {
              <mat-error i18n="@@payments.amountError">Escribe un monto mayor que 0</mat-error>
            }
          </mat-form-field>
        </div>
        <!-- Paying from an asset changes its value: only offered with ASSETS EDIT (the page passes no assets otherwise). -->
        @if (assets.length) {
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>{{ assetLabel }}</mat-label>
            <mat-select formControlName="fromAssetId" data-testid="pay-asset">
              <mat-option [value]="null" i18n="@@pay.noAsset">— No ajustar ningún activo —</mat-option>
              @for (a of assets; track a.id) {
                <mat-option [value]="a.id">{{ a.name }} ({{ a.value | money: a.currency }})</mat-option>
              }
            </mat-select>
          </mat-form-field>
        }
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@pay.note">Nota (opcional)</mat-label>
          <input matInput formControlName="note" maxlength="200" data-testid="pay-note" />
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" data-testid="pay-submit">{{ income ? confirmIncome : confirmPaid }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .fields { display: flex; flex-direction: column; gap: 12px; padding-top: 8px !important; }
    .row { display: flex; gap: 12px; flex-wrap: wrap; > * { flex: 1; min-width: 160px; } }
    .subtitle { margin: 0; }
  `,
})
export class PayDialog {
  protected readonly data = inject<PayDialogData>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject<MatDialogRef<PayDialog, PayInput>>(MatDialogRef);

  protected readonly income = this.data.payment.type === 'INCOME';
  /** Assets offered in the select (debts excluded). */
  readonly assets = this.data.assets.filter((a) => !isDebt(a));
  protected readonly assetLabel = this.income
    ? $localize`:@@pay.addTo:Sumar a (opcional)`
    : $localize`:@@pay.deductFrom:Descontar de (opcional)`;
  protected readonly confirmPaid = $localize`:@@pay.confirm:Marcar como pagado`;
  protected readonly confirmIncome = $localize`:@@pay.confirmIncome:Marcar como recibido`;

  readonly form = new FormGroup({
    paidOn: new FormControl(toIsoDate(this.data.today ?? new Date()), { nonNullable: true, validators: [Validators.required] }),
    amount: new FormControl(this.data.payment.amount, {
      nonNullable: true,
      validators: [Validators.required, Validators.min(0.01)],
    }),
    fromAssetId: new FormControl<number | null>(null),
    note: new FormControl('', { nonNullable: true }),
  });

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    this.dialogRef.close({
      paidOn: value.paidOn,
      amount: Math.round(value.amount * 100) / 100,
      period: this.data.period,
      fromAssetId: value.fromAssetId,
      note: value.note.trim() || null,
    });
  }
}
