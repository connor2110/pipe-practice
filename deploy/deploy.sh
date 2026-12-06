#!/usr/bin/env bash
# Brings the server up to the newest images CI published (run every 5 minutes by birl-deploy.timer).
# Pulls, then recreates only what changed: with nothing new it does nothing. The database's data
# lives in its volume, so a new image never touches it; the API's Flyway migrations run as it starts.
set -euo pipefail
cd "$(dirname "$0")"
compose() {
  docker compose -f compose.prod.yaml --env-file .env "$@"
}
compose pull --quiet
compose up -d --remove-orphans --wait
docker image prune -f > /dev/null
