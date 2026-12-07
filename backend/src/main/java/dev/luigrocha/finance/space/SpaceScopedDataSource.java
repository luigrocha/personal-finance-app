package dev.luigrocha.finance.space;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Tells PostgreSQL which space the current request works on, for the Row-Level Security policies of Flyway V11
 * (ADR 0012).
 *
 * <p>On every connection checkout it runs {@code set_config('app.space_id', <space or ''>, false)}: the id of the
 * space verified by {@link SpaceAccessInterceptor} when the calling thread serves a
 * {@code /api/v1/spaces/{spaceId}/...} request, the empty string otherwise. Setting it on <em>every</em> checkout
 * (rather than set-then-reset) means a pooled connection can never carry a previous request's space: the value is
 * always the one of the thread that holds the connection now. Session level because at checkout the connection is
 * still in auto-commit mode, where a transaction-local setting would vanish immediately; transactions start after
 * the checkout and the connection stays with this thread until it is returned to the pool.
 *
 * <p>No-op on databases other than PostgreSQL (H2 in dev and tests has no RLS).
 */
public class SpaceScopedDataSource extends DelegatingDataSource {

    static final String SETTING = "app.space_id";
    private static final String SET = "SELECT set_config('" + SETTING + "', ?, false)";

    private volatile Boolean postgres;

    public SpaceScopedDataSource(DataSource target) {
        super(target);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return scoped(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return scoped(super.getConnection(username, password));
    }

    private Connection scoped(Connection connection) throws SQLException {
        try {
            if (isPostgres(connection)) {
                try (PreparedStatement statement = connection.prepareStatement(SET)) {
                    statement.setString(1, currentSpace());
                    statement.execute();
                }
            }
            return connection;
        } catch (SQLException | RuntimeException ex) {
            connection.close();
            throw ex;
        }
    }

    private boolean isPostgres(Connection connection) throws SQLException {
        Boolean known = postgres;
        if (known == null) {
            known = "PostgreSQL".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName());
            postgres = known;
        }
        return known;
    }

    /** The membership-checked space of the current request, or {@code ""} outside a space-scoped request. */
    static String currentSpace() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return "";
        }
        try {
            Object value = attributes.getAttribute(CurrentSpace.ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
            return value instanceof SpaceMembership membership && membership.spaceId() != null
                    ? membership.spaceId().toString() : "";
        } catch (IllegalStateException requestNoLongerActive) {
            return "";
        }
    }
}
