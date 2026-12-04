package dev.luigrocha.finance.account;

import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.user.CurrentUser;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AccountService {

    private final AccountRepository accounts;
    private final CurrentUser currentUser;

    public AccountService(AccountRepository accounts, CurrentUser currentUser) {
        this.accounts = accounts;
        this.currentUser = currentUser;
    }

    public List<AccountDto> list() {
        return accounts.findByUserIdOrderByIdAsc(currentUser.id()).stream().map(AccountDto::from).toList();
    }

    @Transactional
    public AccountDto create(CreateAccountRequest request) {
        AccountOwner owner = request.owner() == null ? AccountOwner.SELF : request.owner();
        Account saved = accounts.save(new Account(currentUser.id(), request.name().trim(), request.type(),
                request.institution(), request.currency(), owner));
        return AccountDto.from(saved);
    }

    /** Loads an account owned by the current user or fails with 404. */
    public Account require(Long accountId) {
        return accounts.findByIdAndUserId(accountId, currentUser.id())
                .orElseThrow(() -> new NotFoundException("Account", accountId));
    }

    public List<Account> currentUserAccounts() {
        return accounts.findByUserIdOrderByIdAsc(currentUser.id());
    }
}
