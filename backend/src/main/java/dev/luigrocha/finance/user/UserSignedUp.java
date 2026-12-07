package dev.luigrocha.finance.user;

/** Published when a new user is created (first login). Other modules react to it, e.g. to create a personal space. */
public record UserSignedUp(Long userId) {
}
