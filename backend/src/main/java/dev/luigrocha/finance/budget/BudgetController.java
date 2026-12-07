package dev.luigrocha.finance.budget;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.BUDGETS;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/budgets")
@Tag(name = "Budgets")
public class BudgetController {

    private final BudgetService service;

    public BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission(section = BUDGETS, level = VIEW)
    public List<BudgetDto> list() {
        return service.list();
    }

    @PutMapping("/{category}")
    @RequiresPermission(section = BUDGETS, level = EDIT)
    public BudgetDto upsert(@PathVariable Category category, @Valid @RequestBody UpdateBudgetRequest request) {
        return service.upsert(category, request);
    }
}
