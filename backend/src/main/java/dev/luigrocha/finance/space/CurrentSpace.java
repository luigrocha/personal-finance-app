package dev.luigrocha.finance.space;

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
 */
@Component
public class CurrentSpace {

    /** Request attribute holding the verified {@link SpaceMembership}. */
    public static final String ATTRIBUTE = CurrentSpace.class.getName() + ".membership";

    public Long id() {
        return member().spaceId();
    }

    public SpaceMembership member() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        Object value = attributes == null ? null : attributes.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (value instanceof SpaceMembership membership) {
            return membership;
        }
        throw new IllegalStateException("No space in this request: data endpoints live under /api/v1/spaces/{spaceId}");
    }
}
