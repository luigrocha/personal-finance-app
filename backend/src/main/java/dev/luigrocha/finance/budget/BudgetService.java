package dev.luigrocha.finance.budget;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetService {

    private final BudgetRepository repository;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;

    public BudgetService(BudgetRepository repository, CurrentSpace currentSpace, CurrentUser currentUser) {
        this.repository = repository;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<BudgetDto> list() {
        return repository.findBySpaceIdOrderByIdAsc(currentSpace.id()).stream().map(BudgetDto::from).toList();
    }

    /** Upsert: updates the category's limit, creating the budget (in BRL) if it does not exist yet. */
    @Transactional
    public BudgetDto upsert(Category category, UpdateBudgetRequest request) {
        var limit = request.monthlyLimit().setScale(2, RoundingMode.HALF_UP);
        Long spaceId = currentSpace.id();
        Budget budget = repository.findBySpaceIdAndCategory(spaceId, category)
                .orElseGet(() -> new Budget(spaceId, currentUser.id(), category, limit, CurrencyCode.BRL));
        budget.changeLimit(limit);
        return BudgetDto.from(repository.save(budget));
    }

    @EventListener
    @Order(SpaceDeleting.LEAVES)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        repository.deleteBySpaceId(event.spaceId());
    }
}
