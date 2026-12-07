/**
 * A hint, kept in localStorage, that this browser had a session last time and which space was active then. It only
 * decides whether the shell may ask for the spaces and the permissions in parallel with `GET /me` (one round trip
 * instead of three); it is never trusted for anything else: the session cookie and the API decide. Cleared on
 * logout and on every 401. Holds a space id only (no personal data).
 *
 * Never throws: storage may be missing (private mode, server-side prerendering).
 */
const KEY = 'pf.session';

/** The space that was active in the last session, or null when no session is known. */
export function readSessionHint(): number | null {
  try {
    const raw = localStorage.getItem(KEY);
    const id = raw === null ? NaN : Number(raw);
    return Number.isInteger(id) ? id : null;
  } catch {
    return null;
  }
}

export function writeSessionHint(spaceId: number): void {
  try {
    localStorage.setItem(KEY, String(spaceId));
  } catch {
    /* storage unavailable */
  }
}

export function clearSessionHint(): void {
  try {
    localStorage.removeItem(KEY);
  } catch {
    /* storage unavailable */
  }
}
