import type { Section } from './core/models';

export type NavGroup = 'daily' | 'plan' | 'data';

export interface NavItem {
  path: string;
  label: string;
  icon: string;
  group: NavGroup;
  /** Shown in the mobile bottom bar (4 items + "Más"). */
  primary: boolean;
  /** Shows the number of transactions waiting for review. */
  reviewBadge?: boolean;
  /** Second key of the "g <key>" keyboard shortcut. */
  key: string;
  /** Hidden from the navigation (and guarded) when the member's level on it is NONE (ADR 0011). */
  section: Section;
}

export const NAV_GROUPS: { id: NavGroup; label: string }[] = [
  { id: 'daily', label: $localize`:@@nav.groupDaily:Día a día` },
  { id: 'plan', label: $localize`:@@nav.groupPlan:Planificar` },
  { id: 'data', label: $localize`:@@nav.groupData:Datos` },
];

export const NAV_ITEMS: NavItem[] = [
  { path: '/', label: $localize`:@@nav.dashboard:Resumen`, icon: 'dashboard', group: 'daily', primary: true, key: 'd', section: 'DASHBOARD' },
  { path: '/transactions', label: $localize`:@@nav.transactions:Movimientos`, icon: 'receipt_long', group: 'daily', primary: true, key: 'm', section: 'TRANSACTIONS' },
  { path: '/revisar', label: $localize`:@@nav.review:Por revisar`, icon: 'inbox', group: 'daily', primary: true, reviewBadge: true, key: 'r', section: 'TRANSACTIONS' },
  { path: '/payments', label: $localize`:@@nav.payments:Pagos`, icon: 'calendar_month', group: 'daily', primary: true, key: 'p', section: 'PAYMENTS' },
  { path: '/budgets', label: $localize`:@@nav.budgets:Presupuestos`, icon: 'savings', group: 'plan', primary: false, key: 'b', section: 'BUDGETS' },
  { path: '/recurrentes', label: $localize`:@@nav.recurring:Recurrentes`, icon: 'autorenew', group: 'plan', primary: false, key: 's', section: 'PLANNING' },
  { path: '/metas', label: $localize`:@@nav.goals:Metas`, icon: 'flag', group: 'plan', primary: false, key: 'o', section: 'ASSETS' },
  { path: '/viajes', label: $localize`:@@nav.trips:Viajes`, icon: 'flight_takeoff', group: 'plan', primary: false, key: 'v', section: 'PLANNING' },
  { path: '/import', label: $localize`:@@nav.import:Importar`, icon: 'upload_file', group: 'data', primary: false, key: 'i', section: 'IMPORT' },
  { path: '/patrimonio', label: $localize`:@@nav.patrimonio:Patrimonio`, icon: 'account_balance', group: 'data', primary: false, key: 'n', section: 'ASSETS' },
  { path: '/rules', label: $localize`:@@nav.rules:Reglas`, icon: 'rule', group: 'data', primary: false, key: 'l', section: 'BUDGETS' },
  { path: '/miembros', label: $localize`:@@nav.members:Miembros`, icon: 'group', group: 'data', primary: false, key: 'u', section: 'MEMBERS' },
];
