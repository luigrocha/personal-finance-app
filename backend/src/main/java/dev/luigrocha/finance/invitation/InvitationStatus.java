package dev.luigrocha.finance.invitation;

/** Lifecycle of an invitation: PENDING until accepted, revoked or past its expiry (ADR 0013). */
public enum InvitationStatus {
    PENDING,
    ACCEPTED,
    REVOKED,
    EXPIRED
}
