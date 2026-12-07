package dev.luigrocha.finance.payment;

/** Published when the payment register of a user changes (a payment marked or undone). */
public record PaymentRegisterChanged(Long spaceId) {
}
