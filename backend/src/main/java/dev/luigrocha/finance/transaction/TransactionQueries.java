package dev.luigrocha.finance.transaction;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public API of the transaction module for other modules (dashboard, recurring, statement import). */
@Service
public class TransactionQueries {

    private final TransactionRepository repository;

    public TransactionQueries(TransactionRepository repository) {
        this.repository = repository;
    }

    /** Movements of some accounts between two dates (inclusive), excluding one kind (usually card payments). */
    @Transactional(readOnly = true)
    public List<Transaction> between(Collection<Long> accountIds, LocalDate from, LocalDate to,
                                     TransactionKind excluded) {
        return repository.findByAccountIdInAndDateBetweenAndKindNot(accountIds, from, to, excluded);
    }

    @Transactional(readOnly = true)
    public List<Transaction> ofStatement(Long statementId) {
        return repository.findByStatementId(statementId);
    }

    /** Stores the movements parsed from an imported statement. */
    @Transactional
    public List<Transaction> importAll(List<Transaction> parsed) {
        return repository.saveAll(parsed);
    }
}
