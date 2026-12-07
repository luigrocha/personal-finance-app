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

    /** All scheduled payments of a user, by day of month. */
    public List<ScheduledPayment> forUser(Long userId) {
        return repository.findByUserIdOrderByDayOfMonthAscIdAsc(userId);
    }

    public List<ScheduledPayment> forUser(Long userId, PaymentType type) {
        return repository.findByUserIdAndType(userId, type);
    }

    public Optional<ScheduledPayment> find(Long id, Long userId) {
        return repository.findByIdAndUserId(id, userId);
    }
}
