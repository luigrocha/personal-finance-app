package dev.luigrocha.finance.schedule;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read API of the schedule module for other modules (dashboard, payment): they never use the repository.
 */
@Service
@Transactional(readOnly = true)
public class ScheduledPaymentQueries {

    private final ScheduledPaymentRepository repository;

    public ScheduledPaymentQueries(ScheduledPaymentRepository repository) {
        this.repository = repository;
    }

    /** All scheduled payments of a space, by day of month. */
    public List<ScheduledPayment> forSpace(Long spaceId) {
        return repository.findBySpaceIdOrderByDayOfMonthAscIdAsc(spaceId);
    }

    public List<ScheduledPayment> forSpace(Long spaceId, PaymentType type) {
        return repository.findBySpaceIdAndType(spaceId, type);
    }

    public Optional<ScheduledPayment> find(Long id, Long spaceId) {
        return repository.findByIdAndSpaceId(id, spaceId);
    }
}
