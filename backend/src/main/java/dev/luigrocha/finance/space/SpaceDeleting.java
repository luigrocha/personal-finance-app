package dev.luigrocha.finance.space;

/**
 * Published synchronously, inside the deleting transaction, right before a space row is removed. Every data module
 * deletes its rows of that space in a listener; if any listener fails, nothing is deleted.
 *
 * <p>Foreign keys fix the order, expressed with {@code @Order} on the listeners (lower runs first):
 * {@link #LEAVES} (payment records, goals, recurring decisions, trips, budgets, rules) → {@link #TRANSACTIONS} →
 * {@link #STATEMENTS} → {@link #SCHEDULED_PAYMENTS} → {@link #ROOTS} (accounts, assets).
 */
public record SpaceDeleting(Long spaceId) {

    public static final int LEAVES = 100;
    public static final int TRANSACTIONS = 200;
    public static final int STATEMENTS = 300;
    public static final int SCHEDULED_PAYMENTS = 400;
    public static final int ROOTS = 500;
}
