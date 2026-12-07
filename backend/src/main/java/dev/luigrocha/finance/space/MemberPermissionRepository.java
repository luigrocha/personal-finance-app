package dev.luigrocha.finance.space;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MemberPermissionRepository extends JpaRepository<MemberPermission, Long> {

    List<MemberPermission> findByMemberId(Long memberId);

    List<MemberPermission> findByMemberIdIn(Collection<Long> memberIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from MemberPermission p where p.memberId = :memberId")
    void deleteByMemberId(@Param("memberId") Long memberId);
}
