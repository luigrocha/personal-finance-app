package dev.luigrocha.finance.category;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.BUDGETS;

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

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/category-rules")
@Tag(name = "Category rules")
public class CategoryRuleController {

    private final CategoryRuleService service;

    public CategoryRuleController(CategoryRuleService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission(section = BUDGETS, level = VIEW)
    public List<CategoryRuleDto> list() {
        return service.list();
    }

    @PostMapping
    @RequiresPermission(section = BUDGETS, level = EDIT)
    public ResponseEntity<CategoryRuleDto> create(@PathVariable Long spaceId,
                                                  @Valid @RequestBody CreateCategoryRuleRequest request) {
        CategoryRuleDto created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/category-rules/" + created.id()))
                .body(created);
    }

    @DeleteMapping("/{id}")
    @RequiresPermission(section = BUDGETS, level = EDIT)
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
