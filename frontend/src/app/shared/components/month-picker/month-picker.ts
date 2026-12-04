import { ChangeDetectionStrategy, Component, computed, model } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { shiftYearMonth } from '../../utils/format';

/** Previous / next month selector bound with `[(month)]` (`YYYY-MM`). */
@Component({
  selector: 'app-month-picker',
  imports: [MatButtonModule, MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button mat-icon-button type="button" (click)="shift(-1)" aria-label="Mes anterior" i18n-aria-label="@@month.prev">
      <mat-icon>chevron_left</mat-icon>
    </button>
    <span class="label" aria-live="polite">{{ label() }}</span>
    <button mat-icon-button type="button" (click)="shift(1)" aria-label="Mes siguiente" i18n-aria-label="@@month.next">
      <mat-icon>chevron_right</mat-icon>
    </button>
  `,
  styles: `
    :host { display: inline-flex; align-items: center; gap: 4px; }
    .label { min-width: 9.5em; text-align: center; font: var(--mat-sys-title-medium); }
  `,
})
export class MonthPicker {
  readonly month = model.required<string>();

  protected readonly label = computed(() => {
    const [y, m] = this.month().split('-').map(Number);
    const text = new Intl.DateTimeFormat('es', { month: 'long', year: 'numeric' }).format(new Date(y, m - 1, 1));
    return text.charAt(0).toUpperCase() + text.slice(1);
  });

  shift(delta: number): void {
    this.month.update((m) => shiftYearMonth(m, delta));
  }
}
