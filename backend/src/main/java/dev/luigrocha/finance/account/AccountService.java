package dev.luigrocha.finance.account;

import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AccountService {

    private final AccountRepository accounts;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;

    public AccountService(AccountRepository accounts, CurrentSpace currentSpace, CurrentUser currentUser) {
        this.accounts = accounts;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
    }

    public List<AccountDto> list() {
        return currentSpaceAccounts().stream().map(AccountDto::from).toList();
    }

    @Transactional
    public AccountDto create(CreateAccountRequest request) {
        AccountOwner owner = request.owner() == null ? AccountOwner.SELF : request.owner();
        Account saved = accounts.save(new Account(currentSpace.id(), currentUser.id(), request.name().trim(),
                request.type(), request.institution(), request.currency(), owner));
        return AccountDto.from(saved);
    }

    /** Loads an account of the current space or fails with 404. */
    public Account require(Long accountId) {
        return accounts.findByIdAndSpaceId(accountId, currentSpace.id())
                .orElseThrow(() -> new NotFoundException("Account", accountId));
    }

    public List<Account> currentSpaceAccounts() {
        return accounts.findBySpaceIdOrderByIdAsc(currentSpace.id());
    }

    /** Ids of the accounts of a space; for modules whose rows hang from an account (space deletion). */
    public List<Long> accountIdsOf(Long spaceId) {
        return accounts.findBySpaceIdOrderByIdAsc(spaceId).stream().map(Account::getId).toList();
    }

    @EventListener
    @Order(SpaceDeleting.ROOTS)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        accounts.deleteBySpaceId(event.spaceId());
    }
}
