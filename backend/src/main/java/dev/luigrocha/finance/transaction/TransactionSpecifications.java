package dev.luigrocha.finance.transaction;

import dev.luigrocha.finance.category.Category;
import java.time.LocalDate;
import java.util.Collection;
import org.springframework.data.jpa.domain.Specification;

/** Composable, null-safe filters for the transaction search endpoint. */
final class TransactionSpecifications {

    private TransactionSpecifications() {
    }

    static Specification<Transaction> accountIn(Collection<Long> accountIds) {
        return (root, q, cb) -> root.get("accountId").in(accountIds);
    }

    static Specification<Transaction> accountIs(Long accountId) {
        return accountId == null ? null : (root, q, cb) -> cb.equal(root.get("accountId"), accountId);
    }

    static Specification<Transaction> dateFrom(LocalDate from) {
        return from == null ? null : (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("date"), from);
    }

    static Specification<Transaction> dateTo(LocalDate to) {
        return to == null ? null : (root, q, cb) -> cb.lessThanOrEqualTo(root.get("date"), to);
    }

    static Specification<Transaction> categoryIs(Category category) {
        return category == null ? null : (root, q, cb) -> cb.equal(root.get("category"), category);
    }

    static Specification<Transaction> reviewedIs(Boolean reviewed) {
        return reviewed == null ? null : (root, query, cb) -> cb.equal(root.get("reviewed"), reviewed);
    }
}
