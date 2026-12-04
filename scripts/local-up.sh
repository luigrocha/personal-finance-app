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

if [ ! -f .env ]; then
  cp .env.example .env
  pw=$(LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 24)
  sed -i.bak "s/^POSTGRES_PASSWORD=.*/POSTGRES_PASSWORD=${pw}/" .env && rm -f .env.bak
  echo "Created .env with a random database password."
fi

docker compose -f docker-compose.yml -f docker-compose.local.yml up -d --build

printf "Waiting for the API"
for _ in $(seq 1 90); do
  if curl -fsS "http://localhost:${BACKEND_PORT}/actuator/health" >/dev/null 2>&1; then echo " ready."; break; fi
  printf "."; sleep 2
done

echo "App:     http://localhost:${FRONTEND_PORT}"
echo "Swagger: http://localhost:${BACKEND_PORT}/swagger-ui.html"
echo "Stop:    docker compose -f docker-compose.yml -f docker-compose.local.yml down   (data is kept)"
