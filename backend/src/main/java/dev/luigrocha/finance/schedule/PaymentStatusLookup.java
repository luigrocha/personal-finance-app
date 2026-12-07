package dev.luigrocha.finance.schedule;

import dev.luigrocha.finance.schedule.ScheduledPaymentDto.PaidThisMonth;
import java.time.YearMonth;
import java.util.Map;

/**
 * Port: which scheduled payments are already marked as paid in a month. Defined here, implemented by the payment
 * module, so the schedule module does not depend on payment (dependency inversion, no package cycle).
 */
public interface PaymentStatusLookup {

    /** Scheduled payment id → its record for {@code period}. */
    Map<Long, PaidThisMonth> paidIn(Long spaceId, YearMonth period);
}
