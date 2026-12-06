package dev.luigrocha.finance.transaction;

import dev.luigrocha.finance.category.Category;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Body of {@code POST /transactions/review}: confirms transactions from the "Por revisar" inbox.
 *
 * @param ids        transactions to confirm (1..500)
 * @param category   optional: set this category on all of them before confirming
 * @param createRule with a category: also store a rule per distinct description, so future imports learn it
 */
public record ReviewRequest(@NotEmpty @Size(max = 500) List<Long> ids, Category category, Boolean createRule) {

    public boolean shouldCreateRule() {
        return category != null && Boolean.TRUE.equals(createRule);
    }
}
