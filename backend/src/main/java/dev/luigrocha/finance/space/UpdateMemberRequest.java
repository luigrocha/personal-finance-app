package dev.luigrocha.finance.space;

import java.util.List;
import java.util.Map;

/**
 * Partial update of a member: every field is optional and {@code null} leaves it unchanged. {@code overrides}
 * replaces all the overrides ({@code {}} clears them); {@code accountIds} is required with SELECTED.
 */
public record UpdateMemberRequest(SpaceRole role, Map<Section, AccessLevel> overrides, AccountScope accountScope,
                                  List<Long> accountIds) {
}
