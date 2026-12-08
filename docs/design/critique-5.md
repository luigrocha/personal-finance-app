# Design critique: fifth re-score (independent run)

DEGRADED: single-context (delegated read-only run, no sub-agents; the Impeccable detector binary was not run, so
Assessment B is replaced by screenshots, DOM measurements and source reading).

- **Target:** the static demo at http://localhost:8095 (`/home/claude/wt-ux/frontend/dist/frontend/browser`, mock
  backend), built from `0ad356e Merge ux/impeccable: fourth design critique round` (content commit `9f2a2b1`).
- **Surfaces:** /, Mes específico, /transactions, /revisar, /payments, /budgets, /recurrentes, /metas, /viajes, /import,
  /patrimonio, /rules, /miembros (Personal and Casa), /login. Personas: Propietario, Editor, Lector, Nuevo usuario.
- **Interactions:** rule edit (desktop and phone: focus, row mark, Escape); asset delete; "Agregar pago" empty submit;
  Casa members (desktop, phone); Presupuestos "Mostrar N categorías" (Personal, Casa, newcomer); editor Importar in
  Casa; viewer Pagos actions; Mes específico; Tab from page load; phone "Más" drawer; dark theme on phone.
- **How:** puppeteer-core, 1280x800 and 412x915 (isMobile, hasTouch); every route walked for owner, viewer and
  newcomer on both viewports (editor on Importar, Resumen, Movimientos, Pagos), scrolled in steps through the page's
  scroll container so lazy Resumen sections load (~150 captures in `/tmp/crit5/shots/`, read as images), plus
  `scrollWidth`, target-size and computed-style checks in the DOM. Rubric: Impeccable `critique-rubric.md`, same 10
  heuristics and the same strictness as critique-4.
- **Caveat:** native date inputs show `yyyy-mm-dd`/`mm/dd/yyyy` (headless Chrome). Not scored.

## Design health score

| # | Heuristic | 3rd | 4th | 5th | Key issue (what still blocks the next point) |
|---|-----------|-----|-----|-----|-----------------------------------------------|
| 1 | Visibility of System Status | 3 | 3 | 3 | Q6 fixed (rule edit focuses "Texto a buscar", marks the row, Escape returns to "Nueva regla"). Still: Resumen inline links 20 px (M11); a Lector with a per-section "Pagos: edita" override sees full edit controls on Pagos while the banner and the member row only say "Lector" (R2). |
| 2 | Match System / Real World | 3 | 3 | 3 | Q1 fixed (Ingresos R$ 13.262,50 = Recibido + por recibir) and the calendar now has L M X J V S D with the right offset (M6). Still: reserve 2,7 (Resumen) vs 2,6 (Metas) months (M2); Casa "Compras online por mes −R$ 14,97" (R3); "Eliminó un viaje" without a name (M15). |
| 3 | User Control and Freedom | 3 | 3 | 3 | Escape now cancels rule edit. Asset delete still a confirm "No se puede deshacer" while rules, payments and trips undo (M7). |
| 4 | Consistency and Standards | 3 | 3 | 3 | "≈ ≈" gone (Q3), percentages unified to "21,3 %"/"72,6 %"/"397 %". Still "R$ 1800" in tope inputs vs "R$ 1.800,00", "BRL"/"USD" in Moneda vs "R$"/"US$" everywhere else, masked "c***@" next to full "carla@" (M14, M15), confirm-vs-undo on delete (M7). |
| 5 | Error Prevention | 3 | 3 | 3 | Unchanged: editor Importar preselects "Cuenta conjunta Demo" but leaves Institución empty (M9). |
| 6 | Recognition Rather Than Recall | 4 | 4 | 4 | Labelled grouped nav, skip link first on Tab, shortcut sheet, inline examples, scope notes; editing a rule now shows which row is being edited. |
| 7 | Flexibility and Efficiency | 3 | 3 | 3 | No change: bulk confirm only in Por revisar; no bulk actions in Movimientos or Pagos. |
| 8 | Aesthetic and Minimalist Design | 3 | 3 | 3 | Q2, Q4, Q7, Q9, F12 fixed. Still: phone Patrimonio table (M5), salary row kebab on its own line (Q5), newcomer table header above the empty state (Q8, the CSS fix does not apply), phone sticky save bar (R5). |
| 9 | Error Recovery | 3 | 3 | 3 | Dialog errors specific ("Ponle un nombre, p. ej. «Arriendo»", "Escribe un monto mayor que 0"); server 400/422 still "Algunos datos no son válidos" (F3). |
| 10 | Help and Documentation | 3 | 4 | 4 | Role-aware read-only copy, checklist, empty states and scope sentences still in place; the newcomer tip on Presupuestos remains. |
| **Total** | | **31/40** | **32/40** | **32/40** | **Good** |

The round closed the only P1 (Q1) and most P2/P3 items it targeted (Q2, Q3, Q4, Q6, Q7, Q9, M6, F12 fully; M14 and
Q8 in part). No heuristic moves, because each one that sat at 3 still carries at least one named residue, and the
items left untouched (M2, M5, M7, M9, M11, M15, M16, F3, Q5) map onto almost every heuristic. The product is now
free of arithmetic errors that were visible in the previous run; what is left is consistency and polish.

## Design specificity verdict

Unchanged and still strong: two currencies with "≈" conversions, factura averages, pace markers, a four-step
checklist tied to statement → review → caps → payments, permission copy in household terms. The Pagos card now adds
up: "Ingresos R$ 13.262,50" equals "R$ 12.000,00 / R$ 1.262,50" beside it, and the calendar reads like a real month.
The weakest spot in trust is now the two reserve figures (2,7 vs 2,6 months) and a negative "Compras online por mes"
in Casa.

**Deterministic checks (manual):**
- Horizontal overflow: none. `scrollWidth == innerWidth` on 12 routes x 3 personas x 2 viewports.
- Phone targets: avg toggles 44x44 (12 is 49x44), "Ver pagos agendados" 159x44. Still 20 px: "Pagos de este mes: 1
  de 7 pagados" (221x20), "15 movimientos por revisar" (169x20). Mes normal / Mes específico 40 px tall.
- First Tab: "Saltar al contenido".
- Rule edit: `document.activeElement` = INPUT pattern ("STREAMING|TELEFONIA|MUSICA") on desktop and phone; phone
  scrollTop 0 with the "Editar regla" heading visible below the toolbar; row has class `rule editing`.
- Q8: `.table-card.first-use` is applied but the `thead` computes `display: table-header-group`. The `thead` is
  created by CDK table at runtime and has no `_ngcontent` attribute, so the emulated-encapsulation selector
  `.table-card.first-use thead` never matches.
- Invitation rows: 56 / 36 / 37 px (were ~200).

## What's working

1. **Pagos is trustworthy again.** US$ income converted before adding; per-range totals are expense totals and match
   the rows; Monday-first calendar with weekday header and correct offset (1 Dec 2026 under "M").
2. **Rule editing is now a proper mode.** Focus lands in "Texto a buscar", the row is highlighted, Escape returns
   to "Nueva regla", and on phone the form sits right under the toolbar.
3. **Presupuestos is shorter.** Owner Personal sees 11 rows plus "Mostrar 5 categorías sin tope ni gasto este mes".
4. **Small fixes that read well:** compact invitation rows, "Monto" label floats above the R$ prefix, short Resumen
   cards keep their own height, Por revisar says read-only once.

## Priority issues

- **[M2 · P2, partly] Reserve months still disagree.** Resumen (Promedio de 4) "2,7 meses" with no denominator;
  Metas "3 meses × R$ 10.707,47 de gasto mensual (promedio de 3 meses) · … cubre 2,6 meses". Same reserve, two
  answers, one screen apart.
  *Fix:* have Metas use the Resumen average selection (or a fixed one for both) and show "promedio de N meses" on
  the Resumen tile.
- **[R2 · P2, new] Viewer with a Pagos override is not told why he can edit.** Bruno (banner "Lector", member row
  chip "Lector") sees "Agregar pago", "Marcar como pagado", Deshacer, edit and delete on Pagos, and the dialog opens
  and saves; no other page lets him act. The override (`PAYMENTS: 'EDIT'` in `fixtures.ts:367`) appears nowhere: Ana's
  row says "Solo: Cuenta conjunta Demo", Bruno's says nothing.
  *Fix:* show overrides on the member row ("Lector · Pagos: edita") and a one-line note on Pagos for that persona
  ("Puedes editar Pagos en este espacio").
- **[Q8 · P3, partly] Newcomer Movimientos still shows a table header above "Aún no hay movimientos".** Filters are
  gone, but Fecha / Descripción / Cuenta / Categoría / Monto (desktop) and Descripción / Monto (phone) remain.
  *Fix:* target the template-owned row: `.table-card.first-use .mat-mdc-header-row { display: none }` (or
  `:host ::ng-deep`), or don't render the header row when `firstUse()`.
- **[M5 · P3] Phone Patrimonio table still cramped** (Resumen and /patrimonio): "Acciones / de la / empresa / Demo /
  (RSU)", En US$ and Liquidez off-screen, "Patrimonio neto … R$ 120.725,00 U" clipped. Two-line rows below 600 px.

## Persona red flags

**Jordan (newcomer):** checklist and empty states are clear. Movimientos still shows a header row above the empty
state (Q8). Presupuestos now opens on the tip and a single "Mostrar 16 categorías sin tope ni gasto este mes" plus
disabled "Descartar / Guardar cambios": the tip says "Empieza por dos o tres categorías", but the page's only task
is behind a fold (R4).

**Casey (phone):** no sideways scroll; toolbar and avg toggles 44 px. Inline Resumen links 20 px, mode toggle 40 px
(M11). Salario row still puts its kebab alone on a line (Q5). Presupuestos' sticky save bar floats ~10 px above the
bottom nav with rows showing through the gap, and is always visible even when disabled (R5).

**Sam (keyboard):** skip link first; rule edit now moves focus and Escape cancels. No issue left on the paths tried.

**Riley (stress tester):** schedules a US$ income → Pagos totals now correct. Deletes an asset → confirm, no undo
(M7). Importing as the editor still requires picking a bank the account already implies (M9).

**Household viewer (Bruno):** read-only copy coherent on Por revisar and Viajes, but on Pagos he can do everything
with no explanation (R2). Casa Resumen shows "Compras online por mes −R$ 14,97 · Sin tope definido" (R3).

## Cognitive load

Checklist failures: **1 of 8** (low, unchanged). Progressive disclosure now passes for the owner on Presupuestos;
the remaining failure is the phone Patrimonio table (too many columns at once).

## Status of the previous findings (critique-4)

| ID | P | Was | Status | Evidence |
|----|---|-----|--------|----------|
| Q1 | P1 | Pagos Ingresos summed US$ as R$ | **Fixed** | "Ingresos R$ 13.262,50" = "R$ 12.000,00 / R$ 1.262,50"; Casa "R$ 6.000,00" consistent. |
| Q2 | P2 | Invitation row ~200 px | **Fixed** | Rows 56/36/37 px; email + "Lector · expira el 12/12" left, Revocar right (desktop and phone). |
| M2 | P2 | Reserve 2,7 vs 2,6 months | **Not fixed** (still partly, no change this round) | Resumen "2,7 meses" (avg 4, no denominator); Metas "promedio de 3 meses … 2,6 meses". |
| M5 | P3 | Phone Patrimonio table cramped | **Not fixed** | Names wrap to 4–5 lines; US$ column and total clipped at the right edge. |
| M6 | P3 | Calendar without weekdays | **Fixed** | "L M X J V S D" header, Monday first, 1 Dec under M (Tuesday); same in Casa and dark mode. |
| M7 | P3 | Asset delete without undo | **Partly** (unchanged) | Confirm "¿Eliminar "Previdência privada Demo" del patrimonio? No se puede deshacer…". |
| M9 | P3 | Institución not derived (editor) | **Not fixed** | Cuenta "Cuenta conjunta Demo" preselected, "Institución*" empty. |
| M11 | P3 | Phone targets < 44 px | **Partly** (unchanged) | Inline links 221x20 and 169x20; Mes normal/Mes específico 182x40 / 204x40. |
| M14 | P3 | Number/currency formatting | **Partly** | Percent spacing unified ("21,3 %", "72,6 %", "397 %", "88 %"). Still "R$ 1800"/"R$ 2200" in tope inputs, "BRL" in Nuevo pago Moneda, chart labels "R$ 298,6"/"R$ 1,2 mil". |
| M15 | P3 | Historial names, masked emails | **Not fixed** | "Ana Ejemplo · Eliminó un viaje"; "Invitó a c***@example.com" while "carla@example.com" is shown in full above. |
| M16 | P3 | Editor Importar empty vs Historial | **Not fixed** | "Todavía no importaste extractos" vs Historial "Ana Ejemplo · Importó una factura con 12 movimientos". |
| F3 | P3 | Generic server errors | **Not fixed** | No change to `error.interceptor.ts`. |
| F12 | P3 | Presupuestos 16 rows | **Fixed** | "Mostrar 5 categorías sin tope ni gasto este mes" (Personal), "Mostrar 10 …" (Casa viewer). Side effect for the newcomer: R4. |
| Q3 | P3 | "≈ ≈ US$" | **Fixed** | Tiles "≈ US$ 23.905,94", "≈ US$ 5.576,24", "≈ -US$ 5.487,13". |
| Q4 | P3 | "R$Monto*" collision | **Fixed** | Label "Monto*" floats on the outline, "R$" alone inside. |
| Q5 | P3 | Phone income row kebab wraps | **Not fixed** | Salario row: chip + amount + Deshacer on one line, kebab alone on the next (~60 px of empty row). |
| Q6 | P3 | Rule edit focus/mark/Escape | **Fixed** | Focus on pattern input, `.rule.editing` highlighted, Escape → "Nueva regla"; phone heading visible. |
| Q7 | P3 | "Dónde dejar de gastar" stretched | **Fixed** | Card ends after its sentence; Flujo card keeps its own height. |
| Q8 | P3 | Newcomer filters/header above empty state | **Partly** | Filters and "Limpiar" gone; table header still rendered (selector doesn't match, see checks). |
| Q9 | P3 | Read-only said twice (viewer) | **Fixed** | Intro "Lo importado que aún no se revisó…" + one box "Puedes ver … pero no confirmarlo…". |

**Tally:** 9 fixed (Q1, Q2, Q3, Q4, Q6, Q7, Q9, M6, F12), 4 partly (M7, M11, M14, Q8), 7 not fixed (M2, M5, M9,
M15, M16, F3, Q5; M2 was "partly" last round and saw no change). New: R2–R7.

## All findings (open after this run)

| ID | P | H | Where | What | Fix |
|----|---|---|-------|------|-----|
| M2 | P2 | 2, 4 | Resumen vs Metas | 2,7 vs 2,6 months, Resumen without denominator | One average for both, "promedio de N meses" on the tile |
| R2 | P2 | 1, 4 | Pagos (Lector with Pagos override), Miembros | Full edit controls for a "Lector", override not shown anywhere | "Lector · Pagos: edita" on the member row; one-line note on Pagos |
| M5 | P3 | 8 | Patrimonio table (phone, Resumen + /patrimonio) | Names wrap 4–5 lines, US$ and total clipped | Two-line rows / card list below 600 px |
| M7 | P3 | 3, 4 | Patrimonio delete | Confirm instead of the undo used elsewhere | Snackbar with Deshacer |
| M9 | P3 | 5 | Importar (editor, Casa) | Institución empty with Cuenta preselected | Derive bank from the account or hide the field |
| M11 | P3 | 1, 8 | Resumen phone | Inline links 20 px, mode toggle 40 px | 44 px hit areas (padding / min-height) |
| M14 | P3 | 4 | Presupuestos inputs, Nuevo pago, Gasto por categoría chart | "R$ 1800", "BRL", "R$ 298,6" | Thousands separator in inputs on blur, "R$"/"US$" labels in Moneda, chart labels via the shared formatter |
| M15 | P3 | 2, 4 | Miembros · Historial | "Eliminó un viaje" without name; masked vs full emails | Store/show the trip name; one email policy per page |
| M16 | P3 | 2 | Importar (editor) | Empty list vs Historial import | Check scoping or say "Aquí ves solo tus importaciones" |
| F3 | P3 | 9 | `error.interceptor.ts` | 400/422 → "Algunos datos no son válidos" | Map API validation details to field messages |
| Q5 | P3 | 8 | Pagos phone, received income row | Kebab alone on its own line | Let the chip shrink or move Deshacer into the menu |
| Q8 | P3 | 8 | Movimientos (newcomer) | Header row above empty state | `.first-use .mat-mdc-header-row {display:none}` or skip header row def |
| R3 | P3 | 2 | Resumen Casa (owner/viewer) | "Compras online por mes −R$ 14,97" (refund larger than purchases) | Clamp at R$ 0 and say "reembolsos mayores que compras", or exclude estornos from the average |
| R4 | P3 | 8, 10 | Presupuestos (newcomer) | All 16 categories folded; only a fold link and disabled Descartar/Guardar | When no category has a cap, show the list open (or the 5 most common), hide the save bar until a change |
| R5 | P3 | 8 | Presupuestos phone (all spaces, both themes) | Sticky save bar floats above the bottom nav, rows visible through the gap, permanently disabled | Anchor it flush to the nav with a solid surface, show it only when dirty |
| R6 | P3 | 8 | Miembros owner row (desktop) | "Eres el único propietario…" sits right of "Editar permisos", pushing chip and button out of the column the other rows use | Put the note under the name/email line |
| R7 | P3 | 8 | Por revisar (viewer) | Category text starts right after the description, so the column is ragged (x varies ~90 px) | Fixed-width description column or grid layout as in the owner view |

## Questions to consider

- Should per-section overrides be visible wherever the role is shown (banner, member row), so "Lector" never means
  "can edit payments" silently?
- Should the reserve figure be computed once (one average, one denominator) and read from both Resumen and Metas?
