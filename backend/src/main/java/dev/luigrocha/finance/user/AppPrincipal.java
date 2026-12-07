package dev.luigrocha.finance.user;

import java.io.Serializable;

/**
 * The authenticated principal of this app, whatever the login method: it carries the app user id so
 * {@link CurrentUser} never has to look it up. Serializable because it lives in the JDBC session.
 */
public interface AppPrincipal extends Serializable {

    Long userId();
}
