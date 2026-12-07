import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { AccessLevel, Account, AccountScope, Member, MemberUpdate, Section, SectionLevels, SpaceRole } from '../../core/models';
import { DATA_SECTIONS, ROLES, ROLE_DEFAULTS, atLeast, effectiveLevels, grantableRoles, normalizeOverrides } from '../../core/permissions/permission-model';
import { SegmentOption, Segmented } from '../../shared/components/segmented/segmented';
import { LEVEL_LABELS, ROLE_LABELS, SCOPE_LABELS, SECTION_LABELS } from './labels';

const LEVELS: AccessLevel[] = ['NONE', 'VIEW', 'EDIT'];

/**
 * Editor of one member: role, per-section levels (inherited from the role or overridden) and visible accounts.
 * Never offers more than the person editing has (ADR 0011); the backend checks it again.
 */
@Component({
  selector: 'app-member-editor',
  imports: [MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatIconModule, MatInputModule, Segmented],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="editor" (submit)="$event.preventDefault(); submit()" [attr.aria-label]="formLabel()">
      <mat-form-field appearance="outline" subscriptSizing="dynamic" class="role">
        <mat-label i18n="@@members.roleLabel">Rol</mat-label>
        <select matNativeControl data-testid="role-select" [value]="role()" (change)="onRole($event)">
          @for (r of roleOptions(); track r) {
            <option [value]="r" [selected]="r === role()">{{ roleLabels[r] }}</option>
          }
        </select>
      </mat-form-field>

      @if (role() === 'OWNER') {
        <p class="muted" i18n="@@members.ownerFull">Un propietario siempre tiene acceso completo a todas las secciones y cuentas.</p>
      } @else {
        <fieldset class="matrix">
          <legend i18n="@@members.sectionsLegend">Permisos por sección</legend>
          @for (s of sections; track s) {
            <div class="row" [attr.data-testid]="'perm-' + s">
              <span class="section" [id]="ids + '-' + s">{{ sectionLabels[s] }}</span>
              <app-segmented
                [options]="levelOptions(s)"
                [value]="effective()[s]"
                (valueChange)="setLevel(s, $event)"
                [labelledBy]="ids + '-' + s"
              />
              @if (isOverridden(s)) {
                <span class="tag custom" i18n="@@members.custom">Personalizado</span>
                <button mat-icon-button type="button" (click)="resetLevel(s)" [attr.aria-label]="resetLabel(s)">
                  <mat-icon>close</mat-icon>
                </button>
              } @else {
                <span class="tag" i18n="@@members.inherited">Del rol</span>
              }
            </div>
          }
        </fieldset>

        <fieldset class="scope">
          <legend i18n="@@members.accountsLegend">Cuentas visibles</legend>
          <app-segmented [options]="scopeOptions()" [value]="scope()" (valueChange)="scope.set($event)" ariaLabel="Cuentas visibles" i18n-ariaLabel="@@members.accountsLegend" />
          @if (scope() === 'SELECTED') {
            <div class="accounts">
              @for (a of accounts(); track a.id) {
                <mat-checkbox [checked]="selected().has(a.id)" (change)="toggleAccount(a.id, $event.checked)" [attr.data-testid]="'account-' + a.id">{{ a.name }}</mat-checkbox>
              } @empty {
                <p class="muted" i18n="@@members.noAccounts">Este espacio no tiene cuentas.</p>
              }
            </div>
          }
        </fieldset>
      }

      <div class="actions">
        <button mat-button type="button" (click)="cancelled.emit()" i18n="@@common.cancel">Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="saving() || !dirty()" data-testid="save-member" i18n="@@members.save">Guardar</button>
      </div>
    </form>
  `,
  styles: `
    .editor { display: flex; flex-direction: column; gap: 16px; padding-top: 8px; }
    .role { max-width: 260px; }
    fieldset { border: 1px solid var(--mat-sys-outline-variant); border-radius: 12px; padding: 8px 16px 16px; margin: 0; }
    legend { font: var(--mat-sys-title-small); padding: 0 4px; }
    .row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 12px; padding: 6px 0; --segmented-height: 32px; }
    .row + .row { border-top: 1px solid var(--mat-sys-outline-variant); }
    .section { flex: 1 1 200px; }
    .tag { font: var(--mat-sys-label-small); color: var(--mat-sys-on-surface-variant); min-width: 88px; }
    .tag.custom { color: var(--mat-sys-primary); }
    .accounts { display: flex; flex-direction: column; margin-top: 8px; }
    .scope app-segmented { margin-top: 8px; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; }
  `,
})
export class MemberEditor {
  readonly member = input.required<Member>();
  readonly accounts = input<Account[]>([]);
  /** Role of the person editing. */
  readonly actorRole = input.required<SpaceRole>();
  /** Effective levels of the person editing: nobody grants more than they have. */
  readonly actorLevels = input.required<SectionLevels>();
  /** Accounts the person editing sees (undefined = all). */
  readonly actorAccounts = input<number[] | undefined>(undefined);
  readonly saving = input(false);

  readonly saved = output<MemberUpdate>();
  readonly cancelled = output<void>();

  protected readonly sections = DATA_SECTIONS;
  protected readonly roleLabels = ROLE_LABELS;
  protected readonly sectionLabels = SECTION_LABELS;
  protected readonly ids = `member-editor-${nextId++}`;

  readonly role = signal<SpaceRole>('VIEWER');
  readonly overrides = signal<Partial<SectionLevels>>({});
  readonly scope = signal<AccountScope>('ALL');
  readonly selected = signal<ReadonlySet<number>>(new Set());

  constructor() {
    // (Re)start from the member whenever it changes (e.g. after saving).
    effect(() => {
      const m = this.member();
      untracked(() => {
        this.role.set(m.role);
        this.overrides.set({ ...m.overrides });
        this.scope.set(m.accountScope);
        this.selected.set(new Set(m.accountIds));
      });
    });
  }

  readonly effective = computed(() => effectiveLevels(this.role(), this.overrides()));

  protected readonly roleOptions = computed(() => {
    const grantable = grantableRoles(this.actorRole(), this.actorLevels());
    return ROLES.filter((r) => r === this.member().role || grantable.includes(r));
  });

  protected readonly scopeOptions = computed<SegmentOption<AccountScope>[]>(() =>
    (['ALL', 'SELECTED'] as AccountScope[])
      .filter((s) => s === 'SELECTED' || this.actorAccounts() === undefined || this.member().accountScope === 'ALL')
      .map((s) => ({ value: s, label: SCOPE_LABELS[s], testId: `scope-${s}` })),
  );

  protected readonly formLabel = computed(() => $localize`:@@members.editorLabel:Permisos de ${this.member().displayName ?? this.member().email}:name:`);

  readonly dirty = computed(() => {
    const m = this.member();
    const ids = [...this.selected()].sort((a, b) => a - b).join();
    return (
      this.role() !== m.role ||
      JSON.stringify(normalizeOverrides(this.role(), this.overrides())) !== JSON.stringify(normalizeOverrides(m.role, m.overrides)) ||
      this.scope() !== m.accountScope ||
      (this.scope() === 'SELECTED' && ids !== [...m.accountIds].sort((a, b) => a - b).join())
    );
  });

  /** Levels the person editing may grant on a section (the current value always stays selectable). */
  protected levelOptions(section: Section): SegmentOption<AccessLevel>[] {
    const current = this.effective()[section];
    return LEVELS.filter((l) => l === current || atLeast(this.actorLevels()[section], l)).map((l) => ({
      value: l,
      label: LEVEL_LABELS[l],
      testId: `level-${section}-${l}`,
    }));
  }

  protected isOverridden(section: Section): boolean {
    const o = this.overrides()[section];
    return o !== undefined && o !== ROLE_DEFAULTS[this.role()][section];
  }

  protected resetLabel(section: Section): string {
    return $localize`:@@members.resetLevel:Volver al valor del rol en ${SECTION_LABELS[section]}:section:`;
  }

  onRole(event: Event): void {
    this.role.set((event.target as HTMLSelectElement).value as SpaceRole);
  }

  setLevel(section: Section, level: AccessLevel): void {
    this.overrides.update((o) => ({ ...o, [section]: level }));
  }

  resetLevel(section: Section): void {
    this.overrides.update((o) => {
      const next = { ...o };
      delete next[section];
      return next;
    });
  }

  toggleAccount(id: number, checked: boolean): void {
    this.selected.update((s) => {
      const next = new Set(s);
      if (checked) next.add(id);
      else next.delete(id);
      return next;
    });
  }

  submit(): void {
    if (!this.dirty() || this.saving()) return;
    const role = this.role();
    const m = this.member();
    const update: MemberUpdate = {};
    if (role !== m.role) update.role = role;
    if (role !== 'OWNER') {
      update.overrides = normalizeOverrides(role, this.overrides());
      if (this.scope() !== m.accountScope || this.scope() === 'SELECTED') {
        update.accountScope = this.scope();
        if (this.scope() === 'SELECTED') update.accountIds = [...this.selected()].sort((a, b) => a - b);
      }
    }
    this.saved.emit(update);
  }
}

let nextId = 0;
