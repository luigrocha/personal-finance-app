package dev.luigrocha.finance.support;

import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceMembership;
import dev.luigrocha.finance.space.SpaceRole;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** For tests that call services directly: simulates a request already admitted into a space by the interceptor. */
public final class InSpace {

    private InSpace() {
    }

    public static void enter(Long spaceId, Long userId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(CurrentSpace.ATTRIBUTE, new SpaceMembership(spaceId, userId, SpaceRole.OWNER));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    public static void leave() {
        RequestContextHolder.resetRequestAttributes();
    }
}
