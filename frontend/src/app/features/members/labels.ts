import { AccessLevel, AccountScope, Section, SpaceRole } from '../../core/models';

export const ROLE_LABELS: Record<SpaceRole, string> = {
  OWNER: $localize`:@@members.role.OWNER:Propietario`,
  ADMIN: $localize`:@@members.role.ADMIN:Administrador`,
  EDITOR: $localize`:@@members.role.EDITOR:Editor`,
  VIEWER: $localize`:@@members.role.VIEWER:Lector`,
};

export const SECTION_LABELS: Record<Section, string> = {
  DASHBOARD: $localize`:@@members.section.DASHBOARD:Resumen y proyección`,
  TRANSACTIONS: $localize`:@@members.section.TRANSACTIONS:Movimientos y "Por revisar"`,
  IMPORT: $localize`:@@members.section.IMPORT:Importar facturas`,
  BUDGETS: $localize`:@@members.section.BUDGETS:Presupuestos y reglas`,
  PAYMENTS: $localize`:@@members.section.PAYMENTS:Pagos programados y registro`,
  ASSETS: $localize`:@@members.section.ASSETS:Patrimonio y metas`,
  PLANNING: $localize`:@@members.section.PLANNING:Recurrentes y viajes`,
  ACCOUNTS: $localize`:@@members.section.ACCOUNTS:Cuentas`,
  MEMBERS: $localize`:@@members.section.MEMBERS:Miembros y permisos`,
};

export const LEVEL_LABELS: Record<AccessLevel, string> = {
  NONE: $localize`:@@members.level.NONE:Sin acceso`,
  VIEW: $localize`:@@members.level.VIEW:Ver`,
  EDIT: $localize`:@@members.level.EDIT:Editar`,
};

export const SCOPE_LABELS: Record<AccountScope, string> = {
  ALL: $localize`:@@members.scope.ALL:Todas las cuentas`,
  SELECTED: $localize`:@@members.scope.SELECTED:Solo algunas cuentas`,
};
