package dev.luigrocha.finance.space;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers, in this order, {@link SpaceAccessInterceptor} (membership, 404) and {@link PermissionInterceptor}
 * (section level, 403) on every space-scoped route.
 */
@Configuration
public class SpaceWebConfig implements WebMvcConfigurer {

    /** Prefix of every route that works on the data of one space. */
    public static final String SPACE_ROUTES = "/api/v1/spaces/{spaceId}";

    private static final String[] PATTERNS = {"/api/v1/spaces/*", "/api/v1/spaces/*/**"};

    private final SpaceAccess access;

    public SpaceWebConfig(SpaceAccess access) {
        this.access = access;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SpaceAccessInterceptor(access)).addPathPatterns(PATTERNS).order(0);
        registry.addInterceptor(new PermissionInterceptor(new CurrentSpace())).addPathPatterns(PATTERNS).order(1);
    }
}
