package dev.luigrocha.finance.space;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MemberAccountRepository extends JpaRepository<MemberAccount, Long> {

    List<MemberAccount> findByMemberId(Long memberId);

    List<MemberAccount> findByMemberIdIn(Collection<Long> memberIds);

    boolean existsByMemberIdAndAccountId(Long memberId, Long accountId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from MemberAccount a where a.memberId = :memberId")
    void deleteByMemberId(@Param("memberId") Long memberId);
}
