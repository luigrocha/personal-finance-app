import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import {
  Account,
  PAYMENT_TYPE_LABELS,
  ScheduledPayment,
  ScheduledPaymentInput,
  ScheduledPaymentType,
} from '../../core/models';

export interface PaymentDialogData {
  payment: ScheduledPayment | null;
  accounts: Account[];
}

@Component({
  selector: 'app-payment-dialog',
  imports: [ReactiveFormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>
      @if (data.payment) {
        <span i18n="@@payments.edit">Editar pago</span>
      } @else {
        <span i18n="@@payments.new">Nuevo pago</span>
      }
    </h2>
    <form [formGroup]="form" (ngSubmit)="save()" id="payment-form">
      <mat-dialog-content class="fields">
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@payments.name">Nombre</mat-label>
          <input matInput formControlName="name" maxlength="80" />
          @if (form.controls.name.hasError('required')) {
            <mat-error i18n="@@payment-dialog.required">Ponle un nombre, p. ej. «Arriendo»</mat-error>
          }
        </mat-form-field>
        <div class="row">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@payments.day">Día del mes</mat-label>
            <input matInput type="number" inputmode="numeric" min="1" max="31" formControlName="dayOfMonth" />
            @if (form.controls.dayOfMonth.invalid) {
              <mat-error i18n="@@payments.dayError">Entre 1 y 31</mat-error>
            }
          </mat-form-field>
          <mat-form-field floatLabel="always" appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@payments.amount">Monto</mat-label>
            <span matTextPrefix>{{ form.controls.currency.value === 'USD' ? 'US$' : 'R$' }}&nbsp;</span>
            <input matInput type="number" inputmode="decimal" min="0" step="0.01" formControlName="amount" />
            @if (form.controls.amount.invalid) {
              <mat-error i18n="@@payments.amountError">Escribe un monto mayor que 0</mat-error>
            }
          </mat-form-field>
        </div>
        <div class="row">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@payments.type">Tipo</mat-label>
            <mat-select formControlName="type">
              @for (t of types; track t) {
                <mat-option [value]="t">{{ typeLabels[t] }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@payments.currency">Moneda</mat-label>
            <mat-select formControlName="currency">
              <mat-option value="BRL">BRL</mat-option>
              <mat-option value="USD">USD</mat-option>
            </mat-select>
          </mat-form-field>
        </div>
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@payments.account">Cuenta (opcional)</mat-label>
          <mat-select formControlName="accountId">
            <mat-option [value]="null">—</mat-option>
            @for (a of data.accounts; track a.id) {
              <mat-option [value]="a.id">{{ a.name }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" i18n="@@common.save">Guardar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .fields { display: flex; flex-direction: column; gap: 12px; padding-top: 8px !important; }
    .row { display: flex; gap: 12px; > * { flex: 1; min-width: 0; } }
  `,
})
export class PaymentDialog {
  protected readonly data = inject<PaymentDialogData>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject<MatDialogRef<PaymentDialog, ScheduledPaymentInput>>(MatDialogRef);

  protected readonly typeLabels = PAYMENT_TYPE_LABELS;
  protected readonly types = Object.keys(PAYMENT_TYPE_LABELS) as ScheduledPaymentType[];

  readonly form = new FormGroup({
    name: new FormControl(this.data.payment?.name ?? '', { nonNullable: true, validators: [Validators.required] }),
    dayOfMonth: new FormControl(this.data.payment?.dayOfMonth ?? 1, {
      nonNullable: true,
      validators: [Validators.required, Validators.min(1), Validators.max(31)],
    }),
    // Empty, not 0, for a new payment: a prefilled 0 read as an error before typing (critique M14).
    amount: new FormControl<number | null>(this.data.payment?.amount ?? null, {
      validators: [Validators.required, Validators.min(0.01)],
    }),
    currency: new FormControl(this.data.payment?.currency ?? 'BRL', { nonNullable: true }),
    type: new FormControl<ScheduledPaymentType>(this.data.payment?.type ?? 'OTHER', { nonNullable: true }),
    accountId: new FormControl<number | null>(this.data.payment?.accountId ?? null),
  });

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    this.dialogRef.close({ ...value, name: value.name.trim(), amount: Math.round((value.amount ?? 0) * 100) / 100 });
  }
}
