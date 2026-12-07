import { HttpErrorResponse, HttpInterceptorFn, HttpXsrfTokenExtractor } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { AuthService } from './auth.service';

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

/**
 * `ng serve` talks to the backend on another port (another origin). Angular's own XSRF interceptor skips
 * absolute URLs, so for those API calls this one sends the session cookie (`withCredentials`) and copies the
 * `XSRF-TOKEN` cookie into the `X-XSRF-TOKEN` header. Same-origin builds (nginx, demo) are left untouched.
 */
export const credentialsInterceptor: HttpInterceptorFn = (req, next) => {
  const baseUrl = inject(API_BASE_URL);
  if (!/^https?:\/\//i.test(baseUrl) || !req.url.startsWith(baseUrl)) {
    return next(req);
  }
  const token = SAFE_METHODS.has(req.method) ? null : inject(HttpXsrfTokenExtractor).getToken();
  return next(
    req.clone({
      withCredentials: true,
      setHeaders: token && !req.headers.has('X-XSRF-TOKEN') ? { 'X-XSRF-TOKEN': token } : {},
    }),
  );
};

/** A 401 from the API (session expired or logged out elsewhere) sends the user to /login, keeping the URL. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const baseUrl = inject(API_BASE_URL);
  const auth = inject(AuthService);
  const router = inject(Router);
  return next(req).pipe(
    catchError((error: unknown) => {
      const handled = req.url === `${baseUrl}/me` || req.url.startsWith(`${baseUrl}/auth/`);
      if (error instanceof HttpErrorResponse && error.status === 401 && req.url.startsWith(baseUrl) && !handled) {
        auth.markUnauthenticated();
        const current = router.url;
        if (!current.startsWith('/login')) {
          void router.navigate(['/login'], { queryParams: current && current !== '/' ? { returnUrl: current } : {} });
        }
      }
      return throwError(() => error);
    }),
  );
};
