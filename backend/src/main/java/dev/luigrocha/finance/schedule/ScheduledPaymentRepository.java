package dev.luigrocha.finance.schedule;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduledPaymentRepository extends JpaRepository<ScheduledPayment, Long> {

    List<ScheduledPayment> findByUserIdOrderByDayOfMonthAscIdAsc(Long userId);

    List<ScheduledPayment> findByUserIdAndType(Long userId, PaymentType type);

    Optional<ScheduledPayment> findByIdAndUserId(Long id, Long userId);
}
