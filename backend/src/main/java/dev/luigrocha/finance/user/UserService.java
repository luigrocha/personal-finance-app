package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.error.NotFoundException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final AppUserRepository users;
    private final CurrentUser currentUser;

    public UserService(AppUserRepository users, CurrentUser currentUser) {
        this.users = users;
        this.currentUser = currentUser;
    }

    /** Profile of the authenticated user. */
    @Transactional(readOnly = true)
    public MeResponse me() {
        return profile(currentUser.id());
    }

    /** Public profiles of some users (members of a space), by id; unknown ids are skipped. */
    @Transactional(readOnly = true)
    public Map<Long, MeResponse> profiles(Collection<Long> ids) {
        return users.findAllById(ids).stream().map(MeResponse::from)
                .collect(Collectors.toMap(MeResponse::id, Function.identity()));
    }

    @Transactional(readOnly = true)
    public MeResponse profile(Long id) {
        return users.findById(id).map(MeResponse::from).orElseThrow(() -> new NotFoundException("User", id));
    }

    /** Ids of the users whose stored email is this one (case-insensitive); usually zero or one. */
    @Transactional(readOnly = true)
    public List<Long> idsWithEmail(String email) {
        return users.findByEmailIgnoreCase(email.trim()).stream().map(AppUser::getId).toList();
    }
}
