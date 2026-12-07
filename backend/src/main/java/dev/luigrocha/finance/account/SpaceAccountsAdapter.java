package dev.luigrocha.finance.account;

import dev.luigrocha.finance.space.SpaceAccounts;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The account module's side of the {@link SpaceAccounts} port (member account selection, ADR 0011). */
@Component
class SpaceAccountsAdapter implements SpaceAccounts {

    private final AccountRepository accounts;

    SpaceAccountsAdapter(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> accountIdsIn(Long spaceId) {
        return accounts.findBySpaceIdOrderByIdAsc(spaceId).stream().map(Account::getId).collect(Collectors.toSet());
    }
}
