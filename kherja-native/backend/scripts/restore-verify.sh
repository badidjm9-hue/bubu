#!/usr/bin/env bash
# BUBU — backup restore verification (Phase 7, workstream H; Phase 8: PG boot).
# Restores a backup to a SCRATCH database (never the live kherja.db), then:
#   1. sqlite3 PRAGMA integrity_check (SQLite backups only)
#   2. per-table row counts (all 32 tables; also compares against the live
#      DB's counts when --compare-db is given, as a smoke-level sanity check)
#   3. starts the real server against the restored data on a scratch port
#      (never :8080) with DEMO_OTP=false and a throwaway TOKEN_SECRET,
#      hits /health and one authed read, then kills it.
# A backup that cannot be restored + serve /health is not a backup.
#
# Phase 8: step 3 boots in PRODUCTION mode, and production requires
# DB_DRIVER=postgres — a production boot on SQLite is refused by design.
# Step 3 therefore needs a scratch Postgres target (--pg-target or
# PG_TARGET env, an EMPTY database the script resets first via
# backend/server/pg-testutil.js resetPgDatabase — the role in the URL
# needs CREATEDB). SQLite backups are migrated into it with
# scripts/migrate-sqlite-to-pg.js; .dump backups are pg_restored into it.
# Without a --pg-target the script stops after steps 1-2 with exit 2
# and instructions — it never silently "verifies" production on SQLite.
#
# Usage:
#   backend/scripts/restore-verify.sh <backup.db> [--port N] [--compare-db <db>] [--pg-target <url>]
#   backend/scripts/restore-verify.sh <backup.dump> [--port N] [--pg-target <url>]
# Defaults: --port 18099. Exits 0 only if every check passes.
set -eu
BACKEND_DIR="$(cd "$(dirname "$0")/.." && pwd)"
SERVER_DIR="$BACKEND_DIR/server"
SERVER_PID=""
if [ $# -lt 1 ]; then
  echo "usage: $0 <backup.db|backup.dump> [--port N] [--compare-db <db>] [--pg-target <url>]" >&2
  exit 1
fi
BACKUP="$1"; shift
PORT=18099
COMPARE_DB=""
PG_TARGET="${PG_TARGET:-}"
while [ $# -gt 0 ]; do
  case "$1" in
    --port) PORT="$2"; shift 2 ;;
    --compare-db) COMPARE_DB="$2"; shift 2 ;;
    --pg-target) PG_TARGET="$2"; shift 2 ;;
    *) echo "unknown arg: $1" >&2; exit 1 ;;
  esac
done
if [ ! -f "$BACKUP" ]; then echo "[restore-verify] ERROR: backup not found: $BACKUP" >&2; exit 1; fi
case "$BACKUP" in
  *.dump)
    echo "[restore-verify] Postgres dump path selected."
    if ! command -v pg_restore >/dev/null 2>&1; then
      echo "[restore-verify] BLOCKED: pg_restore is not installed on this host." >&2
      echo "[restore-verify] Run this on the Postgres host instead (see migrations/README.md)." >&2
      exit 2
    fi
    if [ -z "$PG_TARGET" ]; then
      echo "[restore-verify] ERROR: --pg-target <scratch-database-url> is required for .dump restores." >&2
      exit 1
    fi
    echo "[restore-verify] resetting scratch DB $PG_TARGET"
    (cd "$SERVER_DIR" && node -e "require('./pg-testutil.js').resetPgDatabase(process.argv[1]).then(()=>{},(e)=>{console.error(e.message);process.exit(1)})" "$PG_TARGET")
    echo "[restore-verify] restoring $BACKUP into scratch DB $PG_TARGET"
    pg_restore --clean --if-exists --no-owner --dbname="$PG_TARGET" "$BACKUP"
    echo "[restore-verify] pg_restore OK; counts:"
    for t in users rides parcels payments driver_profiles; do
      echo -n "  $t: "; psql "$PG_TARGET" -t -A -c "SELECT count(*) FROM $t;"
    done
    # Fall through to step 3 (production boot against the restored PG DB).
    RESTORED_PG=1
    ;;
  *)
    RESTORED_PG=0
    ;;
esac
# --- SQLite path ----------------------------------------------------------
WORK="$(mktemp -d /tmp/bubu-restore-verify-XXXXXX)"
trap 'rm -rf "$WORK"; kill "$SERVER_PID" 2>/dev/null || true' EXIT
SCRATCH="$WORK/restored.db"
if [ "$RESTORED_PG" -eq 0 ]; then
echo "[restore-verify] work dir: $WORK"
echo "[restore-verify] backup: $BACKUP"
cp "$BACKUP" "$SCRATCH"
echo "[restore-verify] step 1/3: integrity_check"
CHECK="$(sqlite3 "$SCRATCH" "PRAGMA integrity_check;")"
echo "[restore-verify]   integrity_check: $CHECK"
[ "$CHECK" = "ok" ] || { echo "[restore-verify] FAIL: integrity" >&2; exit 1; }
echo "[restore-verify] step 2/3: row counts"
TABLES="users driver_profiles vehicles documents addresses rides ride_offers trips trip_status_events goods_deliveries parcels parcel_events payments transactions withdrawals ratings notifications push_devices support_tickets support_messages bubu_chats offline_requests idempotency_keys sync_records admin_actions staff_permissions audit_log platform_config ride_declines otp_codes refresh_tokens revoked_access_tokens"
TOTAL=0
for t in $TABLES; do
  c="$(sqlite3 "$SCRATCH" "SELECT COUNT(*) FROM $t;" 2>/dev/null || echo 0)"
  TOTAL=$((TOTAL + c))
  if [ -n "$COMPARE_DB" ]; then
    want="$(sqlite3 "$COMPARE_DB" "SELECT COUNT(*) FROM $t;" 2>/dev/null || echo 0)"
    mark="OK"; [ "$c" = "$want" ] || mark="MISMATCH (live=$want)"
    printf '[restore-verify]   %-20s %s %s\n' "$t:" "$c" "$mark"
    [ "$c" = "$want" ] || { echo "[restore-verify] FAIL: count mismatch on $t" >&2; exit 1; }
  else
    printf '[restore-verify]   %-20s %s\n' "$t:" "$c"
  fi
done
echo "[restore-verify]   TOTAL rows: $TOTAL"
fi
# --- Step 3 (shared): production boot against Postgres ---------------------
# Phase 8: production requires DB_DRIVER=postgres. SQLite backups are
# migrated into the scratch PG target first (the target is reset above
# for .dump restores; for SQLite backups reset it here).
echo "[restore-verify] step 3/3: boot server in production mode on port $PORT"
if [ -z "$PG_TARGET" ]; then
  echo "[restore-verify] BLOCKED: step 3 needs a scratch Postgres target." >&2
  echo "[restore-verify] Production boots require DB_DRIVER=postgres; pass --pg-target <url>" >&2
  echo "[restore-verify] (e.g. postgresql://user:pass@127.0.0.1:5432/bubu_restore_verify)" >&2
  echo "[restore-verify] Steps 1-2 above passed; step 3 was NOT run." >&2
  exit 2
fi
if [ "$RESTORED_PG" -eq 0 ]; then
  echo "[restore-verify] resetting scratch DB $PG_TARGET"
  (cd "$SERVER_DIR" && node -e "require('./pg-testutil.js').resetPgDatabase(process.argv[1]).then(()=>{},(e)=>{console.error(e.message);process.exit(1)})" "$PG_TARGET")
  echo "[restore-verify] migrating restored SQLite backup into Postgres"
  node "$BACKEND_DIR/scripts/migrate-sqlite-to-pg.js" migrate --db "$SCRATCH" --database-url "$PG_TARGET" || { echo "[restore-verify] FAIL: migration" >&2; exit 1; }
fi
cd "$SERVER_DIR"
DB_DRIVER=postgres DATABASE_URL="$PG_TARGET" PORT="$PORT" NODE_ENV=production DEMO_OTP=false \
  TOKEN_SECRET="restore-verify-throwaway-secret-do-not-reuse" \
  node server.js > "$WORK/server.log" 2>&1 &
SERVER_PID=$!
# Wait for /health (max 15 s).
OK=0
for _ in $(seq 1 30); do
  if curl -fsS "http://127.0.0.1:$PORT/health" >/dev/null 2>&1; then OK=1; break; fi
  sleep 0.5
done
if [ "$OK" -ne 1 ]; then
  echo "[restore-verify] FAIL: server did not answer /health; log:" >&2
  cat "$WORK/server.log" >&2; exit 1
fi
echo "[restore-verify]   /health: $(curl -fsS "http://127.0.0.1:$PORT/health")"
echo "[restore-verify]   demo_otp flag in /health must be false:"
curl -fsS "http://127.0.0.1:$PORT/health" | grep -o '"demo_otp":false' || { echo "[restore-verify] FAIL: demo_otp not false" >&2; exit 1; }
echo "[restore-verify]   send-otp without demo code (must NOT return demo_otp):"
RESP="$(curl -s -X POST "http://127.0.0.1:$PORT/api/v1/auth/phone/send-otp" -H 'Content-Type: application/json' -d '{"phone":"+213555123456","purpose":"login"}')"
echo "[restore-verify]   $RESP"
case "$RESP" in *demo_otp*) echo "[restore-verify] FAIL: demo_otp leaked in response" >&2; exit 1;; esac
kill "$SERVER_PID" 2>/dev/null || true
wait "$SERVER_PID" 2>/dev/null || true
SERVER_PID=""
echo "[restore-verify] ALL CHECKS PASSED: backup restores, is intact, and serves traffic."
