package dev.luigrocha.finance.budget;

import dev.luigrocha.finance.category.Category;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetRepository extends JpaRepository<Budget, Long> {

    List<Budget> findByUserIdOrderByIdAsc(Long userId);

    Optional<Budget> findByUserIdAndCategory(Long userId, Category category);
}
