package dev.luigrocha.finance.trip;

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
    public List<TripDto> list() {
        return service.list();
    }

    @PostMapping
    public ResponseEntity<TripDto> create(@PathVariable Long spaceId, @Valid @RequestBody TripRequest request) {
        TripDto created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/trips/" + created.id()))
                .body(created);
    }

    @PutMapping("/{id}")
    public TripDto update(@PathVariable Long id, @Valid @RequestBody TripRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/expenses")
    public List<ExpenseDto> expenses(@PathVariable Long id) {
        return service.expenses(id);
    }

    /** Logs an expense and returns the trip with its updated progress. */
    @PostMapping("/{id}/expenses")
    public TripDto addExpense(@PathVariable Long id, @Valid @RequestBody ExpenseRequest request) {
        return service.addExpense(id, request);
    }

    @DeleteMapping("/{id}/expenses/{expenseId}")
    public TripDto deleteExpense(@PathVariable Long id, @PathVariable Long expenseId) {
        return service.deleteExpense(id, expenseId);
    }
}
