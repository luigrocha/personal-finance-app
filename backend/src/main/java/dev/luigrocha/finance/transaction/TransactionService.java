package dev.luigrocha.finance.transaction;

import static dev.luigrocha.finance.transaction.TransactionSpecifications.accountIn;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.accountIs;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.categoryIs;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.dateFrom;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.dateTo;
import static dev.luigrocha.finance.transaction.TransactionSpecifications.reviewedIs;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.category.CategoryRuleService;
import dev.luigrocha.finance.category.CreateCategoryRuleRequest;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.space.SpaceDeleting;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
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
        return search(from, to, accountId, category, null);
    }

    @Transactional(readOnly = true)
    public List<TransactionDto> search(LocalDate from, LocalDate to, Long accountId, Category category,
                                       Boolean reviewed) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        Set<Long> ownAccountIds = ownAccountIds();
        if (ownAccountIds.isEmpty()) {
            return List.of();
        }
        Specification<Transaction> spec = Specification.allOf(
                accountIn(ownAccountIds), accountIs(accountId), dateFrom(from), dateTo(to), categoryIs(category),
                reviewedIs(reviewed));
        return repository.findAll(spec, Sort.by(Sort.Order.desc("date"), Sort.Order.desc("id"))).stream()
                .map(TransactionDto::from)
                .toList();
    }

    @Transactional
    public TransactionDto recategorize(Long id, UpdateTransactionRequest request) {
        Set<Long> own = ownAccountIds();
        Transaction tx = (own.isEmpty() ? java.util.Optional.<Transaction>empty()
                : repository.findByIdAndAccountIdIn(id, own))
                .orElseThrow(() -> new NotFoundException("Transaction", id));
        tx.recategorize(request.category());
        if (request.shouldCreateRule()) {
            String pattern = Pattern.quote(tx.getDescription().trim());
            rules.create(new CreateCategoryRuleRequest(pattern, request.category(), USER_RULE_PRIORITY));
        }
        return TransactionDto.from(tx);
    }

    /** Transactions waiting in the "Por revisar" inbox. */
    @Transactional(readOnly = true)
    public ReviewCount pendingReview() {
        Set<Long> own = ownAccountIds();
        return new ReviewCount(own.isEmpty() ? 0 : repository.count(Specification.allOf(accountIn(own), reviewedIs(false))));
    }

    /**
     * Confirms transactions in bulk, optionally setting a category first (and learning a rule per description).
     * Ids that are unknown or belong to another space → 404 and nothing changes.
     */
    @Transactional
    public List<TransactionDto> review(ReviewRequest request) {
        Set<Long> own = ownAccountIds();
        List<Long> ids = request.ids().stream().distinct().toList();
        List<Transaction> found = own.isEmpty() || ids.isEmpty() ? List.of()
                : repository.findByIdInAndAccountIdIn(ids, own);
        if (found.size() != ids.size()) {
            Set<Long> ok = found.stream().map(Transaction::getId).collect(Collectors.toSet());
            Long missing = ids.stream().filter(id -> !ok.contains(id)).findFirst().orElse(null);
            throw new NotFoundException("Transaction", missing);
        }
        Set<String> learned = new java.util.HashSet<>();
        for (Transaction tx : found) {
            if (request.category() != null) {
                tx.recategorize(request.category());
                String description = tx.getDescription().trim();
                if (request.shouldCreateRule() && learned.add(description)) {
                    rules.create(new CreateCategoryRuleRequest(Pattern.quote(description), request.category(),
                            USER_RULE_PRIORITY));
                }
            } else {
                tx.markReviewed();
            }
        }
        return found.stream()
                .sorted(java.util.Comparator.comparing(Transaction::getDate).reversed()
                        .thenComparing(Transaction::getId, java.util.Comparator.reverseOrder()))
                .map(TransactionDto::from)
                .toList();
    }

    /** The space is being deleted: its movements go before its statements and accounts. */
    @EventListener
    @Order(SpaceDeleting.TRANSACTIONS)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        List<Long> accountIds = accounts.accountIdsOf(event.spaceId());
        if (!accountIds.isEmpty()) {
            repository.deleteByAccountIdIn(accountIds);
        }
    }

    private Set<Long> ownAccountIds() {
        return accounts.currentSpaceAccounts().stream().map(Account::getId).collect(Collectors.toSet());
    }
}
