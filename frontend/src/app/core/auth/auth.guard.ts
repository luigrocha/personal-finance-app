import { inject } from '@angular/core';
import { CanActivateChildFn, CanActivateFn, Router } from '@angular/router';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';

/**
 * Every app route needs a session. Without one (401) the user goes to /login with the requested URL as
 * `returnUrl`; if the server cannot be reached the page loads and shows its own error.
 */
export const authGuard: CanActivateFn & CanActivateChildFn = async (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (environment.useMocks) {
    // Demo: no real login, the demo user is always logged in. Do not hold the first paint for /me.
    void auth.check();
    return true;
  }
  const user = await auth.check();
  if (user) {
    // Back from the Google round trip (the backend lands on /): resume where the user was going.
    const saved = auth.consumeReturnUrl();
    return saved && saved !== state.url ? router.parseUrl(saved) : true;
  }
  if (!auth.isAnonymous()) return true;
  return router.createUrlTree(['/login'], { queryParams: state.url && state.url !== '/' ? { returnUrl: state.url } : {} });
};
