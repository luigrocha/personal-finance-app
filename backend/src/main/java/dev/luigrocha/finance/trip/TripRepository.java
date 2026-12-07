package dev.luigrocha.finance.trip;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TripRepository extends JpaRepository<Trip, Long> {

    List<Trip> findBySpaceIdOrderByStartDateDesc(Long spaceId);

    Optional<Trip> findByIdAndSpaceId(Long id, Long spaceId);

    /** Budget lines and expenses go with their trip through {@code ON DELETE CASCADE}. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Trip t where t.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
