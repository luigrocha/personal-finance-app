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

## Consequences

- Initial JS 189 → 147 KB gzip (852 → 590 kB raw); Lighthouse mobile median ≈ 80 → 88 (5 runs), LCP ≈ 2.9 s, TBT ≈ 320 ms
  (simulated slow 4G), a11y/BP/SEO at 100 and CLS 0.
- On desktop (macOS, Windows) the app uses the system font instead of Roboto: a small visual change.
- Adding an icon means adding it to the URL; the lint check makes that impossible to forget.
