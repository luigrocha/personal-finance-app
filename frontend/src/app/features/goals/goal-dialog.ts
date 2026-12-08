import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Asset, CurrencyCode, Goal, GoalInput, GoalKind } from '../../core/models';

export interface GoalDialogData {
  goal: Goal | null;
  /** Assets that can be linked (debts excluded). */
  assets: Asset[];
}

interface GoalFormValue {
  name: string;
  kind: GoalKind;
  currency: CurrencyCode;
  targetAmount: number | null;
  targetMonths: number | null;
  targetDate: string;
  assetId: number | null;
  savedAmount: number | null;
}

/** Normalises the form into the API body: EMERGENCY sends months, SAVINGS sends an amount. */
export function toGoalInput(v: GoalFormValue): GoalInput {
  const emergency = v.kind === 'EMERGENCY';
  const round = (n: number | null) => (n == null || Number.isNaN(n) ? null : Math.round(n * 100) / 100);
  return {
    name: v.name.trim(),
    kind: v.kind,
    currency: emergency ? 'BRL' : v.currency,
    targetAmount: emergency ? null : round(v.targetAmount),
    targetMonths: emergency ? v.targetMonths : null,
    targetDate: v.targetDate ? v.targetDate : null,
    assetId: v.assetId ?? null,
    savedAmount: v.assetId || emergency ? null : (round(v.savedAmount) ?? 0),
  };
}

@Component({
  selector: 'app-goal-dialog',
  imports: [ReactiveFormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>
      @if (data.goal) {
        <span i18n="@@goals.edit">Editar meta</span>
      } @else {
        <span i18n="@@goals.new">Nueva meta</span>
      }
    </h2>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-dialog-content class="fields">
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@goals.name">Nombre</mat-label>
          <input matInput formControlName="name" maxlength="120" data-testid="goal-name" />
          @if (form.controls.name.hasError('required')) {
            <mat-error i18n="@@goal-dialog.required">Ponle un nombre a la meta</mat-error>
          }
        </mat-form-field>
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@goals.kind">Tipo</mat-label>
          <mat-select formControlName="kind" data-testid="goal-kind">
            <mat-option value="SAVINGS" i18n="@@goals.kindSavings">Ahorro para algo (monto fijo)</mat-option>
            <mat-option value="EMERGENCY" i18n="@@goals.kindEmergency">Reserva de emergencia (meses de gasto)</mat-option>
          </mat-select>
        </mat-form-field>

        @if (form.controls.kind.value === 'EMERGENCY') {
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@goals.months">Meses de gasto a cubrir</mat-label>
            <input matInput type="number" min="1" max="24" step="1" formControlName="targetMonths" data-testid="goal-months" />
            <mat-hint i18n="@@goals.monthsHint">Se calcula con el gasto de un mes normal (promedio de 3 meses), en R$.</mat-hint>
          </mat-form-field>
        } @else {
          <div class="row">
            <mat-form-field appearance="outline" subscriptSizing="dynamic">
              <mat-label i18n="@@goals.currency">Moneda</mat-label>
              <mat-select formControlName="currency">
                <mat-option value="BRL">BRL</mat-option>
                <mat-option value="USD">USD</mat-option>
              </mat-select>
            </mat-form-field>
            <mat-form-field appearance="outline" subscriptSizing="dynamic">
              <mat-label i18n="@@goals.target">Monto objetivo</mat-label>
              <span matTextPrefix>{{ prefix() }}&nbsp;</span>
              <input matInput type="number" inputmode="decimal" min="0.01" step="0.01" formControlName="targetAmount" data-testid="goal-target" />
              @if (form.controls.targetAmount.invalid) {
                <mat-error i18n="@@goals.targetError">Indica un monto mayor que cero</mat-error>
              }
            </mat-form-field>
          </div>
        }

        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@goals.date">Fecha objetivo (opcional)</mat-label>
          <input matInput type="date" formControlName="targetDate" data-testid="goal-date" />
          <mat-hint i18n="@@goals.dateHint">Con fecha, la app calcula cuánto apartar por mes.</mat-hint>
        </mat-form-field>

        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@goals.asset">Seguir el valor de un activo (opcional)</mat-label>
          <mat-select formControlName="assetId">
            <mat-option [value]="null" i18n="@@goals.noAsset">Ninguno: lo registro a mano</mat-option>
            @for (a of data.assets; track a.id) {
              <mat-option [value]="a.id">{{ a.name }}</mat-option>
            }
          </mat-select>
          @if (form.controls.kind.value === 'EMERGENCY' && !form.controls.assetId.value) {
            <mat-hint i18n="@@goals.liquidHint">Sin activo: usa todo tu dinero de liquidez alta.</mat-hint>
          }
        </mat-form-field>

        @if (form.controls.kind.value === 'SAVINGS' && !form.controls.assetId.value) {
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@goals.saved">Ya ahorrado</mat-label>
            <span matTextPrefix>{{ prefix() }}&nbsp;</span>
            <input matInput type="number" inputmode="decimal" min="0" step="0.01" formControlName="savedAmount" />
          </mat-form-field>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" data-testid="goal-save" i18n="@@common.save">Guardar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .fields { display: flex; flex-direction: column; gap: 12px; padding-top: 8px !important; }
    .row { display: flex; flex-wrap: wrap; gap: 12px; > * { flex: 1 1 160px; min-width: 0; } }
  `,
})
export class GoalDialog {
  protected readonly data = inject<GoalDialogData>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject<MatDialogRef<GoalDialog, GoalInput>>(MatDialogRef);

  private readonly g = this.data.goal;
  readonly form = new FormGroup({
    name: new FormControl(this.g?.name ?? '', { nonNullable: true, validators: [Validators.required] }),
    kind: new FormControl<GoalKind>(this.g?.kind ?? 'SAVINGS', { nonNullable: true }),
    currency: new FormControl<CurrencyCode>(this.g?.currency ?? 'BRL', { nonNullable: true }),
    targetAmount: new FormControl<number | null>(this.g && this.g.kind === 'SAVINGS' ? this.g.target : null, [Validators.min(0.01)]),
    targetMonths: new FormControl<number | null>(this.g?.targetMonths ?? 3, [Validators.min(1), Validators.max(24)]),
    targetDate: new FormControl(this.g?.targetDate ?? '', { nonNullable: true }),
    assetId: new FormControl<number | null>(this.g?.assetId ?? null),
    savedAmount: new FormControl<number | null>(this.g && this.g.savedSource === 'MANUAL' ? this.g.saved : null, [Validators.min(0)]),
  });

  protected prefix(): string {
    return this.form.controls.currency.value === 'USD' ? 'US$' : 'R$';
  }

  save(): void {
    const v = this.form.getRawValue();
    if (v.kind === 'SAVINGS' && !(v.targetAmount && v.targetAmount > 0)) {
      this.form.controls.targetAmount.setErrors({ required: true });
    }
    if (v.kind === 'EMERGENCY' && !(v.targetMonths && v.targetMonths >= 1)) {
      this.form.controls.targetMonths.setErrors({ required: true });
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close(toGoalInput(v));
  }
}
