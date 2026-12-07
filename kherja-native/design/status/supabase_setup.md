# BUBU on Supabase Postgres — setup (backend v3, 2026-12-05)

**Status: NOT VERIFIED against real Supabase.** No Supabase project was created, modified or contacted. What *was* verified: the Node API on a local PostgreSQL 16 (see "Evidence").
Decision (owner): keep this Node API; use Supabase **only as the Postgres database**. Supabase Auth / Storage / Realtime / Edge Functions are not used.

## Why no `pg` package
The backend stays zero-dependency: `pgwire.js` + `pg-worker.js` speak the Postgres wire protocol (SCRAM-SHA-256, TLS, extended protocol) with `node:net`/`node:tls`/`node:crypto`. It was built in Phase 8 and passes the suites below. A `pg` dependency would add supply-chain surface and a registry requirement for no functional gain here; the trade-off is that the driver is ours to maintain (one connection, serialised; no pool).

## Steps (do these yourself; nothing below was executed against Supabase)
1. **Create the project** in the Supabase dashboard (region close to Algeria, e.g. EU). Choose a strong database password (store it in your secret manager).
2. **Connection string**: Dashboard -> Connect. Use the **session pooler** (`aws-0-<region>.pooler.supabase.com:5432`, user `postgres.<project-ref>`) — works over IPv4 and keeps session state. The *direct* connection (`db.<ref>.supabase.co:5432`) is IPv6-only on most plans. Avoid the **transaction pooler (port 6543)** for now: the driver uses one long-lived connection, unnamed statements (compatible) but `SET TIME ZONE 'UTC'` is session state and is lost between transactions there.
3. **Environment on the API host** (never in git, never in a file in the repo):
   ```
   NODE_ENV=production
   DB_DRIVER=postgres
   DATABASE_URL=postgresql://postgres.<ref>:<PASSWORD>@aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require
   PGSSLROOTCERT=/etc/ssl/supabase-ca.crt        # optional but recommended: download the project's CA from Dashboard -> Database -> SSL, then use sslmode=verify-full
   TOKEN_SECRET=<openssl rand -hex 32>
   PIN_ENC_KEY=<openssl rand -hex 32>            # different from TOKEN_SECRET (required in production)
   TRUST_PROXY=true                              # behind the supplied nginx only
   ```
   `sslmode=require` encrypts but does **not** verify the certificate (libpq semantics); `verify-full` + `PGSSLROOTCERT` does. In production the server **refuses** a remote host without `sslmode=require|verify-ca|verify-full`.
4. **Schema**: nothing to run by hand. On first boot the server applies `migrations/postgres.sql` and then **reconciles with `db.js`** (`pgReconcile`): any table/column/index that db.js defines and Postgres lacks is created (additive only). `node -e` drift check: `pgSchemaDrift(db)` must return `[]` (tested by `test-pg-schema.js`). The old `postgres.sql` is a base layer; do not hand-edit it to chase db.js.
5. **First super admin**: production never seeds demo accounts. After the first boot create the operator account in the SQL editor (use your real phone; sign in with a real SMS OTP):
   ```sql
   INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at)
   VALUES (gen_random_uuid()::text, '+213XXXXXXXXX', 'Operator', 'super_admin', 'active', 'fr', now(), now());
   ```
   (An SMS provider must be configured: `SMS_PROVIDER=http` ... otherwise OTP sends answer 503 `SMS_NOT_CONFIGURED` — by design.)
6. **Move existing data** (optional, from a SQLite file): `DATABASE_URL=... node scripts/sqlite-to-postgres.js --from server/kherja.db --dry-run`, then without `--dry-run`. The target must be fresh (no users) or add `--allow-nonempty`. Row counts are verified per table; exit 1 on mismatch. The source is opened read-only.
7. **Row Level Security**: the API connects as the `postgres` role (service level) and enforces authorization itself. Supabase exposes every table in `public` through its REST/GraphQL API with the **anon/authenticated keys**, so turn RLS **on** for every table with **no policies** (deny-all for anon/authenticated). The `postgres` role bypasses RLS, so the API is unaffected:
   ```sql
   DO $$ DECLARE r record; BEGIN
     FOR r IN SELECT tablename FROM pg_tables WHERE schemaname = 'public' LOOP
       EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', r.tablename);
     END LOOP; END $$;
   ```
   Re-run after the server adds tables (a new release). Also Dashboard -> API settings: disable "Data API" if you do not need it; never ship the anon key in the apps (the apps talk to this API only). Check Dashboard -> Advisors -> Security.
8. **Backups**: Supabase daily backups (paid plans) / PITR add-on; free plans have none. Also schedule `pg_dump` from a trusted host (`backend/scripts/backup.sh` is the SQLite one; use `pg_dump --format=custom "$DATABASE_URL"`). Test a restore into a scratch project.
9. **Operations**: connection limit (one connection per API instance), `statement_timeout` is not set by the driver; monitor the Supabase dashboard for slow queries; set `RETENTION_DAYS` (default 90) for technical event purges.

## What changed in the backend for this (v3)
- `db.js`: `pgReconcile` / `pgSchemaDrift` / `canonicalSchema` (schema generated from db.js itself), production TLS guard, new tables in `V2_DDL`/`V2_COLUMNS` (shared by SQLite and Postgres so they cannot diverge).
- `pgwire.js`: `PGSSLROOTCERT`, `verify-ca` semantics.
- `scripts/sqlite-to-postgres.js`: data migration through the same driver (no psql dependency). The older `scripts/migrate-sqlite-to-pg.js` (psql COPY) predates the commission/negotiation/v3 tables and is superseded; do not use it for new data.
- Rate limits are in the database (`rate_limits`), so several API instances share them.

## Evidence (local PostgreSQL 16.15, scratch cluster; not Supabase)
- Server boots on an empty database, reconciles 5 missing tables of the old static DDL (commission_*, driver_offers, ...), idempotent on the second boot (`test-pg-schema.js`: 37 checks incl. TLS `require` / `verify-full` with and without CA, production TLS guard, drift detect + heal, migration of the pre-redesign fixture with counts, money sums and FK integrity).
- Suites run on Postgres through the HTTP API: smoke, negotiation, pin, sos, mesh, pricing-v2, commission, gender, legal, requests-v3, tester, security-v3, offline, capabilities, plus pricing, providers, payments, push, storage, commission-engine, test-pg-driver. `test-security.js`, `test-migration-*` and `test-app-split-identity.js` are SQLite-file harnesses (they copy/inspect SQLite files) and were run on SQLite only.
- Not verified: Supabase pooler behaviour, Supabase CA/hostname verification, IPv6 direct host, RLS commands on a real project, load/latency from Algeria, backup/restore on Supabase.

## Evidence addendum 2026-12-06 — BUBU AI on PostgreSQL 16 (scratch cluster, trust auth; still NOT Supabase)
- All six `test-ai-*.js` suites (conversation 37, booking 39, routine 34, night dispatch 36, notifications+memory 29, security 34) pass on Postgres 16 **and** on SQLite. The suites seed and read only through the HTTP API and `openRead()` (the driver-agnostic `PgHandle`/SQLite handle of `test-util-v3.js`); no `node:sqlite` is used any more. Run with `BUBU_TEST_PG_URL=postgresql://bubu@127.0.0.1:55432 node test-ai-<name>.js`.
- Also on Postgres 16: `test-pg-schema.js` 33/33 (the 12 new tables are generated from `db.js`), `test-pg-driver.js` 49/49 (`DB_DRIVER=postgres DATABASE_URL=… node test-pg-driver.js`), `test-security-v3.js` 54/54 (includes the sweep of the 38 new operations), plus capabilities / offline / tester / pricing (see the report).
- Postgres-sensitive SQL in the new code (rowid ordering, `COALESCE(?, …)` parameters) was rewritten earlier to portable forms; the rest (`ON CONFLICT … DO NOTHING`, conditional `UPDATE … WHERE driver_id IS NULL`, ISO-string time comparison, `LIMIT ? OFFSET ?`) ran unchanged on 16.15.
- Still not verified: real Supabase (pooler, CA/hostname verification, RLS), concurrent load on Postgres (the double-accept races were exercised with 2-3 simultaneous requests only).
- 2026-12-07: hour-independence verified on Postgres 16 (scratch, not Supabase): the six `test-ai-*.js` suites pass with the injected clock (`AI_TEST_CLOCK=true AI_TEST_NOW=<ISO>`) at 00:30, 03:00, 08:00, 12:00, 19:45, 20:15 and 23:30 Algiers, on SQLite and on Postgres (42/42 runs each).
