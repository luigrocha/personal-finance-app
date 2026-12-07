package dev.luigrocha.finance.trip;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.PLANNING;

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
@RequestMapping("/api/v1/spaces/{spaceId}/trips")
@Tag(name = "Trips")
public class TripController {

    private final TripService service;

    public TripController(TripService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission(section = PLANNING, level = VIEW)
    public List<TripDto> list() {
        return service.list();
    }

    @PostMapping
    @RequiresPermission(section = PLANNING, level = EDIT)
    public ResponseEntity<TripDto> create(@PathVariable Long spaceId, @Valid @RequestBody TripRequest request) {
        TripDto created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/trips/" + created.id()))
                .body(created);
    }

    @PutMapping("/{id}")
    @RequiresPermission(section = PLANNING, level = EDIT)
    public TripDto update(@PathVariable Long id, @Valid @RequestBody TripRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @RequiresPermission(section = PLANNING, level = EDIT)
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/expenses")
    @RequiresPermission(section = PLANNING, level = VIEW)
    public List<ExpenseDto> expenses(@PathVariable Long id) {
        return service.expenses(id);
    }

    /** Logs an expense and returns the trip with its updated progress. */
    @PostMapping("/{id}/expenses")
    @RequiresPermission(section = PLANNING, level = EDIT)
    public TripDto addExpense(@PathVariable Long id, @Valid @RequestBody ExpenseRequest request) {
        return service.addExpense(id, request);
    }

    @DeleteMapping("/{id}/expenses/{expenseId}")
    @RequiresPermission(section = PLANNING, level = EDIT)
    public TripDto deleteExpense(@PathVariable Long id, @PathVariable Long expenseId) {
        return service.deleteExpense(id, expenseId);
    }
}
