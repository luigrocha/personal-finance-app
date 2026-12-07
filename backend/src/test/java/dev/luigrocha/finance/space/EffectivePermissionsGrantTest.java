package dev.luigrocha.finance.space;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The role-grant rule of ADR 0013 (closes the gap noted in ADR 0011). */
class EffectivePermissionsGrantTest {

    @Test
    void ownerGrantsAnything() {
        EffectivePermissions owner = EffectivePermissions.defaults(SpaceRole.OWNER);
        for (SpaceRole role : SpaceRole.values()) {
            assertThat(owner.canGrantRole(role)).isTrue();
        }
    }

    @Test
    void fullAdminGrantsEverythingButOwner() {
        EffectivePermissions admin = EffectivePermissions.defaults(SpaceRole.ADMIN);
        assertThat(admin.canGrantRole(SpaceRole.OWNER)).isFalse();
        assertThat(admin.canGrantRole(SpaceRole.ADMIN)).isTrue();
        assertThat(admin.canGrantRole(SpaceRole.EDITOR)).isTrue();
        assertThat(admin.canGrantRole(SpaceRole.VIEWER)).isTrue();
    }

    @Test
    void adminWithLoweredLevelsOnlyGrantsRolesWithinThem() {
        EffectivePermissions admin = new EffectivePermissions(SpaceRole.ADMIN,
                Map.of(Section.ASSETS, AccessLevel.VIEW), Optional.empty());
        assertThat(admin.canGrantRole(SpaceRole.ADMIN)).isFalse(); // ADMIN has ASSETS EDIT
        assertThat(admin.canGrantRole(SpaceRole.EDITOR)).isTrue(); // EDITOR has ASSETS VIEW
        assertThat(admin.canGrantRole(SpaceRole.VIEWER)).isTrue();

        EffectivePermissions noImport = new EffectivePermissions(SpaceRole.ADMIN,
                Map.of(Section.IMPORT, AccessLevel.NONE), Optional.empty());
        assertThat(noImport.canGrantRole(SpaceRole.EDITOR)).isFalse(); // EDITOR has IMPORT EDIT
        assertThat(noImport.canGrantRole(SpaceRole.VIEWER)).isTrue();
    }
}
