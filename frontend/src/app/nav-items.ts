export interface NavItem {
  path: string;
  label: string;
  icon: string;
  /** Shown in the mobile bottom bar. */
  primary: boolean;
}

export const NAV_ITEMS: NavItem[] = [
  { path: '/', label: $localize`:@@nav.dashboard:Resumen`, icon: 'dashboard', primary: true },
  { path: '/transactions', label: $localize`:@@nav.transactions:Movimientos`, icon: 'receipt_long', primary: true },
  { path: '/import', label: $localize`:@@nav.import:Importar`, icon: 'upload_file', primary: true },
  { path: '/budgets', label: $localize`:@@nav.budgets:Presupuestos`, icon: 'savings', primary: true },
  { path: '/payments', label: $localize`:@@nav.payments:Pagos`, icon: 'calendar_month', primary: true },
  { path: '/revisar', label: $localize`:@@nav.review:Por revisar`, icon: 'inbox', primary: false },
  { path: '/recurrentes', label: $localize`:@@nav.recurring:Recurrentes`, icon: 'autorenew', primary: false },
  { path: '/viajes', label: $localize`:@@nav.trips:Viajes`, icon: 'flight_takeoff', primary: false },
  { path: '/metas', label: $localize`:@@nav.goals:Metas`, icon: 'flag', primary: false },
  { path: '/patrimonio', label: $localize`:@@nav.patrimonio:Patrimonio`, icon: 'account_balance', primary: false },
  { path: '/rules', label: $localize`:@@nav.rules:Reglas`, icon: 'rule', primary: false },
];
