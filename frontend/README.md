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
| Public demo build | `npm run build:demo` | Mock data, `/` and `/login` prerendered (`index.html`, `login/index.html`; `index.csr.html` for every other route). Writes to the same `dist/` as `npm run build`. Then `npm run check:prerender`. |
| Docker | `docker build -t pf-frontend .` | nginx serves the SPA with history fallback and proxies `/api/` to `backend:8080`. |

Open <http://localhost:4200>.

## Quality

```bash
npm run lint      # angular-eslint (OnPush, signals, control-flow rules enforced)
npm run test:ci   # Vitest + jsdom, headless (no browser needed)
npm run build     # production build with bundle budgets
npm run check:csp        # after `npm run build`: the app under the nginx CSP in headless Chrome
npm run check:prerender  # after `npm run build:demo`: prerendered pages hydrate without re-render or errors
```

## Structure

```
src/app
├── core/            # singletons
│   ├── api/         # typed HttpClient services, one per REST resource
│   ├── auth/        # AuthService (session via /me), authGuard, 401 + credentials interceptors, lazy user menu
│   ├── models/      # TS mirror of docs/api-contract.md + Spanish enum labels ($localize)
│   ├── interceptors/# loading, error (RFC 7807 → snackbar)
│   ├── demo/        # mock/demo builds only: MockHttpBackend, personas ("Ver la demo como…")
│   ├── mocks/       # synthetic fixtures + in-memory MockBackend
│   └── services/    # theme (light/dark), notifications, loading
├── shared/          # pipes (money, dualMoney, categoryLabel), kpi-card, progress-bar, chart, month-picker
└── features/        # lazy-loaded pages: dashboard, import, transactions, budgets, payments, rules
```

- **State**: `rxResource` + `signal`/`computed`/`linkedSignal`; no NgRx needed at this size.
- **Mock mode**: the `mock` build configuration swaps `src/environments/*` via `fileReplacements`, so the fake
  backend is never shipped in real builds.
- **Prerendered demo** (ADR 0008): only the `demo` configuration has a server entry (`main.server.ts`,
  `app.config.server.ts`, `outputMode: static`) and hydration (`environments/hydration.demo.ts`: transfer cache,
  incremental hydration). Templates must render the same markup on the server and in the browser: no screen-size
  or storage reads in templates (the nav layout is pure CSS), browser APIs behind `isPlatformBrowser`/`try`.
- **Login** (ADR 0009): the backend does the Google login and keeps an `HttpOnly` session cookie; the SPA only
  checks `GET /me`. Every route except `/login` has `authGuard`; a 401 goes to `/login?returnUrl=…`. With
  `npm start` the API is on another origin (`:8080`), so `credentialsInterceptor` sends cookies and the
  `X-XSRF-TOKEN` header; `environment.authBaseUrl` is where "Continuar con Google" navigates. The demo/mock
  build has no real login (`/auth/providers` → `{ demo: true }`).
- **Charts**: ECharts through `ngx-echarts`, tree-shaken (`core/config/echarts.ts`) and lazy-loaded.
- **i18n**: UI strings are marked with `i18n` / `$localize` (source locale `es`); run `npm run extract-i18n`
  to produce a translation file.
