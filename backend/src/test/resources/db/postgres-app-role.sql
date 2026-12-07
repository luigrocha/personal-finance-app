-- PostgresIntegrationTest: the backend connects as a regular role that owns the tables (as recommended in ADR 0012),
-- not as the container's superuser, which would skip Row-Level Security altogether. Test-only credentials.
CREATE ROLE finance_app LOGIN PASSWORD 'finance_app' NOSUPERUSER NOBYPASSRLS;
ALTER SCHEMA public OWNER TO finance_app;
