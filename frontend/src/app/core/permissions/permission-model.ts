import { AccessLevel, Section, SectionLevels, SpaceRole } from '../models';

/** Every section, in display order. */
export const SECTIONS: readonly Section[] = ['DASHBOARD', 'TRANSACTIONS', 'IMPORT', 'BUDGETS', 'PAYMENTS', 'ASSETS', 'PLANNING', 'ACCOUNTS', 'MEMBERS'];

/** The sections a per-member override may change (MEMBERS follows the role). */
export const DATA_SECTIONS: readonly Section[] = SECTIONS.filter((s) => s !== 'MEMBERS');

export const ROLES: readonly SpaceRole[] = ['OWNER', 'ADMIN', 'EDITOR', 'VIEWER'];

const RANK: Record<AccessLevel, number> = { NONE: 0, VIEW: 1, EDIT: 2 };

/** Role defaults of ADR 0011 (same table as the backend's `SpaceRole`). */
export const ROLE_DEFAULTS: Record<SpaceRole, SectionLevels> = {
  OWNER: levels('VIEW', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'EDIT'),
  ADMIN: levels('VIEW', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'EDIT'),
  EDITOR: levels('VIEW', 'EDIT', 'EDIT', 'EDIT', 'EDIT', 'VIEW', 'EDIT', 'NONE', 'NONE'),
  VIEWER: levels('VIEW', 'VIEW', 'NONE', 'VIEW', 'VIEW', 'VIEW', 'VIEW', 'NONE', 'NONE'),
};

function levels(...values: AccessLevel[]): SectionLevels {
  return Object.fromEntries(SECTIONS.map((s, i) => [s, values[i]])) as SectionLevels;
}

export function atLeast(level: AccessLevel | undefined, required: AccessLevel): boolean {
  return RANK[level ?? 'NONE'] >= RANK[required];
}

/** True when role `a` is strictly more powerful than `b`. */
export function outranks(a: SpaceRole, b: SpaceRole): boolean {
  return ROLES.indexOf(a) < ROLES.indexOf(b);
}

/** Role defaults, then overrides (data sections only). */
export function effectiveLevels(role: SpaceRole, overrides: Partial<SectionLevels> = {}): SectionLevels {
  const result = { ...ROLE_DEFAULTS[role] };
  for (const s of DATA_SECTIONS) {
    const o = overrides[s];
    if (o) result[s] = o;
  }
  return result;
}

/** Overrides without the entries equal to the role's default (what the backend stores). */
export function normalizeOverrides(role: SpaceRole, overrides: Partial<SectionLevels>): Partial<SectionLevels> {
  const out: Partial<SectionLevels> = {};
  for (const s of DATA_SECTIONS) {
    const o = overrides[s];
    if (o && o !== ROLE_DEFAULTS[role][s]) out[s] = o;
  }
  return out;
}

/**
 * Roles a member may give someone (ADR 0013, same rule as the backend's `EffectivePermissions.canGrantRole`): an
 * owner grants anything; anyone else never OWNER, and only a role whose default levels are all within their own.
 */
export function grantableRoles(actorRole: SpaceRole, actorLevels: SectionLevels): SpaceRole[] {
  if (actorRole === 'OWNER') return [...ROLES];
  return ROLES.filter((r) => r !== 'OWNER' && SECTIONS.every((s) => atLeast(actorLevels[s], ROLE_DEFAULTS[r][s])));
}
