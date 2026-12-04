package dev.luigrocha.finance.transaction;

import static dev.luigrocha.finance.transaction.TransactionSpecifications.accountIn;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.accountIs;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.categoryIs;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.dateFrom;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.dateTo;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.category.CategoryRuleService;
import dev.luigrocha.finance.category.CreateCategoryRuleRequest;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.NotFoundException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {

    static final int USER_RULE_PRIORITY = 200;

    private final TransactionRepository repository;
    private final AccountService accounts;
    private final CategoryRuleService rules;

    public TransactionService(TransactionRepository repository, AccountService accounts, CategoryRuleService rules) {
        this.repository = repository;
        this.accounts = accounts;
        this.rules = rules;
    }

    @Transactional(readOnly = true)
    public List<TransactionDto> search(LocalDate from, LocalDate to, Long accountId, Category category) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        Set<Long> ownAccountIds = ownAccountIds();
        if (ownAccountIds.isEmpty()) {
            return List.of();
        }
        Specification<Transaction> spec = Specification.allOf(
                accountIn(ownAccountIds), accountIs(accountId), dateFrom(from), dateTo(to), categoryIs(category));
        return repository.findAll(spec, Sort.by(Sort.Order.desc("date"), Sort.Order.desc("id"))).stream()
                .map(TransactionDto::from)
                .toList();
    }

    @Transactional
    public TransactionDto recategorize(Long id, UpdateTransactionRequest request) {
        Transaction tx = repository.findById(id)
                .filter(t -> ownAccountIds().contains(t.getAccountId()))
                .orElseThrow(() -> new NotFoundException("Transaction", id));
        tx.recategorize(request.category());
        if (request.shouldCreateRule()) {
            String pattern = Pattern.quote(tx.getDescription().trim());
            rules.create(new CreateCategoryRuleRequest(pattern, request.category(), USER_RULE_PRIORITY));
        }
        return TransactionDto.from(tx);
    }

    private Set<Long> ownAccountIds() {
        return accounts.currentUserAccounts().stream().map(Account::getId).collect(Collectors.toSet());
    }
}
