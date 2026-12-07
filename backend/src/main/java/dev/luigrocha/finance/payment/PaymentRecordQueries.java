package dev.luigrocha.finance.payment;

import dev.luigrocha.finance.schedule.PaymentStatusLookup;
import dev.luigrocha.finance.schedule.ScheduledPaymentDto.PaidThisMonth;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read API of the payment module, and its implementation of the schedule module's {@link PaymentStatusLookup}. */
@Service
@Transactional(readOnly = true)
public class PaymentRecordQueries implements PaymentStatusLookup {

    private final PaymentRecordRepository repository;

    public PaymentRecordQueries(PaymentRecordRepository repository) {
        this.repository = repository;
    }

    /** Records of a user for one month, oldest first. */
    public List<PaymentRecord> recordsIn(Long userId, YearMonth period) {
        return repository.findByUserIdAndPeriodOrderByPaidOnAscIdAsc(userId, period.toString());
    }

    @Override
    public Map<Long, PaidThisMonth> paidIn(Long userId, YearMonth period) {
        return recordsIn(userId, period).stream()
                .collect(Collectors.toMap(PaymentRecord::getScheduledPaymentId,
                        r -> new PaidThisMonth(r.getId(), r.getPaidOn()), (a, b) -> a));
    }
}
