import { ChangeDetectionStrategy, Component, inject, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { PersonaKey } from './personas';
import { PersonaService } from './persona.service';

/**
 * Demo only, on /login: "Entrar a la demo como…" Dueño / Editor / Lector. Emits `entered` once the persona is
 * active, so the page can navigate. Loaded with `@defer`, never in real builds.
 */
@Component({
  selector: 'app-persona-picker',
  imports: [MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (persona.available) {
      <fieldset class="as" [disabled]="persona.busy()">
        <legend i18n="@@persona.enterAs">Entrar a la demo como…</legend>
        @for (p of persona.personas; track p.key) {
          <button mat-stroked-button type="button" (click)="enter(p.key)" [attr.data-testid]="'enter-as-' + p.key">
            <strong>{{ p.roleLabel }}</strong> · {{ p.displayName }}
          </button>
        }
      </fieldset>
    }
  `,
  styles: `
    .as { display: flex; flex-direction: column; gap: 8px; margin: 0; padding: 0; border: 0; }
    legend { padding: 0 0 4px; font: var(--mat-sys-title-small); }
    button { justify-content: flex-start; }
  `,
})
export class PersonaPicker {
  protected readonly persona = inject(PersonaService);
  readonly entered = output<void>();

  protected async enter(key: PersonaKey): Promise<void> {
    await this.persona.switchTo(key);
    this.entered.emit();
  }
}
