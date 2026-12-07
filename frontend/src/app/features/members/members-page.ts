import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { filter, finalize, switchMap } from 'rxjs';
import { AccountsApi } from '../../core/api/accounts.api';
import { MembersApi } from '../../core/api/members.api';
import { initials } from '../../core/auth/initials';
import { Account, Member, MemberUpdate } from '../../core/models';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { NotificationService } from '../../core/services/notification.service';
import { SpaceService } from '../../core/services/space.service';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/components/confirm-dialog/confirm-dialog';
import { ROLE_LABELS } from './labels';
import { MemberEditor } from './member-editor';

/**
 * "Miembros y permisos" (ADR 0011): who belongs to the active space, with which role, section levels and accounts.
 * Owners and admins edit (an admin never touches an owner); everyone can leave the space. Invitations come later.
 */
@Component({
  selector: 'app-members-page',
  imports: [MatButtonModule, MatIconModule, MemberEditor],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './members-page.html',
  styleUrl: './members-page.scss',
})
export class MembersPage {
  private readonly api = inject(MembersApi);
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

  /** Member being edited (one at a time). */
  readonly editing = signal<number | null>(null);
  readonly saving = signal(false);

  readonly spaceName = computed(() => this.spaces.active()?.name ?? '');
  protected readonly myMemberId = computed(() => this.permissions.me()?.memberId ?? null);
  protected readonly actorRole = computed(() => this.permissions.role() ?? 'VIEWER');
  protected readonly actorLevels = computed(() => this.permissions.levels()!);
  protected readonly actorAccounts = computed(() => {
    const me = this.permissions.me();
    return me?.accountScope === 'SELECTED' ? me.accountIds : undefined;
  });

  /** Owners and admins manage members; an admin never changes or removes an owner. */
  canManage(member: Member): boolean {
    if (!this.permissions.canEdit('MEMBERS')) return false;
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
