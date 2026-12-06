import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RecurringCharge } from '../../core/models';

/** Asks for the price of the cheaper plan; closes with { newAmount, note }. */
@Component({
  selector: 'app-downgrade-dialog',
  imports: [FormsModule, ReactiveFormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title i18n="@@rec.downgradeTitle">Bajar de plan: {{ charge.name }}</h2>
    <form (ngSubmit)="save()">
      <mat-dialog-content class="fields">
        <p class="muted" i18n="@@rec.downgradeNow">Hoy pagas {{ charge.amount }} {{ charge.currency }} al mes.</p>
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@rec.newPrice">Precio del plan nuevo</mat-label>
          <span matTextPrefix>{{ charge.currency === 'USD' ? 'US$' : 'R$' }}&nbsp;</span>
          <input matInput type="number" inputmode="decimal" min="0" step="0.01" [formControl]="amount" data-testid="downgrade-amount" />
        </mat-form-field>
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@rec.note">Nota (opcional)</mat-label>
          <input matInput [formControl]="note" maxlength="255" />
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" data-testid="downgrade-save" i18n="@@common.save">Guardar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `.fields { display: flex; flex-direction: column; gap: 8px; padding-top: 8px !important; }`,
})
export class DowngradeDialog {
  protected readonly charge = inject<RecurringCharge>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DowngradeDialog, { newAmount: number; note: string | null }>>(MatDialogRef);
  readonly amount = new FormControl<number | null>(this.charge.decision?.newAmount ?? null, [Validators.required, Validators.min(0)]);
  readonly note = new FormControl(this.charge.decision?.note ?? '', { nonNullable: true });

  save(): void {
    const v = this.amount.value;
    if (this.amount.invalid || v == null || v >= this.charge.amount) {
      this.amount.setErrors({ min: true });
      this.amount.markAsTouched();
      return;
    }
    this.ref.close({ newAmount: Math.round(v * 100) / 100, note: this.note.value.trim() || null });
  }
}
