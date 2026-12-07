package dev.luigrocha.finance.space;

import dev.luigrocha.finance.user.CurrentUser;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Production {@link SpaceAccess}: one indexed lookup on {@code space_member (space_id, user_id)}. */
@Service
public class SpaceAccessService implements SpaceAccess {

    private final SpaceMemberRepository members;
    private final CurrentUser currentUser;

    public SpaceAccessService(SpaceMemberRepository members, CurrentUser currentUser) {
        this.members = members;
        this.currentUser = currentUser;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SpaceMembership> membershipOf(Long spaceId) {
        Long userId = currentUser.id();
        if (spaceId == null || userId == null) {
            return Optional.empty();
        }
        return members.findBySpaceIdAndUserId(spaceId, userId)
                .map(m -> new SpaceMembership(m.getSpaceId(), m.getUserId(), m.getRole()));
    }
}
