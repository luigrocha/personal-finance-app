import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Section } from '../models';
import { NAV_ITEMS } from '../../nav-items';
import { PermissionsService } from './permissions.service';

/**
 * Route guard for a section: a member without VIEW on it is sent to the first page they can see (the dashboard
 * unless it is hidden too). The backend answers 403 anyway; this only avoids an empty page.
 */
export function permissionGuard(section: Section): CanActivateFn {
  return async (_route, state) => {
    const permissions = inject(PermissionsService);
    const router = inject(Router);
    await permissions.whenReady();
    if (permissions.canView(section)) return true;
    const fallback = NAV_ITEMS.find((item) => item.path !== state.url && permissions.canView(item.section));
    return fallback ? router.parseUrl(fallback.path) : true;
  };
}
