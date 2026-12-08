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
  // The API's problem details are for developers (English, internal): the user gets what happened and what to do.
  switch (error.status) {
    case 400:
    case 422:
      return $localize`:@@error.badRequest:Algunos datos no son válidos. Revísalos e inténtalo de nuevo.`;
    case 403:
      return $localize`:@@error.forbidden:Tu rol en este espacio no permite este cambio. Pide acceso a quien lo administra.`;
    case 404:
      return $localize`:@@error.notFound:Ya no existe o no tienes acceso. Recarga la página para ver los datos actuales.`;
    case 409: {
      const known = conflictMessage(problem?.detail);
      if (known) return known;
      return $localize`:@@error.conflict:No se pudo guardar porque entra en conflicto con otro cambio. Recarga e inténtalo de nuevo.`;
    }
    case 413:
      return $localize`:@@error.tooLarge:El archivo es demasiado grande. Usa un PDF de hasta 10 MB.`;
  }
  if (error.status >= 500) {
    return $localize`:@@error.server:El servidor no pudo completar la acción. Tus datos no cambiaron; inténtalo en unos minutos.`;
  }
  return $localize`:@@error.generic:Algo salió mal y no se guardó. Inténtalo de nuevo.`;
}

/** Each known 409 gets its own reason and next step (design critique N2); matched on the API's stable detail text. */
function conflictMessage(detail: string | undefined): string | null {
  if (!detail) return null;
  if (detail.startsWith('A space needs at least one owner')) {
    return $localize`:@@error.lastOwner:Este espacio necesita al menos un propietario. Haz propietario a otra persona antes.`;
  }
  if (detail.startsWith('A personal space cannot be shared')) {
    return $localize`:@@error.personalShare:Tu espacio personal no se comparte. Crea un espacio compartido e invita ahí.`;
  }
  if (detail.startsWith('A personal space cannot be deleted')) {
    return $localize`:@@error.personalDelete:Tu espacio personal no se puede eliminar.`;
  }
  if (detail.startsWith('This person is already a member')) {
    return $localize`:@@error.alreadyMember:Esa persona ya es miembro del espacio.`;
  }
  if (detail.startsWith('You are already a member')) {
    return $localize`:@@error.youAreMember:Ya eres miembro de este espacio.`;
  }
  if (detail.startsWith('This invitation is no longer pending')) {
    return $localize`:@@error.invitationUsed:Esta invitación ya se usó o se canceló.`;
  }
  if (/already marked as paid/.test(detail)) {
    return $localize`:@@error.alreadyPaid:Este pago ya está marcado como pagado en ese mes.`;
  }
  if (/was already imported/.test(detail)) {
    return $localize`:@@error.alreadyImported:Este extracto ya se importó para esa cuenta.`;
  }
  return null;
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
