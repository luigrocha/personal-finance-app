package dev.luigrocha.finance.schedule;

import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.user.CurrentUser;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduledPaymentService {

    private final ScheduledPaymentRepository repository;
    private final AccountService accounts;
    private final CurrentUser currentUser;

    public ScheduledPaymentService(ScheduledPaymentRepository repository, AccountService accounts,
                                   CurrentUser currentUser) {
        this.repository = repository;
        this.accounts = accounts;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<ScheduledPaymentDto> list() {
        return repository.findByUserIdOrderByDayOfMonthAscIdAsc(currentUser.id()).stream()
                .map(ScheduledPaymentDto::from)
                .toList();
    }

    @Transactional
    public ScheduledPaymentDto create(ScheduledPaymentRequest r) {
        validateAccount(r.accountId());
        ScheduledPayment saved = repository.save(new ScheduledPayment(currentUser.id(), r.name().trim(),
                r.dayOfMonth(), r.amount(), r.currency(), r.accountId(), r.type()));
        return ScheduledPaymentDto.from(saved);
    }

    @Transactional
    public ScheduledPaymentDto update(Long id, ScheduledPaymentRequest r) {
        validateAccount(r.accountId());
        ScheduledPayment payment = require(id);
        payment.update(r.name().trim(), r.dayOfMonth(), r.amount(), r.currency(), r.accountId(), r.type());
        return ScheduledPaymentDto.from(payment);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(require(id));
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
