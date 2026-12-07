package dev.luigrocha.finance.space;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpaceMemberRepository extends JpaRepository<SpaceMember, Long> {

    Optional<SpaceMember> findBySpaceIdAndUserId(Long spaceId, Long userId);

    List<SpaceMember> findByUserId(Long userId);

    Optional<SpaceMember> findByIdAndSpaceId(Long id, Long spaceId);

    List<SpaceMember> findBySpaceIdOrderByIdAsc(Long spaceId);

    /** The members of a space with a role, rows locked until the transaction ends (last-owner checks). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from SpaceMember m where m.spaceId = :spaceId and m.role = :role")
    List<SpaceMember> lockBySpaceIdAndRole(@Param("spaceId") Long spaceId, @Param("role") SpaceRole role);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from SpaceMember m where m.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
