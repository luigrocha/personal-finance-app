# 7. Detecting recurring charges with a simple statistical rule

Date: 2026-12-06

## Status

Accepted

## Context

Users want to see their subscriptions and price changes without tagging them. Card descriptions vary
("STREAMING*FICTICIO 12/34", "STREAMING FICTICIO"). An ML model would be opaque and need training data.

## Decision

- Normalise the description (upper case, drop digits, instalment markers and punctuation).
- A merchant is **recurring** when it appears in **3 or more distinct months** of the last N (default 6)
  and every amount is within **±15 % of the median**.
- **Price change**: last amount differs ≥ 5 % from the previous one. **Missing**: no charge this month
  after the usual day + 3 days of grace.
- The same algorithm is mirrored in the frontend mock (`core/mocks/recurring-detect.ts`) so the
  public demo behaves like the API.

## Consequences

- Explainable ("3 charges, R$ 39.90 → 44.90") and cheap: one query, in-memory grouping.
- Annual subscriptions are not detected (need 3 occurrences); variable bills (utilities) are excluded
  by the 15 % band. Both are acceptable and documented.
