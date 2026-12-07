#!/usr/bin/env bash
# Start traffic and arm the incident preset (fraud-check: 700ms + 35% errors).
set -euo pipefail

base="${PULSEOPS_API:-http://127.0.0.1:8081}"

echo "Starting load at 8 rps for 180s"
curl -fsS -X POST "${base}/api/control/load" \
  -H 'content-type: application/json' \
  -d '{"rps":8,"durationSeconds":180}'
echo

echo "Arming fraud-check: 700ms latency, 35% errors"
curl -fsS -X PUT "${base}/api/control/chaos/fraud-check" \
  -H 'content-type: application/json' \
  -d '{"enabled":true,"latencyMs":700,"errorRate":0.35}'
echo

cat <<EOF

Open the RED dashboard:  http://localhost:3000/d/pulseops-red
Prometheus alerts:       http://localhost:9090/alerts
Alertmanager:            http://localhost:9093
Chaos panel:             http://localhost:8080

Give the rates about a minute, then click an exemplar on the latency chart.
EOF
