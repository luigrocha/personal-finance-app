import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { PersonaService } from './persona.service';

/**
 * Demo only: a strip under the toolbar while the demo is seen as another persona, with the way back. Loaded with
 * `@defer` from the shell, so real builds never download it. The status text is a live region that always exists,
 * so screen readers announce the switch.
 */
@Component({
  selector: 'app-persona-banner',
  imports: [MatButtonModule, MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="persona-banner" [class.shown]="persona.impersonating()" data-testid="persona-banner-region">
      <p class="text" role="status">
        @if (persona.impersonating()) {
          <mat-icon aria-hidden="true">visibility</mat-icon>
          <span data-testid="persona-banner" i18n="@@persona.viewingAs">Viendo como <strong>{{ persona.current().displayName }}</strong> ({{ persona.current().roleLabel }})</span>
        }
      </p>
      @if (persona.impersonating()) {
        <button mat-button type="button" (click)="back()" [disabled]="persona.busy()" data-testid="persona-reset" i18n="@@persona.backToOwner">Volver a Propietario</button>
      }
    </div>
  `,
  styles: `
    .persona-banner.shown {
      display: flex; align-items: center; gap: 8px; padding: 2px 4px 2px 16px;
      background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container);
      border-bottom: 1px solid var(--mat-sys-outline-variant);
    }
    .text { flex: 1 1 auto; min-width: 0; display: flex; align-items: center; gap: 8px; margin: 0; font: var(--mat-sys-body-medium); }
    .text span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .text mat-icon { flex: none; font-size: 20px; width: 20px; height: 20px; }
    button { flex: none; --mat-button-text-label-text-color: var(--mat-sys-on-secondary-container); }
    @media (max-width: 599.98px) {
      .persona-banner.shown { padding-left: 12px; }
      .text { font: var(--mat-sys-body-small); }
      .text mat-icon { display: none; }
    }
    /* The live region must stay in the accessibility tree even while hidden. */
    .persona-banner:not(.shown) { height: 0; overflow: hidden; }
  `,
})
export class PersonaBanner {
  protected readonly persona = inject(PersonaService);

  protected back(): void {
    void this.persona.switchTo('owner');
  }
}
