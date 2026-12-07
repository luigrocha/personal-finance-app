package dev.luigrocha.finance.schedule;

import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.schedule.ScheduledPaymentDto.PaidThisMonth;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduledPaymentService {

    private final ScheduledPaymentRepository repository;
    private final AccountService accounts;
    private final PaymentStatusLookup paymentStatus;
    private final ApplicationEventPublisher events;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public ScheduledPaymentService(ScheduledPaymentRepository repository, AccountService accounts,
                                   PaymentStatusLookup paymentStatus, ApplicationEventPublisher events,
                                   CurrentSpace currentSpace, CurrentUser currentUser, Clock clock) {
        this.repository = repository;
        this.accounts = accounts;
        this.paymentStatus = paymentStatus;
        this.events = events;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** Scheduled payments with {@code paidThisMonth} resolved for the current month (injected clock). */
    @Transactional(readOnly = true)
    public List<ScheduledPaymentDto> list() {
        Map<Long, PaidThisMonth> paid = paidThisMonth();
        Optional<Set<Long>> visible = currentSpace.visibleAccountIds();
        return repository.findBySpaceIdOrderByDayOfMonthAscIdAsc(currentSpace.id()).stream()
                .filter(p -> CurrentSpace.isVisible(visible, p.getAccountId()))
                .map(p -> ScheduledPaymentDto.from(p, paid.get(p.getId())))
                .toList();
    }

    @Transactional
    public ScheduledPaymentDto create(ScheduledPaymentRequest r) {
        validateAccount(r.accountId());
        ScheduledPayment saved = repository.save(new ScheduledPayment(currentSpace.id(), currentUser.id(),
                r.name().trim(), r.dayOfMonth(), r.amount(), r.currency(), r.accountId(), r.type()));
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
        ScheduledPayment payment = require(id);
        // Listeners run in this transaction: if undoing the records fails, the payment is not deleted either.
        events.publishEvent(new ScheduledPaymentDeleted(payment.getSpaceId(), payment.getId()));
        repository.delete(payment);
    }

    @EventListener
    @Order(SpaceDeleting.SCHEDULED_PAYMENTS)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        repository.deleteBySpaceId(event.spaceId());
    }

    private Map<Long, PaidThisMonth> paidThisMonth() {
        return paymentStatus.paidIn(currentSpace.id(), YearMonth.now(clock));
    }

    private ScheduledPayment require(Long id) {
        // a payment charged to an account the member cannot see is hidden like the account (404)
        return repository.findByIdAndSpaceId(id, currentSpace.id())
                .filter(p -> CurrentSpace.isVisible(currentSpace.visibleAccountIds(), p.getAccountId()))
                .orElseThrow(() -> new NotFoundException("Scheduled payment", id));
    }

    private void validateAccount(Long accountId) {
        if (accountId != null) {
            accounts.require(accountId);
        }
    }
}
