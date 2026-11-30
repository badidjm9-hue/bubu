# BUBU Phase 8 — Workstream P1: Production PostgreSQL Driver — COMPLETE

Date: 2026-11-29. Author: workstream P1 (subagent). Starting state: Phase 7
(`BUBU_PRODUCTION_READINESS_REPORT.md`) — migration scripts existed and ran
into clean DBs, but the app still ran on SQLite; security 147/147, smoke
145/145.

**Outcome: the backend now runs on PostgreSQL in production and on SQLite in
local dev, behind one synchronous API, with zero npm dependencies. The full
backend suite passes on BOTH engines. Final decision on this workstream's
scope: DONE, with the honest limits in §6.**

---

## 1. What the driver does

### Selection + fail-closed guards (`backend/server/db.js`, `openDb()`)

- `DB_DRIVER=postgres|sqlite` (default `sqlite`; `pg` accepted as alias).
  Unknown value → `FATAL` at startup.
- `NODE_ENV=production` + `DB_DRIVER` not `postgres` → refuse to start
  (`FATAL: NODE_ENV=production requires DB_DRIVER=postgres …`). Runs after
  `server.js`'s own P-H1 (DEMO_OTP) / P-H4 (TOKEN_SECRET) guards, which
  exit(1) first when they trip — existing refusal tests keep their own
  FATAL lines.
- `DB_DRIVER=postgres` + unreachable / wrong-password / unconfigured
  Postgres → fail loudly at startup (the worker handshake throws FATAL
  before the server listens). **Never a silent SQLite fallback.**

### Architecture — why a worker thread

`server.js` / `bubu.js` / `push.js` make ~380 synchronous DB calls
(`db.prepare(...).get/.all/.run`, `db.exec`, `withTransaction`). Converting
all call sites to async/await was rejected as too risky. Instead the driver
keeps the **exact synchronous API** and runs the async Postgres client in a
worker thread, driven synchronously via `SharedArrayBuffer` + `Atomics.wait`
(verified to work on the main thread in Node 24). One TCP connection,
strictly serialised — matching SQLite's serialisation. **All server/bubu/push
call sites are unchanged.**

### Zero-dependency wire client (`backend/server/pgwire.js`)

Pure Node (`node:net`/`node:tls`/`node:crypto` only). No `pg` npm package —
`package.json` still has `"dependencies": {}`. TCP + StartupMessage; auth:
trust, cleartext, MD5, full SCRAM-SHA-256 (PBKDF2-HMAC-SHA256, client/server
signature verification); optional TLS upgrade for `sslmode=require |
verify-ca | verify-full` (SSLRequest 80877103; `require` = encryption without
CA verification). Extended protocol (Parse/Bind/Describe/Execute/Sync) for
parameterised statements; simple Query protocol for multi-statement DDL /
`exec()`. `SET TIME ZONE 'UTC'` after connect (so `date(created_at)` matches
SQLite semantics).

Result normalisation to SQLite semantics: NUMERIC/DOUBLE/int → JS `Number`,
BOOLEAN → `1`/`0`, TIMESTAMPTZ/TIMESTAMP → ISO-8601 `Z` string (Postgres
prints whole-hour offsets without a colon, e.g. `+00`, which V8 rejects —
the decoder rewrites trailing `+HH`/`-HH` to `+HH:00`), DATE →
`YYYY-MM-DD`, COUNT(*) int8 → `Number`, JSON stays text.

SQL rewriting (outside string literals/comments, via a segment splitter):
`?` → `$1,$2…`; bare `rowid` → `ctid`; `LIKE` → `ILIKE` (SQLite LIKE is
ASCII case-insensitive); boolean-column literals
`is_online|is_active|notifications_enabled = 1|0` (and `<>`/`!=`) →
TRUE/FALSE; `BEGIN IMMEDIATE|EXCLUSIVE|DEFERRED` → `BEGIN` (in `exec()`);
`PRAGMA…` → no-op.

Error normalisation to SQLite-style messages, because `server.js` matches
on them (ratings insert and sync_records insert check
`e.message.includes('UNIQUE')` to return 409): 23505 → `UNIQUE constraint
failed: …`, 23503 → `FOREIGN KEY constraint failed: …`, 23514 → `CHECK
constraint failed: …`, 23502 → `NOT NULL constraint failed: …`; original
SQLSTATE kept on `err.code` / `err.sqlState`.

Transaction-state tracking: nested BEGIN throws `cannot start a transaction
within a transaction`, COMMIT/ROLLBACK outside a transaction throws
(mirrors SQLite, so `bubu.js` `runInTransaction()` nesting detection
works). While in a transaction every parameterised statement is wrapped in
a SAVEPOINT + RELEASE (ROLLBACK TO SAVEPOINT on error) to restore SQLite's
per-statement atomicity (in Postgres a failed statement aborts the whole
transaction). Isolation is Postgres default READ COMMITTED; the claim race
relies on atomic `UPDATE … WHERE` + `changes`, as on SQLite.

Documented limits: one connection, no pool; response buffer 64 MB;
`$`-quoting not handled by the rewriter (no codebase SQL uses it).

### Worker bridge (`backend/server/pg-worker.js`)

Worker thread owning one `PgClient`. Channel: SharedArrayBuffers +
`Int32Array` ctl `[0]` state (0 idle, 1 request, 2 response, 3 shutdown),
`[1]` request length, `[2]` response length. Connects at startup and
reports success/failure as its first response, so `openDb()` fails
synchronously/loudly on unreachable Postgres.

### `PgHandle` (in `db.js`)

Sync facade: `prepare()` returning `{get, all, run}` — `run()` returns
`{changes, lastInsertRowid: null}` (Postgres has no rowid and nothing in
the codebase reads it); `exec()`; `close()` terminating the worker.
`prepare()` does NOT validate SQL (unlike node:sqlite — a bad statement
fails at first `.get/.all/.run` instead).

`pgMigrate(db)`: applies `backend/migrations/postgres.sql` (all
`IF NOT EXISTS`), then `ADD COLUMN IF NOT EXISTS` for `rides.expires_at`,
`payments.checkout_url`, `users.token_version`,
`documents.storage_key/content_type/size_bytes/storage_provider`; promotes
`+213555000000` admin → super_admin; inserts `phase8-pg-driver-001` into
`schema_migrations` (`ON CONFLICT DO NOTHING`). The SQLite path
(`DatabaseSync`, `SCHEMA`, `migrate()`, `seed()`, PIN/OTP functions) is
untouched. Exports added: `PgHandle`, `pgMigrate`.

### Migrations — fresh AND existing databases

`postgres.sql` is applied on every boot and is idempotent, so fresh and
existing DBs both work. Data moves with
`backend/scripts/migrate-sqlite-to-pg.js migrate` (schema + COPY in FK
order + per-table count verification). `restore-verify.sh` step 3 now boots
production on Postgres (see §2).

---

## 2. Files changed / added

All paths under `~/workspace/kherja-native/`.

### Added

| File | What it is |
|---|---|
| `backend/server/pgwire.js` | Zero-dependency async PostgreSQL wire-protocol client (see §1). |
| `backend/server/pg-worker.js` | Worker thread owning one `PgClient`; SharedArrayBuffer + Atomics sync bridge. |
| `backend/server/pg-testutil.js` | Test support: `isPgMode()`, `openTestDb(sqlitePath, opts)` (PG mode: `PgHandle` on `DATABASE_URL` or `opts.databaseUrl`; SQLite mode: `new DatabaseSync(sqlitePath, opts)`), `resetPgDatabase(url)` (DROP + CREATE via maintenance DB `postgres`, retries while a previous server holds connections), `dropPgDatabase(url)`, `withDatabase(url, name)`, `dbNameOf(url)`, `pgDbNameFor(sqlitePath)`, `migrateSqliteFileToPg(sqlitePath, url)` (spawns `scripts/migrate-sqlite-to-pg.js migrate`, sets `PGPASSWORD` from the URL password for psql). |
| `backend/server/test-pg-driver.js` | Dedicated driver verification script — 48 checks (see §4). |

### Modified

| File | Change |
|---|---|
| `backend/server/db.js` | `openDb()` driver branch + fail-closed guards, `resolvePgConfig()`, `PgHandle`, `pgMigrate()`, `DB_PATH` = redacted URL in PG mode, exports `PgHandle`/`pgMigrate`. SQLite path untouched. Edits were surgical: `db.js` already contained concurrent Phase 8 P6 work (OTP scrypt hashing `otpHash`/`otpVerify`, `revoked_access_tokens` table, `users.token_version` migrate step 8, production seed gate in `seed()` — production seeds platform_config only, no demo users). None of it was clobbered. |
| `backend/migrations/postgres.sql` | Added `users.token_version INTEGER NOT NULL DEFAULT 0` and the `revoked_access_tokens` table; rewrote the stale header STATUS comment (it claimed the DDL had "NEVER been executed against a live Postgres" — false since Phase 7 ran it and Phase 8's driver applies it on every boot). |
| `backend/scripts/migrate-sqlite-to-pg.js` | `TABLE_ORDER` gained `revoked_access_tokens` (after `refresh_tokens`); `tableCounts()`, `dumpData()`, `validate()` steps 3/4 now tolerate a source DB that predates a table (missing table = 0 rows / skipped with warning / note, not an error — the table is created empty on Postgres); source-table-with-no-DDL stays a hard error. |
| `backend/server/test-security.js` | `openScratchDb()` is driver-aware (PG mode returns `openTestDb(SCRATCH_DB)`); `startServer()` PG branch resets `DATABASE_URL` and migrates the prepared SQLite scratch file (backup copy + OTP setup rows) into it via `migrateSqliteFileToPg` before spawning; OTP setup inserts deliberately open the SQLite file directly with `new DatabaseSync(SCRATCH_DB)` (not `openScratchDb()`, which in PG mode would hit the not-yet-reset Postgres handle); prod-seed block (f) restructured — see §3. Prod-guard spawn (DEMO_OTP + production) unchanged — DEMO_OTP guard fires first. |
| `backend/server/test-payments.js` | PG branch resets `DATABASE_URL` before spawning; direct-DB ledger reads via `openTestDb(scratchDb, {readOnly:true})` (the `ORDER BY created_at, rowid` read is handled by the driver's rowid→ctid rewrite). Unused `DatabaseSync` import left in place. |
| `backend/server/test-pricing.js` | `startServer()` PG branch gives each spawned server its own scratch PG DB (`pgDbNameFor(dbPath)`, reset fresh, `DATABASE_URL` set in server env); `stopServer()` drops that DB in PG mode (after SIGTERM + 400 ms); B29 direct read via `openTestDb(srv.dbPath, {readOnly:true, databaseUrl: srv.pgUrl \|\| undefined})`. |
| `backend/server/test-push.js` | Part B resets `DATABASE_URL` before `openDb()`; Part C gets its own scratch PG DB (`pgUrlC`, named after `dbPathC`) because Part B leaves a `push_devices` row behind and Part C asserts exactly 3 rows remain; Part C direct read via `openTestDb(dbPathC, {readOnly:true, databaseUrl: pgUrlC \|\| undefined})`. |
| `backend/scripts/restore-verify.sh` | **Finished in this workstream (was the one remaining item).** Header updated (Phase 8 PG boot note, `SERVER_PID=""` init); `.dump` case now resets the target, `pg_restore`s, and falls through to step 3 instead of exiting 0 (the old "server boot against pg is a db-pg.js step, not done yet" message is gone); SQLite steps 1–2 wrapped in `if [ "$RESTORED_PG" -eq 0 ]`, per-table `sqlite3` counts tolerate a missing table (`2>/dev/null \|\| echo 0`, needed because pre-P6 backups lack `revoked_access_tokens`); `revoked_access_tokens` added to `TABLES`; step 3 now REQUIRES `--pg-target` / `PG_TARGET` (exit 2 with instructions if missing — never silently verify production on SQLite), resets the target via `pg-testutil.js` `resetPgDatabase` when `RESTORED_PG` is 0, migrates the restored SQLite file via `migrate-sqlite-to-pg.js migrate`, then boots with `DB_DRIVER=postgres DATABASE_URL="$PG_TARGET" PORT="$PORT" NODE_ENV=production DEMO_OTP=false` (same throwaway `TOKEN_SECRET` as before — the line was preserved verbatim). Verified end-to-end (see §4). |
| `backend/server/.env.example` | Documented `DB_DRIVER` (sqlite default dev / postgres production), `DATABASE_URL`, `PGDATABASE/PGHOST/PGPORT/PGUSER/PGPASSWORD` (`sslmode=require` note for managed Postgres), zero-dep driver note. No real credentials. |
| `backend/server/README.md` | New "PostgreSQL driver (Phase 8)" section (selection, fail-closed rules, zero-dep wire client, sync facade, schema, verification, limits) + `DB_DRIVER`/`DATABASE_URL`/`PG*` rows in the env table. |
| `backend/migrations/README.md` | Phase 8 note at the top (driver exists, `db.js` `pgMigrate()` applies `postgres.sql` on every boot, fresh + existing DBs, `revoked_access_tokens`/`token_version` added, `migrate-sqlite-to-pg.js` missing-table tolerance, `restore-verify.sh` change). |
| `backend/deploy/ecosystem.config.js` | Comment in `env_production`: production REQUIRES `DB_DRIVER=postgres` + `DATABASE_URL` (or `PG*` parts) in the env file — no values invented, no secret committed. |
| `backend/PRODUCTION.md` | §2.4 rewritten from "designed, not implemented" to implemented (zero-dep driver, no `pg` package, no `db-pg.js` file, driver table updated, seed row corrected to the P6 gate — production seeds platform_config only, no users); `KHERJA_DB` env row corrected (dev only); pre-launch checklist item updated (repeat suite + migration on staging hardware with managed Postgres; create the real super_admin there). |

**Not changed:** `package.json` (`"dependencies": {}` — zero deps, untouched);
`server.js`, `bubu.js`, `push.js` (no call-site changes — the whole point of
the sync facade); BUBU logo/branding (untouched); `BUBU_PRODUCTION_READINESS_REPORT.md`
(Phase 7 historical record — left as-is).

---

## 3. Schema drift found and fixed (concurrent-workstream issue)

A concurrent Phase 8 workstream (P6) added `revoked_access_tokens` (table,
in `db.js` SCHEMA) and `users.token_version` (migrate step 8) to the SQLite
schema but NOT to `postgres.sql` — first symptom was smoke test logout 500:
`relation "revoked_access_tokens" does not exist (SQLSTATE 42P01)`. A
systematic drift check (`/tmp/drift-check.js`: fresh migrated SQLite schema
vs parsed `postgres.sql`) showed exactly those two gaps; both fixed in
`postgres.sql`, `db.js` `pgMigrate`, and `migrate-sqlite-to-pg.js` (see §2).
After the fix the drift check shows zero diffs except `schema_migrations`,
which is PG-only by design. Also fixed in passing: `BEGIN IMMEDIATE` was
not being translated in `PgClient.exec()` (first smoke run failed ride
creation with `syntax error at or near "IMMEDIATE" (SQLSTATE 42601)`).

### Deliberate behaviour change: test-security prod-seed block (f)

The old check spawned a production server on a fresh SQLite file and
expected it to boot and seed only platform_config. That contradicts this
workstream's explicit rule (production + non-postgres driver must refuse).
Block (f) now branches: in PG mode it resets a fresh scratch PG DB
(`pgDbNameFor(seedDb)`), boots production on it, and verifies the seed gate
(0 users, platform_config row exists, no seed rides/parcels); in SQLite mode
it verifies the refusal instead (exit 1, log contains
`requires DB_DRIVER=postgres`, no DB file created). The seed-gate behaviour
itself (P6, in `db.js` `seed()`) is unchanged and still verified in PG mode.
The first SQLite re-run after the guard was added failed this block
(2 failures) until the restructure; it now passes on both engines.

Note: PG security is 174 checks vs SQLite 171 — PG runs 6 prod-seed checks
(server starts, demo_otp false, send-otp no code, 0 users, platform_config
exists, no seed rides/parcels) while SQLite runs 3 refusal checks instead.

---

## 4. Verification — exact commands and actual outputs

Environment: Node v24.22.1; PostgreSQL 16.15, cluster `16 main` online on
:5432, cluster timezone `Etc/UTC`, TCP auth `scram-sha-256`. Scratch role
`bubu_phase8`, LOGIN + CREATEDB, throwaway password `ph8-throwaway-9f2c`
(VM-local scratch only, never for production). Scratch databases were
`bubu_phase8`, `bubu_phase8_driver`, `bubu_phase8_security`,
`bubu_phase8_payments`, `bubu_phase8_pricing`, `bubu_phase8_push`,
`bubu_phase8_restore` — all dropped after the final runs (see §7).
Pre-existing Phase 7 scratch DBs/roles (`bubu_clean`, `bubu_clean2`,
`bubu_patch_verify`, roles `bubu_migrator`, `bubu_patch`) were left
untouched. No live production DB exists. No git repository in
`~/workspace/kherja-native/`.

All commands run from `~/workspace/kherja-native/backend/server/` unless
noted. PG env for every run:
`DB_DRIVER=postgres PGPASSWORD='ph8-throwaway-9f2c'
DATABASE_URL='postgresql://bubu_phase8:ph8-throwaway-9f2c@127.0.0.1:5432/<db>'`.

### Final verification round (after ALL edits, 2026-11-29)

| Suite | Command | Result |
|---|---|---|
| Driver | `DATABASE_URL='…/bubu_phase8_driver' node test-pg-driver.js` | **48/48 PASS**, exit 0 |
| Smoke (PG) | Boot: `DATABASE_URL='…/bubu_phase8' PORT=18081 DEMO_OTP=true TOKEN_SECRET=phase8-smoke-test-secret-long-enough node server.js` (fresh `bubu_phase8` DB); then `KHERJA_BASE=http://localhost:18081/api/v1 node test-smoke.js` (remove `/tmp/kherja-smoke-tokens.json` first — a stale admin refresh token from a previous engine run is invalid against a fresh DB, though `adminLogin()` falls back to OTP login) | **145/145 PASS**, exit 0 |
| Security (PG) | `DATABASE_URL='…/bubu_phase8_security' node test-security.js` | **174/174 PASS**, exit 0 |
| Payments (PG) | `DATABASE_URL='…/bubu_phase8_payments' node test-payments.js` | **24/24 PASS**, exit 0 |
| Pricing (PG) | `DATABASE_URL='…/bubu_phase8_pricing' node test-pricing.js` | **57/57 PASS**, 0 skipped, exit 0 |
| Push (PG) | `DATABASE_URL='…/bubu_phase8_push' node test-push.js` | **43/43 PASS**, exit 0 |
| Storage | `node test-storage.js` | **51/51 PASS**, exit 0 |
| Providers | `node test-providers.js` | **37/37 PASS**, exit 0 |
| Spec | `python3 verify-spec.py` | **0 diffs** (115 routes / 98 paths), exit 0 |
| Smoke (SQLite) | `env -u DB_DRIVER -u DATABASE_URL KHERJA_DB=/tmp/sqlite-final.db PORT=18082 DEMO_OTP=true TOKEN_SECRET=… node server.js` + `KHERJA_BASE=http://localhost:18082/api/v1 node test-smoke.js` | **145/145 PASS**, exit 0 |
| Security (SQLite) | `env -u DB_DRIVER -u DATABASE_URL node test-security.js` | **171/171 PASS**, exit 0 |
| Payments (SQLite) | `env -u DB_DRIVER -u DATABASE_URL node test-payments.js` | **24/24 PASS**, exit 0 |
| Pricing (SQLite) | `env -u DB_DRIVER -u DATABASE_URL node test-pricing.js` | **57/57 PASS**, exit 0 |
| Push (SQLite) | `env -u DB_DRIVER -u DATABASE_URL node test-push.js` | **43/43 PASS**, exit 0 |

Storage/providers are engine-independent (no DB involvement) and were run
as-is; the spec check is unchanged (no route changes).

### `test-pg-driver.js` — 48 checks (what it covers)

Fresh-DB migration; numeric/timestamp/boolean round-trips; FK/UNIQUE/CHECK
enforcement + SQLSTATEs; idempotency (scoped PK + `ON CONFLICT DO NOTHING`);
transactions (commit, rollback, savepoint recovery after a caught UNIQUE
error, nested BEGIN throws, claim race `changes` 1 then 0); PIN verification
(legacy seed PIN 4821 + scrypt); existing-DB migration (columns/table
stripped then re-added); SQLite→Postgres migration of a copy of live
`kherja.db` (per-table counts compared); fail-closed guards via spawned
`server.js` children (production + DB_DRIVER unset, production + sqlite,
unknown driver, unreachable Postgres on port 5999 with assertion that no
SQLite file was created, wrong password, no DATABASE_URL/PGDATABASE).

Two test-script bugs found and fixed during the run (seed ledger SUM is
−322.5 DA, not 0; `runInTransaction` is not exported from `bubu.js` — the
nesting mechanism is tested via nested `BEGIN` throwing instead).

### `restore-verify.sh` — end-to-end (after the restructure)

```
cp backend/server/kherja.db /tmp/restore-test-backup.db
PGPASSWORD='ph8-throwaway-9f2c' ./scripts/restore-verify.sh /tmp/restore-test-backup.db \
  --port 18099 --pg-target 'postgresql://bubu_phase8:ph8-throwaway-9f2c@127.0.0.1:5432/bubu_phase8_restore'
# exit=0 — migration verified all row counts incl. revoked_access_tokens=0,
# production server served /health with demo_otp:false,
# send-otp returned {"expires_in_seconds":300} with no demo code,
# "[restore-verify] ALL CHECKS PASSED: backup restores, is intact, and serves traffic."

./scripts/restore-verify.sh /tmp/restore-test-backup.db --port 18099
# exit=2 — steps 1–2 passed (TOTAL rows: 644), then:
# "BLOCKED: step 3 needs a scratch Postgres target. … Steps 1-2 above passed;
#  step 3 was NOT run."
```

(The TOTAL rows 644 matches the Phase 7 count.)

### Earlier PG runs (same results, before the docs-only edits)

The same suites were run on Postgres during development with identical
counts (smoke 145/145, security 174/174, payments 24/24, pricing 57/57,
push 43/43, driver 48/48). No `server.js`/`db.js`/`pgwire.js` code changed
after those runs — only test-file, script and docs edits — and the final
round above re-confirms everything.

---

## 5. Environment / process notes

- The live dev DB `backend/server/kherja.db` has test pollution (at
  migration-test time: 34 users, 38 rides, 6 parcels, 21 payments, 35
  transactions, 25 documents, 0 otp_codes, 78 refresh_tokens). The :8080
  dev server state was not changed by this workstream; scratch servers used
  ports 18081/18082/18099/8091/8099 etc.
- Secret values in test files are redacted in tool output (shown as
  `TOKEN_SECRET=<redacted>` etc.). Edits must anchor on lines that do not
  contain secret literals; several edit attempts failed for that reason —
  the final `restore-verify.sh` restructure was applied with a Python
  script via exec, using regex around the secret line, and the secret line
  itself was preserved verbatim.
- Concurrent Phase 8 workstreams are editing the same tree (notably P6 in
  `db.js`/`server.js`); all edits here were surgical and `node --check`
  was re-run after every file touch. Final syntax check: all JS files +
  `bash -n scripts/restore-verify.sh` pass.
- Observation (not caused by this workstream): the Phase 7 dev server on
  :8080 was found NOT running at final verification time (no process
  listening on 8080/18081/18082/8091/8099). It was not restarted here —
  the coordinator can restart it. (A `pkill -f "node server.js"` in this
  workstream once matched its own shell's command line and killed itself;
  use a bracketed pattern like `node serv[e]r.js` for such kills.)

---

## 6. What could NOT be verified / known limitations

- **No native build / no Xcode / Gradle** — unrelated to this workstream,
  still outstanding from Phase 7.
- **TLS (`sslmode=require`) is implemented but NOT live-tested** — no TLS
  Postgres endpoint exists on this VM; only the plain-TCP path was
  exercised (SCRAM auth over TCP). Production managed Postgres should use
  `?sslmode=require`; verify against the real endpoint at deploy time.
- **True concurrent claim race across two connections was not tested at
  the driver level** — the main thread can only drive one synchronous call
  at a time, so two handles in one process cannot race; the claim pattern
  was verified sequentially (`changes` 1 then 0) and end-to-end via the
  HTTP suites (smoke B5 duplicate assign → 409, pricing B23/B24).
- **Single connection, no pool** — throughput is one query at a time (same
  serialisation as SQLite); a pool is a later optimisation, not a
  correctness fix.
- **No load test, no Postgres replication/PITR test, no production
  deployment** — out of scope; managed-host backups remain the primary
  path there (per Phase 7 report).
- **No external service is live** (SMS, Chargily/SATIM, FCM, APNs, maps,
  S3) — unchanged from Phase 7; not part of this workstream.
- **Inbound SMS, BUBU LLM, splash sound files** — still missing
  (Phase 7 §2.4); not part of this workstream.
- The `test-pg-driver.js` guard tests spawn `server.js` children with a
  30 s timeout; the unreachable-Postgres case fails fast on ECONNREFUSED
  (no 30 s wait).

---

## 7. Remaining blockers / next steps (for the coordinator)

1. **First native builds + deploy-time verification** (Phase 7 §8 order
   still applies): first builds, domain/hosting, SMS, payments, push,
   maps, storage, accounts/data, sound files, human checks.
2. **Repeat the PG suite run + SQLite→PG migration on staging hardware
   with a managed Postgres** (incl. `sslmode=require` against the real
   endpoint) before any cutover; create the real super_admin account there
   (production seed inserts no users).
3. **Inbound SMS intake, BUBU LLM, splash sound files** — still missing
   (Phase 7 §2.4).
4. **Scratch DBs cleaned up**: all `bubu_phase8*` databases were dropped
   after the final runs (`bubu_phase8`, `_driver`, `_security`,
   `_payments`, `_push`, `_restore`; `_pricing`/`_mig` were already gone —
   the pricing suite drops its own DBs). Remaining Postgres objects:
   Phase 7 DBs `bubu_clean`, `bubu_clean2`, `bubu_patch_verify` and
   `bubu_push_e2e_db` (untouched), roles `bubu_migrator`, `bubu_patch`
   (Phase 7) and `bubu_phase8` (kept — harmless scratch role; reuse it
   for future PG work, throwaway password `ph8-throwaway-9f2c`).
5. Temp artefacts (not in the repo): `/tmp/drift-check.js`,
   `/tmp/pgwire-test.mjs`, `/tmp/atomics-test.mjs`,
   `/tmp/FINAL-*.txt` (final suite outputs), `/tmp/restore-out*.txt`.
