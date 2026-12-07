package dev.luigrocha.finance.schedule;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScheduledPaymentRepository extends JpaRepository<ScheduledPayment, Long> {

    List<ScheduledPayment> findBySpaceIdOrderByDayOfMonthAscIdAsc(Long spaceId);

    List<ScheduledPayment> findBySpaceIdAndType(Long spaceId, PaymentType type);

    Optional<ScheduledPayment> findByIdAndSpaceId(Long id, Long spaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ScheduledPayment p where p.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
