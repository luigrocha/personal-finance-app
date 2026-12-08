import { Section } from '../../core/models';

/**
 * First-run guide of a space (Resumen): the four steps from an empty space to a useful one. Each step is done when
 * the data exists (never a "mark as done" click), so the guide tracks real progress and a second member of a shared
 * space sees the same state.
 */
export type OnboardingStepId = 'account' | 'import' | 'budgets' | 'payments';

export interface OnboardingCounts {
  accounts: number;
  statements: number;
  budgets: number;
  payments: number;
}

export interface OnboardingStep {
  id: OnboardingStepId;
  title: string;
  text: string;
  /** What the primary action says, and where it goes (`null`: opens the "Nueva cuenta" dialog). */
  action: string;
  link: string | null;
  /** The member needs EDIT here to do the step; steps they cannot do are left out. */
  section: Section;
  done: boolean;
}

export function onboardingSteps(c: OnboardingCounts): OnboardingStep[] {
  return [
    {
      id: 'account',
      title: $localize`:@@onboarding.account.title:Crea tus cuentas`,
      text: $localize`:@@onboarding.account.text:Cada tarjeta o cuenta bancaria, en R$ o US$. Los extractos y pagos se asignan a ellas.`,
      action: $localize`:@@onboarding.account.action:Crear cuenta`,
      link: null,
      section: 'ACCOUNTS',
      done: c.accounts > 0,
    },
    {
      id: 'import',
      title: $localize`:@@onboarding.import.title:Importa un extracto`,
      text: $localize`:@@onboarding.import.text:Sube el PDF de la factura de Santander, Nubank o Diners. Los movimientos llegan categorizados a «Por revisar».`,
      action: $localize`:@@onboarding.import.action:Importar extracto`,
      link: '/import',
      section: 'IMPORT',
      done: c.statements > 0,
    },
    {
      id: 'budgets',
      title: $localize`:@@onboarding.budgets.title:Pon topes de gasto`,
      text: $localize`:@@onboarding.budgets.text:Un tope mensual por categoría te avisa cuando gastas más rápido de lo previsto.`,
      action: $localize`:@@onboarding.budgets.action:Definir topes`,
      link: '/budgets',
      section: 'BUDGETS',
      done: c.budgets > 0,
    },
    {
      id: 'payments',
      title: $localize`:@@onboarding.payments.title:Agenda pagos e ingresos`,
      text: $localize`:@@onboarding.payments.text:Arriendo, facturas y sueldo. De aquí salen el calendario y tu saldo de los próximos 90 días.`,
      action: $localize`:@@onboarding.payments.action:Agregar pago`,
      link: '/payments',
      section: 'PAYMENTS',
      done: c.payments > 0,
    },
  ];
}
