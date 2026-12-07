package dev.luigrocha.finance.asset;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.ASSETS;
import static dev.luigrocha.finance.space.Section.DASHBOARD;
import static dev.luigrocha.finance.space.Section.PAYMENTS;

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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/assets")
@Tag(name = "Assets & debts")
public class AssetController {

    private final AssetService service;

    public AssetController(AssetService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission(section = {ASSETS, PAYMENTS, DASHBOARD}, level = VIEW)
    public List<AssetDto> list() {
        return service.list();
    }

    @PostMapping
    @RequiresPermission(section = ASSETS, level = EDIT)
    public ResponseEntity<AssetDto> create(@PathVariable Long spaceId, @Valid @RequestBody AssetRequest request) {
        AssetDto created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/assets/" + created.id()))
                .body(created);
    }

    @PutMapping("/{id}")
    @RequiresPermission(section = ASSETS, level = EDIT)
    public AssetDto update(@PathVariable Long id, @Valid @RequestBody AssetRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @RequiresPermission(section = ASSETS, level = EDIT)
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
