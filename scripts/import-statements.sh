#!/usr/bin/env bash
# Bulk-imports statement PDFs into a running local instance.
# Usage: scripts/import-statements.sh <INSTITUTION> <ACCOUNT_ID> <folder-with-pdfs>
#   INSTITUTION: SANTANDER | NUBANK | DINERS_EC
# Keep real statements OUTSIDE the repository (or in real-data/, which is git-ignored).
set -euo pipefail
inst=${1:?institution}; acc=${2:?account id}; dir=${3:?folder}
api=${API:-http://localhost:8080/api/v1}
# Data routes live under /spaces/{id} (v1.7): default to the caller's personal space, or set SPACE_ID.
space=${SPACE_ID:-$(curl -s "$api/spaces" | python3 -c "import json,sys;print(next(s['id'] for s in json.load(sys.stdin) if s['personal']))")}
shopt -s nullglob nocaseglob
for f in "$dir"/*.pdf; do
  code=$(curl -s -o /tmp/pfa-import.json -w "%{http_code}" \
    -F "file=@${f}" -F "institution=${inst}" -F "accountId=${acc}" "$api/spaces/${space}/statements/import")
  case "$code" in
    201) python3 -c "import json;d=json.load(open('/tmp/pfa-import.json'));print(f\"OK   {d['dueDate']}  total {d['total']} {d['currency']}  {d['transactionCount']} tx  reconciled={d['reconciled']}  {'; '.join(d['warnings'])}\")" ;;
    409) echo "SKIP $(basename "$f") (already imported)" ;;
    *)   echo "FAIL $(basename "$f") HTTP $code: $(head -c 300 /tmp/pfa-import.json)" ;;
  esac
done
rm -f /tmp/pfa-import.json
