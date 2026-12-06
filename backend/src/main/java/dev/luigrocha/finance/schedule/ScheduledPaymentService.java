package dev.luigrocha.finance.schedule;

import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.payment.PaymentRecord;
import dev.luigrocha.finance.payment.PaymentRecordRepository;
import dev.luigrocha.finance.schedule.ScheduledPaymentDto.PaidThisMonth;
import dev.luigrocha.finance.user.CurrentUser;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduledPaymentService {

    private final ScheduledPaymentRepository repository;
    private final AccountService accounts;
    private final PaymentRecordRepository records;
    private final CurrentUser currentUser;
    private final Clock clock;

    public ScheduledPaymentService(ScheduledPaymentRepository repository, AccountService accounts,
                                   PaymentRecordRepository records, CurrentUser currentUser, Clock clock) {
        this.repository = repository;
        this.accounts = accounts;
        this.records = records;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** Scheduled payments with {@code paidThisMonth} resolved for the current month (injected clock). */
    @Transactional(readOnly = true)
    public List<ScheduledPaymentDto> list() {
        Map<Long, PaidThisMonth> paid = paidThisMonth();
        return repository.findByUserIdOrderByDayOfMonthAscIdAsc(currentUser.id()).stream()
                .map(p -> ScheduledPaymentDto.from(p, paid.get(p.getId())))
                .toList();
    }

    @Transactional
    public ScheduledPaymentDto create(ScheduledPaymentRequest r) {
        validateAccount(r.accountId());
        ScheduledPayment saved = repository.save(new ScheduledPayment(currentUser.id(), r.name().trim(),
                r.dayOfMonth(), r.amount(), r.currency(), r.accountId(), r.type()));
        return ScheduledPaymentDto.from(saved, null);
    }

    @Transactional
    public ScheduledPaymentDto update(Long id, ScheduledPaymentRequest r) {
        validateAccount(r.accountId());
        ScheduledPayment payment = require(id);
        payment.update(r.name().trim(), r.dayOfMonth(), r.amount(), r.currency(), r.accountId(), r.type());
        return ScheduledPaymentDto.from(payment, paidThisMonth().get(payment.getId()));
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(require(id));
    }

    private Map<Long, PaidThisMonth> paidThisMonth() {
        String period = YearMonth.now(clock).toString();
        return records.findByUserIdAndPeriodOrderByPaidOnAscIdAsc(currentUser.id(), period).stream()
                .collect(Collectors.toMap(PaymentRecord::getScheduledPaymentId,
                        r -> new PaidThisMonth(r.getId(), r.getPaidOn()), (a, b) -> a));
    }

    private ScheduledPayment require(Long id) {
        return repository.findByIdAndUserId(id, currentUser.id())
                .orElseThrow(() -> new NotFoundException("Scheduled payment", id));
    }

    private void validateAccount(Long accountId) {
        if (accountId != null) {
            accounts.require(accountId);
        }
    }
}
