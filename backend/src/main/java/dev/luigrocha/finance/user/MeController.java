package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.error.NotFoundException;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "User")
public class MeController {

    private final AppUserRepository users;
    private final CurrentUser currentUser;

    public MeController(AppUserRepository users, CurrentUser currentUser) {
        this.users = users;
        this.currentUser = currentUser;
    }

    @GetMapping
    public MeResponse me() {
        return users.findById(currentUser.id())
                .map(MeResponse::from)
                .orElseThrow(() -> new NotFoundException("User", currentUser.id()));
    }
}
