package dev.luigrocha.finance.category;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRuleRepository extends JpaRepository<CategoryRule, Long> {

    List<CategoryRule> findBySpaceIdOrderByPriorityDescIdAsc(Long spaceId);

    long countBySpaceId(Long spaceId);

    Optional<CategoryRule> findByIdAndSpaceId(Long id, Long spaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from CategoryRule r where r.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
