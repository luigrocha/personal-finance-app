# Design critique: before the refinement pass

⚠️ DEGRADED: single-context (delegated run: no sub-agents; the Impeccable detector binary was not run by
instruction, so Assessment B is replaced by screenshots and source reading).

- **Target:** the demo build (`npm run build:demo`, commit `f8382f3`), served with SPA fallback.
- **Surfaces:** Resumen (/), Movimientos, Por revisar, Pagos, Presupuestos, Recurrentes, Metas, Viajes, Importar,
  Patrimonio, Reglas, Miembros, /login, /invitacion; a fresh space (created in the mock with the empty dataset).
- **How:** puppeteer-core screenshots at 412 × 915 (mobile, touch) and 1280 × 860, light and dark (52 full-page and
  26 viewport captures), plus the templates, styles and copy of every page. Rubric: Impeccable `critique-rubric.md`
  (Nielsen 0–4, cognitive load, personas). Mode: Operate (app), Read (docs), Persuade-ish (/login demo).

## Design health score

| # | Heuristic | Score | Key issue (findings that earn the next point) |
|---|-----------|-------|-----------------------------------------------|
| 1 | Visibility of System Status | 3 | Skeletons on Resumen, global progress bar, snackbars; other pages use a centred spinner (F16) and no page shows setup progress (F1). |
| 2 | Match System / Real World | 3 | Domain words are right (tope, cuotas, factura, extracto); jargon leaks: "meses (por factura)", "Patrón (regex)", "1 subieron de precio" (F7, F8). |
| 3 | User Control and Freedom | 3 | Confirmations and "Deshacer" on payments; deleting a trip expense is instant with no undo (F17). |
| 4 | Consistency and Standards | 2 | Icons missing from the font subset render as raw text ("W", "M", "payments") (F2); empty states in five different shapes (F4); header actions "Agregar" vs "Nueva meta" (F15); brand repeated in toolbar and side nav (F6). |
| 5 | Error Prevention | 3 | Forms validate; Importar lets you start with no account to pick and does not say why the list is empty (F10). |
| 6 | Recognition Rather Than Recall | 3 | Labelled navigation and icons; the 8 sections behind "Más" on phones are only reachable through a drawer, fine; shortcuts only via "?". |
| 7 | Flexibility and Efficiency | 3 | g+letter shortcuts, bulk confirm in Por revisar, saved rules; no bulk edit elsewhere. |
| 8 | Aesthetic and Minimalist Design | 3 | Calm Material base; Resumen KPI tiles carry four lines each and every tile is coloured, so the colour stops ranking (F13); a fresh space shows pages of R$ 0,00 (F11). |
| 9 | Error Recovery | 2 | Backend problem details reach the user verbatim and in English ("Your role in this space does not allow this") (F3). |
| 10 | Help and Documentation | 2 | No first-run guidance at all: a new space is a wall of zeros with no first step (F1); empty states rarely carry an action (F4). |
| **Total** | | **27/40** | **Acceptable** (one point under Good) |

## Design specificity verdict

Coherent and recognisably *this* product: dual-currency figures everywhere, the expected-pace marker on budget
bars, "Mes normal (promedio de 4 meses)", the reconciliation badge on imported statements, the 90-day projection.
The Material 3 base is used with restraint and the semantic money colours (`--pf-positive/negative`) are applied
consistently. What reads as generic is everything around the data: the empty and first-use states, which are plain
centred lines of grey text, and the shell chrome (toolbar title duplicated with the side navigation brand).

**Deterministic scan:** not run (the detector binary is out of bounds for this delegated run). Manual checks
instead: icon subset vs. icons used (3 missing), touch targets (persona buttons 40 px), copy grammar, contrast of
secondary text in both themes (passes; Lighthouse a11y 100 on / and /login).

## Overall impression

A solid, well-engineered Operate surface for someone who already has data. The single biggest gap is the first
five minutes: a new user cannot create an account anywhere in the UI (the API supports it), so the import (which
needs an account) and everything after it is blocked, and Resumen shows six zero KPIs with goals in red.

## What's working

1. **The month at a glance.** Resumen's lead sentence ("Un mes normal hoy deja R$ 2.825 libres…") plus the KPI tiles
   with goal lines answer "is this month safe?" in one screen, in R$ with ≈ US$.
2. **Pace, not just totals.** The budget bar's expected-pace marker and "En rojo: gasto por encima del ritmo" make
   overspending visible before the month ends; the same idea is reused in Viajes.
3. **Permissions are visible.** Read-only pages, hidden sections and the persona banner make the role model
   tangible without explanation.

## Priority issues

- **[F1 · P0] No first-run path; accounts cannot be created in the UI.**
  *Why:* a new space has no accounts, Importar's "Cuenta" list is empty, so the core loop (import → review → budgets)
  cannot start. Resumen shows R$ 0,00 tiles with red goals instead of a first step.
  *Fix:* a "Nueva cuenta" dialog (`POST /accounts`), a dismissible "Primeros pasos" checklist on Resumen that tracks
  real data (accounts → statement → caps → scheduled payments), a first-run Resumen instead of zeros, and a
  first-use empty state with one action on every page. A "Nuevo usuario" demo persona to show it.
  *Command:* `/impeccable onboard`.
- **[F2 · P1] Missing icons render as text.** `payments` (Resumen, "Mes específico" → Gastos), `water_drop` and
  `money_off` (Patrimonio KPIs) are not in the Material Symbols subset; the ligature shows as "payments", "W", "M".
  The icon check only reads `<mat-icon>` contents, not `icon="…"` inputs. *Fix:* add them, extend the check.
  *Command:* `/impeccable polish`.
- **[F3 · P1] English, technical error messages.** `describeHttpError` shows `problem.detail` as is; 403/404/409
  details from the API are English and internal. *Fix:* specific Spanish messages per status (what happened, what to
  do), keep the detail only where it is written for users (statement import). *Command:* `/impeccable clarify`.
- **[F4 · P1] Empty states without a way forward.** Reglas "No hay reglas todavía.", Patrimonio "Aún no registraste
  activos ni deudas.", Movimientos "No hay movimientos para estos filtros." even when the space has none, Metas and
  Viajes without the action inside. *Fix:* one `app-empty-state` (icon, title, why, one action) used everywhere,
  distinguishing first use from "no results" (with "Quitar filtros"). *Command:* `/impeccable onboard`.
- **[F5 · P2] Phone toolbar truncation.** "Finanzas pe…" and the space switcher "Pers…" both truncate at 412 px.
  *Fix:* drop the toolbar title on phones when the switcher is shown (the page `h1` names the place), and on desktop
  (the side navigation already shows the brand). *Command:* `/impeccable layout`.

## Persona red flags

**Jordan (first-timer, new space):** lands on Resumen with six R$ 0,00 tiles, two in red ("Meta: +R$ 2.000");
opens Importar: "Cuenta*" is empty and nothing says how to create one; no page offers a first step. Abandons.

**Casey (phone, one hand):** the toolbar truncates both the title and the space name; on /login the persona buttons
are 40 px tall; the Resumen mode bar wraps "meses (por factura)" onto its own line.

**Sam (keyboard / screen reader):** solid: skip-free but short tab order, labelled icon buttons, progress bars with
values, focus rings. Gaps: decorative icons that failed to load are read as words ("payments").

**Riley (stress tester):** deleting a trip expense is instant and irreversible; a 403 shows an English sentence; an
import of an unsupported PDF explains itself well (good).

## Cognitive load

Checklist failures: **2 of 8** (moderate). *Visual hierarchy* on Resumen (six equally coloured tiles, each with
label, figure, ≈ line and goal) and *progressive disclosure* on Presupuestos (16 identical cap fields shown at once,
including categories nobody uses). Decision points over 4 options: Movimientos filters (5 controls, acceptable),
Por revisar row (checkbox, category, confirm).

## Minor observations

- **F6 · P2** Toolbar title repeats the side navigation brand on desktop.
- **F7 · P2** Resumen mode bar: "Promedio de [3|4|6|12] meses (por factura)" wraps on phones; "(por factura)" is jargon.
- **F8 · P2** Recurrentes lead: "1 subieron de precio este mes" (plural with 1).
- **F9 · P2** Importar: "Toca para elegir el PDF" on desktop; the supported banks are only in the select.
- **F10 · P2** Importar with no accounts: empty "Cuenta" select, no explanation, no way to create one.
- **F11 · P2** Patrimonio, empty: three R$ 0,00 tiles (one green) above the empty line.
- **F12 · P2** Presupuestos: unset caps show "R$" prefix and the floating label "Tope mensual" as placeholder text
  in all 16 rows; nothing explains where to start in a fresh space.
- **F13 · P3** Resumen: every KPI tile is green or red, so colour no longer ranks; "Meta: R$ 0" on Cuotas futuras.
- **F14 · P2** /login: persona buttons 40 px tall (touch target under 44 px).
- **F15 · P3** Header actions: "Agregar" (Pagos, Patrimonio) vs "Nueva meta", "Nuevo viaje".
- **F16 · P3** Patrimonio, Metas, Viajes load with a centred spinner instead of a skeleton.
- **F17 · P2** Viajes: deleting an expense is immediate, with no confirmation or undo.

## Questions to consider

- What would Resumen say to someone on day one, before there is a "normal month" to describe?
- Does every page need to explain itself when it is empty, or only the four on the path to value?
- Should the demo let a reviewer *feel* the first-run path, not just the finished state?

## All findings

| ID | P | H | Where | What | Fix |
|----|---|---|-------|------|-----|
| F1 | P0 | 10, 6 | Resumen, Importar, app | No first-run path; no UI to create accounts | Account dialog, checklist, first-run Resumen, empty states, "Nuevo usuario" persona |
| F2 | P1 | 4 | Patrimonio, Resumen (mes específico) | `payments`, `water_drop`, `money_off` not in the icon subset | Add to `icon_names`, check `icon="…"` inputs |
| F3 | P1 | 9 | Every API error | English/technical problem details in snackbars | Spanish message per status |
| F4 | P1 | 4, 10 | Reglas, Patrimonio, Movimientos, Metas, Viajes, Pagos, Recurrentes | Empty states without action; first use vs no results not distinguished | `app-empty-state` with one action |
| F5 | P2 | 8 | Toolbar, 412 px | Title and space name truncate | Hide title on phones with the switcher |
| F6 | P2 | 4 | Toolbar, ≥ 960 px | Brand duplicated | Hide toolbar title on desktop |
| F7 | P2 | 2, 8 | Resumen mode bar | Wraps; "(por factura)" jargon | Shorter label that keeps one line |
| F8 | P2 | 2 | Recurrentes lead | "1 subieron" | ICU plural |
| F9 | P2 | 2 | Importar drop zone | "Toca" on desktop; no bank list | Neutral verb, banks named |
| F10 | P2 | 5 | Importar | No accounts → empty select | Empty state "Crea una cuenta" with the dialog |
| F11 | P2 | 8 | Patrimonio | Zero KPIs on an empty page | Hide tiles until there is an asset |
| F12 | P2 | 4 | Presupuestos | Placeholder clutter; no first-use guidance | Quieter unset fields, first-use hint |
| F13 | P3 | 8 | Resumen KPIs | All tiles coloured | Keep (data truth); documented |
| F14 | P2 | — | /login | 40 px persona buttons | 44 px |
| F15 | P3 | 4 | Page headers | Generic "Agregar" | "Agregar pago", "Agregar activo" |
| F16 | P3 | 1 | Patrimonio, Metas, Viajes | Spinner instead of skeleton | Skeleton in the final layout |
| F17 | P2 | 3 | Viajes | Expense delete without undo | Snackbar "Deshacer" |

Questions skipped: delegated run.
