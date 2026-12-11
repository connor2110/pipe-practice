#!/usr/bin/env bash
# The server's memory, disk and CPU, and three of the app's own figures (below), sent to CloudWatch
# every minute by birl-metrics.timer, where infra/alerts.tf emails Connor at about 80% (docs/PLAN.md:
# alarms from day one). Lightsail's own figures don't reach CloudWatch, and have no memory or disk
# at all. The app's figures have no alarms yet (builder note 51, C).
set -euo pipefail

memory=$(awk '/^MemTotal:/ {total = $2} /^MemAvailable:/ {free = $2} END {printf "%.1f", (total - free) * 100 / total}' /proc/meminfo)
disk=$(df --output=pcent / | tail -n 1 | tr -dc '0-9')
# CPU busy over five seconds, from the kernel's counters.
read -r _ u1 n1 s1 i1 w1 q1 sq1 st1 _ < /proc/stat
sleep 5
read -r _ u2 n2 s2 i2 w2 q2 sq2 st2 _ < /proc/stat
busy=$(( (u2 + n2 + s2 + q2 + sq2 + st2) - (u1 + n1 + s1 + q1 + sq1 + st1) ))
idle=$(( (i2 + w2) - (i1 + w1) ))
# The whole sum in brackets: Ubuntu's awk (mawk) reads a bare ">" there as a redirect.
cpu=$(awk -v b="$busy" -v i="$idle" 'BEGIN {printf "%.1f", ((b + i) > 0 ? b * 100 / (b + i) : 0)}')

# The app's own timings (builder note 51, C), from the API's Actuator on 127.0.0.1:8081, which only
# this server can reach. One figure of a metric, or 0 when the API doesn't answer or nothing has
# happened yet. MAX is the slowest over Micrometer's last two minutes or so.
app=http://127.0.0.1:8081/actuator/metrics
figure() {
  curl --silent --fail --max-time 3 "$app/$1${2:+?$2}" \
    | grep -o "\"statistic\":\"$3\",\"value\":[0-9.eE+-]*" | head -n 1 | sed 's/.*://' || true
}
recommend=$(figure http.server.requests tag=uri:/sessions/recommend MAX)
recommend=$(awk -v v="${recommend:-0}" 'BEGIN {printf "%.3f", v}')
claude=$(figure birl.assistant.claude '' MAX)
claude=$(awk -v v="${claude:-0}" 'BEGIN {printf "%.3f", v}')
# 5xx answers since the last run: the API counts from its start, so the difference, kept here.
errors_total=$(figure http.server.requests tag=outcome:SERVER_ERROR COUNT)
errors_total=$(awk -v v="${errors_total:-0}" 'BEGIN {printf "%d", v}')
state=/var/tmp/birl-metrics-errors
errors_before=$(cat "$state" 2>/dev/null || echo "$errors_total")
if [ "$errors_total" -lt "$errors_before" ]; then
  errors=$errors_total  # the API has started again since
else
  errors=$((errors_total - errors_before))
fi

# --print: the figures only, sent nowhere and nothing kept (CI runs it so, with Ubuntu's own awk).
if [ "${1:-}" = "--print" ]; then
  echo "memory=$memory disk=$disk cpu=$cpu"
  echo "recommend=$recommend errors=$errors claude=$claude"
  exit 0
fi
echo "$errors_total" > "$state"

aws cloudwatch put-metric-data --region eu-west-2 --namespace Birl --metric-data \
  "MetricName=MemoryUsedPercent,Value=$memory,Unit=Percent" \
  "MetricName=DiskUsedPercent,Value=$disk,Unit=Percent" \
  "MetricName=CpuUsedPercent,Value=$cpu,Unit=Percent" \
  "MetricName=RecommendSlowestSeconds,Value=$recommend,Unit=Seconds" \
  "MetricName=ServerErrors,Value=$errors,Unit=Count" \
  "MetricName=ClaudeSlowestSeconds,Value=$claude,Unit=Seconds"
