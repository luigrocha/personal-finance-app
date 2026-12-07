#!/bin/sh
# Application database role for Row-Level Security (ADR 0012, security review #8).
#
# The postgres image makes POSTGRES_USER a superuser, and superusers skip RLS. This script creates (or updates) a
# regular role, APP_DB_USER (default finance_app), with the password APP_DB_PASSWORD, and makes it the owner of the
# database, of the public schema and of everything already in it. The backend then connects as that role.
#
# - Fresh volume: docker-compose.yml mounts it in /docker-entrypoint-initdb.d, so it runs once on the first start.
#   With APP_DB_USER set in .env, docker compose requires APP_DB_PASSWORD (generate: openssl rand -base64 32).
# - Existing volume (created before this script existed): run it once by hand, see README "Database role".
#   It is idempotent: running it again only resets the password and hands over objects not yet owned by the role.
#
# No `exit` at top level: the postgres entrypoint *sources* scripts that are not executable.

app_role_main() {
  app_user="${APP_DB_USER:-finance_app}"
  if [ -z "${APP_DB_PASSWORD:-}" ]; then
    # Only with an .env from before 2026-12-07 (compose requires the password once APP_DB_USER is set): the backend
    # connects as the superuser, as it always did.
    echo "10-app-role.sh: WARNING: APP_DB_USER/APP_DB_PASSWORD not set; no application role created. The backend" >&2
    echo "  connects as ${POSTGRES_USER:-postgres} (superuser) and Row-Level Security is inert. See README \"Database role\"." >&2
    return 0
  fi
  if [ "$app_user" = "${POSTGRES_USER:-postgres}" ]; then
    echo "10-app-role.sh: APP_DB_USER must differ from POSTGRES_USER (the superuser)." >&2
    return 1
  fi
  psql -v ON_ERROR_STOP=1 --no-psqlrc --username "${POSTGRES_USER:-postgres}" --dbname "${POSTGRES_DB:-postgres}" \
    -v app_user="$app_user" -v app_password="$APP_DB_PASSWORD" -v db="${POSTGRES_DB:-postgres}" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN NOSUPERUSER NOBYPASSRLS NOCREATEDB NOCREATEROLE', :'app_user')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'app_user') \gexec
SELECT format('ALTER ROLE %I WITH LOGIN NOSUPERUSER NOBYPASSRLS PASSWORD %L', :'app_user', :'app_password') \gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', :'db', :'app_user') \gexec
SELECT format('ALTER SCHEMA public OWNER TO %I', :'app_user') \gexec
-- An existing volume: tables, views and sequences created by Flyway as the superuser change hands (identity
-- sequences follow their table). REASSIGN OWNED cannot be used: the superuser also owns the system catalogs.
SELECT format('ALTER %s %s OWNER TO %I',
              CASE c.relkind WHEN 'v' THEN 'VIEW' WHEN 'm' THEN 'MATERIALIZED VIEW' WHEN 'S' THEN 'SEQUENCE'
                             ELSE 'TABLE' END,
              c.oid::regclass, :'app_user')
  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE n.nspname = 'public' AND c.relkind IN ('r', 'p', 'v', 'm', 'S')
   AND pg_get_userbyid(c.relowner) <> :'app_user'
   AND NOT (c.relkind = 'S' AND EXISTS (SELECT 1 FROM pg_depend d
                                         WHERE d.classid = 'pg_class'::regclass AND d.objid = c.oid
                                           AND d.deptype IN ('a', 'i'))) \gexec
SELECT format('ALTER ROUTINE %s OWNER TO %I', p.oid::regprocedure, :'app_user')
  FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
 WHERE n.nspname = 'public' AND pg_get_userbyid(p.proowner) <> :'app_user' \gexec
SQL
  echo "10-app-role.sh: role ${app_user} owns database ${POSTGRES_DB:-postgres}; Row-Level Security applies to it."
}

app_role_main
