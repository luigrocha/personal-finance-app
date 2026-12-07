package dev.luigrocha.finance.budget;

import dev.luigrocha.finance.category.Category;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read API of the budget module for other modules (dashboard, recurring). */
@Service
@Transactional(readOnly = true)
public class BudgetQueries {

    private final BudgetRepository repository;

    public BudgetQueries(BudgetRepository repository) {
        this.repository = repository;
    }

    public List<Budget> forSpace(Long spaceId) {
        return repository.findBySpaceIdOrderByIdAsc(spaceId);
    }

    public Optional<Budget> forCategory(Long spaceId, Category category) {
        return repository.findBySpaceIdAndCategory(spaceId, category);
    }
}
