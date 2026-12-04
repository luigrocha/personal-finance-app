package dev.luigrocha.finance.category;

import dev.luigrocha.finance.category.CategoryRulesEngine.RuleDefinition;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;

/**
 * Categorizes transaction descriptions using the persisted rules.
 * The compiled engine is cached and rebuilt lazily after a rule changes.
 */
@Service
public class CategorizationService {

    private final CategoryRuleRepository repository;
    private final AtomicReference<CategoryRulesEngine> engine = new AtomicReference<>();

    public CategorizationService(CategoryRuleRepository repository) {
        this.repository = repository;
    }

    public Category categorize(String description) {
        return engine().categorize(description);
    }

    public void invalidate() {
        engine.set(null);
    }

    private CategoryRulesEngine engine() {
        CategoryRulesEngine current = engine.get();
        if (current == null) {
            current = new CategoryRulesEngine(repository.findAllByOrderByPriorityDescIdAsc().stream()
                    .map(RuleDefinition::of)
                    .toList());
            engine.set(current);
        }
        return current;
    }
}
