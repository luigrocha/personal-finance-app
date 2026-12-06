import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormArray, FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { CurrencyCode, Trip, TripInput } from '../../core/models';

type LineForm = FormGroup<{ id: FormControl<number | null>; name: FormControl<string>; limit: FormControl<number | null> }>;

/** Suggested lines for a new trip (editable). */
export const DEFAULT_TRIP_LINES = ['Comida y salidas', 'Transporte', 'Regalos', 'Imprevistos'];

@Component({
  selector: 'app-trip-dialog',
  imports: [ReactiveFormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>
      @if (trip) {
        <span i18n="@@trips.edit">Editar viaje</span>
      } @else {
        <span i18n="@@trips.new">Nuevo viaje</span>
      }
    </h2>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-dialog-content class="fields">
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@trips.name">Nombre</mat-label>
          <input matInput formControlName="name" maxlength="120" data-testid="trip-name" />
        </mat-form-field>
        <div class="row">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@trips.start">Desde</mat-label>
            <input matInput type="date" formControlName="startDate" data-testid="trip-start" />
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@trips.end">Hasta</mat-label>
            <input matInput type="date" formControlName="endDate" data-testid="trip-end" />
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic" class="cur">
            <mat-label i18n="@@trips.currency">Moneda</mat-label>
            <mat-select formControlName="currency">
              <mat-option value="USD">USD</mat-option>
              <mat-option value="BRL">BRL</mat-option>
            </mat-select>
          </mat-form-field>
        </div>
        @if (form.hasError('range')) {
          <p class="error" role="alert" i18n="@@trips.rangeError">La fecha de regreso no puede ser antes de la de salida.</p>
        }
        <h3 i18n="@@trips.lines">Presupuesto por rubro</h3>
        <div formArrayName="lines" class="lines">
          @for (line of lines.controls; track line; let i = $index) {
            <div class="line" [formGroupName]="i">
              <mat-form-field appearance="outline" subscriptSizing="dynamic">
                <mat-label i18n="@@trips.lineName">Rubro</mat-label>
                <input matInput formControlName="name" maxlength="120" [attr.data-testid]="'line-name-' + i" />
              </mat-form-field>
              <mat-form-field appearance="outline" subscriptSizing="dynamic" class="limit">
                <mat-label i18n="@@trips.lineLimit">Tope</mat-label>
                <input matInput type="number" inputmode="decimal" min="0.01" step="0.01" formControlName="limit" [attr.data-testid]="'line-limit-' + i" />
              </mat-form-field>
              <button mat-icon-button type="button" (click)="removeLine(i)" [disabled]="lines.length === 1" aria-label="Quitar rubro" i18n-aria-label="@@trips.removeLine">
                <mat-icon>close</mat-icon>
              </button>
            </div>
          }
        </div>
        <button mat-button type="button" (click)="addLine()"><mat-icon>add</mat-icon><span i18n="@@trips.addLine">Agregar rubro</span></button>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" data-testid="trip-save" i18n="@@common.save">Guardar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .fields { display: flex; flex-direction: column; gap: 4px; padding-top: 8px !important; }
    .row { display: flex; flex-wrap: wrap; gap: 12px; > * { flex: 1 1 140px; min-width: 0; } .cur { flex: 0 1 110px; } }
    h3 { font: var(--mat-sys-title-small); margin: 8px 0 4px; }
    .line { display: flex; gap: 8px; align-items: center; > mat-form-field { flex: 1; } .limit { flex: 0 1 130px; } }
    .error { color: var(--pf-negative); margin: 0; font: var(--mat-sys-body-small); }
  `,
})
export class TripDialog {
  protected readonly trip = inject<Trip | null>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<TripDialog, TripInput>>(MatDialogRef);

  readonly lines = new FormArray<LineForm>(
    this.trip ? this.trip.lines.map((l) => this.lineForm(l.id, l.name, l.limit)) : DEFAULT_TRIP_LINES.map((n) => this.lineForm(null, n, null)),
  );
  readonly form = new FormGroup(
    {
      name: new FormControl(this.trip?.name ?? '', { nonNullable: true, validators: [Validators.required] }),
      startDate: new FormControl(this.trip?.startDate ?? '', { nonNullable: true, validators: [Validators.required] }),
      endDate: new FormControl(this.trip?.endDate ?? '', { nonNullable: true, validators: [Validators.required] }),
      currency: new FormControl<CurrencyCode>(this.trip?.currency ?? 'USD', { nonNullable: true }),
      lines: this.lines,
    },
    {
      validators: (g) => {
        const v = (g as FormGroup).getRawValue() as { startDate: string; endDate: string };
        return v.startDate && v.endDate && v.endDate < v.startDate ? { range: true } : null;
      },
    },
  );

  private lineForm(id: number | null, name: string, limit: number | null): LineForm {
    return new FormGroup({
      id: new FormControl<number | null>(id),
      name: new FormControl(name, { nonNullable: true, validators: [Validators.required] }),
      limit: new FormControl<number | null>(limit, [Validators.required, Validators.min(0.01)]),
    });
  }

  addLine(): void {
    this.lines.push(this.lineForm(null, '', null));
  }

  removeLine(i: number): void {
    this.lines.removeAt(i);
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.ref.close({
      name: v.name.trim(),
      startDate: v.startDate,
      endDate: v.endDate,
      currency: v.currency,
      lines: v.lines.map((l) => ({ id: l.id, name: l.name.trim(), limit: Math.round((l.limit ?? 0) * 100) / 100 })),
    });
  }
}
