#!/usr/bin/env bash
# Proves a backup restores (docs/PLAN.md section 9: "a restore actually tested: not optional").
# Restores the newest dump in BACKUP_TARGET (or the file given) into a throwaway PostgreSQL, never
# the live one, and checks the schema and the data came back. Run weekly by
# birl-restore-test.timer; it fails loudly (a non-zero exit, in the journal) if anything is off.
#   ./restore-test.sh                   the newest backup
#   ./restore-test.sh birl-....dump     that file
set -euo pipefail
cd "$(dirname "$0")"
set -a
# shellcheck disable=SC1091
. ./.env
set +a

work=$(mktemp -d)
container="birl-restore-test-$$"
cleanup() {
  docker rm -f "$container" > /dev/null 2>&1 || true
  rm -rf "$work"
}
trap cleanup EXIT

if [ $# -ge 1 ]; then
  dump="$1"
else
  : "${BACKUP_TARGET:?Set BACKUP_TARGET in .env, or name a dump}"
  case "$BACKUP_TARGET" in
    s3://*)
      newest=$(aws s3 ls "${BACKUP_TARGET%/}/" | awk '{print $4}' | grep '^birl-.*\.dump$' | sort | tail -n 1)
      [ -n "$newest" ] || { echo "No backups in $BACKUP_TARGET" >&2; exit 1; }
      aws s3 cp "${BACKUP_TARGET%/}/$newest" "$work/$newest" --only-show-errors
      dump="$work/$newest"
      ;;
    *)
      newest=$(ls "$BACKUP_TARGET" | grep '^birl-.*\.dump$' | sort | tail -n 1 || true)
      [ -n "$newest" ] || { echo "No backups in $BACKUP_TARGET" >&2; exit 1; }
      dump="$BACKUP_TARGET/$newest"
      ;;
  esac
fi

docker run -d --name "$container" -e POSTGRES_PASSWORD=restore-test-only -e POSTGRES_DB=restored postgres:18 > /dev/null
for _ in $(seq 60); do
  docker exec "$container" pg_isready -h 127.0.0.1 -U postgres -d restored > /dev/null 2>&1 && break
  sleep 1
done
# Over TCP: while the image first sets up, its server listens on the socket alone, then restarts.
docker exec "$container" pg_isready -h 127.0.0.1 -U postgres -d restored > /dev/null

# --no-owner and --no-acl: the throwaway database has only its own superuser. Any error fails the test.
docker exec -i "$container" pg_restore -U postgres -d restored --no-owner --no-acl --exit-on-error < "$dump"

query() {
  docker exec "$container" psql -U postgres -d restored -tAc "$1"
}
migrations=$(query "SELECT count(*) FROM flyway_schema_history WHERE success")
failed=$(query "SELECT count(*) FROM flyway_schema_history WHERE NOT success")
tunes=$(query "SELECT count(*) FROM tune")
sessions=$(query "SELECT count(*) FROM practice_session")
if [ "$migrations" -lt 1 ] || [ "$failed" -ne 0 ]; then
  echo "Restore test FAILED: $(basename "$dump"): $migrations migrations, $failed failed" >&2
  exit 1
fi
echo "Restore test passed: $(basename "$dump"): $migrations migrations, $tunes tunes, $sessions sessions"
