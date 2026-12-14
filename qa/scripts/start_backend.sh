#!/usr/bin/env bash
# Starts the REAL BUBU backend (kherja-native/backend/server) on this machine with a throw-away SQLite database.
# Used by CI so the emulator talks to the actual API code, not a mock. Nothing here touches Render, Supabase or production.
#   - DEMO_OTP=true : every phone's SMS code is 1234 (the server refuses this flag in production)
#   - TESTER_MODE   : seeds the four FICTIONAL tester accounts (+213555010001..04) with TESTER_OTP
# Usage: qa/scripts/start_backend.sh   (prints the PID file and log paths; exits non-zero if the server is not healthy in 40 s)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)/kherja-native"
SRV="$ROOT/backend/server"
WORK="${QA_WORK:-$(mktemp -d)}"
export PORT="${PORT:-8080}"
export KHERJA_DB="$WORK/qa.db"
export DEMO_OTP=true
export TESTER_MODE=true
export TESTER_OTP="${TESTER_OTP:-2468}"
export NODE_ENV=development
export TOKEN_SECRET="${TOKEN_SECRET:-qa-$(head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n')}"
mkdir -p "$WORK"
( cd "$SRV" && node seed-testers.js > "$WORK/seed.log" 2>&1 )
( cd "$SRV"; nohup node server.js > "$WORK/server.log" 2>&1 & echo $! > "$WORK/server.pid" )   # ";" so $! is the node process itself
for i in $(seq 1 40); do
  if curl -fsS "http://127.0.0.1:$PORT/health" > "$WORK/health.json" 2>/dev/null; then
    echo "backend healthy on :$PORT after ${i}s"; echo "QA_WORK=$WORK"; echo "QA_PID=$(cat "$WORK/server.pid")"; exit 0
  fi
  sleep 1
done
echo "backend did not become healthy; last log lines:" >&2; tail -20 "$WORK/server.log" >&2; exit 1
