package dev.luigrocha.finance.transaction;

public enum TransactionKind {
    /** One-off purchase paid in full. */
    PURCHASE,
    /** Second or later installment of a purchase made in a previous statement. */
    INSTALLMENT,
    /** First installment of a new installment purchase. */
    NEW_INSTALLMENT_PURCHASE,
    FEE,
    INTEREST,
    /** Bill payment (credit to the card); excluded from spending. */
    PAYMENT,
    /** Merchant refund / chargeback (negative amount). */
    REFUND;

    public boolean isInstallment() {
        return this == INSTALLMENT || this == NEW_INSTALLMENT_PURCHASE;
    }
}
