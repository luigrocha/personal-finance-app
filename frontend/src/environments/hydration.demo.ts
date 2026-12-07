import { EnvironmentProviders, Provider } from '@angular/core';
import { provideClientHydration, withHttpTransferCacheOptions, withI18nSupport, withIncrementalHydration } from '@angular/platform-browser';
import { readPersona } from '../app/core/demo/personas';

/**
 * Demo build, prerendered at build time (ADR 0008, "Prerendered demo"): the client hydrates the prerendered DOM and
 * replays the mock API answers made during the prerender (HTTP transfer cache) until the app is stable.
 */
export const HYDRATION_PROVIDERS: (Provider | EnvironmentProviders)[] = [
  // i18n: the templates use i18n blocks; without it Angular skips hydrating those components.
  // Incremental hydration: `@defer (…; hydrate on …)` blocks stay as prerendered until their trigger, so their cost
  // leaves the startup task (Total Blocking Time).
  provideClientHydration(withI18nSupport(), withIncrementalHydration(), withHttpTransferCacheOptions({})),
];

/** Attribute the prerender writes on `<app-root>`: the route it rendered (`/`, `/login`). */
export const PRERENDERED_ROUTE_ATTR = 'data-prerendered';

/**
 * Class the prerendered page's inline script puts on <html>, before the first paint, when the markup will not be
 * used (same two cases as below): it is hidden instead of flashing, and dropped here.
 */
export const CSR_CLASS = 'pf-csr';

/**
 * Before the bootstrap: the prerendered markup is hydrated only when it is the page this tab must show. It is
 * dropped (and the app renders from scratch, like the SPA) when
 * - the page was served by a fallback (a deep link answered with another route's HTML: SPA fallback of a static
 *   server, the service worker's navigation index), or
 * - the tab views the demo as another persona (sessionStorage): the prerender is always the owner's data.
 */
export function prepareHydration(): void {
  const root = document.querySelector('app-root');
  const rendered = root?.getAttribute(PRERENDERED_ROUTE_ATTR);
  const html = document.documentElement;
  if (!root || rendered == null) return;
  if (!html.classList.contains(CSR_CLASS) && rendered === currentRoute() && readPersona().key === 'owner') return;
  root.replaceChildren();
  root.removeAttribute('ngh');
  root.removeAttribute(PRERENDERED_ROUTE_ATTR);
  document.getElementById('ng-state')?.remove();
  html.classList.remove(CSR_CLASS);
}

/** The app route of this URL: the path after the base href, without a trailing slash (`/`, `/login`, …). */
function currentRoute(): string {
  const base = new URL(document.baseURI).pathname.replace(/\/$/, '');
  let path = location.pathname;
  if (base && path.startsWith(base)) path = path.slice(base.length);
  path = path.replace(/\/+$/, '');
  return path === '' ? '/' : path;
}
