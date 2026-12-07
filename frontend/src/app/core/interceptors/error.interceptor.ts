import { HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { ProblemDetail } from '../models';
import { NotificationService } from '../services/notification.service';

/** Builds a user-facing Spanish message from an HTTP error (RFC 7807 aware). */
export function describeHttpError(error: HttpErrorResponse): string {
  if (error.status === 0) {
    return $localize`:@@error.network:No se pudo conectar con el servidor. Revisa tu conexión.`;
  }
  const problem = (typeof error.error === 'object' ? error.error : null) as ProblemDetail | null;
  if (error.status === 422 && problem?.title === 'Unsupported statement layout') {
    return $localize`:@@error.unsupportedLayout:Formato de extracto no soportado.` + (problem.detail ? ` ${problem.detail}` : '');
  }
  if (error.status === 429) {
    // Daily invitation caps (security review 2, N4) or the rate limit.
    return problem?.reason === 'SPACE_DAILY_LIMIT' || problem?.reason === 'USER_DAILY_LIMIT'
      ? $localize`:@@error.invitationLimit:Se alcanzó el límite de invitaciones de hoy. Inténtalo de nuevo mañana.`
      : $localize`:@@error.tooManyRequests:Demasiadas solicitudes. Espera un momento e inténtalo de nuevo.`;
  }
  if (problem?.detail || problem?.title) {
    return problem.detail ?? problem.title ?? '';
  }
  if (error.status >= 500) {
    return $localize`:@@error.server:Error del servidor (${error.status}:status:). Inténtalo más tarde.`;
  }
  return $localize`:@@error.generic:Ocurrió un error inesperado (${error.status}:status:).`;
}

/** Set on a request whose errors the caller shows itself (e.g. the invitation page): no snackbar. */
export const QUIET_ERRORS = new HttpContextToken<boolean>(() => false);

/** Shows a snackbar for every failed API call and re-throws so callers can react. */
export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const notifications = inject(NotificationService);
  return next(req).pipe(
    catchError((error: unknown) => {
      // 401 is not an error to show: the auth interceptor sends the user to /login.
      if (error instanceof HttpErrorResponse && error.status !== 401 && !req.context.get(QUIET_ERRORS)) {
        notifications.error(describeHttpError(error));
      }
      return throwError(() => error);
    }),
  );
};
