import {
  AccountType,
  AssetType,
  Category,
  Institution,
  Liquidity,
  ScheduledPaymentType,
  TransactionKind,
} from './api.models';

/**
 * Spanish UI labels for API enums. Uses `$localize` with stable IDs so the
 * strings are picked up by `ng extract-i18n` and can be translated later.
 */
export const CATEGORY_LABELS: Record<Category, string> = {
  ONLINE_SHOPPING: $localize`:@@category.ONLINE_SHOPPING:Compras online`,
  GROCERIES: $localize`:@@category.GROCERIES:Supermercado`,
  CLOTHING: $localize`:@@category.CLOTHING:Ropa`,
  DINING_OUT: $localize`:@@category.DINING_OUT:Restaurantes y ocio`,
  TRANSPORT: $localize`:@@category.TRANSPORT:Uber y transporte`,
  SUBSCRIPTIONS: $localize`:@@category.SUBSCRIPTIONS:Suscripciones y telefonía`,
  UTILITIES: $localize`:@@category.UTILITIES:Servicios (luz, gas)`,
  HEALTH: $localize`:@@category.HEALTH:Salud y farmacia`,
  RENT: $localize`:@@category.RENT:Arriendo`,
  CONDO: $localize`:@@category.CONDO:Condominio`,
  TRAVEL: $localize`:@@category.TRAVEL:Viajes`,
  EDUCATION: $localize`:@@category.EDUCATION:Educación`,
  PERSONAL_CARE: $localize`:@@category.PERSONAL_CARE:Cuidado personal`,
  INSTALLMENT_PLAN: $localize`:@@category.INSTALLMENT_PLAN:Cuotas`,
  FEES_INTEREST: $localize`:@@category.FEES_INTEREST:Intereses y tarifas`,
  OTHER: $localize`:@@category.OTHER:Otros`,
};

/** Material Symbols icon per category. */
export const CATEGORY_ICONS: Record<Category, string> = {
  ONLINE_SHOPPING: 'shopping_cart',
  GROCERIES: 'local_grocery_store',
  CLOTHING: 'checkroom',
  DINING_OUT: 'restaurant',
  TRANSPORT: 'local_taxi',
  SUBSCRIPTIONS: 'subscriptions',
  UTILITIES: 'bolt',
  HEALTH: 'medication',
  RENT: 'home',
  CONDO: 'apartment',
  TRAVEL: 'flight',
  EDUCATION: 'school',
  PERSONAL_CARE: 'spa',
  INSTALLMENT_PLAN: 'credit_score',
  FEES_INTEREST: 'percent',
  OTHER: 'category',
};

export const INSTITUTION_LABELS: Record<Institution, string> = {
  SANTANDER: 'Santander',
  NUBANK: 'Nubank',
  DINERS_EC: 'Diners Club (Ecuador)',
  MERCADO_PAGO: 'Mercado Pago',
  OTHER: $localize`:@@institution.OTHER:Otra`,
};

export const ACCOUNT_TYPE_LABELS: Record<AccountType, string> = {
  CHECKING: $localize`:@@accountType.CHECKING:Cuenta corriente`,
  SAVINGS: $localize`:@@accountType.SAVINGS:Ahorros`,
  CREDIT_CARD: $localize`:@@accountType.CREDIT_CARD:Tarjeta de crédito`,
  INVESTMENT: $localize`:@@accountType.INVESTMENT:Inversión`,
};

export const TRANSACTION_KIND_LABELS: Record<TransactionKind, string> = {
  PURCHASE: $localize`:@@kind.PURCHASE:Compra`,
  INSTALLMENT: $localize`:@@kind.INSTALLMENT:Cuota`,
  NEW_INSTALLMENT_PURCHASE: $localize`:@@kind.NEW_INSTALLMENT_PURCHASE:Compra en cuotas`,
  FEE: $localize`:@@kind.FEE:Tarifa`,
  INTEREST: $localize`:@@kind.INTEREST:Interés`,
  PAYMENT: $localize`:@@kind.PAYMENT:Pago`,
  REFUND: $localize`:@@kind.REFUND:Reembolso`,
};

export const PAYMENT_TYPE_LABELS: Record<ScheduledPaymentType, string> = {
  CARD_BILL: $localize`:@@paymentType.CARD_BILL:Factura de tarjeta`,
  RENT: $localize`:@@paymentType.RENT:Arriendo`,
  UTILITY: $localize`:@@paymentType.UTILITY:Servicio`,
  SUBSCRIPTION: $localize`:@@paymentType.SUBSCRIPTION:Suscripción`,
  INCOME: $localize`:@@paymentType.INCOME:Ingreso`,
  OTHER: $localize`:@@paymentType.OTHER:Otro`,
};

export const ASSET_TYPE_LABELS: Record<AssetType, string> = {
  CASH: $localize`:@@assetType.CASH:Efectivo`,
  SAVINGS: $localize`:@@assetType.SAVINGS:Ahorro`,
  RETIREMENT: $localize`:@@assetType.RETIREMENT:Jubilación`,
  INVESTMENT: $localize`:@@assetType.INVESTMENT:Inversión`,
  DEBT: $localize`:@@assetType.DEBT:Deuda`,
};

export const LIQUIDITY_LABELS: Record<Liquidity, string> = {
  HIGH: $localize`:@@liquidity.HIGH:Alta`,
  MEDIUM: $localize`:@@liquidity.MEDIUM:Media`,
  LOW: $localize`:@@liquidity.LOW:Baja`,
  VESTING: $localize`:@@liquidity.VESTING:Vesting`,
  DEBT: $localize`:@@liquidity.DEBT:Deuda`,
};
