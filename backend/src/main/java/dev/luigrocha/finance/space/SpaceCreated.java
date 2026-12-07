package dev.luigrocha.finance.space;

/**
 * Published (synchronously, in the creating transaction) when a space is created, so modules can seed their
 * defaults into it — e.g. the category module copies the default categorization rules.
 */
public record SpaceCreated(Long spaceId) {
}
