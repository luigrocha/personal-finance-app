#!/usr/bin/env bash
# Starts the full stack on your own machine for personal use (macOS/Linux).
# Data stays in a local Docker volume; ports are bound to 127.0.0.1.
set -euo pipefail
cd "$(dirname "$0")/.."

# Ports (override with env vars, e.g. FRONTEND_PORT=47801 scripts/local-up.sh)
export BACKEND_PORT="${BACKEND_PORT:-8080}" FRONTEND_PORT="${FRONTEND_PORT:-8081}" POSTGRES_PORT="${POSTGRES_PORT:-5432}"

if ! command -v docker >/dev/null 2>&1 || ! docker info >/dev/null 2>&1; then
  echo "Docker is not running. Install/start Docker Desktop (https://www.docker.com/products/docker-desktop/) and retry." >&2
  exit 1
fi

random_password() { LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 32; }

if [ ! -f .env ]; then
  cp .env.example .env
  sed -i.bak -e "s/^POSTGRES_PASSWORD=.*/POSTGRES_PASSWORD=$(random_password)/" \
             -e "s/^APP_DB_PASSWORD=.*/APP_DB_PASSWORD=$(random_password)/" .env && rm -f .env.bak
  echo "Created .env with random database passwords (superuser and application role)."
elif ! grep -q '^APP_DB_USER=' .env; then
  # An .env from before the application role (security review #8): keeps working as the superuser.
  echo "Note: .env has no APP_DB_USER, so the backend connects as the database superuser and Row-Level Security"
  echo "      is inert. To switch this data volume to the application role, see README \"Database role\"."
fi

docker compose -f docker-compose.yml -f docker-compose.local.yml up -d --build

printf "Waiting for the API"
for _ in $(seq 1 90); do
  if curl -fsS "http://localhost:${BACKEND_PORT}/actuator/health" >/dev/null 2>&1; then echo " ready."; break; fi
  printf "."; sleep 2
done

echo "App:     http://localhost:${FRONTEND_PORT}"
echo "API:     http://localhost:${BACKEND_PORT}/api/v1 (Swagger UI only with SWAGGER_ENABLED=true in .env)"
echo "Stop:    docker compose -f docker-compose.yml -f docker-compose.local.yml down   (data is kept)"
