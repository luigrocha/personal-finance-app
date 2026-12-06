package dev.luigrocha.finance.trip;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripExpenseRepository extends JpaRepository<TripExpense, Long> {

    List<TripExpense> findByTripIdOrderBySpentOnDescIdDesc(Long tripId);

    List<TripExpense> findByTripIdIn(Collection<Long> tripIds);

    Optional<TripExpense> findByIdAndTripId(Long id, Long tripId);

    void deleteByTripId(Long tripId);
}
