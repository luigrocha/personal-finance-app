import type { CurrentUser } from '../models';

/**
 * Demo only: the people a portfolio reviewer can "be" in the public demo (invented, example.com). The owner is the
 * demo user, OWNER of every demo space; Ana and Bruno are only members of the shared space 2 (fixtures.ts,
 * DEMO_MEMBERS). Shared by the mock backend (who answers) and the persona switcher (who asks), both lazy chunks.
 */
export type PersonaKey = 'owner' | 'editor' | 'viewer';

export interface Persona {
  key: PersonaKey;
  userId: number;
  displayName: string;
  email: string;
  /** Role in the shared space, as the UI calls it. */
  roleLabel: string;
}

export const PERSONAS: readonly Persona[] = [
  { key: 'owner', userId: 1, displayName: 'Demo User', email: 'demo@example.com', roleLabel: $localize`:@@persona.owner:Dueño` },
  { key: 'editor', userId: 2, displayName: 'Ana Ejemplo', email: 'ana.ejemplo@example.com', roleLabel: $localize`:@@persona.editor:Editor` },
  { key: 'viewer', userId: 3, displayName: 'Bruno Ejemplo', email: 'bruno.ejemplo@example.com', roleLabel: $localize`:@@persona.viewer:Lector` },
];

/** The shared demo space, where every persona is a member (the one to land on when switching persona). */
export const SHARED_SPACE_ID = 2;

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
