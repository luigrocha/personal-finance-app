package dev.luigrocha.finance.category;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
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
    public List<CategoryRuleDto> list() {
        return service.list();
    }

    @PostMapping
    public ResponseEntity<CategoryRuleDto> create(@PathVariable Long spaceId,
                                                  @Valid @RequestBody CreateCategoryRuleRequest request) {
        CategoryRuleDto created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/category-rules/" + created.id()))
                .body(created);
    }
}
