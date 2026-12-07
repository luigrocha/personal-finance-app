package dev.luigrocha.finance.asset;

import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Assets and debts of the current space; {@code updatedAt} is stamped server-side. */
@Service
public class AssetService {

    private final AssetRepository repository;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;
    private final Clock clock;

    public AssetService(AssetRepository repository, CurrentSpace currentSpace, CurrentUser currentUser, Clock clock) {
        this.repository = repository;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AssetDto> list() {
        return currentSpaceAssets().stream().map(AssetDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<Asset> currentSpaceAssets() {
        return repository.findBySpaceIdOrderByIdAsc(currentSpace.id());
    }

    @Transactional
    public AssetDto create(AssetRequest r) {
        Asset saved = repository.save(new Asset(currentSpace.id(), currentUser.id(), r.name().trim(), r.type(),
                r.currency(), r.value(), r.liquidity(), LocalDate.now(clock)));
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
     * Adds {@code delta} (already in the asset's currency) to an asset of the current space.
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
        repository.findByIdAndSpaceId(id, currentSpace.id())
                .ifPresent(asset -> asset.adjustValue(delta, LocalDate.now(clock)));
    }

    public Asset require(Long id) {
        return repository.findByIdAndSpaceId(id, currentSpace.id())
                .orElseThrow(() -> new NotFoundException("Asset", id));
    }

    @EventListener
    @Order(SpaceDeleting.ROOTS)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        repository.deleteBySpaceId(event.spaceId());
    }
}
