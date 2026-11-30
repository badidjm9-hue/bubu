#!/usr/bin/env bash
# BUBU — database backup (Phase 7, workstream H).
# SQLite (current): online-safe backup via `sqlite3 .backup` (NOT a raw `cp`
# of the live file while the server writes to it), then a SHA-256 manifest.
# Postgres (after the migration): nightly `pg_dump` when DATABASE_URL is set
# and `pg_dump` exists; otherwise the script says so and exits non-zero for
# the pg part only (SQLite backup still succeeds).
#
# Usage:
#   backend/scripts/backup.sh [--db <sqlite-path>] [--dir <backup-dir>]
#                             [--keep-days N] [--pg-dump]
# Defaults: --db backend/server/kherja.db, --dir backend/backups,
#           --keep-days 30. --pg-dump also writes a pg_dump (custom format)
#           when DATABASE_URL is set; without it, pg backup is skipped with
#           a clear note (managed-host backups are the primary pg path —
#           see backend/PRODUCTION.md §2.6).
# Output: <dir>/kherja-YYYY-MM-DDTHHMMSSZ.db (+ .sha256 + .manifest)
#         and, with --pg-dump, bubu-YYYY-MM-DDTHHMMSSZ.dump (+ .sha256).
# Exit code: 0 = SQLite backup OK (pg part reports separately); 1 = failure.
set -eu
BACKEND_DIR="$(cd "$(dirname "$0")/.." && pwd)"
DB="${KHERA_DB:-$BACKEND_DIR/server/kherja.db}"
DIR="$BACKEND_DIR/backups"
KEEP_DAYS=30
DO_PG=0
while [ $# -gt 0 ]; do
  case "$1" in
    --db) DB="$2"; shift 2 ;;
    --dir) DIR="$2"; shift 2 ;;
    --keep-days) KEEP_DAYS="$2"; shift 2 ;;
    --pg-dump) DO_PG=1; shift ;;
    *) echo "usage: $0 [--db <sqlite-path>] [--dir <backup-dir>] [--keep-days N] [--pg-dump]" >&2; exit 1 ;;
  esac
done
mkdir -p "$DIR"
STAMP="$(date -u +%Y-%m-%dT%H%M%SZ)"
OUT="$DIR/kherja-$STAMP.db"
echo "[backup] source DB: $DB"
echo "[backup] target:     $OUT"
if [ ! -f "$DB" ]; then echo "[backup] ERROR: DB file not found: $DB" >&2; exit 1; fi
# .backup is the SQLite online-backup API: safe while the server runs.
sqlite3 "$DB" ".backup '$OUT'"
# Verify the copy immediately: integrity + row counts (never trust a backup
# you have not at least opened).
CHECK="$(sqlite3 "$OUT" "PRAGMA integrity_check;")"
if [ "$CHECK" != "ok" ]; then echo "[backup] ERROR: integrity_check on backup failed: $CHECK" >&2; rm -f "$OUT"; exit 1; fi
USERS="$(sqlite3 "$OUT" "SELECT COUNT(*) FROM users;")"
RIDES="$(sqlite3 "$OUT" "SELECT COUNT(*) FROM rides;")"
PARCELS="$(sqlite3 "$OUT" "SELECT COUNT(*) FROM parcels;")"
sha256sum "$OUT" > "$OUT.sha256"
{
  echo "backup: $OUT"
  echo "created_utc: $STAMP"
  echo "source_db: $DB"
  echo "integrity_check: ok"
  echo "users: $USERS"
  echo "rides: $RIDES"
  echo "parcels: $PARCELS"
  echo "sha256: $(cut -d' ' -f1 "$OUT.sha256")"
} > "$OUT.manifest"
echo "[backup] SQLite OK: integrity ok, users=$USERS rides=$RIDES parcels=$PARCELS"
echo "[backup] manifest: $OUT.manifest"
# --- optional Postgres dump ---------------------------------------------
if [ "$DO_PG" -eq 1 ]; then
  if [ -z "${DATABASE_URL:-}" ]; then
    echo "[backup] pg_dump SKIPPED: DATABASE_URL is not set (no Postgres configured yet)."
  elif ! command -v pg_dump >/dev/null 2>&1; then
    echo "[backup] pg_dump SKIPPED: pg_dump is not installed on this host." >&2
  else
    PGOUT="$DIR/bubu-$STAMP.dump"
    echo "[backup] pg_dump -> $PGOUT"
    pg_dump --format=custom --no-owner --dbname="$DATABASE_URL" --file="$PGOUT"
    sha256sum "$PGOUT" > "$PGOUT.sha256"
    echo "[backup] pg_dump OK: $PGOUT"
  fi
else
  echo "[backup] pg_dump not requested (pass --pg-dump after the Postgres migration; managed-host backups are primary)."
fi
# --- retention -----------------------------------------------------------
echo "[backup] pruning SQLite backups older than $KEEP_DAYS day(s) in $DIR"
find "$DIR" -maxdepth 1 -name 'kherja-*.db' -type f -mtime +"$KEEP_DAYS" -print -delete | while read -r f; do
  rm -f "$f.sha256" "$f.manifest"
done
echo "[backup] DONE"
