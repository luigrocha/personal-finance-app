package dev.luigrocha.finance.statement;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.space.SpaceDeleting;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StatementService {

    private final StatementRepository statements;
    private final AccountService accounts;

    public StatementService(StatementRepository statements, AccountService accounts) {
        this.statements = statements;
        this.accounts = accounts;
    }

    public List<StatementSummary> list(Long accountId) {
        List<Long> accountIds = accountId != null
                ? List.of(accounts.require(accountId).getId())
                : accounts.currentSpaceAccounts().stream().map(Account::getId).toList();
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return statements.findByAccountIdInOrderByDueDateDesc(accountIds).stream()
                .map(StatementSummary::from)
                .toList();
    }

    /** The space is being deleted: statements go after their transactions and before the accounts. */
    @EventListener
    @Order(SpaceDeleting.STATEMENTS)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        List<Long> accountIds = accounts.accountIdsOf(event.spaceId());
        if (!accountIds.isEmpty()) {
            statements.deleteByAccountIdIn(accountIds);
        }
    }
}
