package dev.luigrocha.finance.category;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRuleRepository extends JpaRepository<CategoryRule, Long> {

    List<CategoryRule> findAllByOrderByPriorityDescIdAsc();
}
