#!/usr/bin/env bash
# Pulls the latest code for both repos and rolls out the production stack.
#
# Layout this script assumes on the server (siblings, matching local dev layout):
#   ~/finance-flow/finance-flow-backend/          <- this repo
#   ~/finance-flow/finance-flow-frontend/         <- frontend repo
#   ~/finance-flow/finance-flow-backend/deploy/production/.env   <- from .env.prod.example
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "$SCRIPT_DIR/../.." && pwd)"
FRONTEND_DIR="$(cd "$BACKEND_DIR/../finance-flow-frontend" && pwd)"

# Backend and frontend CI both trigger this script independently — serialize them
# so two near-simultaneous pushes don't run `docker compose build`/`up` at once.
exec 200>"$SCRIPT_DIR/.deploy.lock"
if ! flock -w 600 200; then
  echo "Timed out waiting for another deploy to finish." >&2
  exit 1
fi

if [[ ! -f "$SCRIPT_DIR/.env" ]]; then
  echo "Missing $SCRIPT_DIR/.env — copy .env.prod.example and fill in real values first." >&2
  exit 1
fi

echo "==> Pulling backend ($BACKEND_DIR)"
git -C "$BACKEND_DIR" pull --ff-only

echo "==> Pulling frontend ($FRONTEND_DIR)"
git -C "$FRONTEND_DIR" pull --ff-only

cd "$SCRIPT_DIR"

echo "==> Building images"
docker compose -f docker-compose.prod.yml --env-file .env build backend frontend

echo "==> Rolling out (backend must pass its healthcheck before frontend starts)"
docker compose -f docker-compose.prod.yml --env-file .env up -d --remove-orphans --wait --wait-timeout 180

echo "==> Pruning dangling images"
docker image prune -f >/dev/null

echo "==> Done. Recent backend logs:"
docker compose -f docker-compose.prod.yml logs --tail=30 backend
