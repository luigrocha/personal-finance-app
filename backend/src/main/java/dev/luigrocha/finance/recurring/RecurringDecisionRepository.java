package dev.luigrocha.finance.recurring;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecurringDecisionRepository extends JpaRepository<RecurringDecision, Long> {

    List<RecurringDecision> findBySpaceId(Long spaceId);

    Optional<RecurringDecision> findBySpaceIdAndChargeKeyAndCurrency(Long spaceId, String chargeKey,
                                                                     CurrencyCode currency);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from RecurringDecision d where d.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
