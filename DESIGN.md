---
name: Finanzas personales
description: Dual-currency (R$ + US$) personal finance PWA, Material 3 on the system font, light and dark.
colors:
  primary: "light-dark(#005cbb, #abc7ff)"
  on-primary: "light-dark(#ffffff, #002f65)"
  primary-container: "light-dark(#d7e3ff, #00458f)"
  secondary-container: "light-dark(#dae2f9, #3e4759)"
  tertiary-container: "light-dark(#77ff61, #015300)"
  surface: "light-dark(#faf9fd, #121316)"
  surface-container-low: "light-dark(#f4f3f6, #1a1b1f)"
  surface-container: "light-dark(#efedf0, #1f2022)"
  surface-container-highest: "light-dark(#e3e2e6, #343537)"
  on-surface: "light-dark(#1a1b1f, #e3e2e6)"
  on-surface-variant: "light-dark(#44474e, #e0e2ec)"
  outline: "light-dark(#74777f, #8e9099)"
  outline-variant: "light-dark(#c4c6d0, #44474e)"
  error: "light-dark(#ba1a1a, #ffb4ab)"
  pf-positive: "light-dark(#146c3e, #6fdc9c)"
  pf-negative: "light-dark(#ba1a1a, #ffb4ab)"
  pf-warning: "light-dark(#8a5a00, #ffb95c)"
  pf-chart-1: "light-dark(#257de0, #338ced)"
typography:
  headline:
    fontFamily: "Roboto, system-ui, -apple-system, 'Segoe UI', sans-serif"
    fontSize: "1.5rem"
    fontWeight: 400
    lineHeight: "2rem"
  title:
    fontFamily: "Roboto, system-ui, -apple-system, 'Segoe UI', sans-serif"
    fontSize: "1rem"
    fontWeight: 500
    lineHeight: "1.5rem"
  body:
    fontFamily: "Roboto, system-ui, -apple-system, 'Segoe UI', sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: "1.25rem"
  label:
    fontFamily: "Roboto, system-ui, -apple-system, 'Segoe UI', sans-serif"
    fontSize: "0.875rem"
    fontWeight: 500
    lineHeight: "1.25rem"
  figure:
    fontFamily: "Roboto, system-ui, -apple-system, 'Segoe UI', sans-serif"
    fontSize: "1.375rem"
    fontWeight: 600
    fontFeature: "tnum"
rounded:
  sm: "6px"
  md: "12px"
  card: "16px"
  dialog: "24px"
  pill: "999px"
spacing:
  xs: "4px"
  sm: "8px"
  gap: "12px"
  md: "16px"
  lg: "24px"
  xl: "32px"
components:
  card:
    backgroundColor: "{colors.surface-container-low}"
    rounded: "{rounded.card}"
    padding: "16px"
  kpi-card:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.card}"
    padding: "14px 16px"
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    rounded: "{rounded.pill}"
    height: "40px"
  nav-item-active:
    backgroundColor: "{colors.secondary-container}"
    rounded: "{rounded.pill}"
    height: "48px"
  badge:
    backgroundColor: "{colors.secondary-container}"
    rounded: "{rounded.pill}"
    padding: "1px 8px"
---

# Design System: Finanzas personales

## Overview

**Creative North Star: "The Household Ledger, Reconciled"**

A calm Material 3 workspace where the numbers lead. Surfaces are quiet tonal layers of a cool azure neutral; colour
is reserved for meaning: the azure primary for action and the current place, green for money that is fine, red for
money that is not, amber for a warning. Everything else is grey on purpose, so a red figure is impossible to miss.

Density is that of a good banking app, not a trading terminal: one card per question ("¿Cuánto me queda?",
"¿Voy dentro del tope?", "¿Qué vence?"), tables where comparison matters, and every figure in tabular numerals with
its currency (R$ / US$). The interface follows the platform (Material components, native `<select>` and `<dialog>`
where the bundle budget asks for it) so that it disappears into the monthly routine.

**Key Characteristics:**
- Material 3 tokens (`--mat-sys-*`, azure primary, green tertiary) emitted as `light-dark()`; one `color-scheme`
  switch flips the theme.
- System font stack, no web font download; hierarchy from Material's type roles.
- Tonal layering, almost no shadows; 16 px rounded cards with a hairline outline.
- Semantic money colours (`--pf-positive`, `--pf-negative`, `--pf-warning`) used for meaning only.
- Mobile: bottom navigation (4 sections + "Más") and a drawer; desktop: a 248 px side navigation.

## Colors

Restrained: a cool azure neutral carries the surfaces, one azure accent marks action and place.

### Primary
- **Azure Action** (`primary`): primary buttons, the active navigation item's text, links in cards, focus rings, the
  current step of a guide. Never decoration.

### Tertiary
- **Demo Green** (`tertiary-container`): only the "Demo" chip of the demo build.

### Neutral
- **Paper** (`surface`): page background.
- **Ledger** (`surface-container-low`): cards and the side navigation.
- **Tile** (`surface-container`): KPI tiles and the bottom navigation, one step above the cards.
- **Ink** (`on-surface`) and **Pencil** (`on-surface-variant`): text and secondary text; Pencil passes AA on every
  surface in both themes.
- **Hairline** (`outline-variant`): card borders, table rules, dividers.

### Semantic (app tokens, `src/styles.scss`)
- **Fine** (`--pf-positive`): balances ≥ goal, income, savings, done steps.
- **Over** (`--pf-negative`): expenses over a cap or over pace, debts, negative balances, overdue.
- **Careful** (`--pf-warning`): approaching a limit, unreconciled statements.
- **Series** (`chart-palette.ts`): the fixed colour-blind-safe order `#257de0, #f47230, #00b894, #f2a600`
  (dark steps alongside); assign in order, never cycle.

**The Meaning-Only Rule.** Green and red are statements about money. A chart bar, an icon or a badge is green or red
only when it says "fine" or "over"; neutral data uses the series blue.

**The Never-Alone Rule.** Colour never carries the meaning by itself: a sign (−R$), a word ("Atrasado", "Tope"),
a marker or an icon goes with it.

## Typography

**Body Font:** Roboto where the device has it, otherwise the system UI font (`system-ui, -apple-system, 'Segoe UI'`).

**Character:** One sans for everything; hierarchy comes from Material's roles, weight and colour, never from a second
family.

### Hierarchy
- **Headline** (`--mat-sys-headline-small`, 24/32): the page `h1`, one per page.
- **Title** (`--mat-sys-title-medium` / `-small`): card headings (`h2`), list item names, dialog titles.
- **Body** (`--mat-sys-body-medium`, 14/20): running text, table cells; `body-small` for captions and notes.
  Prose is capped at 60–65ch.
- **Label** (`--mat-sys-label-large` / `-medium` / `-small`): buttons, navigation, table headers, badges.
- **Figure** (`title-large` at 600, tabular numerals): KPI values; every amount uses `.num`
  (`font-variant-numeric: tabular-nums; white-space: nowrap`).

**The Currency-Always Rule.** An amount is printed with its symbol by `MoneyPipe` / `formatMoney` (`R$ 1.234,56`,
`US$ 1.234,56`, pt-BR grouping); conversions are prefixed "≈". No bare numbers for money.

## Layout

- Shell: CSS grid of side navigation (248 px, sticky, ≥ 960 px) and content; under 960 px the side navigation is
  replaced by a modal `<dialog>` drawer and a fixed bottom bar (5 columns: Resumen, Movimientos, Por revisar, Pagos,
  Más). Both navigations are always in the markup; CSS chooses, so a prerendered page fits every screen.
- Content column: max 1200 px, padding 16/12 px on phones (plus the bottom bar's 84 px) and 24/32 px on desktop.
- Page anatomy: `.page-header` (h1 left, one primary action right), an optional one-line description, then cards.
- Grids: `.kpi-grid` (2 columns, 3 or 5 on wide screens), `.two-col` (1 column, 2 at ≥ 960 px), `.form-row`.
- Spacing on a 4 px base: 4, 8, 12 (`--pf-gap`), 16, 24, 32. Cards are separated by 16 px; groups inside a card by 12.
- Deferred sections reserve their height (`.section-placeholder`, `.chart-placeholder`) so nothing shifts (CLS 0).

## Elevation & Depth

Flat by default, tonal layering instead of shadows: Paper → Ledger (cards) → Tile (KPIs, bottom bar). A hairline
outline (`outline-variant`) separates a card from the page in both themes. Shadows appear only on overlays (menus,
dialogs, snackbars, the /login card at `--mat-sys-level1`).

**The Flat-At-Rest Rule.** If it does not float above the page (overlay, sticky bar), it has no shadow.

## Shapes

Soft, consistent corners: 16 px cards (`--pf-radius`), 24 px dialogs and the /login card, 12 px placeholders and
inner panels, 6 px skeleton bars, pills (999 px) for buttons, chips, badges, the active navigation item and progress
bars. Borders are 1 px hairlines; a 4 px leading border on KPI tiles and the lead sentence carries their tone.

## Components

### Buttons
- **Shape:** pills (Material 3), 40 px tall; on phones primary actions keep a 44 px hit area.
- **Primary** (`mat-flat-button`): one per view, the page's main action, top right of `.page-header`.
- **Secondary** (`mat-stroked-button`) and **text** (`mat-button`): secondary actions, "Reintentar", links in cards.
- **Icon buttons:** always with an `aria-label`.

### Cards / Containers
- `.card`: Ledger background, hairline border, 16 px radius, 16 px padding, `h2` in `title-medium`.
- **KPI tile** (`app-kpi-card`): label with icon, figure, "≈" secondary line, optional goal line; tone on the leading
  border and the figure (positive / negative / warning / neutral).

### Inputs / Fields
- Material outlined form fields; persistent labels, hints for format, `mat-error` with a specific message.
- Native `<select>` styled as a pill for the space switcher (keeps MatSelect out of the initial bundle).

### Navigation
- Side navigation: groups "Día a día", "Planificar", "Datos" (uppercase `label-medium`), 48 px pill items, active =
  secondary container. Bottom bar: icon + label, active icon on a pill; "Por revisar" carries a count badge.

### Progress bar (`app-progress-bar`)
- 10 px pill track; fill green while within pace, red once ahead of the expected-pace marker (a 2 px vertical
  rule) or over the cap.

### Empty state (`app-empty-state`)
- Icon in a 56 px secondary-container circle, title, one sentence on why it matters, one primary action. Kinds:
  first use (teaches), no results (offers a way out), error (retry).

### First-run guide (`app-onboarding-checklist`)
- A card on Resumen with "Primeros pasos", a progress bar and four numbered steps measured from the data; the next
  step carries the only filled button. Dismissible, remembered per user and space.

### Skeletons
- Same boxes as the content they stand in for, with a soft shimmer that stops under `prefers-reduced-motion`.

## Do's and Don'ts

### Do:
- **Do** put the currency on every amount (`MoneyPipe`) and use tabular numerals (`.num`).
- **Do** use `--pf-positive` / `--pf-negative` only for meaning, with a sign or a word alongside.
- **Do** keep one filled (primary) button per view; the rest stroked or text.
- **Do** give every list an empty state with one clear action, and every load a skeleton in the final layout.
- **Do** reserve the height of anything deferred (CLS 0) and keep new UI lazy (`@defer`, lazy routes).
- **Do** keep touch targets ≥ 44 px on phones and a visible focus ring (2 px primary outline).

### Don't:
- **Don't** add a web font, a second family or display type in the app.
- **Don't** add shadows to cards at rest or colour to decorative elements.
- **Don't** import MatSelect, MatMenu, forms or the CDK overlay into the initial bundle of Resumen or /login.
- **Don't** show real data anywhere (screenshots, fixtures, docs): invented examples only.
