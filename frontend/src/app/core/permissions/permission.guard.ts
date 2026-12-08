import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Section } from '../models';
import { NAV_ITEMS } from '../../nav-items';
import { NotificationService } from '../services/notification.service';
import { PermissionsService } from './permissions.service';

/**
 * Route guard for a section: a member without VIEW on it is sent to the first page they can see (the dashboard
 * unless it is hidden too), and told why (design critique N4: no silent redirects). The backend answers 403 anyway.
 */
export function permissionGuard(section: Section): CanActivateFn {
  return async (_route, state) => {
    const permissions = inject(PermissionsService);
    const router = inject(Router);
    const notifications = inject(NotificationService);
    await permissions.whenReady();
    if (permissions.canView(section)) return true;
    const fallback = NAV_ITEMS.find((item) => item.path !== state.url && permissions.canView(item.section));
    if (!fallback) return true;
    const page = NAV_ITEMS.find((item) => item.section === section)?.label ?? section;
    notifications.info(
      $localize`:@@guard.noAccess:No tienes acceso a «${page}:page:» en este espacio. Pide acceso a quien lo administra.`,
    );
    return router.parseUrl(fallback.path);
  };
}
