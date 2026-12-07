package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.SpaceDto;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The invitee's side (ADR 0013): any logged-in user holding a link. Deliberately not under
 * {@code /api/v1/spaces/{spaceId}} (the invitee is not a member yet); the token is the capability. Rate limited with
 * the strict login bucket.
 */
@RestController
@RequestMapping("/api/v1/invitations")
@Tag(name = "Invitations")
public class InvitationController {

    private final InvitationService service;

    public InvitationController(InvitationService service) {
        this.service = service;
    }

    @GetMapping("/{token}")
    public InvitationPreviewDto preview(@PathVariable String token) {
        return service.preview(token);
    }

    @PostMapping("/{token}/accept")
    public SpaceDto accept(@PathVariable String token) {
        return service.accept(token);
    }
}
