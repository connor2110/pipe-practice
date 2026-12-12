#!/usr/bin/env bash
# The load test, start to finish (deploy/loadtest/README.md; builder note 64): how many pipers
# practising at once the 2 GB server holds. From the repository's root, on a machine with Docker:
#
#   deploy/loadtest/run.sh
#
# It builds the images from this checkout, starts compose.prod.yaml with its memory limits plus the
# load test's overlay (HTTPS from Caddy for "localhost", as CI's production-stack job), seeds made-up
# pipers (seed.sql), warms up, then steps the pipers up (10, 25, 50, 100, 200 by default). Each step
# records response times, errors, the API's memory and CPU, and the database's connections, and the
# run stops at the first step whose p95 passes 1 second or which has any error. The table is printed
# and kept in deploy/loadtest/results/<time>/results.md. The stack is removed at the end (KEEP=1
# keeps it).
#
# Settings, all optional:
#   STEPS="10 25 50 100 200"  STEP_DURATION=5m  WARMUP=1m  P95_LIMIT_MS=1000
#   TICK_MIN=10 TICK_MAX=30   seconds between ticks (a real piper: 60 to 120)
#   BIRL_IMAGES / BIRL_VERSION  test published images instead of building, e.g.
#                               BIRL_IMAGES=ghcr.io/connor2110/pipe-practice BIRL_VERSION=latest
#   BIRL_LOADTEST_CPUS=0,1      the CPUs the stack shares, standing for the server's
#   KEEP=1                      leave the stack running afterwards
set -euo pipefail
# Git Bash on Windows: leave arguments that look like paths alone.
export MSYS_NO_PATHCONV=1

cd "$(dirname "$0")/../.."

STEPS=${STEPS:-"10 25 50 100 200"}
STEP_DURATION=${STEP_DURATION:-5m}
WARMUP=${WARMUP:-1m}
P95_LIMIT_MS=${P95_LIMIT_MS:-1000}
TICK_MIN=${TICK_MIN:-10}
TICK_MAX=${TICK_MAX:-30}
KEEP=${KEEP:-0}
PIPERS=0
for n in $STEPS; do
  if [ "$n" -gt "$PIPERS" ]; then PIPERS=$n; fi
done
WARM_PIPERS=$(( PIPERS < 10 ? PIPERS : 10 ))

say() { printf '\n== %s\n' "$*"; }
die() { printf 'run.sh: %s\n' "$*" >&2; exit 1; }

# --- What it needs: Docker, and Compose new enough for the overlay's !override.
command -v docker > /dev/null || die "needs Docker"
compose_version=$(docker compose version --short 2>/dev/null | sed 's/^v//') || die "needs Docker Compose v2"
need=2.24.4
[ "$(printf '%s\n%s\n' "$need" "$compose_version" | sort -V | head -n 1)" = "$need" ] \
  || die "needs Docker Compose $need or newer (found $compose_version)"

out=deploy/loadtest/results/$(date -u +%Y%m%d-%H%M%S)
mkdir -p "$out"

# --- The server's CPUs: the stack shares two, and k6 gets the rest where there are more.
ncpu=$(docker info --format '{{.NCPU}}')
if [ -z "${BIRL_LOADTEST_CPUS:-}" ]; then
  if [ "$ncpu" -ge 3 ]; then
    BIRL_LOADTEST_CPUS=0,1
    BIRL_LOADTEST_K6_CPUS="2-$((ncpu - 1))"
  else
    echo "Only $ncpu CPUs for Docker: the stack and k6 share them, so the figures are pessimistic."
    BIRL_LOADTEST_CPUS="0-$((ncpu - 1))"
  fi
fi
BIRL_LOADTEST_K6_CPUS=${BIRL_LOADTEST_K6_CPUS:-$BIRL_LOADTEST_CPUS}

# --- The images: this checkout's, unless published ones are asked for.
if [ -z "${BIRL_IMAGES:-}" ]; then
  say "Building the API and web images from this checkout"
  docker build -t birl-loadtest/api:local .
  docker build -t birl-loadtest/web:local web
  BIRL_IMAGES=birl-loadtest
  BIRL_VERSION=local
else
  BIRL_VERSION=${BIRL_VERSION:-latest}
  docker pull --quiet "$BIRL_IMAGES/api:$BIRL_VERSION"
  docker pull --quiet "$BIRL_IMAGES/web:$BIRL_VERSION"
fi

# The stack's settings: made up and thrown away with it. Only these, not deploy/.env.
cat > "$out/stack.env" <<ENV
DB_PASSWORD=loadtest-only-throwaway
SITE_ADDRESS=localhost
BIRL_IMAGES=$BIRL_IMAGES
BIRL_VERSION=$BIRL_VERSION
BIRL_LOADTEST_CPUS=$BIRL_LOADTEST_CPUS
BIRL_LOADTEST_K6_CPUS=$BIRL_LOADTEST_K6_CPUS
ENV

compose() {
  docker compose -p birl-loadtest --project-directory deploy --env-file "$out/stack.env" \
    -f deploy/compose.prod.yaml -f deploy/loadtest/compose.loadtest.yaml "$@"
}

finish() {
  compose logs --no-color api > "$out/api.log" 2>&1 || true
  if [ "$KEEP" = 1 ]; then
    echo "The stack is still running (KEEP=1). Remove it with: docker compose -p birl-loadtest down -v"
  else
    compose --profile k6 down -v --remove-orphans > /dev/null 2>&1 || true
  fi
}

say "Starting the production stack with the load test's overlay"
compose --profile k6 down -v --remove-orphans > /dev/null 2>&1 || true
compose build api
trap finish EXIT
compose up -d --wait db api web caddy
compose pull --quiet k6 2>/dev/null || true

api_id=$(compose ps -q api)
db_id=$(compose ps -q db)
# -i only to feed it the seed: the sampler's queries mustn't read this script's input.
seed() { docker exec -i "$db_id" psql -v ON_ERROR_STOP=1 -U pipe_practice -d pipe_practice -qtA "$@"; }
psql() { docker exec "$db_id" psql -v ON_ERROR_STOP=1 -U pipe_practice -d pipe_practice -qtA "$@"; }

say "Seeding $PIPERS made-up pipers"
{ cat deploy/loadtest/seed.sql; echo "SELECT pg_temp.seed_load_test_pipers($PIPERS);"; } | seed
psql -c "VACUUM ANALYZE" > /dev/null

# --- One sample of the stack: the API's and database's memory (MiB) and CPU (%), the database's
# connections (busy, open), and the API's own pool (busy, waiting) from its Actuator on 127.0.0.1:8081.
mib() {
  awk -v v="$1" 'BEGIN { gsub(/ /, "", v); n = v + 0; if (v ~ /GiB$/) n *= 1024; else if (v ~ /KiB$/) n /= 1024;
    else if (v !~ /MiB$/) n /= 1048576; printf "%.0f", n }'
}
pool() {
  curl -s --max-time 2 "http://127.0.0.1:8081/actuator/metrics/hikaricp.connections.$1" 2>/dev/null \
    | sed -n 's/.*"statistic":"VALUE","value":\([0-9.]*\).*/\1/p' | head -n 1
}
sample() {
  local stats api db conns busy waiting
  stats=$(docker stats --no-stream --format '{{.Name}};{{.MemUsage}};{{.CPUPerc}}' "$api_id" "$db_id")
  api=$(grep -e '-api-' <<< "$stats" | cut -d ';' -f 2-)
  db=$(grep -e '-db-' <<< "$stats" | cut -d ';' -f 2-)
  conns=$(psql -c "SELECT count(*) FILTER (WHERE state <> 'idle') || ' ' || count(*) FROM pg_stat_activity
    WHERE datname = 'pipe_practice' AND backend_type = 'client backend' AND pid <> pg_backend_pid()" 2>/dev/null || echo "- -")
  busy=$(pool active); waiting=$(pool pending)
  echo "$(mib "${api%%/*}") ${api##*;} $(mib "${db%%/*}") ${db##*;} $conns ${busy:--} ${waiting:--}" | tr -d '%'
}

# --- One step: N pipers for a while, sampled every few seconds. Writes k6-N.log and samples-N.txt.
step() {
  local n=$1 duration=$2 log="$out/k6-$1.log" samples="$out/samples-$1.txt"
  : > "$samples"
  compose run --rm -T -e VUS="$n" -e DURATION="$duration" -e PIPERS="$PIPERS" \
    -e TICK_MIN="$TICK_MIN" -e TICK_MAX="$TICK_MAX" k6 run -q /loadtest/pipers.js > "$log" 2>&1 &
  local k6=$!
  while kill -0 "$k6" 2> /dev/null; do
    sample >> "$samples" || true
    sleep 2
  done
  wait "$k6" || true
}

result() { grep '^RESULT ' "$1" | tail -n 1 || true; }
field() { tr ' ' '\n' <<< "$1" | sed -n "s/^$2=//p"; }

say "Warming up: $WARM_PIPERS pipers for $WARMUP (not recorded)"
step "$WARM_PIPERS" "$WARMUP"
warm=$(result "$out/k6-$WARM_PIPERS.log")
[ -n "$warm" ] || { tail -n 30 "$out/k6-$WARM_PIPERS.log"; die "the warm-up gave no result: see $out/k6-$WARM_PIPERS.log"; }
[ "$(field "$warm" error_pct)" = "0.00" ] \
  || { tail -n 30 "$out/k6-$WARM_PIPERS.log"; die "the warm-up had errors ($warm): see $out/k6-$WARM_PIPERS.log and $out/api.log"; }
mv "$out/k6-$WARM_PIPERS.log" "$out/warmup.log"; mv "$out/samples-$WARM_PIPERS.txt" "$out/warmup-samples.txt"

table="$out/results.md"
{
  echo "Load test, $(date -u '+%Y-%m-%d %H:%M') UTC: $(git rev-parse --short=12 HEAD 2>/dev/null || echo 'unknown commit'), images $BIRL_IMAGES:$BIRL_VERSION."
  echo "Stack on CPUs $BIRL_LOADTEST_CPUS of $ncpu, memory limits as compose.prod.yaml; $STEP_DURATION a step;" \
    "a tick every $TICK_MIN-$TICK_MAX s; $PIPERS pipers seeded."
  echo
  echo "| Pipers | Req/s | Req/min per piper | p50 ms | p95 ms | p99 ms | Recommend p95 ms | Errors | 429s | 5xx | API memory peak MiB (of 768) | API CPU avg / peak % | DB memory peak MiB (of 512) | DB connections busy / open, peak | API pool busy / waiting, peak |"
  echo "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |"
} > "$table"

stopped=""
for n in $STEPS; do
  say "$n pipers for $STEP_DURATION"
  step "$n" "$STEP_DURATION"
  r=$(result "$out/k6-$n.log")
  if [ -z "$r" ]; then
    echo "| $n | no result: see k6-$n.log | | | | | | | | | | | | | |" >> "$table"
    stopped="$n pipers: k6 gave no result"
    break
  fi
  stats=$(awk '
    function max(a, b) { return (b != "-" && b + 0 > a) ? b + 0 : a }
    { am = max(am, $1); ac += $2; ap = max(ap, $2); dm = max(dm, $3); cb = max(cb, $5); co = max(co, $6);
      pb = max(pb, $7); pw = max(pw, $8); k++ }
    END { if (k == 0) { print "- | - | - | - | -"; exit }
      printf "%d | %.0f / %.0f | %d | %d / %d | %d / %d", am, ac / k, ap, dm, cb, co, pb, pw }' "$out/samples-$n.txt")
  echo "| $n | $(field "$r" rps) | $(field "$r" per_piper_per_minute) | $(field "$r" p50) | $(field "$r" p95) | $(field "$r" p99) | $(field "$r" recommend_p95) | $(field "$r" error_pct)% | $(field "$r" s429) | $(field "$r" s5xx) | $stats |" >> "$table"
  grep -v '^RESULT ' "$out/k6-$n.log" | tail -n 3
  if [ "$(field "$r" p95)" -gt "$P95_LIMIT_MS" ]; then
    stopped="$n pipers: p95 $(field "$r" p95) ms is over ${P95_LIMIT_MS} ms"
    break
  fi
  if [ "$(field "$r" error_pct)" != "0.00" ]; then
    stopped="$n pipers: errors ($(field "$r" error_pct)%; 429: $(field "$r" s429), 5xx: $(field "$r" s5xx), other 4xx: $(field "$r" s4xx))"
    break
  fi
done

{
  echo
  if [ -n "$stopped" ]; then echo "Stopped at $stopped."; else echo "Every step passed (p95 under ${P95_LIMIT_MS} ms, no errors)."; fi
  if grep -q 's429=[1-9]' "$out"/k6-*.log; then
    echo "The rate limit (120 a minute a piper) refused some requests from pipers behaving normally: a finding."
  fi
} >> "$table"

say "Results ($table)"
cat "$table"
