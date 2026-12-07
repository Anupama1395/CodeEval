#!/usr/bin/env bash
# Builds the four services and starts them in the background (logs in ./logs).
# Needs Kafka on localhost:9092 (./scripts/start-kafka.sh or: docker compose up -d kafka).
# Optional: export GITHUB_TOKEN=... for 5000 GitHub requests/hour instead of 60.
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew -q bootJar
mkdir -p logs
for service in analyzer-service repo-fetcher-service notification-service submission-service; do
  # Each service runs in its own folder, so its H2 database is <service>/data/
  (cd "$service" && exec nohup java -Xmx256m -jar "build/libs/$service-1.0.0.jar" > "../logs/$service.log" 2>&1) &
  echo $! > "logs/$service.pid"
  echo "started $service (log: logs/$service.log)"
done
for port in 8092 8091 8093 8090; do
  for i in $(seq 1 60); do
    curl -sf "http://localhost:$port/actuator/health" >/dev/null && break
    sleep 1
  done
  echo "port $port: $(curl -s http://localhost:$port/actuator/health)"
done
echo "Open http://localhost:8090 (notifications: http://localhost:8093)"
