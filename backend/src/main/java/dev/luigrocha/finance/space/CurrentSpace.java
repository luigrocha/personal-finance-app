package dev.luigrocha.finance.space;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * The space addressed by the current request ({@code /api/v1/spaces/{spaceId}/...}).
 *
 * <p>{@link SpaceAccessInterceptor} resolves the {@code spaceId} path variable, checks that the current user is a
 * member (404 otherwise) and stores the {@link SpaceMembership} as a request attribute; this singleton reads it back.
 * Services use {@link #id()} to scope every query. Outside a space-scoped request there is no current space and
 * {@link #id()} fails loudly instead of returning someone else's data.
 *
 * <p>The member's {@link EffectivePermissions} are loaded lazily, at most once per request, and never cached across
 * requests: a role change or a removal applies to the member's next request (ADR 0011).
 */
@Component
public class CurrentSpace {

    /** Request attribute holding the verified {@link SpaceMembership}. */
    public static final String ATTRIBUTE = CurrentSpace.class.getName() + ".membership";

    /** Request attribute holding a {@link Supplier} of the member's {@link EffectivePermissions}. */
    static final String PERMISSIONS = CurrentSpace.class.getName() + ".permissions";

    public Long id() {
        return member().spaceId();
    }

    public SpaceMembership member() {
        Object value = attribute(ATTRIBUTE);
        if (value instanceof SpaceMembership membership) {
            return membership;
        }
        throw new IllegalStateException("No space in this request: data endpoints live under /api/v1/spaces/{spaceId}");
    }

    /** Role defaults + overrides + visible accounts of the current member (role defaults when simulated in tests). */
    public EffectivePermissions permissions() {
        SpaceMembership membership = member();
        if (attribute(PERMISSIONS) instanceof Supplier<?> supplier
                && supplier.get() instanceof EffectivePermissions permissions) {
            return permissions;
        }
        return EffectivePermissions.defaults(membership.role());
    }

    /** True when the current member's effective level in {@code section} is at least {@code level}. */
    public boolean allows(Section section, AccessLevel level) {
        return permissions().allows(section, level);
    }

    /**
     * The accounts the current member may see: empty means all the accounts of the space. Every read of
     * account-linked data filters by it and every write that names a hidden account answers 404.
     */
    public Optional<Set<Long>> visibleAccountIds() {
        return permissions().accountIds();
    }

    /** True when the current member sees this account ({@code null}, no account, is always visible). */
    public boolean canSeeAccount(Long accountId) {
        return isVisible(visibleAccountIds(), accountId);
    }

    /**
     * Filter helper for a {@link #visibleAccountIds()} value fetched once: {@code null} (no account) and "all
     * accounts" (empty) are always visible.
     */
    public static boolean isVisible(Optional<Set<Long>> visible, Long accountId) {
        return accountId == null || visible == null || visible.map(ids -> ids.contains(accountId)).orElse(true);
    }

    private static Object attribute(String name) {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getAttribute(name, RequestAttributes.SCOPE_REQUEST);
    }
}
