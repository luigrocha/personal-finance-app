import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { stashInvitationToken } from './core/auth/pending-invitation';
import { permissionGuard } from './core/permissions/permission.guard';
import { DashboardPage } from './features/dashboard/dashboard-page';

/** Every app page; all of them need a session (see authGuard). */
const appRoutes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    canActivate: [permissionGuard('DASHBOARD')],
    title: $localize`:@@title.dashboard:Resumen`,
    // Eager: it is the landing page, so loading it with main saves one round trip before the first paint.
    component: DashboardPage,
  },
  {
    path: 'import',
    canActivate: [permissionGuard('IMPORT')],
    title: $localize`:@@title.import:Importar extracto`,
    loadComponent: () => import('./features/import/import-page').then((m) => m.ImportPage),
  },
  {
    path: 'transactions',
    canActivate: [permissionGuard('TRANSACTIONS')],
    title: $localize`:@@title.transactions:Movimientos`,
    loadComponent: () => import('./features/transactions/transactions-page').then((m) => m.TransactionsPage),
  },
  {
    path: 'budgets',
    canActivate: [permissionGuard('BUDGETS')],
    title: $localize`:@@title.budgets:Presupuestos`,
    loadComponent: () => import('./features/budgets/budgets-page').then((m) => m.BudgetsPage),
  },
  {
    path: 'payments',
    canActivate: [permissionGuard('PAYMENTS')],
    title: $localize`:@@title.payments:Calendario de pagos`,
    loadComponent: () => import('./features/payments/payments-page').then((m) => m.PaymentsPage),
  },
  {
    path: 'patrimonio',
    canActivate: [permissionGuard('ASSETS')],
    title: $localize`:@@title.patrimonio:Patrimonio`,
    loadComponent: () => import('./features/patrimonio/patrimonio-page').then((m) => m.PatrimonioPage),
  },
  {
    path: 'revisar',
    canActivate: [permissionGuard('TRANSACTIONS')],
    title: $localize`:@@title.review:Por revisar`,
    loadComponent: () => import('./features/review/review-page').then((m) => m.ReviewPage),
  },
  {
    path: 'recurrentes',
    canActivate: [permissionGuard('PLANNING')],
    title: $localize`:@@title.recurring:Cobros recurrentes`,
    loadComponent: () => import('./features/recurring/recurring-page').then((m) => m.RecurringPage),
  },
  {
    path: 'viajes',
    canActivate: [permissionGuard('PLANNING')],
    title: $localize`:@@title.trips:Viajes`,
    loadComponent: () => import('./features/trips/trips-page').then((m) => m.TripsPage),
  },
  {
    path: 'metas',
    canActivate: [permissionGuard('ASSETS')],
    title: $localize`:@@title.goals:Metas de ahorro`,
    loadComponent: () => import('./features/goals/goals-page').then((m) => m.GoalsPage),
  },
  {
    path: 'rules',
    canActivate: [permissionGuard('BUDGETS')],
    title: $localize`:@@title.rules:Reglas de categorías`,
    loadComponent: () => import('./features/rules/rules-page').then((m) => m.RulesPage),
  },
  {
    path: 'miembros',
    canActivate: [permissionGuard('MEMBERS')],
    title: $localize`:@@title.members:Miembros y permisos`,
    loadComponent: () => import('./features/members/members-page').then((m) => m.MembersPage),
  },
  {
    // The invitee is not a member yet: no permission guard, only the session (ADR 0013). The token itself was
    // moved out of the URL by the top-level `invitacion/:token` route below (security review 2, N6).
    path: 'invitacion',
    title: $localize`:@@title.invitation:Invitación`,
    loadComponent: () => import('./features/invitation/invitation-page').then((m) => m.InvitationPage),
  },
];

export const routes: Routes = [
  {
    path: 'login',
    title: $localize`:@@title.login:Iniciar sesión`,
    loadComponent: () => import('./features/login/login-page').then((m) => m.LoginPage),
  },
  // The link of an invitation email: keeps the token (sessionStorage) and continues on `/invitacion`, so the token
  // leaves the address bar and the history before anything else, even before the login.
  { path: 'invitacion/:token', canActivate: [stashInvitationToken], children: [] },
  { path: '', canActivateChild: [authGuard], children: appRoutes },
  { path: '**', redirectTo: '' },
];
