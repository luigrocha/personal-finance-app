import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { PersonaPicker } from '../../core/demo/persona-picker';

/** /login: "Continuar con Google", the dev-login form (development only) or the demo note. */
@Component({
  selector: 'app-login-page',
  imports: [MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, PersonaPicker],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="login">
      <section class="card" aria-labelledby="login-title">
        <div class="brand">
          <mat-icon aria-hidden="true">account_balance_wallet</mat-icon>
          <h1 id="login-title" i18n="@@app.name">Finanzas personales</h1>
        </div>

        @if (error() === 'oauth') {
          <p class="error" role="alert" data-testid="login-error" i18n="@@login.oauthError">No se pudo iniciar sesión con Google. Inténtalo de nuevo.</p>
        } @else if (error() === 'not-allowed') {
          <p class="error" role="alert" data-testid="login-error" i18n="@@login.notAllowed">Esta cuenta no tiene acceso a esta instalación. Pide una invitación a quien la administra o entra con otra cuenta de Google.</p>
        }

        @if (providers.isLoading()) {
          <p class="muted" i18n="@@common.loading">Cargando…</p>
        } @else if (providers.error()) {
          <p class="error" role="alert" i18n="@@error.network">No se pudo conectar con el servidor. Revisa tu conexión.</p>
          <button mat-stroked-button type="button" (click)="providers.reload()" i18n="@@common.retry">Reintentar</button>
        } @else if (providers.value(); as p) {
          @if (p.demo) {
            <p class="note" data-testid="demo-note" i18n="@@login.demoNote">Demo: datos de ejemplo, sin login real</p>
            <section class="tour" aria-labelledby="tour-title" data-testid="demo-tour">
              <h2 id="tour-title" i18n="@@login.tourTitle">Qué probar</h2>
              <ul>
                <li i18n="@@login.tourSpaces">Cambia de <strong>espacio</strong> en la barra superior (Personal ↔ Casa compartido): cada uno tiene sus propios datos.</li>
                <li i18n="@@login.tourViewer">Entra como <strong>Lector</strong> (Bruno): todo pasa a solo lectura salvo <strong>Pagos</strong>, que Bruno puede editar por un permiso especial.</li>
                <li i18n="@@login.tourMembers">Como <strong>Propietario</strong>, abre <strong>Miembros</strong>: roles, permisos por sección y cuentas visibles.</li>
                <li i18n="@@login.tourNewcomer">Entra como <strong>Nuevo usuario</strong>: un espacio vacío y la guía de primeros pasos.</li>
              </ul>
            </section>
            <button mat-flat-button type="button" (click)="enterDemo()" class="enter-demo" data-testid="enter-demo" i18n="@@login.enterDemo">Entrar a la demo</button>
            <!-- Persona switcher: demo builds only, in its own chunk, loaded once the page is idle (keeps it off LCP). -->
            @defer (on idle) {
              <app-persona-picker (entered)="enterDemo()" />
            } @placeholder {
              <div class="persona-placeholder" aria-hidden="true"></div>
            }
          } @else {
            <p class="muted" i18n="@@login.subtitle">Inicia sesión para ver tus finanzas.</p>
            @if (p.google) {
              <button mat-flat-button type="button" class="google" (click)="google()" data-testid="login-google">
                <mat-icon aria-hidden="true">login</mat-icon>
                <span i18n="@@login.google">Continuar con Google</span>
              </button>
            }
            @if (p.devLogin) {
              <form class="dev" (submit)="devLogin($event)" data-testid="dev-login-form">
                <p class="hint" i18n="@@login.devHint">Desarrollo: entrar con un email, sin contraseña.</p>
                <mat-form-field appearance="outline" subscriptSizing="dynamic">
                  <mat-label i18n="@@login.email">Email</mat-label>
                  <input matInput type="email" name="email" autocomplete="email" required [value]="email()" (input)="email.set($any($event.target).value)" data-testid="dev-login-email" />
                </mat-form-field>
                <button mat-stroked-button type="submit" [disabled]="busy() || !validEmail()" data-testid="dev-login-submit" i18n="@@login.devSubmit">Entrar (desarrollo)</button>
              </form>
            }
            @if (!p.google && !p.devLogin) {
              <p class="error" i18n="@@login.noProviders">No hay ningún método de inicio de sesión configurado en el servidor.</p>
            }
          }
        }
      </section>
    </main>
  `,
  styles: `
    /* Same height as the persona picker it stands in for, so nothing moves when it loads. */
    .persona-placeholder { height: 224px; }
    /* Touch target (critique F14): the main demo action is 48 px tall. */
    .enter-demo { height: 48px; }
    /* Top-aligned, not centred: the card grows when the login options arrive, and a centred card would jump up (CLS). */
    .login { min-height: 100vh; display: grid; place-items: start center; padding: max(24px, 8vh) 24px 24px; box-sizing: border-box; background: var(--mat-sys-surface-container-low); }
    .card { width: min(420px, 100%); display: flex; flex-direction: column; gap: 16px; padding: 32px 24px; border-radius: 24px; background: var(--mat-sys-surface); box-shadow: var(--mat-sys-level1); }
    .brand { display: flex; align-items: center; gap: 10px; color: var(--mat-sys-primary); }
    .brand mat-icon { font-size: 32px; width: 32px; height: 32px; }
    h1 { margin: 0; font: var(--mat-sys-headline-small); }
    .muted, .hint { margin: 0; color: var(--mat-sys-on-surface-variant); }
    .hint { font: var(--mat-sys-body-small); }
    .note { margin: 0; padding: 12px 16px; border-radius: 12px; background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); }
    .error { margin: 0; color: var(--mat-sys-error); }
    .tour h2 { margin: 0 0 4px; font: var(--mat-sys-title-small); }
    .tour ul { margin: 0; padding-left: 20px; display: flex; flex-direction: column; gap: 4px; font: var(--mat-sys-body-medium); color: var(--mat-sys-on-surface-variant); }
    .dev { display: flex; flex-direction: column; gap: 8px; padding-top: 8px; border-top: 1px solid var(--mat-sys-outline-variant); }
  `,
})
export class LoginPage {
  /** Query params (router input binding). */
  readonly returnUrl = input<string>();
  readonly error = input<string>();

  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly providers = rxResource({ stream: () => this.auth.providers() });
  protected readonly email = signal('');
  protected readonly busy = signal(false);
  protected readonly validEmail = computed(() => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(this.email().trim()));

  private target(): string {
    const url = this.returnUrl();
    return url && url.startsWith('/') && !url.startsWith('/login') ? url : '/';
  }

  protected google(): void {
    void this.auth.loginWithGoogle(this.target());
  }

  protected devLogin(event: Event): void {
    event.preventDefault();
    if (!this.validEmail() || this.busy()) return;
    this.busy.set(true);
    this.auth.devLogin(this.email().trim()).subscribe({
      next: () => void this.router.navigateByUrl(this.target()),
      error: () => this.busy.set(false),
    });
  }

  protected enterDemo(): void {
    this.auth.reset();
    void this.router.navigateByUrl(this.target());
  }
}
