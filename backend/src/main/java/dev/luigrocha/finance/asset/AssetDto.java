package dev.luigrocha.finance.asset;

import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AssetDto(Long id, String name, AssetType type, CurrencyCode currency, BigDecimal value,
                       Liquidity liquidity, LocalDate updatedAt) {

    static AssetDto from(Asset a) {
        return new AssetDto(a.getId(), a.getName(), a.getType(), a.getCurrency(), a.getValue(), a.getLiquidity(),
                a.getUpdatedAt());
    }
}
