package dev.luigrocha.finance.invitation;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.MEMBERS;

import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Invitations of one space, for its managers (ADR 0013). */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/invitations")
@Tag(name = "Invitations")
public class SpaceInvitationController {

    private final InvitationService service;

    public SpaceInvitationController(InvitationService service) {
        this.service = service;
    }

    @PostMapping
    @RequiresPermission(section = MEMBERS, level = EDIT)
    public ResponseEntity<InvitationDto> create(@PathVariable Long spaceId,
                                                @Valid @RequestBody CreateInvitationRequest request) {
        InvitationDto created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/invitations/" + created.id()))
                .body(created);
    }

    @GetMapping
    @RequiresPermission(section = MEMBERS, level = VIEW)
    public List<InvitationDto> list() {
        return service.list();
    }

    @DeleteMapping("/{invitationId}")
    @RequiresPermission(section = MEMBERS, level = EDIT)
    public ResponseEntity<Void> revoke(@PathVariable Long invitationId) {
        service.revoke(invitationId);
        return ResponseEntity.noContent().build();
    }
}
