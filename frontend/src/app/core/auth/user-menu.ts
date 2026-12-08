import { ChangeDetectionStrategy, Component, afterNextRender, inject, input, output, viewChild } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule, MatMenuTrigger } from '@angular/material/menu';
import { Router } from '@angular/router';
import { CurrentUser } from '../models';
import { PersonaService } from '../demo/persona.service';
import { PersonaKey } from '../demo/personas';
import { AuthService } from './auth.service';
import { initials } from './initials';

/**
 * Account menu of the toolbar. Loaded with `@defer (on interaction)` from the shell, because MatMenu pulls the
 * CDK overlay into whatever bundle imports it; `openOnInit` opens it right away for the click that loaded it.
 */
@Component({
  selector: 'app-user-menu',
  imports: [MatButtonModule, MatMenuModule, MatIconModule, MatDividerModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button
      type="button"
      class="avatar-btn"
      [matMenuTriggerFor]="menu"
      data-testid="user-menu"
      aria-label="Cuenta de usuario"
      i18n-aria-label="@@auth.accountMenu"
    >
      @if (user().avatarUrl; as src) {
        <img [src]="src" alt="" referrerpolicy="no-referrer" width="32" height="32" />
      } @else {
        <span aria-hidden="true">{{ initials(user().displayName) }}</span>
      }
    </button>
    <mat-menu #menu="matMenu" xPosition="before">
      <div class="who" data-testid="user-menu-who">
        <strong>{{ user().displayName }}</strong>
        @if (user().email; as email) {
          <span class="muted">{{ email }}</span>
        }
      </div>
      <mat-divider />
      @if (persona.available) {
        <div class="group-label" id="persona-label" i18n="@@persona.viewAs">Ver la demo como</div>
        <div role="group" aria-labelledby="persona-label">
          @for (p of persona.personas; track p.key) {
            <button
              mat-menu-item
              type="button"
              role="menuitemradio"
              [attr.aria-checked]="persona.current().key === p.key"
              (click)="switchPersona(p.key)"
              [attr.data-testid]="'persona-' + p.key"
            >
              <mat-icon>{{ persona.current().key === p.key ? 'radio_button_checked' : 'radio_button_unchecked' }}</mat-icon>
              <span>{{ p.roleLabel }} ({{ p.displayName }})</span>
            </button>
          }
        </div>
        <mat-divider />
      }
      <!-- The "?" sheet had no visible way in (design critique N10). -->
      <button mat-menu-item type="button" (click)="help.emit()" data-testid="open-shortcuts">
        <mat-icon>keyboard</mat-icon>
        <span i18n="@@app.shortcuts">Atajos de teclado</span>
        <kbd class="key" aria-hidden="true">?</kbd>
      </button>
      <button mat-menu-item type="button" (click)="logout()" data-testid="logout">
        <mat-icon>logout</mat-icon>
        @if (demo()) {
          <span i18n="@@auth.exitDemo">Salir</span>
        } @else {
          <span i18n="@@auth.logout">Cerrar sesión</span>
        }
      </button>
    </mat-menu>
  `,
  styles: `
    .who { display: flex; flex-direction: column; gap: 2px; padding: 8px 16px 12px; max-width: 260px; }
    .who strong { font: var(--mat-sys-title-small); overflow: hidden; text-overflow: ellipsis; }
    .group-label { padding: 8px 16px 4px; font: var(--mat-sys-label-medium); color: var(--mat-sys-on-surface-variant); }
    .key { margin-inline-start: 12px; padding: 0 6px; border: 1px solid var(--mat-sys-outline-variant); border-radius: 4px; font: var(--mat-sys-label-small); color: var(--mat-sys-on-surface-variant); }
    .who .muted { font: var(--mat-sys-body-small); color: var(--mat-sys-on-surface-variant); overflow: hidden; text-overflow: ellipsis; }
  `,
})
export class UserMenu {
  readonly user = input.required<CurrentUser>();
  readonly demo = input(false);
  /** Open the menu as soon as it is rendered (the click that loaded it). */
  readonly openOnInit = input(false);
  /** "Atajos de teclado": the shell opens the shortcuts sheet. */
  readonly help = output<void>();

  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly trigger = viewChild.required(MatMenuTrigger);
  protected readonly initials = initials;
  /** Demo only (inert without the mock backend). */
  protected readonly persona = inject(PersonaService);

  constructor() {
    afterNextRender(() => {
      if (this.openOnInit()) this.trigger().openMenu();
    });
  }

  protected switchPersona(key: PersonaKey): void {
    void this.persona.switchTo(key);
  }

  protected async logout(): Promise<void> {
    try {
      await this.auth.logout();
    } finally {
      await this.router.navigate(['/login']);
    }
  }
}
