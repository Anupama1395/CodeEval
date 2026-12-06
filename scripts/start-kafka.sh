#!/usr/bin/env bash
# Starts a single-node Kafka (KRaft mode, no ZooKeeper) installed with Homebrew.
# Usage: ./scripts/start-kafka.sh      (stop it with ./scripts/stop-kafka.sh)
set -euo pipefail
KAFKA_HOME="${KAFKA_HOME:-$(brew --prefix kafka)}"
CONFIG="${KAFKA_CONFIG:-$(brew --prefix)/etc/kafka/server.properties}"
LOG_DIR=$(grep '^log.dirs=' "$CONFIG" | cut -d= -f2)

if [ ! -f "$LOG_DIR/meta.properties" ]; then
  echo "Formatting Kafka storage in $LOG_DIR (first run only)"
  CLUSTER_ID=$("$KAFKA_HOME/bin/kafka-storage" random-uuid)
  "$KAFKA_HOME/bin/kafka-storage" format --standalone -t "$CLUSTER_ID" -c "$CONFIG"
fi

# Keep the broker small so it fits next to the services on an 8 GB laptop.
export KAFKA_HEAP_OPTS="${KAFKA_HEAP_OPTS:--Xms256m -Xmx512m}"
"$KAFKA_HOME/bin/kafka-server-start" -daemon "$CONFIG"

for i in $(seq 1 30); do
  if "$KAFKA_HOME/bin/kafka-broker-api-versions" --bootstrap-server localhost:9092 >/dev/null 2>&1; then
    echo "Kafka is up on localhost:9092"; exit 0
  fi
  sleep 1
done
echo "Kafka did not start; see $KAFKA_HOME/libexec/logs/server.log" >&2; exit 1
