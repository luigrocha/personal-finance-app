package dev.luigrocha.finance.space;

import dev.luigrocha.finance.common.error.NotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Guards every {@code /api/v1/spaces/{spaceId}/**} handler: reads the {@code spaceId} URI template variable (already
 * extracted by the handler mapping when {@code preHandle} runs), verifies membership through {@link SpaceAccess} and
 * stores it for {@link CurrentSpace}. Unknown space, malformed id or not a member: 404 (the
 * {@code GlobalExceptionHandler} renders the exception, since interceptor exceptions go through the resolvers).
 */
class SpaceAccessInterceptor implements HandlerInterceptor {

    static final String PATH_VARIABLE = "spaceId";

    private final SpaceAccess access;

    SpaceAccessInterceptor(SpaceAccess access) {
        this.access = access;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true; // no controller matched: the request ends in a plain 404 anyway
        }
        @SuppressWarnings("unchecked")
        Map<String, String> variables =
                (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        String raw = variables == null ? null : variables.get(PATH_VARIABLE);
        if (raw == null) {
            return true; // e.g. GET/POST /api/v1/spaces itself
        }
        Long spaceId = parse(raw);
        SpaceMembership membership = access.membershipOf(spaceId)
                .orElseThrow(() -> new NotFoundException("Space", raw));
        request.setAttribute(CurrentSpace.ATTRIBUTE, membership);
        request.setAttribute(CurrentSpace.PERMISSIONS, new Memo<>(() -> access.permissionsOf(membership)));
        return true;
    }

    /** Computes the value on first use, once (per request: the memo lives in a request attribute). */
    static final class Memo<T> implements Supplier<T> {

        private final Supplier<T> source;
        private T value;

        Memo(Supplier<T> source) {
            this.source = source;
        }

        @Override
        public T get() {
            if (value == null) {
                value = source.get();
            }
            return value;
        }
    }

    private static Long parse(String raw) {
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException ex) {
            throw new NotFoundException("Space", raw);
        }
    }
}
