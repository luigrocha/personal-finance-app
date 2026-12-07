import { RenderMode, ServerRoute } from '@angular/ssr';

/**
 * Demo build only: the landing page and the login page are prerendered at build time (static HTML on GitHub
 * Pages); every other route is rendered in the browser, like the SPA (ADR 0008, "Prerendered demo").
 */
export const serverRoutes: ServerRoute[] = [
  { path: '', renderMode: RenderMode.Prerender },
  { path: 'login', renderMode: RenderMode.Prerender },
  { path: '**', renderMode: RenderMode.Client },
];
