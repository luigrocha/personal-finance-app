package dev.luigrocha.finance.space;

import java.util.List;
import java.util.Map;

/** The caller's own permissions in a space ({@code GET /api/v1/spaces/{spaceId}/me}). */
public record MyPermissionsDto(Long memberId, SpaceRole role, Map<Section, AccessLevel> effective,
                               AccountScope accountScope, List<Long> accountIds) {
}
