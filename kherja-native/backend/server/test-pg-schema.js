// Postgres schema drift + SQLite->Postgres data migration. Needs a scratch Postgres:
//   BUBU_TEST_PG_URL=postgresql://user:pw@127.0.0.1:5432 node test-pg-schema.js
// Without it the suite prints SKIPPED and exits 0 (it is NOT a pass: Postgres was not exercised).
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawnSync } = require('node:child_process');
const BASE = process.env.BUBU_TEST_PG_URL;
if (!BASE) { console.log('SKIPPED: BUBU_TEST_PG_URL not set — Postgres not exercised'); process.exit(0); }
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (!c && d !== undefined ? ' — ' + d : '')); c ? pass++ : fail++; return !!c; };
const { resetPgDatabase, dropPgDatabase } = require('./pg-testutil');
(async () => {
  const url = BASE.replace(/\/+$/, '') + '/bubu_schema_check';
  await resetPgDatabase(url);
  process.env.DB_DRIVER = 'postgres'; process.env.DATABASE_URL = url;
  const { openDb, pgSchemaDrift, pgReconcile, canonicalSchema } = require('./db');
  const log = console.log; const quiet = (f) => { console.log = () => {}; try { return f(); } finally { console.log = log; } };
  const db = quiet(() => openDb());
  const want = canonicalSchema();
  check('fresh Postgres boot: zero drift against what db.js builds on SQLite (' + Object.keys(want.tables).length + ' tables)', pgSchemaDrift(db).length === 0, pgSchemaDrift(db).join(', '));
  for (const t of ['rate_limits', 'user_consents', 'data_requests', 'commission_accruals', 'driver_offers', 'mesh_events', 'sos_alerts', 'pricing_regions', 'delivery_pin_events'])
    check('table present on Postgres: ' + t, !!db.prepare("SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = ?").get(t));
  for (const [t, c] of [['users', 'gender'], ['users', 'is_tester'], ['driver_profiles', 'gender_verified'], ['rides', 'prefer_female_driver'], ['parcels', 'client_event_id'], ['goods_deliveries', 'prefer_female_driver'], ['parcels', 'pin_length'], ['offline_requests', 'client_event_id']])
    check('column present on Postgres: ' + t + '.' + c, !!db.prepare("SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = ? AND column_name = ?").get(t, c));
  check('partial unique indexes exist (client_event_id replay safety)', !!db.prepare("SELECT 1 FROM pg_indexes WHERE indexname = 'uq_rides_client_event'").get() && !!db.prepare("SELECT 1 FROM pg_indexes WHERE indexname = 'uq_offline_client_event'").get());
  // drift is detected and healed
  db.exec('ALTER TABLE users DROP COLUMN is_tester'); db.exec('DROP INDEX uq_goods_client_event'); db.exec('DROP TABLE rate_limits');
  const d = pgSchemaDrift(db);
  check('removing a column, an index and a table is DETECTED', d.includes('missing column users.is_tester') && d.includes('missing index uq_goods_client_event') && d.includes('missing table rate_limits'), d.join(', '));
  quiet(() => pgReconcile(db));
  check('reconcile heals all of it (additive)', pgSchemaDrift(db).length === 0);
  // idempotency: a second boot changes nothing
  db.close();
  const db2 = quiet(() => openDb());
  check('second boot on the same database: still zero drift (idempotent)', pgSchemaDrift(db2).length === 0);
  // transactions + idempotency semantics on Postgres
  const { withTransaction } = require('./db');
  const id = require('node:crypto').randomUUID(), t = new Date().toISOString();
  try { withTransaction(db2, () => { db2.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)").run(id, '+213555999001', 'Tx', 'rider', 'active', 'fr', t, t); throw new Error('boom'); }); } catch (_) { /* expected */ }
  check('transaction rolls back on error (Postgres)', !db2.prepare('SELECT 1 FROM users WHERE id = ?').get(id));
  db2.prepare('INSERT INTO rate_limits (key, window_start, hits) VALUES (?,?,1) ON CONFLICT(key) DO UPDATE SET hits = rate_limits.hits + 1').run('k', 1);
  db2.prepare('INSERT INTO rate_limits (key, window_start, hits) VALUES (?,?,1) ON CONFLICT(key) DO UPDATE SET hits = rate_limits.hits + 1').run('k', 1);
  check('atomic upsert counter works on Postgres (durable rate limiter primitive)', db2.prepare('SELECT hits FROM rate_limits WHERE key = ?').get('k').hits === 2);
  db2.close();
  await dropPgDatabase(url);

  // ---- data migration: fixture SQLite -> fresh Postgres
  const migUrl = BASE.replace(/\/+$/, '') + '/bubu_schema_migrate';
  await resetPgDatabase(migUrl);
  const fx = path.join(os.tmpdir(), 'bubu-mig-' + process.pid + '.db'); fs.copyFileSync(path.join(__dirname, 'fixtures', 'pre-redesign-2026-12-02.db'), fx);
  const run = (extra) => spawnSync(process.execPath, [path.join(__dirname, '..', 'scripts', 'sqlite-to-postgres.js'), '--from', fx, ...extra], { env: { ...process.env, DATABASE_URL: migUrl, DB_DRIVER: 'postgres' }, encoding: 'utf8' });
  let r = run(['--dry-run']);
  check('dry run lists tables and writes nothing', r.status === 0 && /dry run: nothing written/.test(r.stdout) && /users\s+source=\s+9/.test(r.stdout), r.stderr.slice(-200));
  r = run([]);
  check('migration copies every table and verifies counts (exit 0)', r.status === 0 && /OK: all \d+ tables copied and counted/.test(r.stdout), r.stdout.slice(-300) + r.stderr.slice(-300));
  r = run([]);
  check('re-running against a populated target refuses (no accidental double load)', r.status === 1 && /ABORT/.test(r.stderr));
  r = run(['--allow-nonempty']);
  check('--allow-nonempty is idempotent (ON CONFLICT DO NOTHING; counts stay equal)', r.status === 0 && /OK:/.test(r.stdout), r.stdout.slice(-200));
  process.env.DATABASE_URL = migUrl;
  const m = quiet(() => openDb());
  const { DatabaseSync } = require('node:sqlite'); const s = new DatabaseSync(fx, { readOnly: true });
  const same = ['users', 'rides', 'payments', 'transactions', 'parcels', 'documents'].every((tb) => m.prepare('SELECT COUNT(*) AS c FROM ' + tb).get().c === s.prepare('SELECT COUNT(*) AS c FROM ' + tb).get().c);
  check('row counts equal on the main tables after migration', same);
  const a = s.prepare('SELECT SUM(fare_dzd) AS f, COUNT(*) AS c FROM rides').get(), b = m.prepare('SELECT SUM(fare_dzd) AS f, COUNT(*) AS c FROM rides').get();
  check('money columns survive exactly (sum of ride fares equal)', Math.abs(a.f - b.f) < 0.005 && a.c === b.c, JSON.stringify([a, b]));
  check('a migrated user keeps phone/role and the new columns have defaults (is_tester=0, gender null)', (() => { const u = m.prepare("SELECT phone, role, is_tester, gender FROM users WHERE phone = '+213555123456'").get(); return u && u.role === 'rider' && u.is_tester === 0 && u.gender === null; })());
  check('foreign keys intact: every ride rider exists', m.prepare('SELECT COUNT(*) AS c FROM rides r LEFT JOIN users u ON u.id = r.rider_id WHERE u.id IS NULL').get().c === 0);
  m.close(); s.close(); fs.rmSync(fx, { force: true });
  await dropPgDatabase(migUrl);
  // ---- production TLS guard (no Postgres needed for the refusal itself)
  const guard = spawnSync(process.execPath, ['-e', "process.env.DB_DRIVER='postgres';try{require('./db').openDb()}catch(e){console.log(e.message)}"], { cwd: __dirname, encoding: 'utf8', env: { ...process.env, NODE_ENV: 'production', DATABASE_URL: 'postgresql://u:p@db.example.supabase.co:5432/postgres' } });
  check('production + remote Postgres host without sslmode=require|verify-* refuses to connect (TLS mandatory)', /requires sslmode=require/.test(guard.stdout), guard.stdout.slice(0, 200));
  // ---- TLS modes (only when the scratch Postgres has ssl=on: BUBU_TEST_PG_CA=/path/to/server.crt)
  if (process.env.BUBU_TEST_PG_CA) {
    const { PgClient, resolvePgConfig } = require('./pgwire');
    const tryMode = async (mode, ca) => { const c = new PgClient(resolvePgConfig({ DATABASE_URL: BASE.replace(/\/+$/, '') + '/postgres?sslmode=' + mode, PGSSLROOTCERT: ca })); try { await c.connect(); const r = await c.query('select ssl from pg_stat_ssl where pid = pg_backend_pid()'); await c.close(); return (r.rows || r)[0].ssl; } catch (e) { return 'ERR:' + e.message; } };
    check('TLS sslmode=require connects encrypted', (await tryMode('require')) === 1);
    check('TLS sslmode=verify-full WITHOUT the CA is rejected (self-signed)', /ERR:.*self-signed/.test(String(await tryMode('verify-full'))));
    check('TLS sslmode=verify-full WITH PGSSLROOTCERT connects encrypted and verified', (await tryMode('verify-full', process.env.BUBU_TEST_PG_CA)) === 1);
    check('TLS sslmode=verify-ca WITH PGSSLROOTCERT connects', (await tryMode('verify-ca', process.env.BUBU_TEST_PG_CA)) === 1);
  } else console.log('NOTE: TLS mode checks skipped (set BUBU_TEST_PG_CA with an ssl=on scratch Postgres)');
  console.log('\nPG SCHEMA TESTS: ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS'));
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
