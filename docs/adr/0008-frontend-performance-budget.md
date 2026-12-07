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

## Consequences

- Initial JS ≈ 189 KB gzip; Lighthouse mobile ≈ 80 with a11y/BP/SEO at 100 and CLS 0.
- Adding an icon means adding it to the URL; the lint check makes that impossible to forget.
