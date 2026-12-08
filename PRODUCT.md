# Product

<!-- impeccable:product-schema 1 -->

> Written from the repository (README, docs/, the features and the demo), not from an interview: every fact below
> is in the code or the docs. Open questions are marked as such.

## Platform

web

## Users

- **One person, or a household, managing money across Brazil (R$) and Ecuador (US$).** Credit cards in both
  countries, *parcelas / cuotas* (installments) that eat next month's budget, rent and bills paid by the calendar,
  some income in another currency. Today they reconcile all of it in spreadsheets, one statement at a time.
- **Members of a shared space** (a partner, a relative) who see some or all of the household's accounts, with a role:
  owner, admin, editor or viewer, plus per-section overrides (ADR 0011). A viewer may still be allowed to mark a
  payment as paid.
- **A portfolio reviewer** (recruiter, engineer) on the public demo: synthetic data in the browser, three personas
  to "be" (owner, editor, viewer) and a new user with an empty space. They give it a few minutes.

## Product Purpose

Turn the month's credit-card statement PDFs into answers: what a normal month costs and leaves, whether this month
runs ahead of its budget, what is due and when, how much the reserve covers, and the balance for the next 90 days.
Success is the user knowing, in a glance at Resumen, whether the month is safe, and acting on what is not
(a cap, a payment, a recurring charge to cancel).

## Positioning

- Statement-first: import the bank's PDF (Santander, Nubank, Diners Club Ecuador), it is parsed, categorized by
  regex rules and **reconciled** against the bank's total, then confirmed in a "Por revisar" inbox that learns rules.
- Dual currency as a first-class fact: BRL base with USD alongside, every figure convertible.
- Installments are modelled (previous vs new, future committed amount), not just expenses.
- Spaces and permissions like a product (roles, per-section levels, visible accounts, invitations, audit log).

## Operating Context

- Used on a phone (installable PWA, bottom navigation) when a bill arrives or a payment is due, and on a laptop
  for the monthly review (import, budgets, recurring charges).
- Monthly rhythm: statement closes, PDF arrives, import, review, compare with caps, mark payments as paid.
- Spanish UI ("tú"), Brazilian number formatting (R$ 1.234,56; US$ 1.234,56), dates dd/mm.

## Capabilities and Constraints

- Pages: Resumen (normal month or a specific month), Movimientos, Por revisar, Pagos (calendar, mark as paid, CSV),
  Presupuestos, Recurrentes (keep / cancel / downgrade), Metas, Viajes, Importar, Patrimonio, Reglas, Miembros,
  /login, /invitacion.
- Accounts are created through the API (`POST /accounts`, ACCOUNTS EDIT); there is no manual entry of movements:
  movements come from imported statements (trip expenses are logged separately).
- Permissions: read-only pages for VIEW, hidden sections for NONE; the backend is the authority (403/404).
- Performance budget (ADR 0008): prerendered `/` and `/login` in the demo, lazy routes, Lighthouse mobile ≥ 97 on
  both; initial bundle warning at 650 kB. Strict CSP, no inline scripts in production builds.
- i18n: every string carries an `$localize` / `i18n` id; Spanish is the only locale today.

## Brand Commitments

- Name: "Finanzas personales", wallet icon. Material 3 base (Angular Material), system font stack, light and dark.
- Voice: plain Spanish, second person (tú), concrete numbers over adjectives, no blame in errors.

## Evidence on Hand

- Synthetic demo data only (`frontend/src/app/core/mocks/fixtures.ts`), invented merchants and people
  (`@example.com`), sample PDFs in `samples/`. **Never real statements, names or amounts.**
- No testimonials, customers or usage numbers exist; do not invent them.

## Product Principles

1. **The month at a glance.** Resumen answers "is this month safe?" before anything else; detail is one tap away.
2. **Both currencies, always honest.** Every amount says its currency (R$ / US$); conversions are marked "≈".
3. **The data does the work.** Imports categorize, rules learn, progress is measured from data, not from clicks.
4. **Trust through reconciliation.** Show when a statement does not add up, and what to check.
5. **Share deliberately.** Spaces, roles and visible accounts make sharing explicit and reversible.

## Accessibility & Inclusion

WCAG 2.2 AA: Lighthouse accessibility 100 on the demo, visible focus, touch targets of at least 44 px on phones,
`prefers-reduced-motion` respected, colour never the only carrier of meaning (signs, labels, icons alongside).
