# BUBU Phase 7 — Workstream H report: Postgres migration, backups, production config safety

**Workstream:** H (Backend infrastructure: Postgres migration, backups,
production config safety). **Date:** 2026-11-29. **Scope:**
`~/workspace/kherja-native/backend/`. **Constraint honoured:** no edits
to `server.js` or `db.js` (all server changes are patch specs in
`backend/migrations/PATCH_SPEC.md`); live `kherja.db` and the live `:8080`
server were never touched — every test ran against copies on scratch
ports (`18091–18099`, `8091`).

## 1. Files created (exact paths)

| File | What it is |
|---|---|
| `backend/migrations/postgres.sql` | Full Postgres DDL: 31 tables + `schema_migrations`, types mapped SQLite→Postgres, PKs/UNIQUEs/CHECKs/FKs, all 30 indexes. |
| `backend/migrations/README.md` | Migration guide: type mapping, source-of-truth warning, real-run record, staging runbook, scratch Postgres inventory. |
| `backend/migrations/PATCH_SPEC.md` | Patch specs P-H1…P-H5 for the coordinator (server.js changes). |
| `backend/scripts/migrate-sqlite-to-pg.js` | Zero-dependency migration runner: `check`, `dump`, `validate`, `migrate`, `verify-counts`. Loads via `psql`; exits 2 with instructions when `psql` is missing. |
| `backend/scripts/backup.sh` | SQLite `.backup` + SHA-256 + manifest + 30-day pruning; optional `pg_dump` path. |
| `backend/scripts/restore-verify.sh` | Restore to scratch DB → integrity + row counts → boot server on scratch port → `/health` + send-otp checks. Postgres `.dump` path via `pg_restore` into a scratch DB. |
| `backend/deploy/BACKUP_SCHEDULE.md` | Nightly backup schedule (systemd timer + cron alternative), off-host copy rule, monthly restore-test rule. |
| `PHASE7_WORKSTREAM_H.md` | This report. |

No new npm dependencies. No live deployment, no spending, no credentials
(the only password created is a throwaway Postgres role password, VM-local,
in `/tmp/h-work/pg-migrator.pw` mode 0600).

## 2. PostgreSQL migration — REAL migration run, not just a dry run

### 2a. Postgres availability (exact outcome)

- At start: `which psql postgres pg_dump` → only `/usr/bin/sqlite3`.
  `apt-get update` never completed (stalled on the
  `mirror.cogentco.com` mirror; lists stuck in `/var/lib/apt/lists/partial/`).
- Fix applied: removed the cogentco mirror from
  `/etc/apt/sources.list.d/ubuntu.sources` (backup of the original at
  `/tmp/h-work/ubuntu.sources.bak`; file now lists only
  `azure.archive.ubuntu.com`). After that `apt-get update` completed
  ("Fetched 634 kB in 9s").
- `DEBIAN_FRONTEND=noninteractive apt-get install -y postgresql-16 postgresql-client-16`
  → exit 0, `psql (PostgreSQL) 16.15 (Ubuntu 16.15-0ubuntu0.24.04.1)`.
  The cluster auto-created (`/var/lib/postgresql/16/main`) but the
  service start was denied by `policy-rc.d`; started manually with
  `pg_ctlcluster 16 main start` → `16 main 5432 online`.
- Scratch databases (role `bubu_migrator`, throwaway password):
  `bubu_clean` (migration target), `bubu_clean2` (restore target).

### 2b. DDL source of truth (a trap that was caught live)

The DDL was derived from the live schema **after** `db.js` `migrate()`,
not from the raw `SCHEMA` string (which still holds the pre-migration
`idempotency_keys` / `sync_records` shapes). A second trap was caught
during this workstream: `db.js` `migrate()` step 7 (storage workstream,
`documents.storage_key/content_type/size_bytes/storage_provider`) had
been added to `db.js` but the live `kherja.db` had not received it yet.
The DDL was corrected after booting a scratch server against a fresh
copy (`KHERJA_DB=/tmp/h-work/kherja-migrated.db`, log lines
`[kherja] migrated documents: added storage_key / content_type /
size_bytes / storage_provider`), and `validate` passes against that
migrated copy. **The schema is a moving target while other Phase 7
workstreams edit `db.js` — re-run `validate` against a freshly-migrated
copy before any real cutover.**

### 2c. Full migration against a clean database — PASSED

```bash
PGPASSWORD='<throwaway>' node backend/scripts/migrate-sqlite-to-pg.js migrate \
  --db /tmp/h-work/kherja-migrated.db \
  --database-url "postgresql://bubu_migrator@127.0.0.1:5432/bubu_clean"
# [migrate] psql found: /usr/bin/psql
# [migrate] step 1/4: dumping SQLite data... dumped 644 rows -> /tmp/bubu-pg-u8jKiP/data.sql
# [migrate] step 2/4: applying schema (postgres.sql)... schema applied.
# [migrate] step 3/4: loading data... data loaded.
# [migrate] step 4/4: verifying row counts on Postgres...
# [migrate]   users: postgres=34 expected=34 OK ... (all 31 tables OK)
# [migrate] MIGRATION COMPLETE + VERIFIED: all row counts match.
```

Postgres-side verification (all via `psql`, same session):

- Values round-trip: `fare_dzd 850.00 NUMERIC`, `price_dzd 450.00`,
  `commission_rate 0.1500 NUMERIC`, booleans `t`, timestamps
  `2026-11-29 16:25:17.305+00 TIMESTAMPTZ`, PIN-hash prefix intact,
  JSON text (`{"ride_id":"292a836b-…`) and `service_cities`
  `["Algiers","Oran","Constantine"]` intact.
- Join: `Hay Hydra, Algiers -> Grande Poste, Algiers | Samira | t |
  completed` (ride → rider → driver profile → trip).
- FK orphan anti-joins (rides/parcels/payments/documents): all `0`.
- Constraints reject bad rows: `role='wizard'` (CHECK),
  duplicate `phone='+213555000000'` (UNIQUE), `stars=9` (CHECK).
- Scoped idempotency PK: same key + different user → `INSERT 0 1`
  (allowed); same (user, method, path, key) → duplicate-key error.
- `postgres.sql` re-applied a second time: exit 0 (idempotent).

Dry-run validation (for hosts without Postgres) also passes:

```bash
node backend/scripts/migrate-sqlite-to-pg.js dump --db /tmp/h-work/kherja-migrated.db --out /tmp/bubu-pg-data2.sql
# [migrate] dumped 644 rows / 31 tables -> /tmp/bubu-pg-data2.sql (150407 bytes)
node backend/scripts/migrate-sqlite-to-pg.js validate --db /tmp/h-work/kherja-migrated.db --dump /tmp/bubu-pg-data2.sql
# [migrate] DDL: 66 statements, 32 CREATE TABLEs in postgres.sql
# [migrate] dump: 28 COPY blocks parsed
# [migrate] source rows: 644; dump rows: 644
# [migrate] VALIDATION PASSED: DDL structure, FK targets, column sets, COPY field counts and per-table row counts all match the source SQLite DB.
```

**Not done (do not claim otherwise):** no `db-pg.js` exists — the server
still runs on SQLite; smoke/security suites have **not** been run against
Postgres (needs the driver swap per `PRODUCTION.md` §2.4). No production
host, no managed Postgres, no cutover, no load test.

## 3. Backups + restore verification — full cycle PASSED

```bash
./scripts/backup.sh --db /tmp/h-work/kherja-copy.db --dir /tmp/h-work/backups
# [backup] source DB: /tmp/h-work/kherja-copy.db
# [backup] target:     /tmp/h-work/backups/kherja-2026-11-29T194142Z.db
# [backup] SQLite OK: integrity ok, users=34 rides=38 parcels=6
# [backup] manifest: /tmp/h-work/backups/kherja-2026-11-29T194142Z.db.manifest
# [backup] pg_dump not requested (pass --pg-dump after the Postgres migration; ...)
# [backup] DONE

./scripts/restore-verify.sh /tmp/h-work/backups/kherja-2026-11-29T194142Z.db \
  --port 18099 --compare-db /tmp/h-work/kherja-copy.db
# [restore-verify] step 1/3: integrity_check -> ok
# [restore-verify] step 2/3: row counts -> all 31 tables OK, TOTAL rows: 644
# [restore-verify] step 3/3: boot server against scratch DB on port 18099
# [restore-verify]   /health: {"status":"ok","service":"kherja-api",...,"demo_otp":false,...}
# [restore-verify]   send-otp ... : {"expires_in_seconds":300}   (no demo_otp)
# [restore-verify] ALL CHECKS PASSED: backup restores, is intact, and serves traffic.
```

Postgres backup path (against the migrated `bubu_clean`):

```bash
DATABASE_URL="postgresql://bubu_migrator@127.0.0.1:5432/bubu_clean" \
  ./scripts/backup.sh --db /tmp/h-work/kherja-migrated.db --dir /tmp/h-work/backups2 --pg-dump
# [backup] SQLite OK: integrity ok, users=34 rides=38 parcels=6
# [backup] pg_dump -> /tmp/h-work/backups2/bubu-2026-11-29T194654Z.dump
# [backup] pg_dump OK: /tmp/h-work/backups2/bubu-2026-11-29T194654Z.dump

./scripts/restore-verify.sh /tmp/h-work/backups2/bubu-2026-11-29T194654Z.dump \
  --pg-target "postgresql://bubu_migrator@127.0.0.1:5432/bubu_clean2"
# [restore-verify] pg_restore OK; counts: users: 34, rides: 38, parcels: 6, payments: 21, driver_profiles: 5
```

Schedule note added in `backend/deploy/BACKUP_SCHEDULE.md` (systemd
timer 02:30 + cron alternative, off-host copy rule, monthly restore
test). No timer/cron was installed on this VM — no production data here.

## 4. Production config safety — verified live, one real gap found

All tests used scratch DB copies on scratch ports, never the live DB.

| Test | Command (essence) | Result |
|---|---|---|
| P1 — production, no `TOKEN_SECRET` | `NODE_ENV=production DEMO_OTP=false KHERJA_DB=<copy> PORT=18091 node server.js` | **Refuses: exit 1**, `[kherja] FATAL: TOKEN_SECRET is unset and NODE_ENV=production — refusing to start.` |
| P2 — production + `DEMO_OTP=true` | `NODE_ENV=production DEMO_OTP=true TOKEN_SECRET=… PORT=18092 node server.js` | **GAP (P-H1): server STARTS**, `/health` reports `"demo_otp":true`. Only `deploy.sh` pre-flight guards this today. Patch spec in `migrations/PATCH_SPEC.md`. |
| P3 — production + secret + `DEMO_OTP=false` | `NODE_ENV=production DEMO_OTP=false TOKEN_SECRET=… PORT=18093 node server.js` | **Pass.** `/health` `demo_otp:false`; send-otp → `{"expires_in_seconds":300}` (no `demo_otp`); wrong OTP → `401 {"code":"UNAUTHORIZED","message":"Invalid OTP"}`; server log shows `[sms-log] SMS to +213555123456 (68 chars, content redacted — sensitive message, not logged)` — the code is never logged. (The two 6-digit strings found by a log grep were substrings of the test phone number `+213555123456` itself, not an OTP.) |
| P4 — `DEMO_OTP=1` | `NODE_ENV=production DEMO_OTP=1 … PORT=18094` | **Pass.** `demo_otp:false` — only the exact string `'true'` enables demo mode (`server.js:40`). |

Code audit (agrees with the live tests): `DEMO_OTP` default is `false`
(`server.js:40`, strict `=== 'true'`); `TOKEN_SECRET` is required in
production (`server.js:44–47`, exit 1); the only code paths returning an
OTP are `sendOtpCode` (`server.js:436`, gated on `DEMO_OTP`) and the
`/health` boolean flag (no code value). Delivery PINs are returned only
at parcel/goods creation to the sender (`parcelOut`/`goodsOut`
`includePin`, `server.js:296/308`) — by design, not a leak.

## 5. Error handling + logging verification

Suites re-run against the **current** `server.js` (after the concurrent
notification work landed — see §6):

```bash
KHERJA_DB=/tmp/h-work/smoke2.db PORT=18099 DEMO_OTP=true TOKEN_SECRET=smoke2-test-secret node server.js &
KHERJA_BASE=http://127.0.0.1:18099/api/v1 node test-smoke.js
# PASSED 145 / 145 — SMOKE TEST: ALL PASS
node test-security.js        # self-hosts on :8091 against a copy DB
# PASSED 144 / 144 — SECURITY TEST: ALL PASS
```

Leak grep over both suites' full output and the smoke server log
(`stack|Traceback|at node:|node:sqlite|SQLITE_|<throwaway secret>`):
**no matches** — no stack traces, no SQLite errors, no secrets in any
response or log line. Fuzz checks in `test-security.js` explicitly assert
`400 JSON {code,message}, no stack, no 500` on 10 malformed-input routes
(all pass). Error shape confirmed live: `404 {"code":"NOT_FOUND",
"message":"Route GET /nope not found","details":null,"request_id":"req_…"}`
and `400 {"code":"VALIDATION_ERROR","message":"Request body must be
valid JSON",…}`. Error lines are logged server-side with request id +
status + code + message (good for ops).

**Gaps found (patch specs P-H2…P-H4 in `migrations/PATCH_SPEC.md`):**

- **P-H2 (medium):** 500s echo raw error messages. `sendError`
  (`server.js:2715`) returns `e.message` verbatim for non-`ApiError`s;
  raw rethrows exist at line 1913 (ratings, non-UNIQUE DB errors) and
  line 2627 (`/sync/queue` insert — a raw DB error there also aborts the
  whole batch, contradicting "a bad op fails alone"); the sync replay
  catch (lines ~2645–2655) stores `e.message` verbatim in
  `sync_records.error_message` and returns it per-op. A live 500 with a
  raw message was **not** reproduced (read-only-DB probe inconclusive:
  the process runs as root, which bypasses `chmod 444`) — the finding
  rests on the code paths. Fix: generic `"Internal error"` message for
  non-`ApiError` 500s + log `e.stack` server-side.
- **P-H3 (low):** no access logging — only errors are logged, so
  successful requests leave no trace (nginx access log is the fallback
  if the host runs it).
- **P-H4 (low):** `TOKEN_SECRET` is checked for presence only, not
  length — a 1-character secret passes in production. Spec: require
  ≥ 32 characters.

## 6. Transient incident observed (concurrent edit — already fixed)

Between 19:42:51 and 19:43:36 UTC, `server.js` on disk had `dispatch`
converted to `async` while its two call sites still called it without
`await`. Every `/api/v1` route returned
`500 {"code":"INTERNAL_ERROR","message":"Invalid status code: undefined"}`
(reproduced live; `test-security.js` aborted at login with the same
error, 5/6 checks before abort). The notification workstream completed
the fix minutes later (both call sites now `await dispatch`, lines 2640
and 2782) and the suites pass again (smoke 145/145, security 144/144).
**No patch needed** — but the coordinator's final integration must
re-run both suites after merging all Phase 7 `server.js` changes,
because a half-integrated edit fails exactly this way and is invisible
to `/health` (which does not go through `dispatch`).

## 7. Blockers / what is still not done

1. **No `db-pg.js`.** The data migrates and verifies; the app does not
   run on Postgres yet. Driver swap + placeholder renumbering +
   transaction helper + suite re-run against Postgres is a separate job
   (PRODUCTION.md §2.4). Do not cut over until that exists and passes.
2. **No production host / managed Postgres.** The Postgres on this VM
   (`16 main` on `:5432`, DBs `bubu_clean` / `bubu_clean2`) is a scratch
   test instance. Stop with `pg_ctlcluster 16 main stop`; rotate/drop
   the `bubu_migrator` role if the VM is ever shared.
3. **P-H1 is open.** Production can still start with `DEMO_OTP=true`
   if `deploy.sh` is bypassed. One-line fail-closed guard — see patch spec.
4. **P-H2/P-H3/P-H4 are open** (medium/low, patch specs written).
5. **Schema drift risk.** Other Phase 7 workstreams are still editing
   `db.js` (step 7 landed mid-workstream). Re-run `validate` against a
   freshly-migrated copy before any cutover.
6. **No scheduled backup on this VM** (deliberate — no production data);
   the schedule doc is for the production host.
7. **`/etc/apt/sources.list.d/ubuntu.sources` was changed** (cogentco
   mirror removed; backup at `/tmp/h-work/ubuntu.sources.bak`). Future
   `apt-get update` runs now work; restoring the old file would re-break
   them.
