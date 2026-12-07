package dev.luigrocha.finance.space;

import java.util.Set;

/**
 * Port implemented by the account module: the ids of a space's accounts, to validate a member's account selection
 * without {@code space} depending on {@code account} (which depends on {@code space}).
 */
public interface SpaceAccounts {

    Set<Long> accountIdsIn(Long spaceId);
}
