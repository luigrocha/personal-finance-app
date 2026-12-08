import type { CurrentUser } from '../models';

/**
 * Demo only: the people a portfolio reviewer can "be" in the public demo (invented, example.com). The owner is the
 * demo user, OWNER of every demo space; Ana and Bruno are only members of the shared space 2 (fixtures.ts,
 * DEMO_MEMBERS). Shared by the mock backend (who answers) and the persona switcher (who asks), both lazy chunks.
 */
export type PersonaKey = 'owner' | 'editor' | 'viewer' | 'newcomer';

export interface Persona {
  key: PersonaKey;
  userId: number;
  displayName: string;
  email: string;
  /** Role in the shared space, as the UI calls it. */
  roleLabel: string;
}

export const PERSONAS: readonly Persona[] = [
  { key: 'owner', userId: 1, displayName: 'Demo User', email: 'demo@example.com', roleLabel: $localize`:@@persona.owner:Propietario` },
  { key: 'editor', userId: 2, displayName: 'Ana Ejemplo', email: 'ana.ejemplo@example.com', roleLabel: $localize`:@@persona.editor:Editor` },
  { key: 'viewer', userId: 3, displayName: 'Bruno Ejemplo', email: 'bruno.ejemplo@example.com', roleLabel: $localize`:@@persona.viewer:Lector` },
  // First run: a new user whose personal space is still empty (onboarding checklist and empty states).
  { key: 'newcomer', userId: 4, displayName: 'Nora Ejemplo', email: 'nora.ejemplo@example.com', roleLabel: $localize`:@@persona.newcomer:Nuevo usuario` },
];

/** The shared demo space, where the owner, the editor and the viewer are members (where they land when switching). */
export const SHARED_SPACE_ID = 2;

/** The new user's own personal space, empty at first (DEMO_SPACES in fixtures.ts). */
export const NEWCOMER_SPACE_ID = 3;

/** The space a persona lands on after switching to it. */
export function landingSpaceOf(key: PersonaKey): number | null {
  if (key === 'newcomer') return NEWCOMER_SPACE_ID;
  return key === 'owner' ? null : SHARED_SPACE_ID;
}

const STORAGE_KEY = 'pf.persona';

export function personaOf(key: string | null | undefined): Persona {
  return PERSONAS.find((p) => p.key === key) ?? PERSONAS[0];
}

/** The persona of this tab (sessionStorage: a new tab starts as the owner). */
export function readPersona(): Persona {
  try {
    return personaOf(sessionStorage.getItem(STORAGE_KEY));
  } catch {
    return PERSONAS[0];
  }
}

export function storePersona(key: PersonaKey): void {
  try {
    if (key === 'owner') sessionStorage.removeItem(STORAGE_KEY);
    else sessionStorage.setItem(STORAGE_KEY, key);
  } catch {
    /* storage unavailable (private mode): the persona lasts until the next reload */
  }
}

/** `GET /me` of a persona. */
export function personaUser(p: Persona): CurrentUser {
  return { id: p.userId, name: p.displayName, email: p.email, displayName: p.displayName, avatarUrl: null, baseCurrency: 'BRL' };
}
