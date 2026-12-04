# Frontend — Personal Finance App

Angular 22 SPA (standalone components, signals, zoneless, Angular Material 3) for the
personal-finance backend. Mobile-first, installable as a PWA, Spanish UI with money in
BRL (`R$ 1.234,56`) plus a USD equivalent.

## Run

| Goal | Command | Notes |
| --- | --- | --- |
| Demo without backend | `npm run start:mock` | In-memory fake API with **synthetic** data (Demo User, card `4000 XXXX XXXX 0000`). A PDF named `*unsupported*.pdf` simulates the 422 error. |
| Against the backend | `npm start` | Calls `http://localhost:8080/api/v1` (see `src/environments/environment.development.ts`). |
| Production build | `npm run build` | Output in `dist/frontend/browser`; API at relative `/api/v1` (proxied by nginx). |
| Docker | `docker build -t pf-frontend .` | nginx serves the SPA with history fallback and proxies `/api/` to `backend:8080`. |

Open <http://localhost:4200>.

## Quality

```bash
npm run lint      # angular-eslint (OnPush, signals, control-flow rules enforced)
npm run test:ci   # Vitest + jsdom, headless (no browser needed)
npm run build     # production build with bundle budgets
```

## Structure

```
src/app
├── core/            # singletons
│   ├── api/         # typed HttpClient services, one per REST resource
│   ├── models/      # TS mirror of docs/api-contract.md + Spanish enum labels ($localize)
│   ├── interceptors/# loading, error (RFC 7807 → snackbar), mock backend
│   ├── mocks/       # synthetic fixtures + in-memory MockBackend
│   └── services/    # theme (light/dark), notifications, loading
├── shared/          # pipes (money, dualMoney, categoryLabel), kpi-card, progress-bar, chart, month-picker
└── features/        # lazy-loaded pages: dashboard, import, transactions, budgets, payments, rules
```

- **State**: `rxResource` + `signal`/`computed`/`linkedSignal`; no NgRx needed at this size.
- **Mock mode**: the `mock` build configuration swaps `src/environments/*` via `fileReplacements`, so the fake
  backend is never shipped in real builds.
- **Charts**: ECharts through `ngx-echarts`, tree-shaken (`core/config/echarts.ts`) and lazy-loaded.
- **i18n**: UI strings are marked with `i18n` / `$localize` (source locale `es`); run `npm run extract-i18n`
  to produce a translation file.
