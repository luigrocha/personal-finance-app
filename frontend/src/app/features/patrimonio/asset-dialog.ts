import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import {
  ASSET_TYPES,
  ASSET_TYPE_LABELS,
  Asset,
  AssetInput,
  AssetType,
  CurrencyCode,
  LIQUIDITIES,
  LIQUIDITY_LABELS,
  Liquidity,
} from '../../core/models';

export interface AssetDialogData {
  asset: Asset | null;
}

/** Normalises the form value: debts are always stored with a negative value. */
export function toAssetInput(value: { name: string; type: AssetType; currency: CurrencyCode; value: number; liquidity: Liquidity }): AssetInput {
  const amount = Math.round(Math.abs(value.value) * 100) / 100;
  const debt = value.type === 'DEBT';
  return {
    name: value.name.trim(),
    type: value.type,
    currency: value.currency,
    value: debt ? -amount : amount,
    liquidity: debt ? 'DEBT' : value.liquidity === 'DEBT' ? 'HIGH' : value.liquidity,
  };
}

@Component({
  selector: 'app-asset-dialog',
  imports: [ReactiveFormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>
      @if (data.asset) {
        <span i18n="@@assets.edit">Editar activo</span>
      } @else {
        <span i18n="@@assets.new">Nuevo activo o deuda</span>
      }
    </h2>
    <form [formGroup]="form" (ngSubmit)="save()" id="asset-form">
      <mat-dialog-content class="fields">
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@assets.name">Nombre</mat-label>
          <input matInput formControlName="name" maxlength="80" />
          @if (form.controls.name.hasError('required')) {
            <mat-error i18n="@@asset-dialog.required">Ponle un nombre</mat-error>
          }
        </mat-form-field>
        <div class="row">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@assets.type">Tipo</mat-label>
            <mat-select formControlName="type" (selectionChange)="onTypeChange($event.value)">
              @for (t of types; track t) {
                <mat-option [value]="t">{{ typeLabels[t] }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@assets.liquidity">Liquidez</mat-label>
            <mat-select formControlName="liquidity">
              @for (l of liquidities; track l) {
                <mat-option [value]="l">{{ liquidityLabels[l] }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        </div>
        <div class="row">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@assets.currency">Moneda</mat-label>
            <mat-select formControlName="currency">
              <mat-option value="BRL">BRL</mat-option>
              <mat-option value="USD">USD</mat-option>
            </mat-select>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@assets.value">Valor</mat-label>
            <span matTextPrefix>{{ form.controls.currency.value === 'USD' ? 'US$' : 'R$' }}&nbsp;</span>
            <input matInput type="number" inputmode="decimal" min="0" step="0.01" formControlName="value" />
            @if (form.controls.type.value === 'DEBT') {
              <mat-hint i18n="@@assets.debtHint">Las deudas se guardan en negativo</mat-hint>
            }
            @if (form.controls.value.invalid) {
              <mat-error i18n="@@assets.valueError">Valor inválido</mat-error>
            }
          </mat-form-field>
        </div>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" i18n="@@common.save">Guardar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .fields { display: flex; flex-direction: column; gap: 12px; padding-top: 8px !important; }
    .row { display: flex; flex-wrap: wrap; gap: 12px; > * { flex: 1 1 160px; min-width: 0; } }
  `,
})
export class AssetDialog {
  protected readonly data = inject<AssetDialogData>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject<MatDialogRef<AssetDialog, AssetInput>>(MatDialogRef);

  protected readonly types = ASSET_TYPES;
  protected readonly liquidities = LIQUIDITIES;
  protected readonly typeLabels = ASSET_TYPE_LABELS;
  protected readonly liquidityLabels = LIQUIDITY_LABELS;

  readonly form = new FormGroup({
    name: new FormControl(this.data.asset?.name ?? '', { nonNullable: true, validators: [Validators.required] }),
    type: new FormControl<AssetType>(this.data.asset?.type ?? 'CASH', { nonNullable: true }),
    liquidity: new FormControl<Liquidity>(this.data.asset?.liquidity ?? 'HIGH', { nonNullable: true }),
    currency: new FormControl<CurrencyCode>(this.data.asset?.currency ?? 'BRL', { nonNullable: true }),
    value: new FormControl(Math.abs(this.data.asset?.value ?? 0), {
      nonNullable: true,
      validators: [Validators.required, Validators.min(0)],
    }),
  });

  onTypeChange(type: AssetType): void {
    const liquidity = this.form.controls.liquidity;
    if (type === 'DEBT') liquidity.setValue('DEBT');
    else if (liquidity.value === 'DEBT') liquidity.setValue('HIGH');
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close(toAssetInput(this.form.getRawValue()));
  }
}
