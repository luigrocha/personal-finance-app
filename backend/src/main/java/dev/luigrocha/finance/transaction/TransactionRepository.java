package dev.luigrocha.finance.transaction;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    List<Transaction> findByAccountIdInAndDateBetweenAndKindNot(
            Collection<Long> accountIds, LocalDate from, LocalDate to, TransactionKind excluded);

    List<Transaction> findByStatementId(Long statementId);
}
