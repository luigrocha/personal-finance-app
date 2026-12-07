package dev.luigrocha.finance.space;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpaceRepository extends JpaRepository<Space, Long> {

    List<Space> findByIdInOrderByPersonalDescIdAsc(Collection<Long> ids);

    Optional<Space> findFirstByCreatedByAndPersonalTrueOrderByIdAsc(Long createdBy);
}
