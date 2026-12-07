package dev.luigrocha.finance.goal;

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
@RequestMapping("/api/v1/spaces/{spaceId}/goals")
@Tag(name = "Savings goals")
public class GoalController {

    private final GoalService service;

    public GoalController(GoalService service) {
        this.service = service;
    }

    @GetMapping
    public List<GoalDto> list() {
        return service.list();
    }

    @PostMapping
    public ResponseEntity<GoalDto> create(@PathVariable Long spaceId, @Valid @RequestBody GoalRequest request) {
        GoalDto created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/goals/" + created.id()))
                .body(created);
    }

    @PutMapping("/{id}")
    public GoalDto update(@PathVariable Long id, @Valid @RequestBody GoalRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/contributions")
    public GoalDto contribute(@PathVariable Long id, @Valid @RequestBody ContributionRequest request) {
        return service.contribute(id, request);
    }
}
