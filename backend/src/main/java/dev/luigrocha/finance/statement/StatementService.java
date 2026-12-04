package dev.luigrocha.finance.statement;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import java.util.List;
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
                : accounts.currentUserAccounts().stream().map(Account::getId).toList();
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return statements.findByAccountIdInOrderByDueDateDesc(accountIds).stream()
                .map(StatementSummary::from)
                .toList();
    }
}
