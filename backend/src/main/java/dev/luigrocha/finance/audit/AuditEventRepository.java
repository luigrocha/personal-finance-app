package dev.luigrocha.finance.audit;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    List<AuditEvent> findBySpaceIdOrderByIdDesc(Long spaceId, Pageable page);

    List<AuditEvent> findBySpaceIdAndIdLessThanOrderByIdDesc(Long spaceId, Long before, Pageable page);
}
