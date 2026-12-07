package dev.luigrocha.finance.goal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavingsGoalRepository extends JpaRepository<SavingsGoal, Long> {

    List<SavingsGoal> findBySpaceIdOrderByIdAsc(Long spaceId);

    Optional<SavingsGoal> findByIdAndSpaceId(Long id, Long spaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from SavingsGoal g where g.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
