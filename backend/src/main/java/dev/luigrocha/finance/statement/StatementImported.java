package dev.luigrocha.finance.statement;

/**
 * Published inside the import transaction after a statement and its transactions were stored. Ids and a count only:
 * no amounts or descriptions (audit log, ADR 0013).
 */
public record StatementImported(Long spaceId, Long statementId, Long accountId, int transactionCount) {
}
