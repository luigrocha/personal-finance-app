#!/usr/bin/env bash
# Restores a backup made by scripts/backup.sh (ADR 0012). REPLACES the current contents of the database.
#
# Usage: scripts/restore.sh <backup file> [--yes]
#
# Decryption:
#   *.dump.age   BACKUP_AGE_IDENTITY = file with the age private key (AGE-SECRET-KEY-...)
#   *.dump.enc   BACKUP_PASSPHRASE_FILE = the passphrase file used for the backup
# Target: DATABASE_URL (local pg_restore) or, when unset, the "db" service of docker compose (see backup.sh).
#
# Stop the backend first (docker compose stop backend) so nothing writes during the restore; it runs in a single
# transaction: on any error the database is left as it was.
set -euo pipefail
umask 077

file=${1:?usage: scripts/restore.sh <backup file> [--yes]}
[[ -r "$file" ]] || { echo "Cannot read $file" >&2; exit 2; }

if [[ -f .env && -z "${DATABASE_URL:-}" ]]; then
  POSTGRES_USER=${POSTGRES_USER:-$(sed -n 's/^POSTGRES_USER=//p' .env | tail -n 1)}
  POSTGRES_DB=${POSTGRES_DB:-$(sed -n 's/^POSTGRES_DB=//p' .env | tail -n 1)}
  APP_DB_USER=${APP_DB_USER:-$(sed -n 's/^APP_DB_USER=//p' .env | tail -n 1)}
fi
db_user=${POSTGRES_USER:-finance}
db_name=${POSTGRES_DB:-finance}

case "$file" in
  *.dump.age)
    [[ -r "${BACKUP_AGE_IDENTITY:-}" ]] || { echo "Set BACKUP_AGE_IDENTITY to the age private key file" >&2; exit 2; }
    decrypt() { age --decrypt --identity "$BACKUP_AGE_IDENTITY" "$file"; } ;;
  *.dump.enc)
    [[ -r "${BACKUP_PASSPHRASE_FILE:-}" ]] || { echo "Set BACKUP_PASSPHRASE_FILE to the passphrase file" >&2; exit 2; }
    decrypt() { openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -pass "file:$BACKUP_PASSPHRASE_FILE" -in "$file"; } ;;
  *) echo "Unknown backup type: $file (expected .dump.age or .dump.enc)" >&2; exit 2 ;;
esac

target=${DATABASE_URL:+"$DATABASE_URL"}
target=${target:-"docker compose service db, database $db_name"}
if [[ "${2:-}" != "--yes" ]]; then
  read -r -p "Replace ALL data in ($target) with $file? Type 'restore' to continue: " answer
  [[ "$answer" == "restore" ]] || { echo "Aborted."; exit 1; }
fi

restore_args=(--clean --if-exists --no-owner --no-privileges --single-transaction --exit-on-error)
# The compose superuser restores the objects as the application role (README "Database role"), so the backend
# still owns them afterwards and Row-Level Security keeps applying.
if [[ -z "${DATABASE_URL:-}" && -n "${APP_DB_USER:-}" ]]; then
  restore_args+=(--role="$APP_DB_USER")
fi
if [[ -n "${DATABASE_URL:-}" ]]; then
  decrypt | pg_restore "${restore_args[@]}" --dbname="$DATABASE_URL"
else
  decrypt | docker compose exec -T db pg_restore "${restore_args[@]}" --username="$db_user" --dbname="$db_name"
fi
echo "Restored $file. Start the backend again (docker compose start backend)."
