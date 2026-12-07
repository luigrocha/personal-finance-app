import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { DashboardPage } from './features/dashboard/dashboard-page';

/** Every app page; all of them need a session (see authGuard). */
const appRoutes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    title: $localize`:@@title.dashboard:Resumen`,
    // Eager: it is the landing page, so loading it with main saves one round trip before the first paint.
    component: DashboardPage,
  },
  {
    path: 'import',
    title: $localize`:@@title.import:Importar extracto`,
    loadComponent: () => import('./features/import/import-page').then((m) => m.ImportPage),
  },
  {
    path: 'transactions',
    title: $localize`:@@title.transactions:Movimientos`,
    loadComponent: () => import('./features/transactions/transactions-page').then((m) => m.TransactionsPage),
  },
  {
    path: 'budgets',
    title: $localize`:@@title.budgets:Presupuestos`,
    loadComponent: () => import('./features/budgets/budgets-page').then((m) => m.BudgetsPage),
  },
  {
    path: 'payments',
    title: $localize`:@@title.payments:Calendario de pagos`,
    loadComponent: () => import('./features/payments/payments-page').then((m) => m.PaymentsPage),
  },
  {
    path: 'patrimonio',
    title: $localize`:@@title.patrimonio:Patrimonio`,
    loadComponent: () => import('./features/patrimonio/patrimonio-page').then((m) => m.PatrimonioPage),
  },
  {
    path: 'revisar',
    title: $localize`:@@title.review:Por revisar`,
    loadComponent: () => import('./features/review/review-page').then((m) => m.ReviewPage),
  },
  {
    path: 'recurrentes',
    title: $localize`:@@title.recurring:Cobros recurrentes`,
    loadComponent: () => import('./features/recurring/recurring-page').then((m) => m.RecurringPage),
  },
  {
    path: 'viajes',
    title: $localize`:@@title.trips:Viajes`,
    loadComponent: () => import('./features/trips/trips-page').then((m) => m.TripsPage),
  },
  {
    path: 'metas',
    title: $localize`:@@title.goals:Metas de ahorro`,
    loadComponent: () => import('./features/goals/goals-page').then((m) => m.GoalsPage),
  },
  {
    path: 'rules',
    title: $localize`:@@title.rules:Reglas de categorías`,
    loadComponent: () => import('./features/rules/rules-page').then((m) => m.RulesPage),
  },
];

export const routes: Routes = [
  {
    path: 'login',
    title: $localize`:@@title.login:Iniciar sesión`,
    loadComponent: () => import('./features/login/login-page').then((m) => m.LoginPage),
  },
  { path: '', canActivateChild: [authGuard], children: appRoutes },
  { path: '**', redirectTo: '' },
];
