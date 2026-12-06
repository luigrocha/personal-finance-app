import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule } from '@angular/material/dialog';
import { NAV_ITEMS } from '../../nav-items';

/** List of keyboard shortcuts (opened with "?"). Loaded on demand. */
@Component({
  selector: 'app-shortcuts-dialog',
  imports: [MatDialogModule, MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title i18n="@@shortcuts.title">Atajos de teclado</h2>
    <mat-dialog-content>
      <p class="muted" i18n="@@shortcuts.intro">Pulsa <kbd>g</kbd> y luego la letra para ir a una sección.</p>
      <table>
        <tbody>
          @for (item of items; track item.path) {
            <tr>
              <td><kbd>g</kbd> <kbd>{{ item.key }}</kbd></td>
              <td>{{ item.label }}</td>
            </tr>
          }
          <tr>
            <td><kbd>?</kbd></td>
            <td i18n="@@shortcuts.help">Esta ayuda</td>
          </tr>
        </tbody>
      </table>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" mat-dialog-close i18n="@@common.close">Cerrar</button>
    </mat-dialog-actions>
  `,
  styles: `
    table { border-collapse: collapse; width: 100%; }
    td { padding: 6px 8px; border-bottom: 1px solid var(--mat-sys-outline-variant); }
    td:first-child { white-space: nowrap; width: 1%; }
    kbd {
      display: inline-block; min-width: 22px; padding: 1px 6px; border-radius: 6px; text-align: center;
      border: 1px solid var(--mat-sys-outline-variant); background: var(--mat-sys-surface-container); font: var(--mat-sys-label-medium);
    }
  `,
})
export class ShortcutsDialog {
  protected readonly items = NAV_ITEMS;
}
