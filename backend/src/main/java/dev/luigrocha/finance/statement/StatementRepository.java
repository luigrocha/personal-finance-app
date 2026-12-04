package dev.luigrocha.finance.statement;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StatementRepository extends JpaRepository<Statement, Long> {

    boolean existsByAccountIdAndDueDateAndTotal(Long accountId, LocalDate dueDate, BigDecimal total);

    List<Statement> findByAccountIdInOrderByDueDateDesc(Collection<Long> accountIds);

    Optional<Statement> findFirstByAccountIdOrderByDueDateDesc(Long accountId);
}
