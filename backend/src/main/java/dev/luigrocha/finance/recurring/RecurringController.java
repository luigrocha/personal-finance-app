package dev.luigrocha.finance.recurring;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.PLANNING;

import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/recurring")
@Tag(name = "Recurring charges")
public class RecurringController {

    private final RecurringService service;

    public RecurringController(RecurringService service) {
        this.service = service;
    }

    /** Charges that repeat every month in the last {@code months} months (3..24), with price changes. */
    @GetMapping
    @RequiresPermission(section = PLANNING, level = VIEW)
    public RecurringReport detect(@RequestParam(defaultValue = "6") int months) {
        return service.detect(months);
    }

    /** Keep, cancel or downgrade a recurring charge (identified by its {@code key} and currency). */
    @PutMapping("/decisions")
    @RequiresPermission(section = PLANNING, level = EDIT)
    public DecisionDto decide(@Valid @RequestBody DecisionRequest request) {
        return service.decide(request);
    }

    @DeleteMapping("/decisions")
    @RequiresPermission(section = PLANNING, level = EDIT)
    public ResponseEntity<Void> undecide(@RequestParam String key, @RequestParam CurrencyCode currency) {
        service.undecide(key, currency);
        return ResponseEntity.noContent().build();
    }
}
