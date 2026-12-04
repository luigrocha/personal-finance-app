package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.money.CurrencyCode;

public record MeResponse(Long id, String name, CurrencyCode baseCurrency) {

    static MeResponse from(AppUser user) {
        return new MeResponse(user.getId(), user.getName(), user.getBaseCurrency());
    }
}
