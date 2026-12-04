package dev.luigrocha.finance.budget;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetService {

    private final BudgetRepository repository;
    private final CurrentUser currentUser;

    public BudgetService(BudgetRepository repository, CurrentUser currentUser) {
        this.repository = repository;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<BudgetDto> list() {
        return repository.findByUserIdOrderByIdAsc(currentUser.id()).stream().map(BudgetDto::from).toList();
    }

    /** Upsert: updates the category's limit, creating the budget (in BRL) if it does not exist yet. */
    @Transactional
    public BudgetDto upsert(Category category, UpdateBudgetRequest request) {
        var limit = request.monthlyLimit().setScale(2, RoundingMode.HALF_UP);
        Budget budget = repository.findByUserIdAndCategory(currentUser.id(), category)
                .orElseGet(() -> new Budget(currentUser.id(), category, limit, CurrencyCode.BRL));
        budget.changeLimit(limit);
        return BudgetDto.from(repository.save(budget));
    }
}
