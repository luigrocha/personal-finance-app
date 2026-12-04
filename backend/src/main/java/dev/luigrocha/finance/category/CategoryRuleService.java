package dev.luigrocha.finance.category;

import dev.luigrocha.finance.common.error.BadRequestException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryRuleService {

    private final CategoryRuleRepository repository;
    private final CategorizationService categorization;

    public CategoryRuleService(CategoryRuleRepository repository, CategorizationService categorization) {
        this.repository = repository;
        this.categorization = categorization;
    }

    @Transactional(readOnly = true)
    public List<CategoryRuleDto> list() {
        return repository.findAllByOrderByPriorityDescIdAsc().stream().map(CategoryRuleDto::from).toList();
    }

    @Transactional
    public CategoryRuleDto create(CreateCategoryRuleRequest request) {
        try {
            CategoryRulesEngine.compile(request.pattern());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(ex.getMessage());
        }
        CategoryRule saved = repository.save(
                new CategoryRule(request.pattern().trim(), request.category(), request.priority()));
        categorization.invalidate();
        return CategoryRuleDto.from(saved);
    }
}
