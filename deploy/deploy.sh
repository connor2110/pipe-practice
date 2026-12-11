#!/usr/bin/env bash
# Brings the server up to the newest images CI published (run every 5 minutes by birl-deploy.timer).
# Pulls, then recreates only what changed: with nothing new it does nothing. The database's data
# lives in its volume, so a new image never touches it; the API's Flyway migrations run as it starts.
#
# Before an API image with migrations the database hasn't had, a backup is taken and checked first
# (builder note 53, A). If the backup fails, or the migrations can't be read, nothing is deployed and
# the old version keeps running. Every run tells CloudWatch whether it failed (DeployFailed, 1 or 0),
# for the birl-deploy-failed alarm (infra/alerts.tf), which emails Connor. deploy/README.md, "Going
# back", says how to undo a deploy. BIRL_DEPLOY_PULL=0 skips the pull: only for CI's images, which
# are built on its runner and can't be pulled.
set -euo pipefail
cd "$(dirname "$0")"
compose() {
  docker compose -f compose.prod.yaml --env-file .env "$@"
}
report() {
  if command -v aws > /dev/null; then
    aws cloudwatch put-metric-data --region eu-west-2 --namespace Birl \
      --metric-data "MetricName=DeployFailed,Value=$1,Unit=Count" > /dev/null 2>&1 || true
  fi
}
trap 'report 1' ERR
fail() {
  echo "Not deployed: $1" >&2
  report 1
  exit 1
}

# The highest migration in an API image (V26__... is 26), read from its jar. Fails, rather than
# answering, if the jar can't be read; leaves nothing behind either way.
newest_migration_in() {
  local work cid="" found="" status=0
  work=$(mktemp -d)
  if cid=$(docker create "$1") && docker cp "$cid:/app/app.jar" "$work/app.jar" > /dev/null; then
    found=$(python3 - "$work/app.jar" <<'PY'
import re, sys, zipfile
names = zipfile.ZipFile(sys.argv[1]).namelist()
found = [int(m.group(1)) for n in names if (m := re.search(r"db/migration/V(\d+)__", n))]
print(max(found, default=0))
PY
) || status=$?
  else
    status=1
  fi
  if [ -n "$cid" ]; then docker rm "$cid" > /dev/null 2>&1 || true; fi
  rm -rf "$work"
  [ "$status" = 0 ] || return "$status"
  echo "$found"
}

if [ "${BIRL_DEPLOY_PULL:-1}" != 0 ]; then
  compose pull --quiet
fi

image=$(compose config --images | grep '/api:')
running=$(docker inspect --format '{{.Image}}' "$(compose ps -q api 2>/dev/null)" 2>/dev/null || true)
pulled=$(docker image inspect --format '{{.Id}}' "$image")
if [ -n "$running" ] && [ "$running" != "$pulled" ]; then
  in_image=$(newest_migration_in "$image") || fail "couldn't read the migrations in $image"
  in_database=$(compose exec -T db psql -U pipe_practice -d pipe_practice -tAc \
    "SELECT coalesce(max(version::int), 0) FROM flyway_schema_history WHERE success") \
    || fail "couldn't read the database's migrations"
  case "$in_image$in_database" in
    '' | *[!0-9]*) fail "the migrations read weren't numbers ($in_image, $in_database)" ;;
  esac
  if [ "$in_image" -gt "$in_database" ]; then
    echo "New migrations ($in_database to $in_image): a backup first"
    ./backup.sh || fail "the backup before the new migrations failed"
  fi
fi

compose up -d --remove-orphans --wait
docker image prune -f > /dev/null
report 0
