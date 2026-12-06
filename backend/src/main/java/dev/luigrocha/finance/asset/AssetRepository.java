package dev.luigrocha.finance.asset;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetRepository extends JpaRepository<Asset, Long> {

    List<Asset> findByUserIdOrderByIdAsc(Long userId);

    Optional<Asset> findByIdAndUserId(Long id, Long userId);
}
