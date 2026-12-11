#!/usr/bin/env bash
# A backup of Birl's database (docs/PLAN.md section 9: a dump copied off the server).
# Run every 6 hours by birl-backup.timer (nightly until 11 Dec 2026; the bucket's prefix is still
# called nightly/). Reads BACKUP_TARGET from .env beside this script:
#   s3://bucket/prefix   copied to S3 (the bucket keeps them for its lifecycle's days)
#   /a/directory         copied there (for trying it, and for CI)
# Every dump is checked before it's kept: one pg_restore can't read is not a backup.
set -euo pipefail
cd "$(dirname "$0")"
set -a
# shellcheck disable=SC1091
. ./.env
set +a
: "${BACKUP_TARGET:?Set BACKUP_TARGET in .env: an s3:// address or a directory}"

compose() {
  docker compose -f compose.prod.yaml --env-file .env "$@"
}

name="birl-$(date -u +%Y-%m-%dT%H%M%SZ).dump"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

compose exec -T db pg_dump -U pipe_practice -d pipe_practice --format=custom > "$work/$name"
compose exec -T db pg_restore --list < "$work/$name" > /dev/null

case "$BACKUP_TARGET" in
  s3://*)
    aws s3 cp "$work/$name" "${BACKUP_TARGET%/}/$name" --only-show-errors
    ;;
  *)
    mkdir -p "$BACKUP_TARGET"
    cp "$work/$name" "$BACKUP_TARGET/$name"
    ;;
esac
echo "Backed up $name ($(wc -c < "$work/$name") bytes) to $BACKUP_TARGET"
