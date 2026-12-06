import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Goal } from '../../core/models';

/** Returns the signed amount: positive = deposit, negative = withdrawal. */
@Component({
  selector: 'app-contribution-dialog',
  // FormsModule gives the <form> an NgForm, so (ngSubmit) runs instead of a native page reload.
  imports: [FormsModule, ReactiveFormsModule, MatDialogModule, MatButtonModule, MatButtonToggleModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ goal.name }}</h2>
    <form (ngSubmit)="save()">
      <mat-dialog-content class="fields">
        <mat-button-toggle-group [formControl]="direction" aria-label="Tipo de movimiento" i18n-aria-label="@@goals.direction">
          <mat-button-toggle value="in" i18n="@@goals.deposit">Aportar</mat-button-toggle>
          <mat-button-toggle value="out" i18n="@@goals.withdraw">Retirar</mat-button-toggle>
        </mat-button-toggle-group>
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label i18n="@@goals.amount">Monto</mat-label>
          <span matTextPrefix>{{ goal.currency === 'USD' ? 'US$' : 'R$' }}&nbsp;</span>
          <input matInput type="number" inputmode="decimal" min="0.01" step="0.01" [formControl]="amount" data-testid="contribution-amount" />
          @if (goal.monthlyNeeded) {
            <mat-hint i18n="@@goals.suggested">Sugerido por mes: {{ goal.monthlyNeeded }}</mat-hint>
          }
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" data-testid="contribution-save" i18n="@@common.save">Guardar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `.fields { display: flex; flex-direction: column; gap: 16px; padding-top: 8px !important; }`,
})
export class ContributionDialog {
  protected readonly goal = inject<Goal>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject<MatDialogRef<ContributionDialog, number>>(MatDialogRef);

  readonly direction = new FormControl<'in' | 'out'>('in', { nonNullable: true });
  readonly amount = new FormControl<number | null>(this.goal.monthlyNeeded, [Validators.required, Validators.min(0.01)]);

  save(): void {
    const value = this.amount.value;
    if (this.amount.invalid || !value) {
      this.amount.markAsTouched();
      return;
    }
    const rounded = Math.round(value * 100) / 100;
    this.dialogRef.close(this.direction.value === 'out' ? -rounded : rounded);
  }
}
