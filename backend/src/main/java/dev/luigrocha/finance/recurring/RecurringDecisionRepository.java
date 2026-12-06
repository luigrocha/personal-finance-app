package dev.luigrocha.finance.recurring;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecurringDecisionRepository extends JpaRepository<RecurringDecision, Long> {

    List<RecurringDecision> findByUserId(Long userId);

    Optional<RecurringDecision> findByUserIdAndChargeKeyAndCurrency(Long userId, String chargeKey,
                                                                    CurrencyCode currency);
}
