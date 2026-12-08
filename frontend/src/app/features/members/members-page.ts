import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { filter, finalize, switchMap } from 'rxjs';
import { AccountsApi } from '../../core/api/accounts.api';
import { InvitationsApi } from '../../core/api/invitations.api';
import { MembersApi } from '../../core/api/members.api';
import { initials } from '../../core/auth/initials';
import { Account, Invitation, InvitationStatus, Member, MemberUpdate } from '../../core/models';
import { grantableRoles } from '../../core/permissions/permission-model';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { NotificationService } from '../../core/services/notification.service';
import { SpaceService } from '../../core/services/space.service';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/components/confirm-dialog/confirm-dialog';
import { AuditHistory } from './audit-history';
import type { InviteDialogData } from './invite-dialog';
import { ROLE_LABELS } from './labels';
import { MemberEditor } from './member-editor';

/**
 * "Miembros y permisos" (ADR 0011): who belongs to the active space, with which role, section levels and accounts.
 * Owners and admins edit (an admin never touches an owner); everyone can leave the space. Managers invite people
 * (dialog loaded on demand), see pending invitations and the space's "Historial" (ADR 0013).
 */
@Component({
  selector: 'app-members-page',
  imports: [DatePipe, MatButtonModule, MatIconModule, MemberEditor, AuditHistory],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './members-page.html',
  styleUrl: './members-page.scss',
})
export class MembersPage {
  private readonly api = inject(MembersApi);
  private readonly invitationsApi = inject(InvitationsApi);
  private readonly accountsApi = inject(AccountsApi);
  private readonly spaces = inject(SpaceService);
  protected readonly permissions = inject(PermissionsService);
  private readonly notifications = inject(NotificationService);
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);

  protected readonly roleLabels = ROLE_LABELS;
  protected readonly initials = initials;

  readonly members = rxResource({ params: () => this.spaces.activeId(), stream: () => this.api.list(), defaultValue: [] as Member[] });
  readonly accounts = rxResource({ params: () => this.spaces.activeId(), stream: () => this.accountsApi.list(), defaultValue: [] as Account[] });
  readonly invitations = rxResource({
    params: () => (this.isShared() ? this.spaces.activeId() : undefined),
    stream: () => this.invitationsApi.list(),
    defaultValue: [] as Invitation[],
  });
  readonly pending = computed(() => this.invitations.value().filter((i) => i.status === 'PENDING'));
  readonly recent = computed(() => this.invitations.value().filter((i) => i.status !== 'PENDING'));
  /** Bumped after inviting or revoking so the history shows the new entries. */
  readonly historyVersion = signal(0);
  protected readonly statusLabels: Record<InvitationStatus, string> = {
    PENDING: $localize`:@@invitations.status.PENDING:Pendiente`,
    ACCEPTED: $localize`:@@invitations.status.ACCEPTED:Aceptada`,
    REVOKED: $localize`:@@invitations.status.REVOKED:Revocada`,
    EXPIRED: $localize`:@@invitations.status.EXPIRED:Expirada`,
  };

  /** Member being edited (one at a time). */
  readonly editing = signal<number | null>(null);
  readonly saving = signal(false);

  readonly spaceName = computed(() => this.spaces.active()?.name ?? '');
  /** A personal space is never shared (409 in the API): no invitations there. */
  readonly isShared = computed(() => this.spaces.active()?.personal === false);
  readonly canInvite = computed(() => this.isShared() && this.permissions.canEdit('MEMBERS'));
  protected readonly historyKey = computed(() => ({ space: this.spaces.activeId(), version: this.historyVersion() }));
  protected readonly myMemberId = computed(() => this.permissions.me()?.memberId ?? null);
  protected readonly actorRole = computed(() => this.permissions.role() ?? 'VIEWER');
  protected readonly actorLevels = computed(() => this.permissions.levels()!);
  protected readonly actorAccounts = computed(() => {
    const me = this.permissions.me();
    return me?.accountScope === 'SELECTED' ? me.accountIds : undefined;
  });

  /** Owners and admins manage members; an admin never changes or removes an owner, nor edits itself. */
  canManage(member: Member): boolean {
    if (!this.permissions.canEdit('MEMBERS')) return false;
    if (this.isMe(member) && this.actorRole() !== 'OWNER') return false;
    return member.role !== 'OWNER' || this.actorRole() === 'OWNER';
  }

  isMe(member: Member): boolean {
    return member.memberId === this.myMemberId();
  }

  displayName(member: Member): string {
    return member.displayName ?? member.email ?? $localize`:@@members.unnamed:Sin nombre`;
  }

  accountNames(member: Member): string {
    const byId = new Map(this.accounts.value().map((a) => [a.id, a.name]));
    return member.accountIds.map((id) => byId.get(id) ?? `#${id}`).join(', ');
  }

  /** Roles the current member may grant (an admin with lowered levels cannot hand out ADMIN). */
  grantable() {
    return grantableRoles(this.actorRole(), this.actorLevels());
  }

  /** Owners and admins revoke pending invitations whose role they could grant. */
  canRevoke(invitation: Invitation): boolean {
    return this.permissions.canEdit('MEMBERS') && this.grantable().includes(invitation.role);
  }

  async invite(): Promise<void> {
    const { InviteDialog } = await import('./invite-dialog');
    const visible = this.actorAccounts();
    const data: InviteDialogData = {
      spaceName: this.spaceName(),
      roles: this.grantable(),
      accounts: this.accounts.value().filter((a) => !visible || visible.includes(a.id)),
      canGrantAll: visible === undefined,
    };
    this.dialog
      .open(InviteDialog, { data, autoFocus: 'first-tabbable' })
      .afterClosed()
      .subscribe(() => {
        this.invitations.reload();
        this.historyVersion.update((v) => v + 1);
      });
  }

  revoke(invitation: Invitation): void {
    const data: ConfirmDialogData = {
      title: $localize`:@@invitations.revokeTitle:Revocar invitación`,
      message: $localize`:@@invitations.revokeMsg:El enlace enviado a ${invitation.email}:email: dejará de funcionar.`,
      confirmLabel: $localize`:@@invitations.revoke:Revocar`,
    };
    this.dialog
      .open<ConfirmDialog, ConfirmDialogData, boolean>(ConfirmDialog, { data })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => this.invitationsApi.revoke(invitation.id)),
      )
      .subscribe({
        next: () => {
          this.invitations.reload();
          this.historyVersion.update((v) => v + 1);
          this.notifications.success($localize`:@@invitations.revoked:Invitación revocada`);
        },
        error: () => undefined,
      });
  }

  edit(member: Member): void {
    this.editing.set(member.memberId);
  }

  save(member: Member, changes: MemberUpdate): void {
    this.saving.set(true);
    this.api
      .update(member.memberId, changes)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (updated) => {
          this.members.update((list) => list.map((m) => (m.memberId === updated.memberId ? updated : m)));
          this.editing.set(null);
          if (this.isMe(updated)) this.permissions.reload();
          this.notifications.success($localize`:@@members.saved:Permisos de ${this.displayName(updated)}:name: guardados`);
        },
        error: () => undefined,
      });
  }

  /** The last owner cannot leave (the API answers 409): say why instead of offering a button that fails. */
  isSoleOwner(member: Member): boolean {
    return member.role === 'OWNER' && this.members.value().filter((m) => m.role === 'OWNER').length === 1;
  }

  remove(member: Member): void {
    const self = this.isMe(member);
    const data: ConfirmDialogData = self
      ? {
          title: $localize`:@@members.leaveTitle:Salir de este espacio`,
          message: $localize`:@@members.leaveMsg:Dejarás de ver los datos de "${this.spaceName()}:space:". Para volver, alguien tendrá que invitarte de nuevo.`,
          confirmLabel: $localize`:@@members.leave:Salir del espacio`,
        }
      : {
          title: $localize`:@@members.removeTitle:Quitar miembro`,
          message: $localize`:@@members.removeMsg:¿Quitar a ${this.displayName(member)}:name: de "${this.spaceName()}:space:"?`,
          confirmLabel: $localize`:@@members.remove:Quitar`,
        };
    this.dialog
      .open<ConfirmDialog, ConfirmDialogData, boolean>(ConfirmDialog, { data })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => this.api.remove(member.memberId)),
      )
      .subscribe({
        next: () => {
          if (self) {
            this.notifications.success($localize`:@@members.left:Saliste del espacio`);
            this.spaces.load().subscribe(() => void this.router.navigateByUrl('/'));
            return;
          }
          this.members.update((list) => list.filter((m) => m.memberId !== member.memberId));
          this.notifications.success($localize`:@@members.removed:${this.displayName(member)}:name: ya no es miembro`);
        },
        error: () => undefined,
      });
  }
}
