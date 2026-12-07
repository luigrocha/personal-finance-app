package dev.luigrocha.finance.space;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.common.error.ForbiddenException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;

class PermissionInterceptorTest {

    private final PermissionInterceptor interceptor = new PermissionInterceptor(new CurrentSpace());

    @AfterEach
    void leave() {
        RequestContextHolder.resetRequestAttributes();
    }

    @SuppressWarnings("unused")
    static class Handlers {
        @RequiresPermission(section = Section.PAYMENTS, level = AccessLevel.EDIT)
        public void pay() {
        }

        @RequiresPermission(section = {Section.IMPORT, Section.TRANSACTIONS}, level = AccessLevel.VIEW)
        public void statements() {
        }

        @RequiresMembership("test")
        public void anyone() {
        }

        public void undeclared() {
        }
    }

    @Test
    void checksTheLevelOfAnyDeclaredSection() throws Exception {
        MockHttpServletRequest request = inSpace(new EffectivePermissions(SpaceRole.VIEWER,
                Map.of(Section.PAYMENTS, AccessLevel.EDIT), Optional.empty()));
        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), handler("pay"))).isTrue();
        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), handler("statements"))).isTrue();
        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), handler("anyone"))).isTrue();

        MockHttpServletRequest plain = inSpace(EffectivePermissions.defaults(SpaceRole.VIEWER));
        assertThatThrownBy(() -> interceptor.preHandle(plain, new MockHttpServletResponse(), handler("pay")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void failsClosedWhenAHandlerDeclaresNothing() throws Exception {
        MockHttpServletRequest request = inSpace(EffectivePermissions.defaults(SpaceRole.OWNER));
        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), handler("undeclared")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void outsideASpaceThereIsNothingToCheck() throws Exception {
        assertThat(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                handler("undeclared"))).isTrue();
    }

    @Test
    void effectivePermissionsCombineRoleOverridesAndAccounts() {
        EffectivePermissions p = new EffectivePermissions(SpaceRole.EDITOR,
                Map.of(Section.ASSETS, AccessLevel.EDIT, Section.PLANNING, AccessLevel.NONE), Optional.of(Set.of(7L)));
        assertThat(p.level(Section.ASSETS)).isEqualTo(AccessLevel.EDIT);
        assertThat(p.level(Section.PLANNING)).isEqualTo(AccessLevel.NONE);
        assertThat(p.level(Section.MEMBERS)).isEqualTo(AccessLevel.NONE);
        assertThat(p.accountScope()).isEqualTo(AccountScope.SELECTED);
        assertThat(p.canSeeAccount(7L)).isTrue();
        assertThat(p.canSeeAccount(8L)).isFalse();
        assertThat(p.canSeeAccount(null)).isTrue();
        assertThat(CurrentSpace.isVisible(Optional.empty(), 8L)).isTrue();
    }

    private static MockHttpServletRequest inSpace(EffectivePermissions permissions) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(CurrentSpace.ATTRIBUTE, new SpaceMembership(1L, 1L, permissions.role(), 1L));
        Supplier<EffectivePermissions> supplier = () -> permissions;
        request.setAttribute(CurrentSpace.PERMISSIONS, supplier);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        return request;
    }

    private static HandlerMethod handler(String name) throws NoSuchMethodException {
        return new HandlerMethod(new Handlers(), Handlers.class.getMethod(name));
    }
}
