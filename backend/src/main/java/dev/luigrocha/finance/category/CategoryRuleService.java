package dev.luigrocha.finance.category;

import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceCreated;
import dev.luigrocha.finance.space.SpaceDeleting;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categorization rules of the current space. */
@Service
public class CategoryRuleService {

    private final CategoryRuleRepository repository;
    private final CategorizationService categorization;
    private final CurrentSpace currentSpace;

    public CategoryRuleService(CategoryRuleRepository repository, CategorizationService categorization,
                               CurrentSpace currentSpace) {
        this.repository = repository;
        this.categorization = categorization;
        this.currentSpace = currentSpace;
    }

    @Transactional(readOnly = true)
    public List<CategoryRuleDto> list() {
        return repository.findBySpaceIdOrderByPriorityDescIdAsc(currentSpace.id()).stream()
                .map(CategoryRuleDto::from).toList();
    }

    @Transactional
    public CategoryRuleDto create(CreateCategoryRuleRequest request) {
        try {
            CategoryRulesEngine.compile(request.pattern());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(ex.getMessage());
        }
        Long spaceId = currentSpace.id();
        CategoryRule saved = repository.save(
                new CategoryRule(spaceId, request.pattern().trim(), request.category(), request.priority()));
        categorization.invalidate(spaceId);
        return CategoryRuleDto.from(saved);
    }

    /** A new space starts with its own copy of the default rules. */
    @EventListener
    @Transactional
    public void onSpaceCreated(SpaceCreated event) {
        if (repository.countBySpaceId(event.spaceId()) > 0) {
            return;
        }
        repository.saveAll(DefaultCategoryRules.RULES.stream()
                .map(r -> new CategoryRule(event.spaceId(), r.pattern(), r.category(), r.priority()))
                .toList());
        categorization.invalidate(event.spaceId());
    }

    @EventListener
    @Order(SpaceDeleting.LEAVES)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        repository.deleteBySpaceId(event.spaceId());
        categorization.invalidate(event.spaceId());
    }
}
