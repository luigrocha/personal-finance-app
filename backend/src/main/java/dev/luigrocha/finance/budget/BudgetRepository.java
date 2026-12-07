package dev.luigrocha.finance.budget;

import dev.luigrocha.finance.category.Category;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BudgetRepository extends JpaRepository<Budget, Long> {

    List<Budget> findBySpaceIdOrderByIdAsc(Long spaceId);

    Optional<Budget> findBySpaceIdAndCategory(Long spaceId, Category category);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Budget b where b.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
