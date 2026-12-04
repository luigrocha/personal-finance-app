package dev.luigrocha.finance.transaction;

import dev.luigrocha.finance.category.Category;
import jakarta.validation.constraints.NotNull;

/**
 * Manual recategorization.
 *
 * @param category   new category
 * @param createRule when {@code true}, also stores a high-priority rule matching this description so future
 *                   imports are categorized the same way
 */
public record UpdateTransactionRequest(@NotNull Category category, Boolean createRule) {

    public boolean shouldCreateRule() {
        return Boolean.TRUE.equals(createRule);
    }
}
