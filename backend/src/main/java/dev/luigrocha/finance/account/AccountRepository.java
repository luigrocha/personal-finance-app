package dev.luigrocha.finance.account;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, Long> {

    List<Account> findBySpaceIdOrderByIdAsc(Long spaceId);

    Optional<Account> findByIdAndSpaceId(Long id, Long spaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Account a where a.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
