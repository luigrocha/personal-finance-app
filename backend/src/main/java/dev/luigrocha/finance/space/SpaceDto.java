package dev.luigrocha.finance.space;

import dev.luigrocha.finance.common.money.CurrencyCode;

/** A space as seen by one of its members ({@code role} is that member's role). */
public record SpaceDto(Long id, String name, boolean personal, CurrencyCode baseCurrency, SpaceRole role) {

    static SpaceDto from(Space s, SpaceRole role) {
        return new SpaceDto(s.getId(), s.getName(), s.isPersonal(), s.getBaseCurrency(), role);
    }
}
