package dev.luigrocha.finance.dashboard;

/**
 * How card spending is assigned to a month.
 * <ul>
 *   <li>{@link #BILLING}: by the due month of the statement it was billed in — matches what you actually pay
 *       each month (default).</li>
 *   <li>{@link #PURCHASE}: by the purchase / installment date.</li>
 * </ul>
 */
public enum Basis {
    BILLING,
    PURCHASE
}
