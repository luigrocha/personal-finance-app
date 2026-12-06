package dev.luigrocha.finance.transaction;

/** Number of transactions waiting in the "Por revisar" inbox. */
public record ReviewCount(long pending) {
}
