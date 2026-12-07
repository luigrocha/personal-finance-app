package dev.luigrocha.finance.payment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRecordRepository extends JpaRepository<PaymentRecord, Long> {

    List<PaymentRecord> findBySpaceIdAndPeriodOrderByPaidOnAscIdAsc(Long spaceId, String period);

    List<PaymentRecord> findBySpaceIdOrderByPeriodDescPaidOnDescIdDesc(Long spaceId);

    /** Scoped through the scheduled payment, which the caller has already loaded from the current space. */
    boolean existsByScheduledPaymentIdAndPeriod(Long scheduledPaymentId, String period);

    Optional<PaymentRecord> findByIdAndSpaceId(Long id, Long spaceId);

    List<PaymentRecord> findBySpaceIdAndScheduledPaymentId(Long spaceId, Long scheduledPaymentId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PaymentRecord r where r.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
