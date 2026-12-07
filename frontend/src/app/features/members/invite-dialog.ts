import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { finalize } from 'rxjs';
import { InvitationsApi } from '../../core/api/invitations.api';
import { Account, AccountScope, Invitation, InvitationCreate, SpaceRole } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { ROLE_LABELS, SCOPE_LABELS } from './labels';

export interface InviteDialogData {
  spaceName: string;
  /** Roles the person inviting may grant (ADR 0013). */
  roles: SpaceRole[];
  /** Accounts the person inviting sees (the only ones they can share). */
  accounts: Account[];
  /** False when the person inviting is limited to some accounts: they cannot grant "all accounts". */
  canGrantAll: boolean;
}

/**
 * "Invitar": email, role and optional accounts; on success shows the link (only shown once) with a copy button.
 * Closes with the created invitation, or undefined.
 */
@Component({
  selector: 'app-invite-dialog',
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatIconModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title i18n="@@invite.title">Invitar a «{{ data.spaceName }}»</h2>
    @if (created(); as inv) {
      <mat-dialog-content class="fields" data-testid="invite-result">
        <p i18n="@@invite.ready">Invitación creada para <strong>{{ inv.email }}</strong>. Comparte este enlace; solo se muestra ahora.</p>
        <div class="link-row">
          <mat-form-field appearance="outline" subscriptSizing="dynamic" class="link">
            <mat-label i18n="@@invite.link">Enlace de invitación</mat-label>
            <input #linkInput matInput readonly [value]="inv.link" data-testid="invite-link" (focus)="linkInput.select()" />
          </mat-form-field>
          <button mat-flat-button type="button" (click)="copy()" data-testid="copy-link">
            <mat-icon>content_copy</mat-icon>
            @if (copied()) {
              <span i18n="@@invite.copied">Copiado</span>
            } @else {
              <span i18n="@@invite.copy">Copiar</span>
            }
          </button>
        </div>
        <p class="muted" data-testid="invite-expiry" i18n="@@invite.expires">Expira el {{ inv.expiresAt | date: 'dd/MM' }}. Solo puede aceptarla quien inicie sesión con ese email.</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-flat-button type="button" (click)="ref.close(inv)" data-testid="invite-done" i18n="@@invite.done">Listo</button>
      </mat-dialog-actions>
    } @else {
      <form [formGroup]="form" (ngSubmit)="send()">
        <mat-dialog-content class="fields">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@invite.email">Email</mat-label>
            <input matInput type="email" formControlName="email" autocomplete="off" maxlength="254" data-testid="invite-email" />
            @if (form.controls.email.touched && form.controls.email.invalid) {
              <mat-error i18n="@@invite.emailInvalid">Escribe un email válido</mat-error>
            }
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label i18n="@@members.roleLabel">Rol</mat-label>
            <select matNativeControl formControlName="role" data-testid="invite-role">
              @for (r of data.roles; track r) {
                <option [value]="r">{{ roleLabels[r] }}</option>
              }
            </select>
          </mat-form-field>
          @if (form.controls.role.value !== 'OWNER') {
            <fieldset class="scope">
              <legend i18n="@@members.accountsLegend">Cuentas visibles</legend>
              @if (data.canGrantAll) {
                <mat-checkbox [checked]="scope() === 'SELECTED'" (change)="scope.set($event.checked ? 'SELECTED' : 'ALL')" data-testid="invite-limit">
                  {{ scopeLabels.SELECTED }}
                </mat-checkbox>
              }
              @if (scope() === 'SELECTED') {
                <div class="accounts">
                  @for (a of data.accounts; track a.id) {
                    <mat-checkbox [checked]="selected().has(a.id)" (change)="toggle(a.id, $event.checked)" [attr.data-testid]="'invite-account-' + a.id">{{ a.name }}</mat-checkbox>
                  } @empty {
                    <p class="muted" i18n="@@members.noAccounts">Este espacio no tiene cuentas.</p>
                  }
                </div>
              } @else {
                <p class="muted" i18n="@@invite.allAccounts">Verá todas las cuentas del espacio.</p>
              }
            </fieldset>
          }
        </mat-dialog-content>
        <mat-dialog-actions align="end">
          <button mat-button type="button" mat-dialog-close i18n="@@common.cancel">Cancelar</button>
          <button mat-flat-button type="submit" [disabled]="sending() || !valid()" data-testid="invite-send" i18n="@@invite.send">Crear invitación</button>
        </mat-dialog-actions>
      </form>
    }
  `,
  styles: `
    .fields { display: flex; flex-direction: column; gap: 12px; padding-top: 8px; min-width: min(420px, 80vw); }
    fieldset { border: 1px solid var(--mat-sys-outline-variant); border-radius: 12px; padding: 8px 16px; margin: 0; }
    legend { font: var(--mat-sys-title-small); padding: 0 4px; }
    .accounts { display: flex; flex-direction: column; }
    .link-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
    .link { flex: 1 1 240px; }
    .muted { margin: 0; }
  `,
})
export class InviteDialog {
  protected readonly data = inject<InviteDialogData>(MAT_DIALOG_DATA);
  protected readonly ref = inject<MatDialogRef<InviteDialog, Invitation | undefined>>(MatDialogRef);
  private readonly api = inject(InvitationsApi);
  private readonly notifications = inject(NotificationService);
  private readonly linkInput = viewChild<ElementRef<HTMLInputElement>>('linkInput');

  protected readonly roleLabels = ROLE_LABELS;
  protected readonly scopeLabels = SCOPE_LABELS;

  readonly form = new FormGroup({
    email: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.email] }),
    role: new FormControl<SpaceRole>(this.defaultRole(), { nonNullable: true }),
  });
  readonly scope = signal<AccountScope>(this.data.canGrantAll ? 'ALL' : 'SELECTED');
  readonly selected = signal<ReadonlySet<number>>(new Set());
  readonly sending = signal(false);
  readonly created = signal<Invitation | null>(null);
  readonly copied = signal(false);

  valid(): boolean {
    const selectionOk = this.form.controls.role.value === 'OWNER' || this.scope() === 'ALL' || this.selected().size > 0;
    return this.form.valid && selectionOk;
  }

  toggle(id: number, checked: boolean): void {
    const next = new Set(this.selected());
    if (checked) next.add(id);
    else next.delete(id);
    this.selected.set(next);
  }

  /** The body sent to the API. */
  request(): InvitationCreate {
    const { email, role } = this.form.getRawValue();
    const body: InvitationCreate = { email: email.trim(), role };
    if (role !== 'OWNER' && this.scope() === 'SELECTED') {
      body.accountScope = 'SELECTED';
      body.accountIds = [...this.selected()].sort((a, b) => a - b);
    }
    return body;
  }

  send(): void {
    this.form.markAllAsTouched();
    if (!this.valid() || this.sending()) return;
    this.sending.set(true);
    this.api
      .create(this.request())
      .pipe(finalize(() => this.sending.set(false)))
      .subscribe({ next: (inv) => this.created.set(inv), error: () => undefined });
  }

  /** Clipboard API when available (secure context), else the old select + execCommand. */
  async copy(): Promise<void> {
    const link = this.created()?.link ?? '';
    try {
      await navigator.clipboard.writeText(link);
    } catch {
      const input = this.linkInput()?.nativeElement;
      input?.select();
      if (!document.execCommand?.('copy')) {
        this.notifications.error($localize`:@@invite.copyFailed:No se pudo copiar: selecciona el enlace y cópialo a mano.`);
        return;
      }
    }
    this.copied.set(true);
    this.notifications.success($localize`:@@invite.copiedToast:Enlace copiado`);
  }

  private defaultRole(): SpaceRole {
    const roles = this.data.roles;
    return roles.includes('VIEWER') ? 'VIEWER' : roles[roles.length - 1];
  }
}
