#!/usr/bin/env bash
# Encrypted PostgreSQL backup (ADR 0012). Never writes an unencrypted dump to disk.
#
# Usage: scripts/backup.sh
#
# Source database (one of):
#   DATABASE_URL   e.g. postgresql://finance@db.example.com:5432/finance (needs a local pg_dump; the password comes
#                  from ~/.pgpass or PGPASSWORD, never put it in the URL on a shared machine)
#   (unset)        the "db" service of docker compose, run from the repository root (POSTGRES_USER / POSTGRES_DB
#                  from the environment or .env, default "finance")
#
# Encryption (one of):
#   BACKUP_AGE_RECIPIENT     age public key (age1...): preferred, only the holder of the private key can decrypt
#   BACKUP_PASSPHRASE_FILE   file holding a passphrase: openssl AES-256-CBC, PBKDF2 with 600000 iterations
#                            (used when age is not installed or no recipient is set)
#
# Output: BACKUP_DIR (default ./backups, git-ignored)/finance-<UTC timestamp>.dump.age|.dump.enc, mode 600.
# Retention: only the BACKUP_KEEP (default 14) most recent backups are kept.
# The dump is pg_dump's custom format (already compressed); restore with scripts/restore.sh.
set -euo pipefail
umask 077

backup_dir=${BACKUP_DIR:-./backups}
keep=${BACKUP_KEEP:-14}
[[ "$keep" =~ ^[1-9][0-9]*$ ]] || { echo "BACKUP_KEEP must be a positive integer" >&2; exit 2; }

if [[ -f .env && -z "${DATABASE_URL:-}" ]]; then
  # Only the two names we need, without executing the file.
  POSTGRES_USER=${POSTGRES_USER:-$(sed -n 's/^POSTGRES_USER=//p' .env | tail -n 1)}
  POSTGRES_DB=${POSTGRES_DB:-$(sed -n 's/^POSTGRES_DB=//p' .env | tail -n 1)}
fi
db_user=${POSTGRES_USER:-finance}
db_name=${POSTGRES_DB:-finance}

if command -v age >/dev/null 2>&1 && [[ -n "${BACKUP_AGE_RECIPIENT:-}" ]]; then
  ext=age
  encrypt() { age --encrypt --recipient "$BACKUP_AGE_RECIPIENT"; }
elif [[ -n "${BACKUP_PASSPHRASE_FILE:-}" ]]; then
  [[ -r "$BACKUP_PASSPHRASE_FILE" ]] || { echo "Cannot read BACKUP_PASSPHRASE_FILE" >&2; exit 2; }
  ext=enc
  encrypt() { openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass "file:$BACKUP_PASSPHRASE_FILE"; }
else
  echo "No encryption configured: set BACKUP_AGE_RECIPIENT (with age installed) or BACKUP_PASSPHRASE_FILE." >&2
  exit 2
fi

# --enable-row-security: with a non-superuser owner the V11 policies apply to pg_dump too; outside a request
# they show every row, and without the flag pg_dump would refuse to run (ADR 0012).
dump_args=(--format=custom --compress=6 --no-owner --no-privileges --enable-row-security)
dump() {
  if [[ -n "${DATABASE_URL:-}" ]]; then
    pg_dump "${dump_args[@]}" --dbname="$DATABASE_URL"
  else
    docker compose exec -T db pg_dump "${dump_args[@]}" --username="$db_user" --dbname="$db_name"
  fi
}

mkdir -p "$backup_dir"
name="finance-$(date -u +%Y%m%dT%H%M%SZ).dump.$ext"
tmp="$backup_dir/.$name.partial"
trap 'rm -f "$tmp"' EXIT

dump | encrypt > "$tmp"
[[ -s "$tmp" ]] || { echo "Backup is empty" >&2; exit 1; }
chmod 600 "$tmp"
mv "$tmp" "$backup_dir/$name"
trap - EXIT
echo "Backup written: $backup_dir/$name ($(wc -c < "$backup_dir/$name") bytes)"

# Retention: names sort chronologically (UTC timestamp), oldest first.
shopt -s nullglob
backups=("$backup_dir"/finance-*.dump.age "$backup_dir"/finance-*.dump.enc)
if (( ${#backups[@]} > keep )); then
  mapfile -t sorted < <(printf '%s\n' "${backups[@]}" | sort)
  for old in "${sorted[@]:0:${#sorted[@]}-keep}"; do
    rm -f -- "$old"
    echo "Removed old backup: $old"
  done
fi
