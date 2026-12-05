> **Backend v3 (2026-12-05): superseded for new work.** `postgres.sql` is now only the *base layer*: on every boot `db.js` reconciles Postgres with the schema
> that db.js itself builds (`pgReconcile`, tested by `server/test-pg-schema.js`), so new tables/columns need no edit here. Use
> `scripts/sqlite-to-postgres.js` (through the server's own driver) to move data; `scripts/migrate-sqlite-to-pg.js` (psql COPY) predates the commission,
> negotiation and v3 tables and must not be used for them. Supabase steps: `design/status/supabase_setup.md`.

# BUBU — SQLite → PostgreSQL migration (Phase 7, workstream H)

> **Phase 8 update (2026-11-29, workstream P1): the Postgres driver now
> exists.** `backend/server/db.js` runs on Postgres (`DB_DRIVER=postgres`,
> zero-dependency wire-protocol client in `pgwire.js` + `pg-worker.js`),
> applying this DDL on every boot (fresh and existing databases). The
> full suites pass against Postgres (see `PHASE8_WORKSTREAM_P1.md`).
> `postgres.sql` now has 32 tables + `schema_migrations`
> (`revoked_access_tokens` and `users.token_version` were added for the
> Phase 8 P6 logout work; keep this file in sync with `db.js` SCHEMA +
> `migrate()`). `migrate-sqlite-to-pg.js` now tolerates source DBs that
> predate a table (skips it with a warning — the table is created empty
> on Postgres) and `restore-verify.sh` step 3 boots production on
> Postgres (`--pg-target`, required). What below says "no db-pg.js
> exists yet" is superseded by Phase 8.

How to take the backend's data from SQLite (`backend/server/kherja.db`,
`node:sqlite`) to managed Postgres, and what has actually been proven so
far. Read `backend/PRODUCTION.md` §2.4 first — this is the implementation
of that design, with one deliberate deviation: **no `pg` npm driver**.
The zero-dependency policy still holds, so the loader is the `psql` CLI
(the standard Postgres client) driven by a zero-dependency Node script.

## Files

| File | What it is |
|---|---|
| `postgres.sql` | Full Postgres DDL: all 31 tables, types mapped SQLite→Postgres, PKs, UNIQUEs, CHECKs, FKs, all 30 indexes, `schema_migrations` table. Derived from the live schema **after** `db.js` `migrate()` (see "Source of truth" below). |
| `../scripts/migrate-sqlite-to-pg.js` | Migration runner (Node built-ins only). Modes: `check`, `dump`, `validate`, `migrate`, `verify-counts`. See `node ../scripts/migrate-sqlite-to-pg.js` with no args for usage. |
| `PATCH_SPEC.md` | Patch specs for the coordinator (server.js/db.js changes this workstream found necessary but did not make). |
| `README.md` | This file. |

## Source of truth (important — read this before re-deriving anything)

The DDL was derived from the **live schema after `migrate()`**, not from
the raw `SCHEMA` string in `db.js`. Two traps:

1. `db.js`'s `SCHEMA` still contains the **pre-migration** shapes of
   `idempotency_keys` (global `PRIMARY KEY` on `key`) and `sync_records`
   (global `UNIQUE` on `client_mutation_id`). `migrate()` rebuilds both
   at startup (scoped composite PK / scoped UNIQUE). `postgres.sql`
   contains the post-migration shapes.
2. `db.js` `migrate()` step 7 (Phase 7, storage workstream) adds
   `documents.storage_key / content_type / size_bytes / storage_provider`.
   The live `kherja.db` had **not** received step 7 when this file was
   first written (no server restart since `db.js` changed). The DDL was
   corrected after booting a scratch server against a fresh copy and
   letting `migrate()` apply it. **The schema is a moving target while
   other Phase 7 workstreams edit `db.js`**: re-run `validate` (below)
   against a freshly-migrated copy before any real cutover, and treat a
   `validate` failure as a hard stop.

## What was actually tested (2026-11-29, this VM)

PostgreSQL **was** installed on this VM during this workstream
(`apt-get install -y postgresql-16 postgresql-client-16`, Ubuntu noble,
Postgres 16.15; the stock `apt-get update` never completed until the
broken/slow `mirror.cogentco.com` mirror was removed from
`/etc/apt/sources.list.d/ubuntu.sources` — backup of the original at
`/tmp/h-work/ubuntu.sources.bak`; the file now lists only
`azure.archive.ubuntu.com`). Cluster `16 main` is online on `:5432`.

Real migration run (not a dry run):

```bash
# 1. Fresh copy of the live DB, booted once so migrate() applies step 7:
cp backend/server/kherja.db /tmp/h-work/kherja-migrated.db
KHERJA_DB=/tmp/h-work/kherja-migrated.db PORT=18098 node backend/server/server.js
#    (log: "migrated documents: added storage_key / content_type / size_bytes / storage_provider")

# 2. Clean target DB (role + DBs created as postgres superuser):
su postgres -c "psql -c \"CREATE ROLE bubu_migrator LOGIN PASSWORD '<throwaway>'\" \
  -c 'CREATE DATABASE bubu_clean OWNER bubu_migrator' \
  -c 'CREATE DATABASE bubu_clean2 OWNER bubu_migrator'"

# 3. Full migration:
PGPASSWORD='<throwaway>' node backend/scripts/migrate-sqlite-to-pg.js migrate \
  --db /tmp/h-work/kherja-migrated.db \
  --database-url "postgresql://bubu_migrator@127.0.0.1:5432/bubu_clean"
#    -> MIGRATION COMPLETE + VERIFIED: all 31 tables' counts match (644 rows)
```

Verified on the Postgres side after the load (all with `psql`, recorded
in `../PHASE7_WORKSTREAM_H.md`):

- Values: `fare_dzd 850.00 NUMERIC`, `price_dzd 450.00`,
  `commission_rate 0.1500 NUMERIC`, booleans `t`, timestamps
  `2026-11-29 16:25:17.305+00 TIMESTAMPTZ`, PIN hashes, JSON text and
  `service_cities` JSON text all round-trip byte-identical.
- Join: completed ride Hay Hydra → Grande Poste resolves to rider
  Samira + driver profile + trip `completed`.
- Zero FK orphans (anti-joins on rides/parcels/payments/documents).
- Constraints reject bad rows: `role='wizard'` (CHECK), duplicate phone
  (UNIQUE), `stars=9` (CHECK).
- Scoped idempotency PK behaves as designed: same key + different user
  inserts fine; same (user, method, path, key) is rejected.
- `postgres.sql` re-applied a second time: exit 0 (idempotent —
  `IF NOT EXISTS` + `ON CONFLICT DO NOTHING`).

Dry-run validation (also available when no Postgres exists):

```bash
node backend/scripts/migrate-sqlite-to-pg.js dump \
  --db /tmp/h-work/kherja-migrated.db --out /tmp/bubu-pg-data.sql
node backend/scripts/migrate-sqlite-to-pg.js validate \
  --db /tmp/h-work/kherja-migrated.db --dump /tmp/bubu-pg-data.sql
# -> VALIDATION PASSED (DDL structure, FK targets, column sets, COPY field
#    counts, per-table row counts — 644 rows, 28 COPY blocks, 3 empty tables)
```

What was **NOT** tested (do not claim otherwise):

- No `db-pg.js` exists yet: the server still runs on SQLite. The smoke
  and security suites have **not** been run against Postgres — that
  needs the driver swap (`node:sqlite` → `pg`, placeholder renumbering
  `?` → `$1…`, `withTransaction` on a pool client) per PRODUCTION.md
  §2.4. The migration proves the **data** moves; it does not prove the
  **app** runs on Postgres.
- No production host, no managed Postgres, no cutover. The `bubu_clean`
  database on this VM is a scratch test target, not a staging server.
- No load test, no replication, no point-in-time recovery test on
  Postgres (managed-host backups are the primary path there).

## Type mapping (SQLite → Postgres)

| SQLite | Postgres | Notes |
|---|---|---|
| `TEXT` ids / phones / enums / free text | `TEXT` | Ids stay `TEXT`, not `UUID`, so the existing code (opaque strings) and the COPY loader need no casts. |
| `TEXT` ISO-8601 timestamps (`*_at`, `expires_at`, `scheduled_for`) | `TIMESTAMPTZ` | Values are UTC `Z` ISO strings; `TIMESTAMPTZ` parses them exactly. |
| `INTEGER` counts / attempts / stars / minutes / year / codes | `INTEGER` | |
| `INTEGER` 0/1 flags (`users.notifications_enabled`, `driver_profiles.is_online`, `vehicles.is_active`) | `BOOLEAN` | Loader converts `0`→`f`, `1`→`t`. |
| `REAL` money (`*_dzd`, `amount_dzd`, `fare_dzd`, `proposed_fare`, `price_dzd`, `base_fare_*`, `per_km_*`) | `NUMERIC(12,2)` | Exact decimal money; the server already rounds to 2 decimals in JS. |
| `REAL` `commission_rate` | `NUMERIC(5,4)` | |
| `REAL` other (`average_rating`, `distance_km`, `weight_kg`, lat/lng) | `DOUBLE PRECISION` | |
| `TEXT` JSON blobs (`notifications.data`, `admin_actions.details`, `audit_log.details`, `idempotency_keys.response_body`, `platform_config.service_cities`) | `TEXT` | Kept as JSON text so the future `db-pg.js` needs no JSON/JSONB handling change; consider `JSONB` later. |

Deliberate non-changes: `parcels.sync_state` has **no** CHECK constraint
in SQLite either (only a DEFAULT) — none was added here. `platform_config`
stays a single-row table (`id = 1`).

## How to run the migration for real (staging first)

```bash
# 0. On the staging host (or this VM — Postgres 16 is installed here):
#    create the target DB and a role for it; keep DATABASE_URL out of git.
# 1. Freeze writes, copy the SQLite file, boot once so migrate() applies:
cp backend/server/kherja.db /tmp/kherja-for-pg.db
KHERJA_DB=/tmp/kherja-for-pg.db PORT=18098 node backend/server/server.js
#    (wait for /health, then stop it — this only runs migrate())
# 2. Dry-run first:
node backend/scripts/migrate-sqlite-to-pg.js dump --db /tmp/kherja-for-pg.db --out /tmp/bubu-pg-data.sql
node backend/scripts/migrate-sqlite-to-pg.js validate --db /tmp/kherja-for-pg.db --dump /tmp/bubu-pg-data.sql
# 3. Migrate (schema + data + count verification, exits non-zero on mismatch):
node backend/scripts/migrate-sqlite-to-pg.js migrate --db /tmp/kherja-for-pg.db \
  --database-url "$DATABASE_URL"
# 4. Re-run the suites against a db-pg.js build BEFORE cutover (not done yet).
# 5. Production seed: ONLY the super_admin account — never demo users,
#    demo rides or the demo OTP (PRODUCTION.md §2.4).
```

If `psql` is missing the runner exits 2 with instructions instead of
pretending anything happened. It never writes to the source SQLite DB
(opened read-only) and refuses the live `kherja.db` path unless
`--allow-live-db` is passed.

## Postgres on this VM (scratch, not production)

- Cluster `16 main`, Postgres 16.15, on `:5432`, data dir
  `/var/lib/postgresql/16/main`. Started with `pg_ctlcluster 16 main start`.
- Databases: `bubu_clean` (the migrated copy — 644 rows, verified) and
  `bubu_clean2` (pg_restore target — verified). Role `bubu_migrator`
  (LOGIN, owns both DBs); its throwaway password is in
  `/tmp/h-work/pg-migrator.pw` (mode 0600, VM-local only — rotate or drop
  the role if this VM is ever shared).
- Stop it with `pg_ctlcluster 16 main stop`. It is a dev-VM scratch
  instance: do not point any app at it, do not treat it as staging.
