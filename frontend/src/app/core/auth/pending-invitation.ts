import { inject } from '@angular/core';
import { CanActivateFn, RedirectCommand, Router } from '@angular/router';

/**
 * The invitation link being followed (security review 2, N1/N6). `/invitacion/:token` keeps the token here, in this
 * tab's sessionStorage, and immediately replaces the URL by `/invitacion` so the token does not linger in the
 * address bar or the history. It survives the Google round trip (same tab); before the login the token is sent to
 * the backend (`POST /auth/pending-invitation`), which only then lets a new account be created for the invited email.
 */
const KEY = 'pf.invitationToken';
const FORMAT = /^[A-Za-z0-9_-]{1,64}$/;

export function rememberInvitationToken(token: string | null): void {
  if (token && FORMAT.test(token)) {
    sessionStorage.setItem(KEY, token);
  } else {
    sessionStorage.removeItem(KEY);
  }
}

export function pendingInvitationToken(): string | null {
  const token = sessionStorage.getItem(KEY);
  return token && FORMAT.test(token) ? token : null;
}

export function forgetInvitationToken(): void {
  sessionStorage.removeItem(KEY);
}

/** `/invitacion/:token` → remembers the token and goes to `/invitacion`, replacing the history entry. */
export const stashInvitationToken: CanActivateFn = (route) => {
  rememberInvitationToken(route.paramMap.get('token'));
  const router = inject(Router);
  return new RedirectCommand(router.parseUrl('/invitacion'), { replaceUrl: true });
};
