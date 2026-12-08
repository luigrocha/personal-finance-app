# Design critique: fourth re-score (independent run)

DEGRADED: single-context (delegated read-only run, no sub-agents; the Impeccable detector binary was not run, so
Assessment B is replaced by screenshots, DOM measurements and source reading).

- **Target:** the static demo at http://localhost:8095 (`/home/claude/wt-ux/frontend/dist/frontend/browser`, mock
  backend), built from `cebc4fc ux: third critique round (M1–M15, N7)`.
- **Surfaces:** /, Mes específico, /transactions, /revisar, /payments, /budgets, /recurrentes, /metas, /viajes, /import,
  /patrimonio, /rules, /miembros (Personal and Casa), /login. Personas: Propietario, Editor, Lector, Nuevo usuario.
- **Interactions:** rule edit and rule delete (desktop and phone); asset delete; Importar with nothing chosen;
  "Agregar pago" empty submit; Casa members page; editor Importar in Casa; Mes específico; Tab from page load;
  phone "Más" drawer; dark theme on phone.
- **How:** puppeteer-core, 1280x800 and 412x915 (isMobile, hasTouch); every route walked for owner, viewer and
  newcomer on both viewports, scrolled in steps through the page's scroll container so lazy Resumen sections load
  (~110 captures in `/tmp/crit4/shots/`, read as images), plus `scrollWidth`, target-size and icon-size checks in the
  DOM. Rubric: Impeccable `critique-rubric.md`, same 10 heuristics and the same strictness as critique-3.
- **Caveat:** native date inputs show `mm/dd/yyyy` (headless Chrome en-US). Not scored.

## Design health score

| # | Heuristic | 2nd | 3rd | 4th | Key issue (what still blocks the next point) |
|---|-----------|-----|-----|-----|-----------------------------------------------|
| 1 | Visibility of System Status | 3 | 3 | 3 | Empty import now says what is missing (all three fields), rule delete confirms with Deshacer. Gaps: editing a rule moves neither focus nor highlight to what is being edited (Q6); Resumen inline links still 20 px. |
| 2 | Match System / Real World | 3 | 3 | 3 | Mes específico is now honest ("Saldo de movimientos", "Ahorro sobre movimientos", scope line, "≈"). But Pagos "Ingresos R$ 12.250,00" adds US$ 250 as R$ 250 (Q1), reserve 2,7 vs 2,6 months remains (M2), calendar still has no weekday row (M6). |
| 3 | User Control and Freedom | 3 | 3 | 3 | Rules are now editable and deletable with Deshacer (M3). Asset delete is a confirm with "No se puede deshacer" rather than undo; Escape does not leave rule-edit mode. |
| 4 | Consistency and Standards | 3 | 3 | 3 | F13 fixed (Cuotas futuras red in both modes). Still: "R$ 1800" vs "R$ 1.800,00", "BRL/USD" vs "R$/US$", "72,6 %" vs "21,3%", undo on payments/trips/rules but confirm on assets; new "≈ ≈ US$" on Patrimonio tiles (Q3). |
| 5 | Error Prevention | 3 | 3 | 3 | Monto starts empty, asset delete explains its consequence for goals. Residue: Institución not derived from the preselected account for the editor (M9). |
| 6 | Recognition Rather Than Recall | 3 | 4 | 4 | Labelled nav with groups, skip link, shortcut sheet, inline examples, scope notes. Nothing important needs memorising. |
| 7 | Flexibility and Efficiency | 3 | 3 | 3 | Rules can now be maintained; bulk confirm in Por revisar; CSV; g-shortcuts. Still no bulk actions in Movimientos or Pagos. |
| 8 | Aesthetic and Minimalist Design | 3 | 3 | 3 | M4, M10, M12 fixed. New: pending invitation row is ~200 px tall with the email, Revocar and meta spread apart (Q2); phone Patrimonio table still cramped (M5); Presupuestos still lists 16 rows (F12); "R$Monto*" label collision (Q4). |
| 9 | Error Recovery | 3 | 3 | 3 | Dialog errors are now specific ("Ponle un nombre, p. ej. «Arriendo»", "Escribe un monto mayor que 0", "Elige el PDF del extracto para importarlo."). Server 400/422 still map to "Algunos datos no son válidos" (F3). |
| 10 | Help and Documentation | 2 | 3 | 4 | The blocker named last round is gone: viewer copy is role-aware (Por revisar "Solo lectura: quien edita Movimientos lo confirma o corrige", Viajes "Tu rol es de solo lectura…", no actionable badge), Mes específico and Metas explain what their numbers count. Checklist, empty states and the shortcut sheet are in context. |
| **Total** | | **30/40** | **31/40** | **32/40** | **Good** |

The round fixed most of what it targeted (M1, M3, M4, M8, M10, M12, M13, N7, F13 fully), which removes the last
blocker on Help (3 → 4). Every other heuristic stays at 3 because each still has at least one named residue, and
the pass introduced two visible regressions (double "≈", invitation row) and left one real arithmetic error in Pagos.

## Design specificity verdict

Still clearly this product: two currencies, factura averages, pace markers, a checklist tied to statement → review →
caps → payments, permission copy that speaks the household domain. The Mes específico scope sentence ("Solo lo
registrado en Movimientos este mes. Arriendo y pagos fijos que no pasaron por una cuenta están en Mes normal.") is
exactly the kind of domain honesty a finance tool needs. The weakest spot remains trust in numbers: Pagos now shows
an income total that is simply wrong when a US$ income is scheduled.

**Deterministic checks (manual):**
- Horizontal overflow: none. `scrollWidth == innerWidth` on 12 routes x 3 personas x 2 viewports.
- Phone shell targets: toolbar icon buttons 44x44, space select 145x44, "Ver pagos agendados" 44 px. Still 20 px:
  "Pagos de este mes: 1 de 7 pagados", "15 movimientos por revisar". Mes normal / Mes específico toggle 40 px.
- KPI icons on phone: all 18x18 (M10 fixed).
- First Tab: "Saltar al contenido".
- `dualMoney` now adds "≈" itself, but `patrimonio-page.ts:61/69/76` still prefixes `'≈ '` → "≈ ≈ US$ 23.905,94".
- `.invitation .name { flex: 1 1 200px }` (members-page.scss) applies inside the column-flex `.who`, so the name
  gets a 200 px height basis.

## What's working

1. **Rules are maintainable.** Each active rule has labelled Editar / Eliminar ("Eliminar regla ACME|…"), edit reuses
   the form with "Guardar cambios / Cancelar", delete snackbars "Regla «ANUIDADE|IOF|JUROS» eliminada · Deshacer".
2. **Mes específico no longer contradicts Mes normal.** Renamed KPIs, a scope sentence, "≈" on converted US$, and the
   same tone rule for Cuotas futuras in both modes.
3. **Forms explain themselves.** Empty Importar marks Institución, Cuenta and the drop zone each with its own text;
   Nuevo pago starts with an empty amount and its errors say what to type.
4. **Viewer experience is coherent.** No red badge to act on, read-only notes where an action would be expected.

## Priority issues

- **[Q1 · P1] Pagos "Ingresos" adds a US$ income as reais.**
  *Why:* Personal, December: "Ingresos R$ 12.250,00" = R$ 12.000 + US$ 250 summed raw. The line next to it says
  "Recibido / por recibir R$ 12.000,00 / R$ 1.262,50" (= R$ 13.262,50). Two income totals on one card, ~R$ 1.000
  apart; `groupPayments` / `totalIncome` in `payments-page.ts` sum `p.amount` without converting by currency (the
  per-range "Días 1–10" totals use the same helper).
  *Fix:* convert with `fxUsd` before summing (as `monthTotals` already does), and add a unit test with a USD income.
  *Command:* `/impeccable harden`.
- **[Q2 · P2] Pending invitation row is broken on Miembros (Casa, owner, both viewports).**
  *Why:* "carla@example.com", "Revocar" and "Lector · expira el 12/12" are spread over ~200 px of empty card; it reads
  as a rendering bug on the page that manages access.
  *Fix:* scope the rule to recent rows (`.invitation > .name { flex: 1 1 200px }`) or set `.who .name { flex: none }`.
- **[M2 · P2, partly] Reserve months still disagree.** Metas now says "3 meses × R$ 10.707,47 de gasto mensual
  (promedio de 3 meses) · … cubre 2,6 meses"; Resumen (Promedio de 4) says "2,7 meses" with no denominator.
  *Fix:* show the denominator on the Resumen tile, or have Metas follow the Resumen average selection.
- **[M5 · P3] Phone Patrimonio table still cramped** (Resumen and /patrimonio): names wrap to 4 lines, En US$ and
  Liquidez off to the right. Two-line rows below 600 px. *Command:* `/impeccable adapt`.
- **[Q3 · P3] "≈ ≈ US$" on the three Patrimonio tiles** (owner and viewer). Remove the `'≈ '` prefix in
  `patrimonio-page.ts`.

## Persona red flags

**Jordan (newcomer):** checklist, empty states and the Importar "Primero, crea la cuenta de la tarjeta" step are
clear. Movimientos still shows Desde/Hasta/Cuenta/Categoría/Limpiar and a table header above "Aún no hay movimientos"
(Q8). Presupuestos shows 16 empty rows (with a helpful "Empieza por dos o tres categorías" tip).

**Casey (phone):** no sideways scroll, 44 px toolbar. The received Salario row wraps its kebab onto a line of its own
(row 156 px vs ~100 px, Q5). Inline Resumen links still 20 px tall (M11). Patrimonio table cramped (M5).

**Sam (keyboard):** skip link first. Pressing a rule's Editar leaves focus on `body`; the form changes above with no
announcement and Escape does not cancel (Q6).

**Riley (stress tester):** schedules a US$ income → Pagos "Ingresos" is wrong (Q1). Deletes an asset → clear confirm
("No se puede deshacer, y las metas que lo usan dejan de contarlo"), but unlike rules/payments/trips there is no undo.

**Household viewer (Bruno):** fixed. Por revisar says read-only twice (intro sentence and a box below it); Viajes
still leads with "Planifica tu próximo viaje" before the read-only note (cosmetic).

## Cognitive load

Checklist failures: **1 of 8** (low, unchanged). Progressive disclosure still fails on Presupuestos (16 categories,
10 "Sin tope", all visible).

## Status of the previous findings (critique-3)

| ID | P | Was | Status | Evidence |
|----|---|-----|--------|----------|
| M1 | P2 | Mes específico "Balance"/72,6 % read like Mes normal | **Fixed** | "Saldo de movimientos", "Ahorro sobre movimientos 72,6 %", scope sentence under the month picker. |
| M2 | P2 | Reserve 2,7 vs 2,6 months | **Partly** | Metas now states its denominator (promedio de 3 meses); Resumen still 2,7 with none. |
| M3 | P2 | Rules cannot be edited/deleted | **Fixed** | Editar / Eliminar per row with aria-labels; delete → snackbar with Deshacer. Residue Q6. |
| M4 | P2 | US$ column clipped in "Dónde dejar de gastar" | **Fixed** | Column removed; sentence "liberas R$ 1.843 (US$ 365) al mes". Residue: card stretches with ~350 px blank (Q7). |
| N7 | P3 | No "≈" in Mes específico | **Fixed** | "≈ US$ 1.725,19", "≈ US$ 651,05", "≈ US$ 1.825,74". Regression elsewhere: Q3. |
| M5 | P3 | Phone Patrimonio table cramped | **Not fixed** | "Acciones / de la / empresa / Demo / (RSU)"; En US$ cut at the right edge. |
| M6 | P3 | Calendar without weekdays | **Not fixed** | Grid still starts "1" in column 1 with no L M M J V S D row (1 Dec 2026 is a Tuesday). |
| M7 | P3 | Asset delete without undo | **Partly** | Now a confirm dialog naming the consequence; still no undo, unlike rules/payments/trips. |
| M8 | P3 | Empty import: red border, no words | **Fixed** | "Elige el banco del extracto", "Elige a qué cuenta pertenece", "Elige el PDF del extracto para importarlo." |
| M9 | P3 | Institución not derived (editor, Casa) | **Not fixed** | Cuenta "Cuenta conjunta Demo" preselected, Institución empty. |
| M10 | P3 | KPI icons squashed on phone | **Fixed** | All 18x18. |
| M11 | P3 | Phone targets < 44 px | **Partly** | Toolbar 44x44, select 44; Resumen inline links still 20 px, month toggle 40 px. |
| M12 | P3 | Personal-space hint, "Editar permisos" wraps | **Fixed** | Personal: "Tu espacio personal no se comparte…" only; pill one line on phone. |
| M13 | P3 | Viewer action copy, red badge | **Fixed** | Role-aware copy on Por revisar and Viajes; no badge for the viewer. |
| M14 | P3 | Number/currency formatting, Monto 0 | **Partly** | Monto empty and specific error fixed; "R$ 1800", "BRL"/"USD" in Moneda, "72,6 %" vs "21,3%" remain. |
| M15 | P3 | "Eliminó un viaje (#3)", masked emails | **Partly** | Id gone but name not shown ("Eliminó un viaje"); "c***@example.com" next to full emails remains. |
| M16 | P3 | Editor Importar empty vs Historial import | **Not fixed** | "Todavía no importaste extractos" while Historial: "Ana Ejemplo · Importó una factura con 12 movimientos" (may be mock data). |
| F3 | P3 | Generic errors | **Partly** | Dialog errors specific now; server 400/422 still "Algunos datos no son válidos" (`error.interceptor.ts:24-26`). |
| F12 | P3 | Presupuestos 16 rows | **Not fixed** | All 16 rows; newcomer gets a tip but no collapse. |
| F13 | P3 | Cuotas futuras tone differs by mode | **Fixed** | Red in both Mes normal and Mes específico. |

**Tally:** 9 fixed (M1, M3, M4, N7, M8, M10, M12, M13, F13), 6 partly (M2, M7, M11, M14, M15, F3), 5 not fixed
(M5, M6, M9, M16, F12).

## All findings (open after this run)

| ID | P | H | Where | What | Fix |
|----|---|---|-------|------|-----|
| Q1 | P1 | 2, 4 | Pagos summary | "Ingresos R$ 12.250,00" sums US$ 250 as R$ 250; contradicts "Recibido / por recibir" on the same card | Convert by currency before summing (`groupPayments`/`totalIncome`), test with a USD income |
| Q2 | P2 | 8 | Miembros · Invitaciones pendientes (desktop + phone) | Row ~200 px tall, email / Revocar / meta far apart | `.who .name { flex: none }` or scope the 200 px basis to recent rows |
| M2 | P2 | 2, 4 | Resumen vs Metas | 2,7 vs 2,6 months | Same average or denominator shown on Resumen |
| M5 | P3 | 8 | Patrimonio table (phone) | Names wrap to 4 lines, US$ off-screen | Two-line rows below 600 px |
| M6 | P3 | 2, 6 | Pagos calendar | No weekday row, no weekday offset | L M M J V S D header + offset |
| M7 | P3 | 3, 4 | Patrimonio delete | Confirm instead of the undo pattern used elsewhere | Snackbar with Deshacer |
| M9 | P3 | 5 | Importar (editor, Casa) | Institución empty with Cuenta preselected | Derive bank from account or hide field |
| M11 | P3 | 8 | Resumen phone | Inline links 20 px, month toggle 40 px | 44 px hit areas |
| M14 | P3 | 4 | Presupuestos, Nuevo pago, KPIs | "R$ 1800", "BRL", "72,6 %" vs "21,3%" | Shared number/currency formatting |
| M15 | P3 | 2 | Miembros · Historial | "Eliminó un viaje" without name; masked vs full emails | Trip name; one email policy |
| M16 | P3 | 2 | Importar (editor) | Empty list vs Historial import | Check scoping / copy |
| F3 | P3 | 9 | Error interceptor | 400/422 generic | Field-level messages from API validation details |
| F12 | P3 | 8 | Presupuestos | 16 rows, 10 "Sin tope" | Collapse "Sin tope" behind "Mostrar todas" |
| Q3 | P3 | 4 | Patrimonio tiles | "≈ ≈ US$ …" | Drop the `'≈ '` prefix in `patrimonio-page.ts:61,69,76` |
| Q4 | P3 | 8 | Nuevo pago dialog | Empty amount renders "R$Monto*" (prefix collides with unfloated label) | `floatLabel="always"` or show prefix only when filled |
| Q5 | P3 | 8 | Pagos phone, received income row | Kebab wraps alone onto a third line | Let the status chip shrink or move "Deshacer" into the menu |
| Q6 | P3 | 1, 3 | Reglas edit | Focus stays on body, edited row not marked, Escape doesn't cancel; phone scroll leaves the form heading under the toolbar | Focus the first field, mark the row, Escape = Cancelar, scroll-margin-top |
| Q7 | P3 | 8 | Resumen desktop | "Dónde dejar de gastar" card stretched to the Flujo card height, ~350 px blank | `align-self: start` or re-pair the cards |
| Q8 | P3 | 8 | Movimientos (newcomer) | Filters and table header above the empty state | Hide filters/header when there are no movements |
| Q9 | P3 | 8 | Por revisar (viewer) | Read-only stated twice (intro + box) | Keep one |

## Questions to consider

- Should every money total go through one currency-aware helper, so a USD row can never be summed raw again (Q1)?
- Should asset delete join the undo pattern so that every delete in the app behaves the same?
