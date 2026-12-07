package dev.luigrocha.finance.space;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What a member may do in a space, computed once per request (ADR 0011): role defaults, then the member's per-section
 * overrides, then the visible accounts.
 *
 * @param role       the member's role
 * @param overrides  per-section overrides (data sections only)
 * @param accountIds visible accounts; empty means every account of the space ({@link AccountScope#ALL})
 */
public record EffectivePermissions(SpaceRole role, Map<Section, AccessLevel> overrides,
                                   Optional<Set<Long>> accountIds) {

    public EffectivePermissions {
        overrides = overrides.isEmpty() ? Map.of() : Collections.unmodifiableMap(new EnumMap<>(overrides));
        accountIds = accountIds.map(Set::copyOf);
    }

    /** Role defaults, no overrides, every account. */
    public static EffectivePermissions defaults(SpaceRole role) {
        return new EffectivePermissions(role, Map.of(), Optional.empty());
    }

    public AccessLevel level(Section section) {
        AccessLevel override = section.overridable() ? overrides.get(section) : null;
        return override != null ? override : role.defaultLevel(section);
    }

    public boolean allows(Section section, AccessLevel required) {
        return level(section).atLeast(required);
    }

    /** The effective level of every section, in declaration order. */
    public Map<Section, AccessLevel> levels() {
        Map<Section, AccessLevel> map = new EnumMap<>(Section.class);
        for (Section s : Section.values()) {
            map.put(s, level(s));
        }
        return Collections.unmodifiableMap(map);
    }

    public AccountScope accountScope() {
        return accountIds.isPresent() ? AccountScope.SELECTED : AccountScope.ALL;
    }

    /** True when the account is visible; {@code null} (no account) is always visible. */
    public boolean canSeeAccount(Long accountId) {
        return accountId == null || accountIds.map(ids -> ids.contains(accountId)).orElse(true);
    }
}
