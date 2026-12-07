package dev.luigrocha.finance.space;

/**
 * Published inside the transaction after a member left the space ({@code left}) or was removed by someone else.
 */
public record MemberRemoved(Long spaceId, Long memberId, Long userId, boolean left) {
}
