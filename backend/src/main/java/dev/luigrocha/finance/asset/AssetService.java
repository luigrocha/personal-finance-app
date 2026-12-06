package dev.luigrocha.finance.asset;

import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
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

    /**
     * Adds {@code delta} (already in the asset's currency) to an asset of the current user.
     * No sign validation here: paying from a CASH/SAVINGS asset may leave it negative (an overdraft is a fact,
     * not an invalid request); {@link AssetRequest} still enforces the sign rule on explicit create/update.
     */
    @Transactional
    public Asset adjustValue(Long id, BigDecimal delta) {
        Asset asset = require(id);
        asset.adjustValue(delta, LocalDate.now(clock));
        return asset;
    }

    /** Like {@link #adjustValue} but silently skips assets that no longer exist (used to revert adjustments). */
    @Transactional
    public void adjustValueIfPresent(Long id, BigDecimal delta) {
        repository.findByIdAndUserId(id, currentUser.id())
                .ifPresent(asset -> asset.adjustValue(delta, LocalDate.now(clock)));
    }

    public Asset require(Long id) {
        return repository.findByIdAndUserId(id, currentUser.id())
                .orElseThrow(() -> new NotFoundException("Asset", id));
    }
}
