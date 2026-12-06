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
}

export const NAV_GROUPS: { id: NavGroup; label: string }[] = [
  { id: 'daily', label: $localize`:@@nav.groupDaily:Día a día` },
  { id: 'plan', label: $localize`:@@nav.groupPlan:Planificar` },
  { id: 'data', label: $localize`:@@nav.groupData:Datos` },
];

export const NAV_ITEMS: NavItem[] = [
  { path: '/', label: $localize`:@@nav.dashboard:Resumen`, icon: 'dashboard', group: 'daily', primary: true, key: 'd' },
  { path: '/transactions', label: $localize`:@@nav.transactions:Movimientos`, icon: 'receipt_long', group: 'daily', primary: true, key: 'm' },
  { path: '/revisar', label: $localize`:@@nav.review:Por revisar`, icon: 'inbox', group: 'daily', primary: true, reviewBadge: true, key: 'r' },
  { path: '/payments', label: $localize`:@@nav.payments:Pagos`, icon: 'calendar_month', group: 'daily', primary: true, key: 'p' },
  { path: '/budgets', label: $localize`:@@nav.budgets:Presupuestos`, icon: 'savings', group: 'plan', primary: false, key: 'b' },
  { path: '/recurrentes', label: $localize`:@@nav.recurring:Recurrentes`, icon: 'autorenew', group: 'plan', primary: false, key: 's' },
  { path: '/metas', label: $localize`:@@nav.goals:Metas`, icon: 'flag', group: 'plan', primary: false, key: 'o' },
  { path: '/viajes', label: $localize`:@@nav.trips:Viajes`, icon: 'flight_takeoff', group: 'plan', primary: false, key: 'v' },
  { path: '/import', label: $localize`:@@nav.import:Importar`, icon: 'upload_file', group: 'data', primary: false, key: 'i' },
  { path: '/patrimonio', label: $localize`:@@nav.patrimonio:Patrimonio`, icon: 'account_balance', group: 'data', primary: false, key: 'n' },
  { path: '/rules', label: $localize`:@@nav.rules:Reglas`, icon: 'rule', group: 'data', primary: false, key: 'l' },
];
