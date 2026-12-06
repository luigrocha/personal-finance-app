package dev.luigrocha.finance.recurring;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/recurring")
@Tag(name = "Recurring charges")
public class RecurringController {

    private final RecurringService service;

    public RecurringController(RecurringService service) {
        this.service = service;
    }

    /** Charges that repeat every month in the last {@code months} months (3..24), with price changes. */
    @GetMapping
    public RecurringReport detect(@RequestParam(defaultValue = "6") int months) {
        return service.detect(months);
    }
}
