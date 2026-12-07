package dev.luigrocha.finance.support;

import dev.luigrocha.finance.space.MemberService;
import dev.luigrocha.finance.space.SpaceRole;
import dev.luigrocha.finance.space.SpaceService;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * A space owned by user 1 (the demo user) with one invented member per other role, for permission tests. Users and
 * memberships are created directly (invitations are phase 4).
 *
 * @param users   user id per role
 * @param members member id per role
 */
public record SpaceTeam(Long spaceId, Map<SpaceRole, Long> users, Map<SpaceRole, Long> members) {

    public static final long OWNER_USER = 1L;

    public static SpaceTeam create(JdbcTemplate jdbc, SpaceService spaces, MemberService memberService) {
        Long spaceId = spaces.personalSpaceOf(OWNER_USER);
        Map<SpaceRole, Long> users = new EnumMap<>(SpaceRole.class);
        Map<SpaceRole, Long> members = new EnumMap<>(SpaceRole.class);
        users.put(SpaceRole.OWNER, OWNER_USER);
        members.put(SpaceRole.OWNER, jdbc.queryForObject(
                "SELECT id FROM space_member WHERE space_id = ? AND user_id = ?", Long.class, spaceId, OWNER_USER));
        long next = 910001L;
        for (SpaceRole role : new SpaceRole[] {SpaceRole.ADMIN, SpaceRole.EDITOR, SpaceRole.VIEWER}) {
            long userId = next++;
            jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, ?, ?, 'BRL')", userId,
                    role.name().charAt(0) + role.name().substring(1).toLowerCase() + " (test)",
                    role.name().toLowerCase() + "@example.com");
            users.put(role, userId);
            members.put(role, memberService.addMember(spaceId, userId, role));
        }
        return new SpaceTeam(spaceId, users, members);
    }

    public String base() {
        return "/api/v1/spaces/" + spaceId;
    }

    public Long user(SpaceRole role) {
        return users.get(role);
    }

    public Long member(SpaceRole role) {
        return members.get(role);
    }
}
