package dev.luigrocha.finance.user;

/**
 * Published (in the sign-up transaction) when a login creates a new app user, so other modules can prepare
 * what a new user needs (e.g. a personal space) without the user module knowing about them.
 */
public record UserSignedUp(Long userId) {
}
