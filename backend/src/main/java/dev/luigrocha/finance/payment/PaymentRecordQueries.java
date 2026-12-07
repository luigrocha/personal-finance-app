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

    /** Records of a space for one month, oldest first. */
    public List<PaymentRecord> recordsIn(Long spaceId, YearMonth period) {
        return repository.findBySpaceIdAndPeriodOrderByPaidOnAscIdAsc(spaceId, period.toString());
    }

    @Override
    public Map<Long, PaidThisMonth> paidIn(Long spaceId, YearMonth period) {
        return recordsIn(spaceId, period).stream()
                .collect(Collectors.toMap(PaymentRecord::getScheduledPaymentId,
                        r -> new PaidThisMonth(r.getId(), r.getPaidOn()), (a, b) -> a));
    }
}
