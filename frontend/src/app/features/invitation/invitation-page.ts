import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { InvitationsApi } from '../../core/api/invitations.api';
import { AuthService } from '../../core/auth/auth.service';
import { InvitationPreview, SpaceRole } from '../../core/models';
import { SpaceService } from '../../core/services/space.service';

/** Same texts (and i18n ids) as the members page; features do not import each other. */
const ROLE_LABELS: Record<SpaceRole, string> = {
  OWNER: $localize`:@@members.role.OWNER:Propietario`,
  ADMIN: $localize`:@@members.role.ADMIN:Administrador`,
  EDITOR: $localize`:@@members.role.EDITOR:Editor`,
  VIEWER: $localize`:@@members.role.VIEWER:Lector`,
};

/** What the page shows besides the preview. */
export type InvitationProblem = 'not-found' | 'expired' | 'used' | 'wrong-email' | 'member' | 'error';

/** Maps an API error of preview/accept to a page state (ADR 0013: 404 unknown/revoked, 410 expired/used...). */
export function problemOf(error: unknown): { kind: InvitationProblem; invitedEmail?: string } {
  if (!(error instanceof HttpErrorResponse)) return { kind: 'error' };
  const body = (typeof error.error === 'object' && error.error) || {};
  switch (error.status) {
    case 404:
      return { kind: 'not-found' };
    case 410:
      return { kind: body.reason === 'EXPIRED' ? 'expired' : 'used' };
    case 403:
      return { kind: 'wrong-email', invitedEmail: body.invitedEmail };
    case 409:
      return { kind: 'member' };
    default:
      return { kind: 'error' };
  }
}

/**
 * `/invitacion/:token`: the invitee's side. Needs a session (the auth guard sends anonymous users to
 * `/login?returnUrl=/invitacion/…`) but no space. Shows who invites to which space and role; "Aceptar" joins it,
 * makes it the active space and goes home; "Rechazar" just leaves (nothing is stored).
 */
@Component({
  selector: 'app-invitation-page',
  imports: [DatePipe, MatButtonModule, MatIconModule, MatProgressSpinnerModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card invitation" aria-live="polite">
      @if (loading()) {
        <mat-spinner diameter="32" aria-label="Cargando invitación" i18n-aria-label="@@invitation.loading" />
      } @else if (problem(); as p) {
        <div class="state" [attr.data-testid]="'invitation-' + p">
          @if (p === 'member') {
            <mat-icon aria-hidden="true">group</mat-icon>
          } @else {
            <mat-icon aria-hidden="true">error</mat-icon>
          }
          @switch (p) {
            @case ('expired') {
              <h1 i18n="@@invitation.expiredTitle">Esta invitación expiró</h1>
              <p i18n="@@invitation.expired">Las invitaciones valen 7 días. Pide a quien te invitó que te envíe una nueva.</p>
            }
            @case ('used') {
              <h1 i18n="@@invitation.usedTitle">Esta invitación ya se usó</h1>
              <p i18n="@@invitation.used">Cada enlace sirve una sola vez. Si no fuiste tú, pide una nueva invitación.</p>
            }
            @case ('wrong-email') {
              <h1 i18n="@@invitation.wrongEmailTitle">Esta invitación es para otra cuenta</h1>
              <p>
                <span i18n="@@invitation.wrongEmail">Fue enviada a {{ invitedEmail() ?? preview()?.email }} y entraste como <strong>{{ userEmail() }}</strong>.</span>
              </p>
              <button mat-flat-button type="button" (click)="switchAccount()" data-testid="switch-account">
                <mat-icon>logout</mat-icon>
                <span i18n="@@invitation.switchAccount">Cerrar sesión y entrar con otra cuenta</span>
              </button>
            }
            @case ('member') {
              <h1 i18n="@@invitation.memberTitle">Ya eres miembro de este espacio</h1>
              <p i18n="@@invitation.member">Puedes elegirlo en el selector de espacios.</p>
            }
            @case ('not-found') {
              <h1 i18n="@@invitation.notFoundTitle">Invitación no encontrada</h1>
              <p i18n="@@invitation.notFound">El enlace no es válido o la invitación fue revocada.</p>
            }
            @default {
              <h1 i18n="@@invitation.errorTitle">No se pudo abrir la invitación</h1>
              <p i18n="@@invitation.error">Inténtalo de nuevo en unos minutos.</p>
            }
          }
          @if (p !== 'wrong-email') {
            <button mat-button type="button" (click)="goHome()" data-testid="invitation-home" i18n="@@invitation.home">Ir al inicio</button>
          }
        </div>
      } @else if (preview(); as inv) {
        <div class="state" data-testid="invitation-preview">
          <mat-icon aria-hidden="true">mail</mat-icon>
          <h1 data-testid="invitation-headline" i18n="@@invitation.headline">{{ inviter() }} te invita a «{{ inv.spaceName }}» como {{ roleLabels[inv.role] }}</h1>
          <p class="muted" i18n="@@invitation.details">Para {{ inv.email }} · expira el {{ inv.expiresAt | date: 'dd/MM/yyyy' }}</p>
          <div class="actions">
            <button mat-button type="button" (click)="goHome()" [disabled]="accepting()" data-testid="invitation-decline" i18n="@@invitation.decline">Rechazar</button>
            <button mat-flat-button type="button" (click)="accept()" [disabled]="accepting()" data-testid="invitation-accept" i18n="@@invitation.accept">Aceptar</button>
          </div>
        </div>
      }
    </section>
  `,
  styles: `
    .invitation { max-width: 560px; margin: 32px auto; padding: 24px; }
    .state { display: flex; flex-direction: column; align-items: center; gap: 12px; text-align: center; }
    .state mat-icon { font-size: 40px; width: 40px; height: 40px; color: var(--mat-sys-primary); }
    h1 { font: var(--mat-sys-title-large); }
    p { margin: 0; overflow-wrap: anywhere; }
    .actions { display: flex; gap: 8px; justify-content: center; flex-wrap: wrap; }
    mat-spinner { margin: 24px auto; }
  `,
})
export class InvitationPage {
  private readonly api = inject(InvitationsApi);
  private readonly auth = inject(AuthService);
  private readonly spaces = inject(SpaceService);
  private readonly router = inject(Router);

  /** Route parameter (component input binding). */
  readonly token = input.required<string>();

  protected readonly roleLabels = ROLE_LABELS;
  readonly loading = signal(true);
  readonly accepting = signal(false);
  readonly preview = signal<InvitationPreview | null>(null);
  readonly problem = signal<InvitationProblem | null>(null);
  readonly invitedEmail = signal<string | undefined>(undefined);
  readonly userEmail = computed(() => this.auth.user()?.email ?? '');
  readonly inviter = computed(() => this.preview()?.invitedBy ?? $localize`:@@invitation.someone:Alguien`);

  constructor() {
    effect(() => {
      const token = this.token();
      untracked(() => this.load(token));
    });
  }

  accept(): void {
    this.accepting.set(true);
    this.api
      .accept(this.token())
      .pipe(finalize(() => this.accepting.set(false)))
      .subscribe({
        next: (space) => {
          this.spaces.load().subscribe(() => {
            this.spaces.select(space.id);
            void this.router.navigateByUrl('/');
          });
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  goHome(): void {
    void this.router.navigateByUrl('/');
  }

  /** Logs out and comes back here after logging in with the invited account. */
  async switchAccount(): Promise<void> {
    const back = `/invitacion/${this.token()}`;
    try {
      await this.auth.logout();
    } finally {
      await this.router.navigate(['/login'], { queryParams: { returnUrl: back } });
    }
  }

  private load(token: string): void {
    this.loading.set(true);
    this.problem.set(null);
    this.api
      .preview(token)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({ next: (p) => this.preview.set(p), error: (error: unknown) => this.fail(error) });
  }

  private fail(error: unknown): void {
    const { kind, invitedEmail } = problemOf(error);
    this.invitedEmail.set(invitedEmail);
    this.problem.set(kind);
  }
}
