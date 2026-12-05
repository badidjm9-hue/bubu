// BUBU backend — Postgres test support (Phase 8).
//
// Lets the existing backend suites run against Postgres with minimal,
// PG-only branches (the SQLite path in every suite is untouched). The
// suites' HTTP assertions are identical on both engines; only the
// direct-DB setup/verification scaffolding goes through the driver.
//
//   openTestDb(sqlitePath, opts) — a synchronous db handle:
//       PG mode: a PgHandle on DATABASE_URL (opts.databaseUrl overrides)
//       SQLite mode: new DatabaseSync(sqlitePath, opts) (as before)
//   resetPgDatabase(databaseUrl) — DROP + CREATE the named database
//       (connects to the maintenance DB 'postgres' as the same role;
//       the role needs CREATEDB — bubu_phase8 has it). Retries while
//       a previous server still holds connections.
//   dropPgDatabase(databaseUrl) — DROP DATABASE IF EXISTS (cleanup).
//   withDatabase(databaseUrl, name) — same URL, different database.
//   pgDbNameFor(sqlitePath) — deterministic PG database name derived
//       from a suite's scratch SQLite path, e.g.
//       /tmp/kherja-pricing-18321.db -> bubu_kherja_pricing_18321_db.
//   migrateSqliteFileToPg(sqlitePath, databaseUrl) — runs
//       scripts/sqlite-to-postgres.js (schema via db.js + rows + counts).
//
// All helpers throw on failure (never pretend a reset/migration happened).
// Nothing here touches a production database: the URLs passed in are
// scratch databases created by the caller for one suite run.
'use strict';
const { spawnSync } = require('node:child_process');
const path = require('node:path');
const { DatabaseSync } = require('node:sqlite');
const { PgClient, parseDatabaseUrl } = require('./pgwire');
const { PgHandle } = require('./db');

const HERE = __dirname;
const BACKEND_DIR = path.join(HERE, '..');
const MIGRATE_SCRIPT = path.join(BACKEND_DIR, 'scripts', 'migrate-sqlite-to-pg.js');

function isPgMode() {
  return (process.env.DB_DRIVER || 'sqlite').trim().toLowerCase() === 'postgres'
    || (process.env.DB_DRIVER || '').trim().toLowerCase() === 'pg';
}

function openTestDb(sqlitePath, opts) {
  opts = opts || {};
  if (isPgMode()) {
    const url = opts.databaseUrl || process.env.DATABASE_URL;
    if (!url) throw new Error('openTestDb: DB_DRIVER=postgres but DATABASE_URL is not set');
    const { resolvePgConfig } = require('./pgwire');
    const env = { ...process.env, DATABASE_URL: url };
    return new PgHandle(resolvePgConfig(env));
  }
  const db = new DatabaseSync(sqlitePath, opts.readOnly ? { readOnly: true } : {});
  return db;
}

function maintenanceUrl(databaseUrl) {
  const cfg = parseDatabaseUrl(databaseUrl);
  return withDatabase(databaseUrl, 'postgres');
}

function withDatabase(databaseUrl, name) {
  const u = new URL(databaseUrl);
  u.pathname = '/' + encodeURIComponent(name);
  return u.toString();
}

function dbNameOf(databaseUrl) {
  return parseDatabaseUrl(databaseUrl).database;
}

function pgDbNameFor(sqlitePath) {
  const base = path.basename(String(sqlitePath)).toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '');
  const name = ('bubu_' + base).slice(0, 60).replace(/_+$/, '');
  if (!/^[a-z_]/.test(name)) throw new Error('pgDbNameFor: cannot derive a database name from ' + sqlitePath);
  return name;
}

async function pgAdminClient(databaseUrl) {
  const { resolvePgConfig } = require('./pgwire');
  const cfg = resolvePgConfig({ ...process.env, DATABASE_URL: maintenanceUrl(databaseUrl) });
  const client = new PgClient(cfg);
  await client.connect(10000);
  return client;
}

function quoteIdent(name) {
  if (!/^[A-Za-z_][A-Za-z0-9_$]*$/.test(name)) throw new Error('unsafe database name: ' + JSON.stringify(name));
  return '"' + name + '"';
}

async function resetPgDatabase(databaseUrl) {
  const name = dbNameOf(databaseUrl);
  const cfg = parseDatabaseUrl(databaseUrl);
  const client = await pgAdminClient(databaseUrl);
  try {
    for (let attempt = 1; attempt <= 10; attempt++) {
      try {
        await client.exec(`DROP DATABASE IF EXISTS ${quoteIdent(name)}`);
        break;
      } catch (e) {
        if (attempt === 10) throw e;
        await new Promise((r) => setTimeout(r, 500)); // previous server still connected
      }
    }
    await client.exec(`CREATE DATABASE ${quoteIdent(name)} OWNER ${quoteIdent(cfg.user)}`);
  } finally {
    await client.close();
  }
  return databaseUrl;
}

async function dropPgDatabase(databaseUrl) {
  const name = dbNameOf(databaseUrl);
  const client = await pgAdminClient(databaseUrl);
  try {
    for (let attempt = 1; attempt <= 10; attempt++) {
      try {
        await client.exec(`DROP DATABASE IF EXISTS ${quoteIdent(name)}`);
        return;
      } catch (e) {
        if (attempt === 10) throw e;
        await new Promise((r) => setTimeout(r, 500));
      }
    }
  } finally {
    await client.close();
  }
}

// Run the Phase 7 migration (schema + COPY + count verification) from a
// prepared SQLite file into a (fresh, empty) Postgres database. The child
// gets PGPASSWORD from the URL so psql authenticates even when the shell
// has no PGPASSWORD set.
function migrateSqliteFileToPg(sqlitePath, databaseUrl) {
  // Backend v3: uses scripts/sqlite-to-postgres.js (same code path as the server: schema by db.js, rows through the driver).
  const r = spawnSync(process.execPath, [path.join(BACKEND_DIR, 'scripts', 'sqlite-to-postgres.js'), '--from', sqlitePath],
    { encoding: 'utf8', env: { ...process.env, DB_DRIVER: 'postgres', DATABASE_URL: databaseUrl } });
  const out = (r.stdout || '') + (r.stderr || '');
  if (r.status !== 0) {
    throw new Error('sqlite-to-postgres failed for ' + sqlitePath + ' -> ' + databaseUrl + ' (exit ' + r.status + '):\n' + out.slice(-3000));
  }
  return out;
}

module.exports = {
  isPgMode, openTestDb, resetPgDatabase, dropPgDatabase,
  withDatabase, dbNameOf, pgDbNameFor, migrateSqliteFileToPg,
};
