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

    public List<Budget> forUser(Long userId) {
        return repository.findByUserIdOrderByIdAsc(userId);
    }

    public Optional<Budget> forCategory(Long userId, Category category) {
        return repository.findByUserIdAndCategory(userId, category);
    }
}
