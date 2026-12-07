package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.error.NotFoundException;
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

    @Transactional(readOnly = true)
    public MeResponse profile(Long id) {
        return users.findById(id).map(MeResponse::from).orElseThrow(() -> new NotFoundException("User", id));
    }
}
