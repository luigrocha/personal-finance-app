package dev.luigrocha.finance.account;

import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.MemberService;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
    private final MemberService members;

    public AccountService(AccountRepository accounts, CurrentSpace currentSpace, CurrentUser currentUser,
                          MemberService members) {
        this.accounts = accounts;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.members = members;
    }

    public List<AccountDto> list() {
        return currentSpaceAccounts().stream().map(AccountDto::from).toList();
    }

    @Transactional
    public AccountDto create(CreateAccountRequest request) {
        AccountOwner owner = request.owner() == null ? AccountOwner.SELF : request.owner();
        Account saved = accounts.save(new Account(currentSpace.id(), currentUser.id(), request.name().trim(),
                request.type(), request.institution(), request.currency(), owner));
        members.revealToCurrentMember(saved.getId());
        return AccountDto.from(saved);
    }

    /**
     * Loads an account of the current space that the current member may see, or fails with 404 (another space and a
     * hidden account look the same: ADR 0011).
     */
    public Account require(Long accountId) {
        return accounts.findByIdAndSpaceId(accountId, currentSpace.id())
                .filter(a -> CurrentSpace.isVisible(currentSpace.visibleAccountIds(), a.getId()))
                .orElseThrow(() -> new NotFoundException("Account", accountId));
    }

    /**
     * The accounts of the current space that the current member may see. Every module that reads account-linked
     * data (transactions, statements, dashboard, recurring) starts from this list, so the member's account scope
     * applies to all of them.
     */
    public List<Account> currentSpaceAccounts() {
        Optional<Set<Long>> visible = currentSpace.visibleAccountIds();
        return accounts.findBySpaceIdOrderByIdAsc(currentSpace.id()).stream()
                .filter(a -> CurrentSpace.isVisible(visible, a.getId()))
                .toList();
    }

    /**
     * Ids of all the accounts of a space, whoever is asking; only for system work on the whole space (deletion),
     * never to answer a member's request.
     */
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
