#!/usr/bin/env bash
cd "$(dirname "$0")/.."
for pid in logs/*.pid; do
  [ -f "$pid" ] && kill "$(cat "$pid")" 2>/dev/null && echo "stopped $(basename "$pid" .pid)"
  rm -f "$pid"
done
