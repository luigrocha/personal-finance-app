-- Row-Level Security as defense in depth (ADR 0012). PostgreSQL only: H2 (dev/tests) has no RLS, so this file
-- lives in db/vendor/postgresql (spring.flyway.locations adds classpath:db/vendor/{vendor}).
--
-- What it does: inside a request for /api/v1/spaces/{spaceId}/..., the backend sets the session setting
-- app.space_id to the (membership-checked) space on every connection checkout (SpaceScopedDataSource). The policies
-- below then only show/accept rows of that space, so a repository query that forgot its space filter returns
-- nothing from other spaces instead of leaking them.
--
-- What it deliberately does NOT do: when app.space_id is unset or empty (login, provisioning, creating/listing
-- spaces, the demo seeder, Flyway itself, scheduled jobs) every row stays visible, exactly as before. RLS only
-- narrows space-scoped requests; it is a safety net, not an isolation boundary (that would need a separate
-- database role and policies that deny by default).
--
-- FORCE ROW LEVEL SECURITY: the backend connects as the owner of the tables, and owners skip RLS unless forced.
-- Superusers and roles with BYPASSRLS always skip it: the backend logs a warning at startup in that case
-- (e.g. the default POSTGRES_USER of the postgres Docker image is a superuser).
--
-- Foreign keys and ON DELETE CASCADE are not affected (referential integrity checks bypass RLS).

CREATE OR REPLACE FUNCTION app_current_space_id() RETURNS BIGINT
    LANGUAGE sql STABLE PARALLEL SAFE
AS $$ SELECT NULLIF(current_setting('app.space_id', true), '')::BIGINT $$;

COMMENT ON FUNCTION app_current_space_id() IS
    'Space of the current API request (app.space_id), NULL outside a space-scoped request. See ADR 0012.';

-- Tables with their own space_id.
ALTER TABLE account ENABLE ROW LEVEL SECURITY;
ALTER TABLE account FORCE ROW LEVEL SECURITY;
CREATE POLICY account_space ON account
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE budget ENABLE ROW LEVEL SECURITY;
ALTER TABLE budget FORCE ROW LEVEL SECURITY;
CREATE POLICY budget_space ON budget
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE scheduled_payment ENABLE ROW LEVEL SECURITY;
ALTER TABLE scheduled_payment FORCE ROW LEVEL SECURITY;
CREATE POLICY scheduled_payment_space ON scheduled_payment
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE asset ENABLE ROW LEVEL SECURITY;
ALTER TABLE asset FORCE ROW LEVEL SECURITY;
CREATE POLICY asset_space ON asset
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE payment_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_record FORCE ROW LEVEL SECURITY;
CREATE POLICY payment_record_space ON payment_record
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE savings_goal ENABLE ROW LEVEL SECURITY;
ALTER TABLE savings_goal FORCE ROW LEVEL SECURITY;
CREATE POLICY savings_goal_space ON savings_goal
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE recurring_decision ENABLE ROW LEVEL SECURITY;
ALTER TABLE recurring_decision FORCE ROW LEVEL SECURITY;
CREATE POLICY recurring_decision_space ON recurring_decision
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE trip ENABLE ROW LEVEL SECURITY;
ALTER TABLE trip FORCE ROW LEVEL SECURITY;
CREATE POLICY trip_space ON trip
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE category_rule ENABLE ROW LEVEL SECURITY;
ALTER TABLE category_rule FORCE ROW LEVEL SECURITY;
CREATE POLICY category_rule_space ON category_rule
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

-- Tables that hang from a space-scoped parent: the parent decides.
ALTER TABLE statement ENABLE ROW LEVEL SECURITY;
ALTER TABLE statement FORCE ROW LEVEL SECURITY;
CREATE POLICY statement_space ON statement
    USING (app_current_space_id() IS NULL
           OR EXISTS (SELECT 1 FROM account p WHERE p.id = statement.account_id AND p.space_id = app_current_space_id()));

ALTER TABLE financial_transaction ENABLE ROW LEVEL SECURITY;
ALTER TABLE financial_transaction FORCE ROW LEVEL SECURITY;
CREATE POLICY financial_transaction_space ON financial_transaction
    USING (app_current_space_id() IS NULL
           OR EXISTS (SELECT 1 FROM account p WHERE p.id = financial_transaction.account_id AND p.space_id = app_current_space_id()));

ALTER TABLE trip_budget_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE trip_budget_line FORCE ROW LEVEL SECURITY;
CREATE POLICY trip_budget_line_space ON trip_budget_line
    USING (app_current_space_id() IS NULL
           OR EXISTS (SELECT 1 FROM trip p WHERE p.id = trip_budget_line.trip_id AND p.space_id = app_current_space_id()));

ALTER TABLE trip_expense ENABLE ROW LEVEL SECURITY;
ALTER TABLE trip_expense FORCE ROW LEVEL SECURITY;
CREATE POLICY trip_expense_space ON trip_expense
    USING (app_current_space_id() IS NULL
           OR EXISTS (SELECT 1 FROM trip p WHERE p.id = trip_expense.trip_id AND p.space_id = app_current_space_id()));
