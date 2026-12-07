package dev.luigrocha.finance.space;

import dev.luigrocha.finance.common.error.ForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Enforces {@link RequiresPermission} on every space-scoped handler, after {@link SpaceAccessInterceptor} admitted the
 * member (so a failure here is a 403, never a 404). Fails closed: a space-scoped handler with neither
 * {@link RequiresPermission} nor {@link RequiresMembership} is refused (ArchUnit also rejects it at build time).
 */
class PermissionInterceptor implements HandlerInterceptor {

    private final CurrentSpace currentSpace;

    PermissionInterceptor(CurrentSpace currentSpace) {
        this.currentSpace = currentSpace;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method) || request.getAttribute(CurrentSpace.ATTRIBUTE) == null) {
            return true; // not inside a space (e.g. GET /api/v1/spaces): nothing to check
        }
        if (method.hasMethodAnnotation(RequiresMembership.class)) {
            return true;
        }
        RequiresPermission required = method.getMethodAnnotation(RequiresPermission.class);
        if (required == null) {
            throw new ForbiddenException("This operation declares no permission");
        }
        EffectivePermissions permissions = currentSpace.permissions();
        boolean allowed = Arrays.stream(required.section()).anyMatch(s -> permissions.allows(s, required.level()));
        if (!allowed) {
            throw new ForbiddenException("Your role in this space does not allow this ("
                    + Arrays.toString(required.section()) + " " + required.level() + ")");
        }
        return true;
    }
}
