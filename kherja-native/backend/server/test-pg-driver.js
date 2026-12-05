// BUBU backend — PostgreSQL driver verification (Phase 8).
//
// Verifies the production Postgres driver (db.js + pgwire.js +
// pg-worker.js) directly, without HTTP: fresh-DB migration, existing-DB
// migration, SQLite -> Postgres migration of the live database, numeric /
// timestamp round-trips, FK / UNIQUE / CHECK enforcement, idempotency,
// transactions (commit / rollback / mid-transaction error recovery via
// savepoints), boolean + rowid + LIKE normalisation, and the fail-closed
// startup guards (spawned server.js children).
//
// Usage (from backend/server/):
//   DB_DRIVER=postgres DATABASE_URL='postgresql://user:pass@127.0.0.1:5432/bubu_phase8_driver' \
//     node test-pg-driver.js
// The DATABASE_URL database is a SCRATCH database: it is dropped and
// recreated by this script. Never point it at a real database.
// Exit 0 only when every case passes.
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { spawnSync } = require('node:child_process');
const { DatabaseSync } = require('node:sqlite');

const DATABASE_URL = process.env.DATABASE_URL;
if (!DATABASE_URL) {
  console.error('ABORT: set DATABASE_URL to a scratch Postgres database, e.g.\n  DATABASE_URL=\'postgresql://bubu_phase8:***@127.0.0.1:5432/bubu_phase8_driver\' node test-pg-driver.js');
  process.exit(2);
}
if ((process.env.DB_DRIVER || 'sqlite').toLowerCase() !== 'postgres') {
  console.error('ABORT: run with DB_DRIVER=postgres');
  process.exit(2);
}

const { openDb, seed, withTransaction, pinHash, pinVerify } = require('./db');
const { resetPgDatabase, dropPgDatabase, withDatabase, migrateSqliteFileToPg } = require('./pg-testutil');

let passes = 0, failures = 0;
const failedNames = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS' : 'FAIL') + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++; else { failures++; failedNames.push(name); }
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

(async () => {
  // =====================================================================
  // 1. Fresh-DB migration: empty database -> schema + seed via openDb()
  // =====================================================================
  await resetPgDatabase(DATABASE_URL);
  let db = openDb();
  // v3: the expected table set is whatever db.js builds on SQLite (canonicalSchema) — no hard-coded count to rot.
  const expectTables = Object.keys(require('./db').canonicalSchema().tables).length;
  check('fresh DB: openDb creates every table db.js defines (' + expectTables + ' incl. schema_migrations)',
    db.prepare("SELECT COUNT(*) AS c FROM information_schema.tables WHERE table_schema = 'public'").get().c === expectTables);
  check('fresh DB: schema_migrations has postgres.sql + phase8 rows',
    db.prepare('SELECT COUNT(*) AS c FROM schema_migrations').get().c >= 2);
  check('fresh DB: seed inserts demo data', seed(db) === true);
  check('fresh DB: seed users present (admin/super_admin + rider + driver)',
    db.prepare('SELECT COUNT(*) AS c FROM users').get().c === 3
    && db.prepare("SELECT role FROM users WHERE phone = '+213555000000'").get().role === 'super_admin');
  check('fresh DB: seed ride 850 DA + parcel 450 DA',
    db.prepare('SELECT fare_dzd FROM rides').get().fare_dzd === 850
    && db.prepare('SELECT price_dzd FROM parcels').get().price_dzd === 450);
  check('fresh DB: seed ledger has 5 transactions, SUM = -322.5 DA (rider -1300 + driver +1105 + commission -127.5)',
    db.prepare('SELECT COUNT(*) AS c FROM transactions').get().c === 5
    && db.prepare('SELECT COALESCE(SUM(amount_dzd),0) AS s FROM transactions').get().s === -322.5);
  check('fresh DB: seed() is a no-op the second time', seed(db) === false);
  check('fresh DB: revoked_access_tokens table exists (P6)',
    db.prepare("SELECT COUNT(*) AS c FROM information_schema.tables WHERE table_name = 'revoked_access_tokens'").get().c === 1);
  check('fresh DB: users.token_version exists, default 0',
    db.prepare('SELECT token_version FROM users LIMIT 1').get().token_version === 0);

  // =====================================================================
  // 2. Numeric / timestamp / boolean round-trips
  // =====================================================================
  const uid = '00000000-0000-4000-8000-000000000001';
  db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, average_rating, ratings_count, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)")
    .run(uid, '+213555000101', 'Round Trip', 'rider', 'active', 'fr', 4.55, 7, '2026-11-29T16:25:17.305Z', '2026-11-29T16:25:17.305Z');
  const rt = db.prepare('SELECT average_rating, ratings_count, notifications_enabled, created_at FROM users WHERE id = ?').get(uid);
  check('round-trip: DOUBLE 4.55 stays a number', rt.average_rating === 4.55 && typeof rt.average_rating === 'number');
  check('round-trip: TIMESTAMPTZ returns the identical ISO string', rt.created_at === '2026-11-29T16:25:17.305Z', JSON.stringify(rt.created_at));
  check('round-trip: BOOLEAN default reads back as 1 (number)', rt.notifications_enabled === 1 && typeof rt.notifications_enabled === 'number');
  db.prepare('UPDATE users SET notifications_enabled = ? WHERE id = ?').run(0, uid);
  check('round-trip: boolean param 0 writes FALSE, reads back 0',
    db.prepare('SELECT notifications_enabled FROM users WHERE id = ?').get(uid).notifications_enabled === 0);
  check('round-trip: boolean literal in WHERE (is_online = 1) works',
    db.prepare('SELECT COUNT(*) AS c FROM driver_profiles WHERE is_online = 1').get().c === 1);
  check('round-trip: boolean literal in WHERE (menu_items.is_available = 1) works (regression: is_available was missing from BOOL_COLUMNS and 500\'d GET /restaurants/:id on Postgres)',
    db.prepare('SELECT COUNT(*) AS c FROM menu_items WHERE is_available = 1').get().c >= 1);
  db.prepare('INSERT INTO payments (id, reference_type, reference_id, payer_id, amount_dzd, currency, method, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)')
    .run('00000000-0000-4000-8000-000000000002', 'ride', 'x', uid, 722.5, 'DZD', 'cash', 'paid', '2026-11-29T16:25:17.305Z', '2026-11-29T16:25:17.305Z');
  const money = db.prepare('SELECT amount_dzd, COALESCE(SUM(amount_dzd),0) AS s FROM payments WHERE payer_id = ? GROUP BY amount_dzd').get(uid);
  check('round-trip: NUMERIC(12,2) 722.50 reads back as number 722.5, SUM is exact',
    money.amount_dzd === 722.5 && money.s === 722.5, JSON.stringify(money));
  check('round-trip: commission NUMERIC(5,4) 0.15 stays exact',
    db.prepare('SELECT commission_rate FROM platform_config').get().commission_rate === 0.15);
  check('round-trip: date(created_at) uses UTC (seed users share today, no TZ shift)',
    db.prepare('SELECT COUNT(*) AS c FROM users WHERE date(created_at) = ?').get(new Date().toISOString().slice(0, 10)).c >= 3);
  check('round-trip: date() of a fixed UTC timestamp is its UTC date, not the local date',
    db.prepare("SELECT COUNT(*) AS c FROM users WHERE date(created_at) = ? AND phone = ?").get('2026-11-29', '+213555000101').c === 1);
  check('normalisation: LIKE is case-insensitive like SQLite',
    db.prepare("SELECT COUNT(*) AS c FROM users WHERE full_name LIKE ?").get('%samira%').c === 1);
  check('normalisation: rowid orders like SQLite (bubu_chats ORDER BY rowid)',
    (() => {
      db.prepare('INSERT INTO bubu_chats (id, user_id, role, message, language, created_at) VALUES (?,?,?,?,?,?)')
        .run('00000000-0000-4000-8000-000000000003', uid, 'user', 'first', 'ar', '2026-11-29T16:25:17.000Z');
      db.prepare('INSERT INTO bubu_chats (id, user_id, role, message, language, created_at) VALUES (?,?,?,?,?,?)')
        .run('00000000-0000-4000-8000-000000000004', uid, 'user', 'second', 'ar', '2026-11-29T16:25:17.000Z');
      const rows = db.prepare('SELECT message FROM bubu_chats WHERE user_id = ? ORDER BY created_at DESC, rowid DESC LIMIT 1').all(uid);
      return rows.length === 1 && rows[0].message === 'second';
    })());

  // =====================================================================
  // 3. FK / UNIQUE / CHECK enforcement (+ SQLite-style messages)
  // =====================================================================
  let e1 = null;
  try { db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)").run('00000000-0000-4000-8000-000000000005', '+213555123456', 'Dup', 'rider', 'active', 'ar', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z'); } catch (e) { e1 = e; }
  check('enforcement: duplicate phone rejected, SQLSTATE 23505, message says UNIQUE',
    !!e1 && e1.code === '23505' && String(e1.message).includes('UNIQUE'), e1 && e1.message);
  let e2 = null;
  try { db.prepare("INSERT INTO driver_profiles (id, user_id, created_at, updated_at) VALUES (?,?,?,?)").run('00000000-0000-4000-8000-000000000006', 'no-such-user', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z'); } catch (e) { e2 = e; }
  check('enforcement: FK to missing user rejected, SQLSTATE 23503',
    !!e2 && e2.code === '23503', e2 && e2.message);
  let e3 = null;
  try { db.prepare("INSERT INTO ratings (id, rater_id, target_type, target_id, stars, created_at) VALUES (?,?,?,?,?,?)").run('00000000-0000-4000-8000-000000000007', uid, 'trip', 'x', 9, '2026-11-29T00:00:00.000Z'); } catch (e) { e3 = e; }
  check('enforcement: stars=9 rejected by CHECK, SQLSTATE 23514',
    !!e3 && e3.code === '23514', e3 && e3.message);
  let e4 = null;
  try { db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)").run('00000000-0000-4000-8000-000000000008', '+213555000102', 'Wiz', 'wizard', 'active', 'ar', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z'); } catch (e) { e4 = e; }
  check('enforcement: role=wizard rejected by CHECK', !!e4 && e4.code === '23514');

  // =====================================================================
  // 4. Idempotency: scoped PK + ON CONFLICT DO NOTHING
  // =====================================================================
  const keyParams = [uid, 'POST', '/rides', 'k1', 'hash1', 201, '{"id":"r1"}', 'r1', '2026-11-29T00:00:00.000Z'];
  const ins1 = db.prepare('INSERT INTO idempotency_keys (user_id, method, path, key, request_hash, response_status, response_body, resource_id, created_at) VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT (user_id, method, path, key) DO NOTHING').run(...keyParams);
  const ins2 = db.prepare('INSERT INTO idempotency_keys (user_id, method, path, key, request_hash, response_status, response_body, resource_id, created_at) VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT (user_id, method, path, key) DO NOTHING').run(...keyParams);
  check('idempotency: first insert changes=1, replay changes=0 (no duplicate effect)',
    ins1.changes === 1 && ins2.changes === 0, `first=${ins1.changes} replay=${ins2.changes}`);
  const otherUser = db.prepare('SELECT id FROM users WHERE phone = ?').get('+213555123456').id;
  const ins3 = db.prepare('INSERT INTO idempotency_keys (user_id, method, path, key, request_hash, response_status, response_body, resource_id, created_at) VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT (user_id, method, path, key) DO NOTHING').run(otherUser, 'POST', '/rides', 'k1', 'hash1', 201, '{}', null, '2026-11-29T00:00:00.000Z');
  check('idempotency: same key for a DIFFERENT user is a separate row (scoped PK)',
    ins3.changes === 1);
  check('idempotency: duplicate request leaves exactly one row per scope',
    db.prepare('SELECT COUNT(*) AS c FROM idempotency_keys WHERE key = ?').get('k1').c === 2);

  // =====================================================================
  // 5. Transactions: commit, rollback, mid-tx error recovery, nesting
  // =====================================================================
  const txUser = '00000000-0000-4000-8000-000000000009';
  withTransaction(db, () => {
    db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
      .run(txUser, '+213555000103', 'Tx Commit', 'rider', 'active', 'ar', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z');
  });
  check('tx: withTransaction commit persists', !!db.prepare('SELECT id FROM users WHERE id = ?').get(txUser));
  let threw = false;
  try {
    withTransaction(db, () => {
      db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
        .run('00000000-0000-4000-8000-00000000000a', '+213555000104', 'Tx Rollback', 'rider', 'active', 'ar', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z');
      throw new Error('boom');
    });
  } catch (_) { threw = true; }
  check('tx: withTransaction rollback on throw (row gone)',
    threw && !db.prepare('SELECT id FROM users WHERE phone = ?').get('+213555000104'));
  // Mid-transaction UNIQUE violation, caught by the caller, tx continues.
  withTransaction(db, () => {
    db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
      .run('00000000-0000-4000-8000-00000000000b', '+213555000105', 'Tx Savepoint', 'rider', 'active', 'ar', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z');
    let dupErr = null;
    try {
      db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
        .run('00000000-0000-4000-8000-00000000000c', '+213555123456', 'Dup', 'rider', 'active', 'ar', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z');
    } catch (e) { dupErr = e; }
    if (!dupErr) throw new Error('expected duplicate-phone error inside tx');
    db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
      .run('00000000-0000-4000-8000-00000000000d', '+213555000106', 'Tx After Error', 'rider', 'active', 'ar', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z');
  });
  check('tx: savepoint recovery — writes before AND after a caught UNIQUE error both commit',
    !!db.prepare('SELECT id FROM users WHERE phone = ?').get('+213555000105')
    && !!db.prepare('SELECT id FROM users WHERE phone = ?').get('+213555000106'));
  // bubu.js runInTransaction() is not exported; it nests by try/catching
  // BEGIN (a failed BEGIN means "already in a transaction, run inside
  // it"). Test the mechanism it relies on: BEGIN inside an open
  // transaction must THROW (SQLite behaviour), so the nested call never
  // COMMITs the outer transaction early.
  withTransaction(db, () => {
    let nestedThrew = false;
    try { db.exec('BEGIN IMMEDIATE'); } catch (_) { nestedThrew = true; }
    if (!nestedThrew) throw new Error('nested BEGIN should throw like SQLite');
    db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
      .run('00000000-0000-4000-8000-00000000000e', '+213555000107', 'Tx Nested', 'rider', 'active', 'ar', '2026-11-29T00:00:00.000Z', '2026-11-29T00:00:00.000Z');
  });
  check('tx: nested BEGIN throws (bubu runInTransaction stays in the outer tx, no early COMMIT)',
    !!db.prepare('SELECT id FROM users WHERE phone = ?').get('+213555000107'));
  // Claim race pattern: atomic UPDATE ... WHERE + changes.
  const rideId = db.prepare('SELECT id FROM rides LIMIT 1').get().id;
  const profId = db.prepare('SELECT id FROM driver_profiles LIMIT 1').get().id;
  db.prepare("UPDATE rides SET status = 'searching', driver_id = NULL WHERE id = ?").run(rideId);
  const claim1 = db.prepare("UPDATE rides SET status = 'matched', driver_id = ?, updated_at = ? WHERE id = ? AND status IN ('searching','offered','counter_offered','accepted') AND (driver_id IS NULL OR driver_id = ?)")
    .run(profId, '2026-11-29T00:00:00.000Z', rideId, profId);
  const claim2 = db.prepare("UPDATE rides SET status = 'matched', driver_id = ?, updated_at = ? WHERE id = ? AND status IN ('searching','offered','counter_offered','accepted') AND (driver_id IS NULL OR driver_id = ?)")
    .run(profId, '2026-11-29T00:00:00.000Z', rideId, profId);
  check('concurrency: claim race — first claim changes=1, second changes=0',
    claim1.changes === 1 && claim2.changes === 0, `first=${claim1.changes} second=${claim2.changes}`);
  // PIN hashing still works through the driver (scrypt + legacy seed hash).
  const parcel = db.prepare('SELECT delivery_pin_hash FROM parcels LIMIT 1').get();
  check('pins: legacy seed PIN 4821 verifies, scrypt round-trips',
    pinVerify('4821', parcel.delivery_pin_hash) === true
    && pinVerify('4821', pinHash('4821')) === true
    && pinVerify('0000', pinHash('4821')) === false);
  db.close();

  // =====================================================================
  // 6. Existing-DB migration: strip P6/P7 additions, re-open, all restored
  // =====================================================================
  {
    const { PgClient, resolvePgConfig } = require('./pgwire');
    // Reopen the same DB through a raw client to simulate an "old" DB.
    const raw = new PgClient(resolvePgConfig(process.env));
    await raw.connect(10000);
    await raw.exec('ALTER TABLE documents DROP COLUMN IF EXISTS storage_key');
    await raw.exec('ALTER TABLE users DROP COLUMN IF EXISTS token_version');
    await raw.exec('DROP TABLE IF EXISTS revoked_access_tokens');
    await raw.exec("DELETE FROM schema_migrations WHERE version = 'phase8-pg-driver-001'");
    await raw.close();
  }
  db = openDb();
  check('existing DB: documents.storage_key re-added by pgMigrate',
    db.prepare("SELECT COUNT(*) AS c FROM information_schema.columns WHERE table_name = 'documents' AND column_name = 'storage_key'").get().c === 1);
  check('existing DB: users.token_version re-added by pgMigrate',
    db.prepare("SELECT COUNT(*) AS c FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'token_version'").get().c === 1);
  check('existing DB: revoked_access_tokens re-created by pgMigrate',
    db.prepare("SELECT COUNT(*) AS c FROM information_schema.tables WHERE table_name = 'revoked_access_tokens'").get().c === 1);
  check('existing DB: no data lost (seed users + ride intact)',
    db.prepare('SELECT COUNT(*) AS c FROM users').get().c >= 3
    && db.prepare('SELECT COUNT(*) AS c FROM rides').get().c >= 1);
  check('existing DB: pgMigrate is idempotent (second openDb works)',
    (() => { db.close(); db = openDb(); return db.prepare('SELECT COUNT(*) AS c FROM users').get().c >= 3; })());
  db.close();

  // =====================================================================
  // 7. SQLite -> Postgres migration of the live dev database
  // =====================================================================
  {
    const srcDb = path.join(__dirname, 'fixtures', 'pre-redesign-2026-12-02.db'); // deterministic fixture (no live DB needed)
    const copyDb = '/tmp/pg-driver-mig-src.db';
    fs.copyFileSync(srcDb, copyDb);
    const migUrl = withDatabase(DATABASE_URL, 'bubu_phase8_mig');
    await resetPgDatabase(migUrl);
    const out = migrateSqliteFileToPg(copyDb, migUrl);
    check('sqlite->pg: migrate script completes (schema + COPY + counts)',
      /OK: all \d+ tables copied and counted/.test(out), out.slice(-500));
    // Count comparison: source copy (read-only) vs migrated PG.
    const src = new DatabaseSync(copyDb, { readOnly: true });
    const srcCounts = {};
    for (const t of ['users', 'rides', 'parcels', 'payments', 'transactions', 'documents', 'otp_codes', 'refresh_tokens']) {
      try { srcCounts[t] = src.prepare(`SELECT COUNT(*) AS c FROM "${t}"`).get().c; } catch (_) { srcCounts[t] = 0; }
    }
    src.close();
    const savedUrl = process.env.DATABASE_URL;
    process.env.DATABASE_URL = migUrl;
    const migDb = openDb();
    let countsOk = true, detail = '';
    for (const [t, expected] of Object.entries(srcCounts)) {
      const got = migDb.prepare(`SELECT COUNT(*) AS c FROM "${t}"`).get().c;
      if (got !== expected) { countsOk = false; detail += `${t}: pg=${got} expected=${expected}; `; }
    }
    check('sqlite->pg: per-table row counts match the source copy', countsOk, detail || JSON.stringify(srcCounts));
    check('sqlite->pg: migrated DB boots via openDb (data present, users readable)',
      migDb.prepare('SELECT COUNT(*) AS c FROM users').get().c > 0);
    check('sqlite->pg: migrated seed ride resolves (Hydra -> Grande Poste, 850 DA)',
      migDb.prepare("SELECT fare_dzd FROM rides WHERE pickup_text LIKE '%Hydra%' AND status = 'completed'").get().fare_dzd === 850);
    migDb.close();
    process.env.DATABASE_URL = savedUrl;
    await dropPgDatabase(migUrl);
    fs.unlinkSync(copyDb);
  }

  // =====================================================================
  // 8. Fail-closed startup guards (spawned server.js children)
  // =====================================================================
  function spawnServer(env) {
    return spawnSync(process.execPath, ['server.js'], {
      cwd: __dirname,
      env: { ...process.env, ...env },
      encoding: 'utf8',
      timeout: 30000,
    });
  }
  const guardDb = '/tmp/pg-driver-guard.db';
  try { fs.unlinkSync(guardDb); } catch (_) {}
  const baseEnv = { PORT: '18099', KHERJA_DB: guardDb, TOKEN_SECRET: 'phase8-guard-test-secret-long-enough-1234' };
  {
    // DB_DRIVER must be explicitly EMPTY here: the parent process runs
    // with DB_DRIVER=postgres, and the child inherits process.env, so
    // omitting it would test the wrong thing (a postgres boot).
    const r = spawnServer({ ...baseEnv, NODE_ENV: 'production', PIN_ENC_KEY: 'k'.repeat(40), DB_DRIVER: '' });
    check('guard: NODE_ENV=production + DB_DRIVER unset refuses to start (exit 1)',
      r.status === 1 && String(r.stderr + r.stdout).includes('requires DB_DRIVER=postgres'), 'exit=' + r.status + ' out=' + (r.stderr + r.stdout).slice(0, 200));
  }
  {
    const r = spawnServer({ ...baseEnv, NODE_ENV: 'production', PIN_ENC_KEY: 'k'.repeat(40), DB_DRIVER: 'sqlite' });
    check('guard: NODE_ENV=production + DB_DRIVER=sqlite refuses to start',
      r.status === 1 && String(r.stderr + r.stdout).includes('requires DB_DRIVER=postgres'), 'exit=' + r.status);
  }
  {
    const r = spawnServer({ ...baseEnv, NODE_ENV: 'development', DB_DRIVER: 'bogus' });
    check('guard: unknown DB_DRIVER refuses to start',
      r.status === 1 && String(r.stderr + r.stdout).includes('unknown DB_DRIVER'), 'exit=' + r.status);
  }
  {
    const r = spawnServer({ ...baseEnv, NODE_ENV: 'development', DB_DRIVER: 'postgres', DATABASE_URL: 'postgresql://bubu_phase8:ph8-throwaway-9f2c@127.0.0.1:5999/bubu_phase8_driver' });
    check('guard: DB_DRIVER=postgres + unreachable Postgres fails loudly, no SQLite fallback',
      r.status === 1 && String(r.stderr + r.stdout).includes('FATAL: DB_DRIVER=postgres but the Postgres connection failed')
      && !fs.existsSync(guardDb), 'exit=' + r.status + ' sqlite-file-created=' + fs.existsSync(guardDb));
  }
  {
    const r = spawnServer({ ...baseEnv, NODE_ENV: 'development', DB_DRIVER: 'postgres', DATABASE_URL: 'postgresql://bubu_phase8:wrong-password@127.0.0.1:5432/bubu_phase8_driver' });
    check('guard: DB_DRIVER=postgres + wrong password fails loudly',
      r.status === 1 && String(r.stderr + r.stdout).includes('FATAL: DB_DRIVER=postgres but the Postgres connection failed'), 'exit=' + r.status);
  }
  {
    const r = spawnServer({ ...baseEnv, NODE_ENV: 'development', DB_DRIVER: 'postgres', DATABASE_URL: '', PGDATABASE: '' });
    check('guard: DB_DRIVER=postgres + no DATABASE_URL/PGDATABASE fails loudly',
      r.status === 1 && String(r.stderr + r.stdout).includes('no Postgres is configured'), 'exit=' + r.status);
  }
  try { fs.unlinkSync(guardDb); } catch (_) {}

  console.log('\nPASSED ' + passes + ' / ' + (passes + failures));
  if (failures) { console.log('FAILURES:'); for (const n of failedNames) console.log('  - ' + n); }
  console.log(failures === 0 ? 'PG DRIVER TEST: ALL PASS' : 'PG DRIVER TEST: ' + failures + ' FAILURE(S)');
  process.exit(failures === 0 ? 0 : 1);
})().catch((e) => {
  console.error('PG DRIVER TEST ERROR', e);
  process.exit(1);
});
