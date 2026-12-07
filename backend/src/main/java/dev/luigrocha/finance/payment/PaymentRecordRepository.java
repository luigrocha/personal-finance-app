package dev.luigrocha.finance.payment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRecordRepository extends JpaRepository<PaymentRecord, Long> {

    List<PaymentRecord> findByUserIdAndPeriodOrderByPaidOnAscIdAsc(Long userId, String period);

    List<PaymentRecord> findByUserIdOrderByPeriodDescPaidOnDescIdDesc(Long userId);

    boolean existsByScheduledPaymentIdAndPeriod(Long scheduledPaymentId, String period);

    Optional<PaymentRecord> findByIdAndUserId(Long id, Long userId);

    List<PaymentRecord> findByUserIdAndScheduledPaymentId(Long userId, Long scheduledPaymentId);
}
