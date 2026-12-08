import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ACCOUNT_TYPE_LABELS, AccountInput, AccountType, CurrencyCode, INSTITUTION_LABELS, Institution } from '../../../core/models';

const TYPES: AccountType[] = ['CREDIT_CARD', 'CHECKING', 'SAVINGS', 'INVESTMENT'];
const INSTITUTIONS: Institution[] = ['SANTANDER', 'NUBANK', 'DINERS_EC', 'MERCADO_PAGO', 'OTHER'];

/** Ecuadorian institutions keep their accounts in US$; the rest default to R$. */
export function defaultCurrencyOf(institution: Institution): CurrencyCode {
  return institution === 'DINERS_EC' ? 'USD' : 'BRL';
}

/** "Nueva cuenta": name, type, institution and currency (ACCOUNTS EDIT). Closes with the input to create. */
@Component({
  selector: 'app-account-dialog',
  imports: [ReactiveFormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title i18n="@@account.new">Nueva cuenta</h2>
    <form [formGroup]="form" (ngSubmit)="save()" id="account-form" novalidate>
      <mat-dialog-content class="fields">
        <p class="intro" i18n="@@account.intro">Cada tarjeta o cuenta bancaria es una cuenta: a ella se asignan sus extractos y pagos.</p>
        <mat-form-field appearance="outline">
          <mat-label i18n="@@account.name">Nombre</mat-label>
          <input matInput formControlName="name" maxlength="120" autocomplete="off" data-testid="account-name" />
          <mat-hint i18n="@@account.nameHint">Por ejemplo: Nubank Visa, Cuenta sueldo</mat-hint>
          @if (form.controls.name.hasError('required')) {
            <mat-error i18n="@@account.nameRequired">Ponle un nombre para reconocerla en los filtros</mat-error>
          }
        </mat-form-field>
        <div class="row">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@account.type">Tipo</mat-label>
            <mat-select formControlName="type" data-testid="account-type">
              @for (t of types; track t) {
                <mat-option [value]="t">{{ typeLabels[t] }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@account.institution">Banco</mat-label>
            <mat-select formControlName="institution" (selectionChange)="onInstitution($event.value)" data-testid="account-institution">
              @for (i of institutions; track i) {
                <mat-option [value]="i">{{ institutionLabels[i] }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        </div>
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@account.currency">Moneda</mat-label>
          <mat-select formControlName="currency" data-testid="account-currency">
            <mat-option value="BRL" i18n="@@currency.BRL">Real (R$)</mat-option>
            <mat-option value="USD" i18n="@@currency.USD">Dólar (US$)</mat-option>
          </mat-select>
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" data-testid="account-save" i18n="@@account.create">Crear cuenta</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .fields { display: flex; flex-direction: column; gap: 12px; padding-top: 8px !important; }
    .intro { margin: 0 0 4px; font: var(--mat-sys-body-medium); color: var(--mat-sys-on-surface-variant); }
    .row { display: flex; flex-wrap: wrap; gap: 12px; > * { flex: 1 1 160px; min-width: 0; } }
  `,
})
export class AccountDialog {
  private readonly dialogRef = inject<MatDialogRef<AccountDialog, AccountInput>>(MatDialogRef);
  protected readonly types = TYPES;
  protected readonly institutions = INSTITUTIONS;
  protected readonly typeLabels = ACCOUNT_TYPE_LABELS;
  protected readonly institutionLabels = INSTITUTION_LABELS;

  readonly form = new FormGroup({
    name: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(120)] }),
    type: new FormControl<AccountType>('CREDIT_CARD', { nonNullable: true }),
    institution: new FormControl<Institution>('NUBANK', { nonNullable: true }),
    currency: new FormControl<CurrencyCode>('BRL', { nonNullable: true }),
  });

  onInstitution(institution: Institution): void {
    this.form.controls.currency.setValue(defaultCurrencyOf(institution));
  }

  save(): void {
    const name = this.form.controls.name.value.trim();
    if (!name) this.form.controls.name.setValue('');
    if (this.form.invalid || !name) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close({ ...this.form.getRawValue(), name });
  }
}
