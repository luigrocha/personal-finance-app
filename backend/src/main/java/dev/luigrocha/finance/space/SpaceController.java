package dev.luigrocha.finance.space;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Spaces of the current user. Routes with {@code {spaceId}} are membership-checked by the interceptor (404). */
@RestController
@RequestMapping("/api/v1/spaces")
@Tag(name = "Spaces")
public class SpaceController {

    private final SpaceService service;

    public SpaceController(SpaceService service) {
        this.service = service;
    }

    @GetMapping
    public List<SpaceDto> list() {
        return service.mySpaces();
    }

    @PostMapping
    public ResponseEntity<SpaceDto> create(@Valid @RequestBody CreateSpaceRequest request) {
        SpaceDto created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + created.id())).body(created);
    }

    @GetMapping("/{spaceId}")
    @RequiresMembership("every member sees the space itself")
    public SpaceDto get() {
        return service.current();
    }

    @PatchMapping("/{spaceId}")
    @RequiresPermission(section = Section.MEMBERS, level = AccessLevel.EDIT)
    public SpaceDto rename(@Valid @RequestBody RenameSpaceRequest request) {
        return service.rename(request);
    }

    @DeleteMapping("/{spaceId}")
    @RequiresMembership("only an owner deletes a space; the service checks the role")
    public ResponseEntity<Void> delete() {
        service.delete();
        return ResponseEntity.noContent().build();
    }
}
