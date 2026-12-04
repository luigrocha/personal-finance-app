import { HttpInterceptorFn } from '@angular/common/http';

/**
 * Additional HTTP interceptors per build configuration. Empty by default; the
 * `mock` configuration swaps this file for `extra-interceptors.mock.ts`, so the
 * fake backend and its fixtures are never bundled into real builds.
 */
export const EXTRA_INTERCEPTORS: HttpInterceptorFn[] = [];
