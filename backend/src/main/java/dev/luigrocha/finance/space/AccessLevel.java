package dev.luigrocha.finance.space;

/** How much a member may do in a {@link Section}: {@code NONE < VIEW < EDIT}. */
public enum AccessLevel {
    NONE,
    VIEW,
    EDIT;

    public boolean atLeast(AccessLevel required) {
        return compareTo(required) >= 0;
    }
}
