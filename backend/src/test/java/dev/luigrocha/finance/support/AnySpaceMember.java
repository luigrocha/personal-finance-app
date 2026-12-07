package dev.luigrocha.finance.support;

import dev.luigrocha.finance.space.SpaceAccess;
import dev.luigrocha.finance.space.SpaceMembership;
import dev.luigrocha.finance.space.SpaceRole;
import java.util.Optional;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * For {@code @WebMvcTest} slices: the space interceptor lets user 1 into any space as OWNER, so controller tests
 * only exercise HTTP mapping. Membership itself is tested in {@code CrossSpaceAccessIntegrationTest}.
 */
@TestConfiguration
public class AnySpaceMember {

    @Bean
    SpaceAccess anySpaceMember() {
        return spaceId -> Optional.of(new SpaceMembership(spaceId, 1L, SpaceRole.OWNER));
    }
}
