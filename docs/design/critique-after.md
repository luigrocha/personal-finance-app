# Design critique: after the refinement pass

⚠️ DEGRADED: single-context (delegated read-only run: no sub-agents; the Impeccable detector binary was not run by
instruction, so Assessment B is replaced by screenshots, DOM checks and source reading).

- **Target:** the demo build already in `frontend/dist/frontend/browser` (not rebuilt), served with SPA fallback.
- **Surfaces:** Resumen (normal and specific month), Movimientos, Por revisar, Pagos, Presupuestos, Recurrentes, Metas,
  Viajes, Importar, Patrimonio, Reglas, Miembros, /login, /invitacion/demo-token. Personas: owner, editor, viewer and
  newcomer (empty space).
- **Interactions:** the newcomer's first step (Crear cuenta: empty submit, valid submit, checklist going to 1 of 4,
  snackbar, in-app navigation to Importar, import with no bank or account picked); an API error (owner leaves their
  personal space, which returns a 409); deleting a trip expense; a viewer marking a payment as paid; the mobile
  "Más" drawer; Tab order and focus ring on desktop; the "?" shortcut sheet; horizontal overflow and target sizes
  measured in the DOM.
- **How:** puppeteer-core at 412×915 (mobile, touch) and 1280×860, light and dark, about 60 captures, all read as
  images. Rubric: Impeccable `critique-rubric.md`. Same 10 heuristics as `critique-before.md`.
- **Caveat:** the native date inputs show `mm/dd/yyyy` because headless Chrome runs in en-US. That is the browser's
  locale, not the app, so it is not scored.

## Design health score

| # | Heuristic | Before | After | Key issue (findings that earn the next point) |
|---|-----------|--------|-------|-----------------------------------------------|
| 1 | Visibility of System Status | 3 | 3 | The checklist shows real progress ("1 de 4 pasos hechos"), a snackbar confirms each create or delete, and skeletons replace the spinners. Gaps: an editor who opens /miembros is sent to Resumen with no message (N4). |
| 2 | Match System / Real World | 3 | 3 | Mode bar and plurals fixed. Still leaks: rule syntax "separadas por \|" (N17); "Mes específico" drops the "≈" on converted amounts (N7). |
| 3 | User Control and Freedom | 3 | 3 | Undo on trip expenses and payments, every dialog can be cancelled, the checklist can be dismissed. To reach 4: undo for rule and asset deletes, and a safe exit from the leave-space dead end (N2). |
| 4 | Consistency and Standards | 2 | 3 | Icons render, one empty-state pattern everywhere, specific action labels. Left over: two primary buttons on empty pages (N9), Dueño vs Propietario (N13), red for "Pagos del mes" though nothing is late (N12). |
| 5 | Error Prevention | 3 | 3 | Importar now blocks without an account and offers to create one. New: "Salir del espacio" is offered to the only owner of a personal space and can only fail (N2). The only account and its bank are not preselected on Importar (N5). |
| 6 | Recognition Rather Than Recall | 3 | 3 | Labelled navigation, checklist steps link to their pages. The "?" shortcut sheet is good but nothing on screen points to it (N10). |
| 7 | Flexibility and Efficiency | 3 | 3 | g+letter shortcuts, bulk confirm and "Crear regla" in Por revisar, CSV export. No bulk actions on Movimientos or Pagos; no skip link (N10). |
| 8 | Aesthetic and Minimalist Design | 3 | 3 | KPI colour now ranks (only off-target tiles are red) and the toolbar is clean. New: the phone page scrolls sideways on Patrimonio and Resumen (N1); payment rows wrap the delete icon onto a line of its own (N3); the Movimientos filters fill the first phone screen (N15). |
| 9 | Error Recovery | 2 | 3 | Spanish messages per status with a next step, and specific inline errors ("Ponle un nombre para reconocerla en los filtros"). The one API error reached in testing gave the wrong diagnosis and the wrong fix (N2). Generic 400/422 text. |
| 10 | Help and Documentation | 2 | 3 | Setup checklist, first-run Resumen card, empty states that explain the why and offer one action, the Presupuestos starter hint. To reach 4: a visible entry for shortcuts and help (N10), with help in the context of Reglas and Por revisar. |
| **Total** | | **27/40** | **30/40** | **Good** (was Acceptable) |

## Design specificity verdict

**LLM assessment.** Still clearly *this* product, and more so now. The new first-run surfaces speak the domain: "Primero, crea la
cuenta de la tarjeta", "Sube el PDF de la factura de Santander, Nubank o Diners", "Aquí verás tu mes normal… en R$ y US$".
The checklist is tied to the statement → review → caps → payments loop and measures real data, not clicks. The
empty states share one component (tinted icon disc, title, why, one action). That is consistent, but it is also
the most generic visual in the app. It could sit in any SaaS product, and its copy carries all the specificity.
The KPI grid now follows the Meaning-Only Rule (neutral when fine, red when not), which makes the
Resumen read faster. Missed opportunity: the first-run Resumen card could preview the real thing (a ghosted KPI row
with the currencies) instead of a sparkle icon and a paragraph.

**Deterministic scan.** Not run (the detector binary is out of bounds for this run). Manual checks instead:
- Horizontal overflow at 412 px: `scrollWidth` 549 on /patrimonio and 505 on / once the Patrimonio section loads.
- Login button heights: 40, 44, 44, 44, 44 px ("Entrar a la demo" is 40).
- Tab order: the first stop is the side navigation, with no skip link. Focus ring: 2 px solid, visible in light and dark.
- Icons: every icon renders. The previously missing `payments`, `water_drop` and `money_off` now show as icons.

## Overall impression

The refinement fixed what it set out to fix. A new user now has a guided path from an empty space to an account, an
import and caps, and every page explains itself when empty. The remaining problems are smaller and mostly on the
phone: the page scrolls sideways, payment rows wrap, and a conflict error tells the user the wrong thing. The
biggest opportunity is a phone layout pass on the table-heavy pages, Patrimonio and Pagos.

## What's working

1. **The first five minutes.** A newcomer lands on "Configura «Personal» en 4 pasos". "Crear cuenta" opens a short
   dialog with sensible defaults (tarjeta, Nubank, R$). An empty name gets a specific error. Saving shows
   "Cuenta «Nubank Visa» creada", strikes the step and moves the primary button to "Importar extracto". This is
   onboarding by doing, not a tour.
2. **Empty states with one way forward.** Importar ("Primero, crea la cuenta de la tarjeta" + Crear cuenta),
   Movimientos, Pagos, Patrimonio, Viajes and Reglas each say what will appear and how to get it, with one action.
3. **Colour that ranks.** On Resumen only the tiles that miss their goal are red. Budget and trip bars keep the pace
   marker with a sentence ("Vas más rápido de lo planeado: llevas 63 % del tope"), so colour is never alone.

## Priority issues

- **[N1 · P1] The phone page scrolls sideways on Patrimonio and Resumen.**
  *Why:* the assets table (Activo / Moneda / Valor / En R$) is wider than 412 px, so the whole document becomes
  549 px wide. The toolbar and bottom bar stay at 412 px while the content pans, the "Patrimonio neto" total is cut
  off, and Resumen inherits the problem once its Patrimonio section loads. This is the phone-first context
  PRODUCT.md describes.
  *Fix:* below 600 px, show each asset as a two-line row (name and type; value with ≈ R$), or drop the Moneda column
  and wrap the table in an `overflow-x: auto` container inside the card. Add `scrollWidth ≤ innerWidth` to the e2e
  checks for every route. *Command:* `/impeccable adapt`.
- **[N2 · P1] Leaving your own personal space: the action is offered, then fails with a misleading message.**
  *Why:* the only owner of «Personal» sees "Salir del espacio". After confirmation (styled as a normal primary
  button), the 409 becomes "No se pudo guardar porque entra en conflicto con otro cambio. Recarga e inténtalo de
  nuevo." Reloading changes nothing, and the real reason (you are the last owner of a personal space) is never
  said. This is where F3's per-status mapping falls short: one message for every conflict.
  *Fix:* hide or disable "Salir del espacio" for the last owner and for personal spaces, with the reason under it.
  Map the API's 409 `reason` codes (last owner, duplicate statement, space not empty) to their own messages and
  keep the generic conflict text as the fallback. Style the leave confirmation as destructive.
  *Command:* `/impeccable harden` (then `/impeccable clarify` for the copy).
- **[N3 · P2] Pagos rows on the phone wrap their actions.**
  *Why:* each payment row is amount + "Marcar como pagado" + edit, with the trash icon pushed to a third line of
  its own. It is repeated 7 times, doubles the page length and puts a destructive icon right under the primary
  action.
  *Fix:* on phones, keep amount + main action on one line and move edit/delete into a `more_vert` menu (as on
  Metas).
  *Command:* `/impeccable layout`.
- **[N5 · P2] Importar does not use what it already knows.**
  *Why:* right after creating the only account ("Nubank Visa", bank Nubank), Importar shows both "Institución*" and
  "Cuenta*" empty. Pressing Importar turns both red with "Campo obligatorio". This is the step the checklist
  pushes the user to next.
  *Fix:* preselect the account when there is only one, and derive the institution from the account (or drop the
  field when the account has a bank).
  *Command:* `/impeccable onboard`.
- **[N4 · P2] Hidden sections redirect silently.**
  *Why:* the editor (Miembros: NONE) who opens /miembros from a link lands on Resumen with no explanation. Jordan will
  think the link is broken.
  *Fix:* a snackbar or an inline page: "No tienes acceso a Miembros en «Casa». Pídeselo a quien administra el
  espacio."
  *Command:* `/impeccable clarify`.

## Persona red flags

**Jordan (first-timer, newcomer persona):** the path works: checklist, dialog, confirmation, next step. Breaks at
Importar, where the account just created is not selected and both fields go red (N5). Movimientos greets an empty
space with four filter fields above the empty state (N15). Patrimonio, Pagos and Viajes show two primary buttons for
the same action (N9).

**Casey (phone, one hand):** Patrimonio and Resumen pan sideways (N1). Pagos rows run to three lines with an
isolated trash can (N3). The Movimientos filters take the whole first screen (N15). "Entrar a la demo" is 40 px tall,
under the 44 px target (F14 residue). Good: the bottom nav with badge, the save bar on Presupuestos that stays above
it, and the skeletons.

**Sam (keyboard):** the focus ring is clear (2 px primary) in both themes, and dialogs trap focus. But the first
Tab goes into the 12-item navigation with no skip link, and the "?" shortcut sheet can only be found by accident
(N10).

**Riley (stress tester):** "Salir del espacio" on a personal space ends in a wrong diagnosis (N2). A full reload in
the demo drops the account just created, so the checklist goes back to step 1 (a mock state limit; worth a
line in the demo banner). Deleting a trip expense now offers "Deshacer" (good).

**Household member (viewer, from PRODUCT.md):** the login copy promises "todo pasa a solo lectura, salvo marcar
pagos como pagados". In practice Bruno also gets "Agregar pago", edit and delete on Pagos (the PAYMENTS: EDIT
override) (N16). Presupuestos tells him to "Define un tope" above disabled fields, with no read-only note.

## Cognitive load

Checklist failures: **2 of 8** (moderate, unchanged count, different items).
- *Single focus* on the phone Movimientos (filters before content).
- *Progressive disclosure* on Presupuestos, which still shows all 16 categories with "R$ Sin tope" fields. The new
  hint helps, but it does not collapse anything.

Decision points over 4 options: the Movimientos filters (5) and the newcomer checklist (4 steps, but only one is
primary at a time, which is correct).

## Minor observations

- **N6 · P2** Editor's Resumen: green lead "lo que entra cubre los gastos" next to a red "Saldo mensual" tile (below
  its R$ 2.000 goal). The two signals contradict each other. Key the lead's tone to the goal as well.
- **N7 · P3** "Mes específico" KPIs show "US$ 1.725,19" without "≈". "Mes normal" uses "≈ US$" (Principle 2).
- **N8 · P3** Presupuestos: unset caps still read "R$ Sin tope" (prefix before a placeholder). Hide the prefix while
  the field is empty.
- **N9 · P3** Empty Patrimonio / Pagos / Viajes: the header button and the empty-state button do the same thing. Hide
  the header button while the empty state is shown.
- **N10 · P3** No skip link, and no visible entry point for the "?" shortcuts (add it to the avatar menu or the drawer
  footer).
- **N11 · P3** The "Tu saldo en los próximos 90 días" card links to "Metas". The relation is unclear; name it
  ("Ver metas de ahorro") or link to Pagos, which feeds the projection.
- **N12 · P3** Pagos header: "Pagos del mes R$ 13.631,35" is red even when nothing is overdue (Meaning-Only Rule).
  Use neutral ink and keep red for "Atrasado".
- **N13 · P3** Role names: "Dueño" on the persona banner and login, "Propietario" on the Miembros badge.
- **N14 · P3** Viajes "Anotar un gasto": the field rows touch with no gap, and the "Fecha*" label crowds "Qué fue*".
- **N15 · P3** Movimientos on phones: the four filters fill the first screen, also in an empty space. Put them behind
  a "Filtros" button with a count.
- **N16 · P3** The viewer's login copy understates what the viewer can do on Pagos. Align the copy with the override.
- **N17 · P3** Reglas: "Palabras de la descripción, separadas por |" is still syntax. Use chips, or "una o varias
  palabras; separa con |" plus an example.

## Status of the previous findings

| ID | P | Was | Status | Evidence |
|----|---|-----|--------|----------|
| F1 | P0 | No first-run path; no UI to create accounts | **Fixed** | Newcomer persona, 4-step checklist with real progress, "Nueva cuenta" dialog, first-run Resumen card, Importar's "Primero, crea la cuenta". Residue: N5. |
| F2 | P1 | Missing icons rendered as text | **Fixed** | "Gastos" (Mes específico), "Disponible" and "Deudas" (Patrimonio) show icons. |
| F3 | P1 | English, technical API errors | **Partly fixed** | Spanish message per status with a next step. But the reached 409 is misdiagnosed ("Recarga e inténtalo de nuevo") and 400/422 are generic (N2). |
| F4 | P1 | Empty states without a way forward | **Fixed** | One empty-state pattern with an action on Movimientos, Importar, Pagos, Patrimonio, Viajes and Reglas; "Quitar filtros" for no results (source). |
| F5 | P2 | Phone toolbar truncation | **Fixed** | The space switcher shows "Personal" in full; the title shows only when there is no switcher. |
| F6 | P2 | Brand duplicated on desktop | **Fixed** | Desktop toolbar: Demo chip, switcher, theme, avatar; brand only in the side nav. |
| F7 | P2 | Mode bar wraps; "(por factura)" jargon | **Fixed** | "Promedio de 3 · 4 · 6 · 12 meses" on one line at 412 px. |
| F8 | P2 | "1 subieron" | **Fixed** | "1 subió de precio este mes". |
| F9 | P2 | "Toca" on desktop; no bank list | **Fixed** | "Elige el PDF del extracto · Santander, Nubank o Diners Club · hasta 10 MB". |
| F10 | P2 | Importar with no accounts: empty select | **Fixed** | Empty state with "Crear cuenta". |
| F11 | P2 | Zero KPIs on empty Patrimonio | **Fixed** | Only the empty state shows. |
| F12 | P2 | Presupuestos placeholder clutter, no guidance | **Partly fixed** | Starter hint added; the "R$ Sin tope" prefix and all 16 rows remain (N8). |
| F13 | P3 | Every KPI tile coloured | **Fixed** (residue) | Only off-goal tiles are red; "Meta: R$ 0" on Cuotas futuras remains. |
| F14 | P2 | 40 px persona buttons on /login | **Partly fixed** | Persona buttons are 44 px; "Entrar a la demo" is still 40 px. |
| F15 | P3 | Generic "Agregar" | **Fixed** | "Agregar pago", "Agregar activo", "Nueva meta", "Nuevo viaje". |
| F16 | P3 | Spinner instead of skeleton | **Fixed** | Skeletons in Patrimonio, Metas and Viajes (source; none caught on screen because loading is near-instant). |
| F17 | P2 | Trip expense delete without undo | **Fixed** | "Gasto «Cena (demo)» borrado · Deshacer". |

**Tally:** 13 fixed, 4 partly fixed, 0 still open.

## All findings (this run)

| ID | P | H | Where | What | Fix |
|----|---|---|-------|------|-----|
| N1 | P1 | 8 | Patrimonio, Resumen (412 px) | Document 549/505 px wide; sideways pan | Stacked rows or scroll container on phones |
| N2 | P1 | 5, 9 | Miembros (personal space) | Last owner offered "Salir"; 409 → wrong message | Hide/disable with reason; map 409 reasons |
| N3 | P2 | 8 | Pagos (phone) | Delete icon wraps to its own line | Overflow menu for edit/delete |
| N4 | P2 | 1 | /miembros as editor | Silent redirect | Explain the missing access |
| N5 | P2 | 5 | Importar after the first account | Account and bank not preselected | Preselect; derive the bank |
| N6 | P2 | 4 | Resumen lead vs tile | Green lead, red tile | Lead tone keyed to the goal |
| N7 | P3 | 2 | Mes específico | No "≈" on US$ | Add "≈" |
| N8 | P3 | 8 | Presupuestos | "R$ Sin tope" | Prefix only with a value |
| N9 | P3 | 4 | Empty Patrimonio, Pagos, Viajes | Two primaries for one action | Hide the header button when empty |
| N10 | P3 | 6, 7 | Shell | No skip link; "?" undiscoverable | Skip link; help entry in the menu |
| N11 | P3 | 2 | Projection card | "Metas" link unclear | Rename or retarget |
| N12 | P3 | 4 | Pagos header | Red total without overdue | Neutral ink |
| N13 | P3 | 4 | Login, banner vs Miembros | Dueño vs Propietario | One term |
| N14 | P3 | 8 | Viajes form | Rows touch; label crowding | Row gap |
| N15 | P3 | 8 | Movimientos (phone) | Filters fill the first screen | "Filtros" disclosure |
| N16 | P3 | 2 | Login copy vs viewer | Copy understates the override | Align the copy |
| N17 | P3 | 2 | Reglas | "separadas por \|" | Chips or an example |

## Questions to consider

- What would the first-run Resumen look like if it showed a ghosted version of the real month instead of a paragraph?
- Should a phone ever show a table, or should every table have a list form below 600 px?
- Should errors the API can name (last owner, duplicate statement) ever reach the generic message?

Questions skipped: delegated run.
