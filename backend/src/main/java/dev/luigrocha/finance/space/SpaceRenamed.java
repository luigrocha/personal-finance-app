package dev.luigrocha.finance.space;

/** Published inside the transaction after a space got a new name. */
public record SpaceRenamed(Long spaceId, String name) {
}
