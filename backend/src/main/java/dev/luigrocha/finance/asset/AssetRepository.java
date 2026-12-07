package dev.luigrocha.finance.asset;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetRepository extends JpaRepository<Asset, Long> {

    List<Asset> findBySpaceIdOrderByIdAsc(Long spaceId);

    Optional<Asset> findByIdAndSpaceId(Long id, Long spaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Asset a where a.spaceId = :spaceId")
    void deleteBySpaceId(@Param("spaceId") Long spaceId);
}
