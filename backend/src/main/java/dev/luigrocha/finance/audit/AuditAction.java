package dev.luigrocha.finance.audit;

/** What the audit log records (ADR 0013). Metadata only: never amounts or descriptions of movements. */
public enum AuditAction {
    MEMBER_ROLE_CHANGED,
    MEMBER_PERMISSIONS_CHANGED,
    MEMBER_ACCOUNTS_CHANGED,
    MEMBER_REMOVED,
    MEMBER_LEFT,
    INVITATION_CREATED,
    INVITATION_REVOKED,
    INVITATION_ACCEPTED,
    SPACE_RENAMED,
    STATEMENT_IMPORTED,
    SCHEDULED_PAYMENT_DELETED,
    TRIP_DELETED
}
