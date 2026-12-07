package dev.luigrocha.finance.transaction;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Transactions hang from an account; every query takes the account ids of the current space (or a statement the
 * caller loaded through them), never a bare transaction id.
 */
public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    List<Transaction> findByAccountIdInAndDateBetweenAndKindNot(
            Collection<Long> accountIds, LocalDate from, LocalDate to, TransactionKind excluded);

    List<Transaction> findByStatementId(Long statementId);

    Optional<Transaction> findByIdAndAccountIdIn(Long id, Collection<Long> accountIds);

    List<Transaction> findByIdInAndAccountIdIn(Collection<Long> ids, Collection<Long> accountIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Transaction t where t.accountId in :accountIds")
    void deleteByAccountIdIn(@Param("accountIds") Collection<Long> accountIds);
}
