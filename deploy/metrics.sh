#!/usr/bin/env bash
# The server's memory, disk and CPU, sent to CloudWatch every minute by birl-metrics.timer, where
# infra/alerts.tf emails Connor at about 80% (docs/PLAN.md: alarms from day one). Lightsail's own
# figures don't reach CloudWatch, and have no memory or disk at all.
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

# --print: the figures only, sent nowhere (CI runs it so, with Ubuntu's own awk).
if [ "${1:-}" = "--print" ]; then
  echo "memory=$memory disk=$disk cpu=$cpu"
  exit 0
fi

aws cloudwatch put-metric-data --region eu-west-2 --namespace Birl --metric-data \
  "MetricName=MemoryUsedPercent,Value=$memory,Unit=Percent" \
  "MetricName=DiskUsedPercent,Value=$disk,Unit=Percent" \
  "MetricName=CpuUsedPercent,Value=$cpu,Unit=Percent"
