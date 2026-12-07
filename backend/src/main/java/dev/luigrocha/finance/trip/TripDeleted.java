package dev.luigrocha.finance.trip;

/** Published inside the transaction after a trip (and its expenses) was deleted. Ids only (audit log, ADR 0013). */
public record TripDeleted(Long spaceId, Long tripId) {
}
