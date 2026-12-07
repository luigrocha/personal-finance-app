import { Injectable, computed, signal } from '@angular/core';
import { AccessLevel, MyPermissions, Section, SectionLevels, SpaceRole } from '../app/core/models';
import { ROLE_DEFAULTS, atLeast } from '../app/core/permissions/permission-model';
import { PermissionsService } from '../app/core/permissions/permissions.service';

/**
 * In-memory stand-in for {@link PermissionsService} in component specs: no `/me` request, OWNER levels by default.
 * Change them with `setRole` / `setLevels`.
 */
@Injectable()
export class TestPermissions implements Pick<PermissionsService, 'me' | 'levels' | 'ready' | 'role' | 'level' | 'can' | 'canView' | 'canEdit' | 'reload' | 'whenReady'> {
  private readonly current = signal<{ role: SpaceRole; levels: SectionLevels }>({ role: 'OWNER', levels: ROLE_DEFAULTS.OWNER });
  readonly levels = computed<SectionLevels | undefined>(() => this.current().levels);
  readonly role = computed<SpaceRole | undefined>(() => this.current().role);
  readonly ready = signal(true).asReadonly();
  /** The caller's own member id and account scope, for pages that need them (members page). */
  readonly mine = signal<{ memberId: number | null; accountScope: MyPermissions['accountScope']; accountIds: number[] }>({ memberId: 1, accountScope: 'ALL', accountIds: [] });
  readonly me = computed<MyPermissions | undefined>(() => ({ ...this.mine(), role: this.current().role, effective: this.current().levels }));

  setRole(role: SpaceRole): void {
    this.current.set({ role, levels: ROLE_DEFAULTS[role] });
  }

  setLevels(levels: Partial<SectionLevels>, role: SpaceRole = this.current().role): void {
    this.current.set({ role, levels: { ...this.current().levels, ...levels } });
  }

  level(section: Section): AccessLevel {
    return this.current().levels[section];
  }

  can(section: Section, level: AccessLevel = 'VIEW'): boolean {
    return atLeast(this.level(section), level);
  }

  canView(section: Section): boolean {
    return this.can(section, 'VIEW');
  }

  canEdit(section: Section): boolean {
    return this.can(section, 'EDIT');
  }

  reload(): void {
    /* nothing to reload */
  }

  whenReady(): Promise<void> {
    return Promise.resolve();
  }
}
