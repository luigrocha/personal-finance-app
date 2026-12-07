package dev.luigrocha.finance.space;

/**
 * Published inside the transaction after a member's role, section overrides or visible accounts changed (only when
 * something actually changed). Metadata only: the audit log records it (ADR 0013).
 *
 * @param previousRole        role before the change
 * @param role                role after the change
 * @param permissionsChanged  the per-section overrides changed
 * @param accountsChanged     the account scope or the selected accounts changed
 */
public record MemberUpdated(Long spaceId, Long memberId, Long userId, SpaceRole previousRole, SpaceRole role,
                            boolean permissionsChanged, boolean accountsChanged) {
}
