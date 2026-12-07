package dev.luigrocha.finance.category;

import dev.luigrocha.finance.category.CategoryRulesEngine.RuleDefinition;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Categorizes transaction descriptions using the rules of one space.
 * One compiled engine is cached per space and rebuilt lazily after a rule of that space changes.
 */
@Service
public class CategorizationService {

    private final CategoryRuleRepository repository;
    private final Map<Long, CategoryRulesEngine> engines = new ConcurrentHashMap<>();

    public CategorizationService(CategoryRuleRepository repository) {
        this.repository = repository;
    }

    public Category categorize(Long spaceId, String description) {
        return engines.computeIfAbsent(spaceId, this::load).categorize(description);
    }

    public void invalidate(Long spaceId) {
        engines.remove(spaceId);
    }

    private CategoryRulesEngine load(Long spaceId) {
        return new CategoryRulesEngine(repository.findBySpaceIdOrderByPriorityDescIdAsc(spaceId).stream()
                .map(RuleDefinition::of)
                .toList());
    }
}
