package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.money.CurrencyCode;

/**
 * The authenticated user.
 *
 * @param displayName name to show (Google name, else the stored name)
 * @param avatarUrl   Google picture, or null
 */
public record MeResponse(Long id, String name, String email, String displayName, String avatarUrl,
                         CurrencyCode baseCurrency) {

    static MeResponse from(AppUser user) {
        String display = user.getDisplayName() != null ? user.getDisplayName() : user.getName();
        return new MeResponse(user.getId(), user.getName(), user.getEmail(), display, user.getAvatarUrl(),
                user.getBaseCurrency());
    }
}
