package dev.luigrocha.finance.schedule;

/**
 * Published (synchronously, inside the transaction) right before a scheduled payment is deleted, so other modules
 * can clean up what hangs from it — the payment module undoes its records and their asset adjustments.
 */
public record ScheduledPaymentDeleted(Long spaceId, Long scheduledPaymentId) {
}
