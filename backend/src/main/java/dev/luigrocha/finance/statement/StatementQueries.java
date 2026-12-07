package dev.luigrocha.finance.statement;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read API of the statement module for other modules (dashboard). */
@Service
@Transactional(readOnly = true)
public class StatementQueries {

    private final StatementRepository repository;

    public StatementQueries(StatementRepository repository) {
        this.repository = repository;
    }

    /** Statements of some accounts, newest due date first. */
    public List<Statement> newestFirst(Collection<Long> accountIds) {
        return repository.findByAccountIdInOrderByDueDateDesc(accountIds);
    }

    public Optional<Statement> latest(Long accountId) {
        return repository.findFirstByAccountIdOrderByDueDateDesc(accountId);
    }
}
