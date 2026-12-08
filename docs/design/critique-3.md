# Design critique: final re-score (independent run)

DEGRADED: single-context (delegated read-only run, no sub-agents; the Impeccable detector binary was not run, so
Assessment B is replaced by screenshots, DOM measurements and source reading).

- **Target:** the static demo at http://localhost:8095 (`/home/claude/wt-ux/frontend/dist/frontend/browser`, mock backend).
- **Surfaces:** /, Mes específico, /transactions, /revisar, /payments, /budgets, /recurrentes, /metas, /viajes, /import,
  /patrimonio, /rules, /miembros (Personal and Casa), /login. Personas: Propietario, Editor, Lector, Nuevo usuario,
  switched from /login and from the avatar menu.
- **Interactions:** newcomer "Crear cuenta" (dialog, save, checklist 1 de 4) then "Importar extracto" and an empty
  import; editor and viewer opening /miembros and /import by URL; deleting an asset; "Nuevo pago" empty submit;
  Casa members page; Tab from page load (skip link), avatar menu, "?" sheet; dark theme; the phone "Más" drawer.
- **How:** puppeteer-core, 1280x800 and 412x915 (isMobile, hasTouch), viewport-by-viewport captures through each
  page's scroll container (about 120 captures, read as images), plus `scrollWidth`, clipped-container and target-size
  checks in the DOM. Rubric: Impeccable `critique-rubric.md`, same 10 heuristics as before.
- **Caveat:** native date inputs show `mm/dd/yyyy` (headless Chrome en-US). Not scored.

## Design health score

| # | Heuristic | Before | After | Final | Key issue (what still blocks the next point) |
|---|-----------|--------|-------|-------|-----------------------------------------------|
| 1 | Visibility of System Status | 3 | 3 | 3 | Hidden sections now explain themselves ("No tienes acceso a «Miembros» en este espacio…"), snackbars confirm creates/deletes, checklist tracks real progress. Gap: an empty import turns the drop zone red with no words (M8). |
| 2 | Match System / Real World | 3 | 3 | 3 | Rule syntax now has an example, viewer copy matches reality, "Ver pagos agendados". But the numbers disagree between views: Mes específico "Balance" and a 72,6 % savings rate that ignore rent and bills (M1), reserve 2,7 vs 2,6 months (M2); the payment calendar has no weekday row (M6); "≈" still missing in Mes específico (N7). |
| 3 | User Control and Freedom | 3 | 3 | 3 | Undo on payments and trip expenses, every dialog cancels, checklist dismissable, "Volver a Propietario" in the banner. Active rules cannot be edited or deleted at all (M3); asset delete has no undo (M7). |
| 4 | Consistency and Standards | 2 | 3 | 3 | N6, N9, N12, N13 fixed. Small divergences remain: "Balance" vs "Saldo mensual", "72,6 %" vs "21,3%", "BRL" vs "Real (R$)", "R$ 1800" vs "R$ 1.800,00", undo on some deletes only, "Cuotas futuras" red in one mode and neutral in the other (M14, M7). |
| 5 | Error Prevention | 3 | 3 | 3 | Last owner is no longer offered "Salir" (reason shown), Importar preselects the only account and its bank, read-only fields for the viewer. Residue: "Monto" defaults to 0 and then errors; Institución not derived for an account without a bank (M9). |
| 6 | Recognition Rather Than Recall | 3 | 3 | 4 | Labelled nav with section groups and badges, skip link, "Atajos de teclado ?" in the avatar menu, checklist steps that link to their pages, inline example on Reglas. Nothing important needs memorising. |
| 7 | Flexibility and Efficiency | 3 | 3 | 3 | g+letter shortcuts now discoverable, bulk confirm + "Crear regla" in Por revisar, CSV export, persona switch from the menu. Still no bulk actions in Movimientos or Pagos; rules cannot be reused/edited (M3). |
| 8 | Aesthetic and Minimalist Design | 3 | 3 | 3 | No page pans sideways anymore (`scrollWidth` = 412 on every route), Pagos rows use an overflow menu, filters behind "Filtros", "Sin tope" without prefix. New: desktop "Dónde dejar de gastar" clips its US$ column (M4); phone Patrimonio table still cramped (M5); KPI icons squashed on phone (M10); Presupuestos still lists 16 rows (F12). |
| 9 | Error Recovery | 2 | 3 | 3 | Known 409s now map to their own message (last owner, personal space, already paid, already imported). Still generic: 400/422 "Algunos datos no son válidos", and dialog errors "Campo obligatorio" / "Monto inválido" on Nuevo pago (F3 residue). |
| 10 | Help and Documentation | 2 | 3 | 3 | Checklist, first-run card, explanatory empty states, shortcut sheet now reachable, rule example. Help is not role-aware: the viewer reads "Confírmalo o corrígelo" and "Planifica tu próximo viaje" with no way to act (M13). |
| **Total** | | **27/40** | **30/40** | **31/40** | **Good** |

The pass fixed almost everything it targeted (15 of 17 N-items fully), but most fixes removed blockers that were
already priced into a 3; only Recognition crosses to 4. New problems are mostly about numbers that disagree across
views and small polish on the phone.

## Design specificity verdict

Still clearly this product: two currencies everywhere, factura-based averages, pace markers with sentences, a
checklist tied to statement → review → caps → payments. The new members/permissions copy ("Eres el único
propietario…", "No tienes acceso a «Importar» en este espacio") speaks the domain. The weakest spot for specificity
is now trust in the numbers: the same concept (savings, reserve months, balance) shows different values on
different screens without saying why, which matters more in a finance app than any visual detail.

**Deterministic checks (manual):**
- Horizontal overflow: none. `scrollWidth == innerWidth` on all 12 routes x 4 personas x 2 viewports.
- Clipped container: `div.table-scroll` 458/442 px in "Dónde dejar de gastar" at 1280 px.
- Login buttons: 48 / 44 / 44 / 44 / 44 px. Phone shell: toolbar icon buttons 40x40, Resumen inline links 20 px tall.
- KPI icons on phone: `account_balance` 12x18, `shield` 11x18, `credit_score` 14x18 (should be 18x18).
- First Tab: "Saltar al contenido" → focuses `main`. Avatar menu lists personas and "Atajos de teclado ?".

## What's working

1. **Permissions explain themselves.** Viewer and editor get "No tienes acceso a «Miembros» en este espacio. Pide
   acceso a quien lo administra." instead of a silent redirect; Presupuestos and Por revisar say "Solo lectura" /
   "Puedes ver lo que está por revisar, pero no confirmarlo"; the login copy now matches Bruno's Pagos override.
2. **The newcomer path is unbroken.** Crear cuenta (sensible defaults) → "1 de 4 pasos hechos" → Importar with
   Institución "Nubank" and Cuenta "Nubank Visa" already selected.
3. **Phone layout holds.** No sideways panning, Pagos rows are amount + "Marcar como pagado" + kebab, Movimientos
   opens on content with a "Filtros" button.

## Priority issues

- **[M1 · P2] Mes específico shows a different kind of number under familiar names.**
  *Why:* "Balance R$ 8.712,22" is ingresos − gastos de tarjeta (12.000 − 3.287,78), so rent, condominio and bills
  are left out, and "Tasa de ahorro 72,6 %" sits next to Mes normal's 21,3 %. "Balance" is also the only English-ish
  label; Mes normal says "Saldo mensual". A user switching modes will think they saved 72 % this month.
  *Fix:* include scheduled payments already paid this month (or label it "Ingresos menos gastos con tarjeta"), name
  it "Saldo del mes", and add one line under the KPIs saying what is counted. *Command:* `/impeccable clarify`.
- **[M2 · P2] Reserve months disagree between Resumen and Metas.**
  *Why:* Resumen: "2,7 meses" (Reserva líquida R$ 28.160). Metas, same reserve: "3 meses × R$ 10.707,47 de gasto
  mensual · hoy cubres 2,6 meses". Two denominators for one figure.
  *Fix:* one service for "gasto mensual" used by both, and show the denominator on Resumen too.
- **[M3 · P2] Active rules cannot be edited or deleted.**
  *Why:* "Reglas activas (6)" rows have no actions (source `rules-page.html` has only the create button). A wrong
  rule keeps miscategorising every import with no way out except creating a higher-priority one.
  *Fix:* row overflow menu with Editar / Eliminar, delete with "Deshacer". *Command:* `/impeccable harden`.
- **[M4 · P2] Desktop Resumen clips money in "Dónde dejar de gastar".**
  *Why:* at 1280 px the table is 458 px in a 442 px scroller; the "Ahorro US$/mes" header and values read
  "US$ 333,4" / "US$ 31,4", which look like wrong amounts.
  *Fix:* drop the US$ column below ~480 px card width (as the phone already does) or show US$ under R$ in one cell.
- **[M5 · P3] Patrimonio table on the phone is cramped.** The page no longer pans (N1 fixed), but names wrap to 4
  lines ("Acciones / de la / empresa / Demo (RSU)") and En US$ / Liquidez are off to the right. Use two-line rows below
  600 px. *Command:* `/impeccable adapt`.

## Persona red flags

**Jordan (newcomer):** path works end to end. Pressing Importar with no PDF only turns the drop zone border red, no
words (M8).

**Casey (phone):** no sideways scroll, good Pagos rows. Targets under 44 px: toolbar icons 40x40, the "Pagos de este
mes" / "15 movimientos por revisar" links 20 px tall (M11). KPI icons squashed (M10). Miembros "Editar permisos"
wraps to two lines inside its pill (M12).

**Sam (keyboard):** skip link first, focus lands on `main`, shortcuts sheet in the avatar menu. No blockers found.

**Riley (stress tester):** delete an asset → "Activo eliminado", no undo (M7). Create a bad rule → cannot remove it
(M3). Compare Mes normal and Mes específico → contradicting savings (M1).

**Household viewer (Bruno):** copy now matches the Pagos override and Presupuestos is clearly read-only. But Por
revisar's intro still says "Confírmalo o corrígelo", the red "7" badge asks for action he cannot take, and Viajes
shows "Planifica tu próximo viaje" with no action and no read-only note (M13).

## Cognitive load

Checklist failures: **1 of 8** (low; was 2). Single focus on phone Movimientos is fixed. Progressive disclosure
still fails on Presupuestos (all 16 categories, 10 of them "Sin tope", visible at once).

## Status of the previous findings

| ID | P | Was | Status | Evidence |
|----|---|-----|--------|----------|
| N1 | P1 | Phone page pans sideways (Patrimonio, Resumen) | **Fixed** | `scrollWidth` 412 on every route incl. Resumen after all lazy sections load; table scrolls inside its card. Residue: cramped table (M5). |
| N2 | P1 | Last owner offered "Salir", wrong 409 text | **Fixed** | No "Salir" button; "Eres el único propietario: para salir, haz propietario a otra persona." 409s mapped by detail in `error.interceptor.ts`. Copy residue on personal space (M12). |
| N3 | P2 | Pagos rows wrap delete icon | **Fixed** | Phone rows: amount + "Marcar como pagado" + kebab. |
| N4 | P2 | Silent redirect on hidden sections | **Fixed** | Snackbar "No tienes acceso a «Miembros»/«Importar» en este espacio. Pide acceso a quien lo administra." |
| N5 | P2 | Importar ignores the only account | **Fixed** | Newcomer: Institución "Nubank", Cuenta "Nubank Visa" preselected. Residue for accounts without a bank (M9). |
| N6 | P2 | Green lead vs red tile | **Fixed** | Viewer/Casa: neutral lead "cubre los gastos, pero queda por debajo de la meta de +R$ 2.000". |
| N7 | P3 | No "≈" in Mes específico | **Not fixed** | "US$ 1.725,19", "US$ 651,05", "US$ 1.825,74" without "≈". |
| N8 | P3 | "R$ Sin tope" | **Fixed** | Empty caps read "Sin tope". |
| N9 | P3 | Two primaries on empty pages | **Fixed** | Empty Patrimonio shows only "Agregar el primer activo". |
| N10 | P3 | No skip link; "?" undiscoverable | **Fixed** | "Saltar al contenido" is the first Tab stop; "Atajos de teclado ?" in the avatar menu. |
| N11 | P3 | Projection links to Metas | **Fixed** | "Ver pagos agendados". |
| N12 | P3 | Red "Pagos del mes" | **Fixed** | Neutral ink. |
| N13 | P3 | Dueño vs Propietario | **Fixed** | "Propietario" on login, menu and Miembros; no "Dueño" in the UI. |
| N14 | P3 | Viajes form rows touch | **Fixed** | Clear row gap; Fecha label no longer crowds. |
| N15 | P3 | Phone filters fill first screen | **Fixed** | "Filtros" button. |
| N16 | P3 | Viewer copy understates override | **Fixed** | "todo pasa a solo lectura salvo Pagos, que Bruno puede editar por un permiso especial"; read-only note on Presupuestos. |
| N17 | P3 | "separadas por \|" | **Fixed** | "Una o varias palabras de la descripción. Para varias, sepáralas con \| (ej.: uber\|cabify)". |
| F3 | P1 | Technical API errors | **Partly fixed** | 409s specific now; 400/422 and dialog errors still generic ("Monto inválido"). |
| F12 | P2 | Presupuestos clutter | **Partly fixed** | Prefix gone; all 16 rows remain. |
| F13 | P3 | KPI colour | **Fixed (residue)** | "Cuotas futuras · Meta: R$ 0" still red in Mes normal, neutral in Mes específico. |
| F14 | P2 | Small login buttons | **Fixed** | 48 / 44 px. Shell targets: M11. |

**Tally:** 15 of 17 N-items fixed, 1 not fixed (N7); of leftover F-items, F14 fixed, F3/F12/F13 partly.

## All findings (open after this run)

| ID | P | H | Where | What | Fix |
|----|---|---|-------|------|-----|
| M1 | P2 | 2, 4 | Resumen · Mes específico | "Balance" and 72,6 % savings ignore fixed payments; contradict Mes normal | Count paid scheduled payments or relabel; "Saldo del mes"; one explanatory line |
| M2 | P2 | 2, 4 | Resumen vs Metas | Reserve 2,7 vs 2,6 months | One "gasto mensual" source; show denominator |
| M3 | P2 | 3, 7 | Reglas | Active rules have no edit/delete | Row menu Editar/Eliminar + Deshacer |
| M4 | P2 | 8 | Resumen desktop, "Dónde dejar de gastar" | US$ column clipped (458/442 px) | Drop or stack the US$ column in narrow cards |
| N7 | P3 | 2 | Mes específico KPIs | No "≈" on US$ | Prefix "≈" |
| M5 | P3 | 8 | Patrimonio / Resumen (phone) | Table cramped, columns off-screen | Two-line rows below 600 px |
| M6 | P3 | 2, 6 | Pagos calendar | No weekday header; 1 Dec placed in column 1 though it is a Tuesday | L M M J V S D row and weekday offset |
| M7 | P3 | 3, 4 | Patrimonio delete | "Activo eliminado" without Deshacer (trips/payments have it) | Same undo snackbar |
| M8 | P3 | 1, 9 | Importar, submit without PDF | Drop zone turns red with no message | "Elige el PDF del extracto" error text, announced |
| M9 | P3 | 5 | Importar (editor, Casa) | Cuenta preselected, Institución empty | Derive bank from account or hide field |
| M10 | P3 | 8 | KPI tiles (phone) | Icons squashed to 11–14 px wide | `flex: none` on the icon |
| M11 | P3 | 8 | Phone shell / Resumen | Targets < 44 px: toolbar 40x40, inline links 20 px | 44 px hit areas |
| M12 | P3 | 2 | Miembros, personal space | "para salir, haz propietario a otra persona" contradicts "no se comparte"; "Editar permisos" wraps on phone, text touches button on desktop | "Es tu espacio personal: no se puede abandonar."; nowrap + gap |
| M13 | P3 | 10 | Viewer: Por revisar, nav badge, Viajes | Action copy and red badge for a read-only role; empty Viajes with no note | Role-aware intro and empty states; neutral badge for viewers |
| M14 | P3 | 4 | Presupuestos, Nuevo pago, KPIs | "R$ 1800"; "72,6 %" vs "21,3%"; "BRL" vs "Real (R$)"; Monto defaults 0 → "Monto inválido" | Shared number/currency formatting; empty amount default; specific error text |
| M15 | P3 | 2 | Miembros · Historial | "Eliminó un viaje (#3)"; masked emails next to full ones | Use the trip name; one email policy |
| M16 | P3 | 2 | Importar (editor) | "Todavía no importaste extractos" while Historial says Ana imported one (may be mock data) | Check list scoping / copy |
| F3 | P3 | 9 | Error interceptor, dialogs | 400/422 and "Campo obligatorio"/"Monto inválido" generic | Field-level messages from the API's validation details |
| F12 | P3 | 8 | Presupuestos | 16 rows, 10 "Sin tope" | Collapse "Sin tope" categories behind "Mostrar todas" |
| F13 | P3 | 4 | Resumen KPI | "Cuotas futuras · Meta: R$ 0" red in one mode only | Same tone rule in both modes |

## Questions to consider

- Should Mes específico and Mes normal share one definition of "saldo" and "tasa de ahorro", with the month view
  marked as partial?
- Should every delete in the app (asset, rule, goal) follow the trip/payment pattern: no confirm, snackbar with undo?
