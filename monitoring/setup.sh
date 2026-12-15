#!/usr/bin/env bash
# One-time setup for monitoring: creates .env with a random Grafana admin password. Safe to run again.
set -euo pipefail
cd "$(dirname "$0")"

if [[ ! -f .env ]]; then
  cp .env.example .env
  sed -i "s/^GRAFANA_ADMIN_PASSWORD=.*/GRAFANA_ADMIN_PASSWORD=$(openssl rand -hex 16)/" .env
  echo "Created monitoring/.env with a random Grafana admin password (user: admin)"
fi
echo "Done. Next: docker compose up -d, then open http://localhost:3001"
