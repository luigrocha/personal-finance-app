package dev.luigrocha.finance.space;

import java.util.List;
import java.util.Map;

/**
 * A member of a space as shown in "Miembros y permisos".
 *
 * @param overrides  per-section levels that differ from the role's defaults
 * @param accountIds the selected accounts when {@code accountScope} is SELECTED, else empty
 * @param effective  the resulting level of every section
 */
public record MemberDto(Long memberId, Long userId, String displayName, String email, String avatarUrl,
                        SpaceRole role, Map<Section, AccessLevel> overrides, AccountScope accountScope,
                        List<Long> accountIds, Map<Section, AccessLevel> effective) {
}
