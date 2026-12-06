package dev.luigrocha.finance.asset;

import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.user.CurrentUser;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Assets and debts of the current user; {@code updatedAt} is stamped server-side. */
@Service
public class AssetService {

    private final AssetRepository repository;
    private final CurrentUser currentUser;
    private final Clock clock;

    public AssetService(AssetRepository repository, CurrentUser currentUser, Clock clock) {
        this.repository = repository;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AssetDto> list() {
        return currentUserAssets().stream().map(AssetDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<Asset> currentUserAssets() {
        return repository.findByUserIdOrderByIdAsc(currentUser.id());
    }

    @Transactional
    public AssetDto create(AssetRequest r) {
        Asset saved = repository.save(new Asset(currentUser.id(), r.name().trim(), r.type(), r.currency(), r.value(),
                r.liquidity(), LocalDate.now(clock)));
        return AssetDto.from(saved);
    }

    @Transactional
    public AssetDto update(Long id, AssetRequest r) {
        Asset asset = require(id);
        asset.update(r.name().trim(), r.type(), r.currency(), r.value(), r.liquidity(), LocalDate.now(clock));
        return AssetDto.from(asset);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(require(id));
    }

    private Asset require(Long id) {
        return repository.findByIdAndUserId(id, currentUser.id())
                .orElseThrow(() -> new NotFoundException("Asset", id));
    }
}
