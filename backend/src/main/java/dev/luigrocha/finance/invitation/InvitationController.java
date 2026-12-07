package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.SpaceDto;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The invitee's side (ADR 0013): any logged-in user holding a link. Deliberately not under
 * {@code /api/v1/spaces/{spaceId}} (the invitee is not a member yet); the token is the capability. Rate limited with
 * the strict login bucket. The token travels in the POST body, never in the URL (security review 2, N6: URLs end up
 * in access logs); both are POSTs, so both need the CSRF header.
 */
@RestController
@RequestMapping("/api/v1/invitations")
@Tag(name = "Invitations")
public class InvitationController {

    private final InvitationService service;

    public InvitationController(InvitationService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    public InvitationPreviewDto preview(@Valid @RequestBody InvitationTokenRequest body) {
        return service.preview(body.token());
    }

    @PostMapping("/accept")
    public SpaceDto accept(@Valid @RequestBody InvitationTokenRequest body) {
        return service.accept(body.token());
    }
}
