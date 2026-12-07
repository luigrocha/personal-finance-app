# 8. Frontend performance budget

Date: 2026-12-06

## Status

Accepted

## Context

Lighthouse mobile on the demo scored ~75. The main costs were the full Material Symbols font
(~3 MB), the mock backend bundled in the initial chunk, and eagerly rendered dashboard charts.

## Decision

- Load **Material Symbols with `icon_names=`** (only the icons used); `scripts/check-icons.mjs`
  runs in `npm run lint` and fails if a template uses an icon missing from the subset.
- Load the **demo mock backend lazily** (dynamic import), preloaded during bootstrap only in the
  mock build.
- Render below-the-fold dashboard sections with **`@defer (on viewport)`** and skeleton placeholders;
  keep the dashboard route eager because it is the landing page.
- **Lighthouse CI** gates: accessibility, best practices and SEO ≥ 0.95, CLS ≤ 0.1, performance
  warning below 0.75.

### Second round (same day)

- The landing page no longer loads ECharts (≈ 600 KB raw, ≈ 1 s of CPU on a mid-range phone): the
  90-day projection, the only chart above the fold, is a small hand-drawn SVG component
  (`ProjectionChart`, pointer and keyboard tooltip). Charts further down load **only** on viewport
  (no `on idle` trigger).
- `mat-button-toggle` and an unused `MatSelectModule` pulled `@angular/forms`, the CDK overlay and
  the form field into the initial bundle; replaced by a 2 KB WAI-ARIA radio group (`app-segmented`).
- `mat-sidenav` replaced by a CSS grid + native `<dialog>` for the mobile menu (focus trap, Esc and
  inert background come from the browser).
- No Roboto web font: Roboto where the device has it (Android), the system UI font elsewhere. Its two
  files competed with the app bundle for bandwidth on slow connections.
- Budgets: initial bundle warning at 650 kB, error at 750 kB; Lighthouse performance warning below 0.8.

### Prerendered demo (SSG), 2026-12-07

The demo's Largest Contentful Paint was the dashboard lead ("Un mes normal hoy deja R$ …"), painted only after
main.js (≈ 150 kB gzip) was evaluated and `/me` → `/spaces` → `/spaces/{id}/me` → dashboard data had run one
after another: ≈ 3.2 s on Lighthouse mobile, performance median 84 (5 runs), Total Blocking Time 260–680 ms.

- **Session bootstrap in parallel (every build).** `SessionBootstrap` sends `/spaces` and the likely space's
  permissions together with `/me` when a session is plausible: the demo, or a *session hint* in localStorage (last
  active space id, written once the session is confirmed, cleared on logout and on every 401). These parallel
  requests are quiet probes (`SESSION_PROBE`: no redirect to /login, no snackbar); `/me` and the auth guard still
  decide, and a failed probe is simply asked again once the session is confirmed. One round trip before the first
  data request instead of three in the real app. The dashboard route guard still waits for the permissions:
  `DASHBOARD` itself can be overridden to `NONE`, and `/assets` is only requested with `ASSETS ≥ VIEW` (ADR 0011).
- **Only the `demo` configuration is prerendered** (`@angular/ssr`, `outputMode: "static"`, server entry
  `main.server.ts`): `/` and `/login` become static HTML with the mock data of the build day; every other route is
  client-rendered (`index.csr.html`, which the Pages workflow copies to `404.html`). The production build has no
  server entry and is unchanged: same SPA for nginx, same CSP and `check:csp`.
- **Hydration with the HTTP transfer cache** (`environments/hydration.demo.ts`, swapped in by the demo
  configuration only): the mock answers given while prerendering are embedded in the page and replayed until the
  app is stable, so the first client render matches the HTML. The mock backend is now `HttpClient`'s
  `HttpBackend` instead of the last interceptor: Angular's transfer cache is a root interceptor, always after the
  app's interceptors, and could never see answers from a short-circuiting interceptor.
- **When the prerendered markup is not used.** It is dropped and the app renders from scratch, exactly like the SPA,
  when the page was served by a fallback for another route (the service worker's navigation index, `serve -s`,
  Lighthouse CI's SPA fallback) or when the tab views the demo as another persona (sessionStorage): the prerender is
  always the owner's data. An inline script at the end of `<head>` makes that decision before the first paint and
  hides `<app-root>` (`html.pf-csr`), so neither the dashboard of a fallback nor the owner's numbers in a persona tab
  are ever painted (or laid out); `prepareHydration()` then empties it before the bootstrap.
- **Dates.** The prerendered numbers are from the build day (local time of the CI runner). `PrerenderState`
  compares that day with today's; when they differ, the dashboard reloads its data in place once the hydrated app
  is idle (the transfer cache is off by then; values are kept while reloading, so no skeleton and no layout
  shift) and the nav badge asks again. Later navigations always fetch fresh data. A visitor on another day sees
  the build-day numbers for about a second, then today's.
- **Same markup on every screen.** The navigation is chosen by CSS (side nav from 960 px, drawer + bottom bar
  below) instead of `BreakpointObserver`, which has no answer on the server: a prerendered shell must hydrate on
  phones and desktops alike. The drawer's links are rendered the first time it opens, and the nav marks the
  current section with a class binding on the URL signal instead of `RouterLinkActive`.
- **Theme.** The same inline script applies the stored light/dark choice to `<html>` before the first paint; `ThemeService` does not write the server's "system" choice into the page. Inline scripts
  (theme, transfer state, event replay) exist only in the demo HTML on GitHub Pages, which sends no CSP.
- **Service worker.** `ngsw-config.json` is unchanged: its navigation index is the prerendered `index.html`, used
  as is for `/` and dropped by `prepareHydration()` for any other route.
- **Shorter startup tasks.** Incremental hydration (`withIncrementalHydration`): side nav (`hydrate on viewport`,
  so never on phones, where it is hidden), bottom bar (`on idle`), overview KPI tiles and the projection chart
  (`on viewport`), each written `@defer (on immediate; hydrate on …)` so the client-rendered builds still render
  them at once. `main.ts` starts the app in a task of its own after the bundle is evaluated, and the shell starts the
  session in another; the first navigation has no view transition. The demo build does not inline critical CSS:
  the 2.5 kB (gzip) stylesheet blocks the first paint instead of being swapped in after the prerendered page was
  laid out, which caused a second layout after FCP. `ngx-echarts` is provided by the chart component, so it left
  the initial bundle.
- **Checks.** `npm run check:prerender` (CI, after `build:demo`): the HTML holds the lead before any JavaScript;
  `/` and `/login` hydrate without re-rendering a node and without console errors, on a phone and a desktop
  viewport; a deep link and a persona tab render their own page and never paint the prerendered one. Lighthouse
  CI (now `@lhci/cli` 0.16, Lighthouse 13) asserts performance ≥ 0.9 and LCP ≤ 2.5 s (warnings) on the prerendered
  `/` and `/login`; the client-rendered routes keep the 0.8 warning. Lighthouse 12 (`@lhci/cli` 0.15) simulated the
  prerendered page's first paint as waiting for main.js (≈ 2.1 s instead of 0.9 s).
- Tried and dropped after measuring: a lazy dashboard route (main.js −58 kB but no TBT gain: the dashboard already
  hydrates in its own task, and the real app would pay one more round trip) and deferring the toolbar's
  hydration (no measurable gain).

| Lighthouse mobile, median of 5 | `/` perf | LCP | TBT | CLS | `/login` perf | LCP | TBT |
|---|---|---|---|---|---|---|---|
| Before | 84 | 3.2 s | 412 ms | 0.001 | 84 | 3.3 s | 383 ms |
| Parallel bootstrap | 81 | 3.2 s | 483 ms | 0.001 | – | – | – |
| Prerendered + hydration | 93 | 0.84 s | 320 ms | 0 | 93 | 0.67 s | 308 ms |
| Shorter startup tasks, no flash (final) | 99 | 0.91 s | 136 ms | 0 | 99 | 0.77 s | 100 ms |

Measured on a 2-core VM (`serve`, Lighthouse default simulated throttling); TBT varies by ±50–100 ms between runs
of the same build there (other 5-run sessions of nearly the same code: `/` 97–99 with TBT 149–193 ms; `/login` 99–100 with TBT 86–98 ms). The parallel bootstrap does not show in the demo (its session calls answer without
latency) but saves two round trips in the real app.

## Consequences

- Initial JS 189 → 147 KB gzip (852 → 590 kB raw); Lighthouse mobile median ≈ 80 → 88 (5 runs), LCP ≈ 2.9 s, TBT ≈ 320 ms
  (simulated slow 4G), a11y/BP/SEO at 100 and CLS 0.
- On desktop (macOS, Windows) the app uses the system font instead of Roboto: a small visual change.
- Adding an icon means adding it to the URL; the lint check makes that impossible to forget.
- The demo build needs `@angular/ssr` and `@angular/platform-server` and prerenders at build time; a template
  must render the same markup on the server and in the browser (no screen-size or storage reads in templates,
  browser-only APIs behind `isPlatformBrowser` or `try/catch`), or `check:prerender` fails.
- Initial bundle: production 611 → 603 kB raw, demo 611 → 634 kB (hydration runtime; under the 650 kB warning).
