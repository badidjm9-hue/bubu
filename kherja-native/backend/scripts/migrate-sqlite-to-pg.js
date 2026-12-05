// DEPRECATED (backend v3): predates the commission/negotiation/v3 tables (it validates against postgres.sql only). Use scripts/sqlite-to-postgres.js.
// BUBU — SQLite -> PostgreSQL migration runner (Phase 7, workstream H).
// Node.js 24, ZERO npm dependencies (node:sqlite + built-ins only).
//
// WHY THERE IS NO `pg` DRIVER HERE (deliberate, per PRODUCTION.md §2.4):
// the zero-dependency policy still holds, and there is no `pg` npm driver
// on this machine. Instead this script produces a portable SQL dump
// (schema is applied from backend/migrations/postgres.sql; data is emitted
// as PostgreSQL COPY text-format statements) and loads it with the `psql`
// command-line client when it is present. If neither a `pg` driver nor
// `psql` exists, the script says so plainly and stops — it never pretends
// a migration happened.
//
// Usage (run from the repo root, backend/ is the working dir here):
//   node scripts/migrate-sqlite-to-pg.js check [--db <sqlite-path>]
//       Report environment readiness: Node version, psql presence,
//       source DB tables + row counts. Exits 0 even when psql is missing
//       (it is a check, not a migration).
//   node scripts/migrate-sqlite-to-pg.js dump --db <sqlite-path> --out <file.sql>
//       Write a COPY-format data dump for ALL 31 tables in FK-safe
//       dependency order. The source DB is opened READ-ONLY; use a COPY of
//       kherja.db, never the live file (the script refuses a path whose
//       basename is exactly "kherja.db" unless --allow-live-db is passed).
//   node scripts/migrate-sqlite-to-pg.js validate --db <sqlite-path> --dump <file.sql>
//       Dry-run validation of a dump WITHOUT any Postgres: re-reads the
//       dump, checks statement balance, that every FK target in
//       postgres.sql exists, that every COPY row has exactly the declared
//       number of fields, and that per-table row counts match the source
//       SQLite DB. Exits non-zero on any mismatch.
//   node scripts/migrate-sqlite-to-pg.js migrate --db <sqlite-path> --database-url <url>
//       Full migration: dump -> psql applies postgres.sql -> psql loads the
//       dump -> per-table counts re-checked via psql. Requires `psql` on
//       PATH and DATABASE_URL (or --database-url). Exits 2 with a clear
//       message when psql is missing.
//   node scripts/migrate-sqlite-to-pg.js verify-counts --db <sqlite-path>
//       Print the expected per-table row counts (for manual comparison
//       against SELECT count(*) on the Postgres side).
//
// Data-type conversions (must match postgres.sql):
//   INTEGER 0/1 flag columns -> BOOLEAN ('f'/'t' in COPY text):
//     users.notifications_enabled, driver_profiles.is_online,
//     vehicles.is_active
//   REAL money columns -> NUMERIC(12,2): emitted as plain decimal text;
//     JS numbers stringify without exponent for these magnitudes.
//   TEXT ISO-8601 timestamps -> TIMESTAMPTZ: emitted verbatim.
//   NULL -> \N ; backslash/tab/newline/CR in text -> COPY escapes.
//   Empty string stays an empty (non-NULL) field.
//
// Safety: the script never writes to the source SQLite DB (opened with
// { readOnly: true }) and never touches the live :8080 server.
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync, spawnSync } = require('node:child_process');
const { DatabaseSync } = require('node:sqlite');

const HERE = __dirname;
const BACKEND_DIR = path.join(HERE, '..');
const DDL_PATH = path.join(BACKEND_DIR, 'migrations', 'postgres.sql');

// FK-safe load order. Every table appears only after every table it
// references (users first; children later). Matches the FK graph in db.js.
const TABLE_ORDER = [
  'users',
  'driver_profiles',
  'vehicles',
  'documents',
  'addresses',
  'rides',
  'ride_offers',
  'trips',
  'trip_status_events',
  'goods_deliveries',
  'parcels',
  'parcel_events',
  'payments',
  'transactions',
  'withdrawals',
  'ratings',
  'notifications',
  'push_devices',
  'support_tickets',
  'support_messages',
  'bubu_chats',
  'offline_requests',
  'idempotency_keys',
  'sync_records',
  'admin_actions',
  'staff_permissions',
  'audit_log',
  'platform_config',
  'ride_declines',
  'otp_codes',
  'refresh_tokens',
  'revoked_access_tokens', // Phase 8 (P6): logout denylist, REFERENCES users(id)
];

// SQLite INTEGER 0/1 columns that become Postgres BOOLEAN.
const BOOLEAN_COLUMNS = new Set([
  'users.notifications_enabled',
  'driver_profiles.is_online',
  'vehicles.is_active',
]);

function usage(code) {
  console.log(`Usage:
  node scripts/migrate-sqlite-to-pg.js check [--db <sqlite-path>]
  node scripts/migrate-sqlite-to-pg.js dump --db <sqlite-path> --out <file.sql>
  node scripts/migrate-sqlite-to-pg.js validate --db <sqlite-path> --dump <file.sql>
  node scripts/migrate-sqlite-to-pg.js migrate --db <sqlite-path> --database-url <postgres-url>
  node scripts/migrate-sqlite-to-pg.js verify-counts --db <sqlite-path>

Default --db is backend/server/kherja.db (refused unless --allow-live-db:
pass a COPY of the DB instead). Never point --db at the live file while the
server is running against it.`);
  process.exit(code);
}

function parseArgs(argv) {
  const out = {};
  for (let i = 0; i < argv.length; i++) {
    if (argv[i].startsWith('--')) {
      const k = argv[i].slice(2).replace(/-/g, '_');
      out[k] = argv[i + 1] && !argv[i + 1].startsWith('--') ? argv[++i] : true;
    }
  }
  return out;
}

function resolveDbPath(args) {
  const p = args.db ? path.resolve(String(args.db))
    : path.join(BACKEND_DIR, 'server', 'kherja.db');
  if (!fs.existsSync(p)) {
    console.error(`[migrate] ERROR: SQLite file not found: ${p}`);
    process.exit(1);
  }
  if (path.basename(p) === 'kherja.db' && !args.allow_live_db) {
    console.error('[migrate] REFUSING to use the live kherja.db. Copy it first, e.g.:');
    console.error('  cp backend/server/kherja.db /tmp/kherja-copy.db');
    console.error('  node scripts/migrate-sqlite-to-pg.js dump --db /tmp/kherja-copy.db --out /tmp/bubu-pg-data.sql');
    console.error('Pass --allow-live-db only if you really mean it (read-only open, but still).');
    process.exit(2);
  }
  return p;
}

function openReadOnly(dbPath) {
  return new DatabaseSync(dbPath, { readOnly: true });
}

function tableColumns(db, table) {
  return db.prepare(`PRAGMA table_info(${table})`).all().map((c) => c.name);
}

function tableCounts(db) {
  const counts = {};
  const existing = new Set(listTables(db));
  for (const t of TABLE_ORDER) {
    // Phase 8: a source DB created before a table existed (e.g. a pre-P6
    // backup has no revoked_access_tokens) counts as 0 rows, not an
    // error — the table is created empty on the Postgres side by
    // postgres.sql. A table that exists but cannot be counted still throws.
    if (!existing.has(t)) { counts[t] = 0; continue; }
    const row = db.prepare(`SELECT COUNT(*) AS c FROM "${t}"`).get();
    counts[t] = row.c;
  }
  return counts;
}

function listTables(db) {
  return db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name").all().map((r) => r.name);
}

// --- COPY text-format encoding (Postgres docs: COPY ... FROM STDIN, text) ---
function copyField(value, table, column) {
  if (value === null || value === undefined) return '\\N';
  if (BOOLEAN_COLUMNS.has(`${table}.${column}`)) {
    if (value === 1 || value === '1' || value === true) return 't';
    if (value === 0 || value === '0' || value === false) return 'f';
    throw new Error(`boolean column ${table}.${column} has non-0/1 value: ${JSON.stringify(value)}`);
  }
  if (typeof value === 'number') {
    if (!Number.isFinite(value)) throw new Error(`non-finite number in ${table}.${column}: ${value}`);
    return String(value);
  }
  return String(value)
    .replace(/\\/g, '\\\\')
    .replace(/\t/g, '\\t')
    .replace(/\n/g, '\\n')
    .replace(/\r/g, '\\r');
}

function dumpData(db, outPath) {
  const lines = [];
  lines.push('-- BUBU SQLite -> PostgreSQL data dump (COPY text format)');
  lines.push('-- Generated by backend/scripts/migrate-sqlite-to-pg.js. Load AFTER');
  lines.push('-- backend/migrations/postgres.sql, in a single transaction.');
  lines.push('-- Source DB row counts are recorded at the end for verification.');
  lines.push('BEGIN;');
  const counts = {};
  for (const table of TABLE_ORDER) {
    const cols = tableColumns(db, table);
    // Phase 8: a table missing from an older source DB (e.g. pre-P6
    // revoked_access_tokens) is skipped with a warning — it is created
    // empty on the Postgres side. It is NOT an error: no rows can exist
    // in a table the source never had.
    if (cols.length === 0) {
      console.log(`[migrate] WARNING: source DB has no table ${table} — skipping (0 rows, created empty on Postgres)`);
      counts[table] = 0;
      continue;
    }
    const rows = db.prepare(`SELECT * FROM "${table}"`).all();
    counts[table] = rows.length;
    lines.push(`-- ${table}: ${rows.length} row(s)`);
    if (rows.length === 0) continue;
    lines.push(`COPY ${table} (${cols.join(', ')}) FROM STDIN;`);
    for (const row of rows) {
      lines.push(cols.map((c) => copyField(row[c], table, c)).join('\t'));
    }
    lines.push('\\.');
  }
  lines.push('COMMIT;');
  lines.push('-- EXPECTED ROW COUNTS (from source SQLite at dump time):');
  for (const t of TABLE_ORDER) lines.push(`--   ${t}: ${counts[t]}`);
  const total = Object.values(counts).reduce((a, b) => a + b, 0);
  lines.push(`-- TOTAL: ${total} rows across ${TABLE_ORDER.length} tables`);
  fs.writeFileSync(outPath, lines.join('\n') + '\n', 'utf8');
  return { counts, total, bytes: fs.statSync(outPath).size };
}

// --- DDL structural checks (no Postgres needed) ---
function parseDdl(ddlText) {
  // Split on ';' at end of a line. No statement in postgres.sql contains a
  // ';' inside a string literal, so this is safe for this file.
  const stmts = ddlText.split(/;\s*\n/).map((s) => s.trim()).filter(Boolean);
  const tables = {}; // name -> { columns: [names], refs: [{column, targetTable}] }
  for (const s of stmts) {
    const m = s.match(/^CREATE TABLE IF NOT EXISTS (\w+)\s*\(([\s\S]*)$/);
    if (!m) continue;
    const name = m[1];
    const body = m[2];
    // Column names: lines starting with an identifier at depth 0.
    const columns = [];
    for (const line of body.split('\n')) {
      const cm = line.trim().match(/^"?([a-z_][a-z0-9_]*)"?\s+(TEXT|INTEGER|BOOLEAN|TIMESTAMPTZ|NUMERIC|DOUBLE PRECISION|PRIMARY|UNIQUE|CHECK|CONSTRAINT)\b/i);
      if (cm) columns.push(cm[1]);
    }
    const refs = [];
    for (const rm of body.matchAll(/REFERENCES\s+(\w+)\s*\(/gi)) refs.push(rm[1]);
    tables[name] = { columns, refs: [...new Set(refs)] };
  }
  return { stmts, tables };
}

function validateDump(db, dumpPath) {
  const errors = [];
  const notes = [];
  const ddlText = fs.readFileSync(DDL_PATH, 'utf8');
  const { stmts, tables } = parseDdl(ddlText);
  notes.push(`DDL: ${stmts.length} statements, ${Object.keys(tables).length} CREATE TABLEs in postgres.sql`);
  // 1. Balanced parens per statement.
  for (const s of stmts) {
    const open = (s.match(/\(/g) || []).length, close = (s.match(/\)/g) || []).length;
    if (open !== close) errors.push(`unbalanced parens (${open} vs ${close}) in statement starting: ${s.slice(0, 80)}`);
  }
  // 2. Every FK target table exists in the DDL.
  for (const [t, info] of Object.entries(tables)) {
    for (const ref of info.refs) {
      if (!tables[ref]) errors.push(`table ${t} REFERENCES missing table ${ref}`);
    }
  }
  // 3. Every source table is in the DDL and vice versa (except schema_migrations).
  const srcTables = listTables(db);
  for (const t of srcTables) if (!tables[t]) errors.push(`source table ${t} has no CREATE TABLE in postgres.sql`);
  for (const t of Object.keys(tables)) {
    if (t === 'schema_migrations') continue;
    // Phase 8: a DDL table missing from an older source DB (e.g. pre-P6
    // revoked_access_tokens) is a NOTE, not an error — dump() skips it
    // and postgres.sql creates it empty. The reverse (source table with
    // no DDL) stays a hard error: that would silently drop data.
    if (!srcTables.includes(t)) notes.push(`DDL table ${t} does not exist in source SQLite DB (created empty on Postgres)`);
  }
  // 4. Column-name sets match (SQLite source vs Postgres DDL), order-insensitive.
  // A table missing from the source entirely is skipped here (covered by
  // the step-3 note above); a table that exists must match exactly.
  for (const t of TABLE_ORDER) {
    if (!tables[t]) continue;
    const srcCols = tableColumns(db, t);
    if (srcCols.length === 0) continue;
    const ddlCols = tables[t].columns;
    const missing = srcCols.filter((c) => !ddlCols.includes(c));
    const extra = ddlCols.filter((c) => !srcCols.includes(c));
    if (missing.length) errors.push(`table ${t}: DDL missing columns ${missing.join(', ')}`);
    if (extra.length) errors.push(`table ${t}: DDL has extra columns ${extra.join(', ')}`);
  }
  // 5. Parse the dump: COPY blocks, row field counts, row counts.
  const dumpText = fs.readFileSync(dumpPath, 'utf8');
  const dumpLines = dumpText.split('\n');
  const dumpCounts = {};
  let i = 0, copyBlocks = 0;
  while (i < dumpLines.length) {
    const line = dumpLines[i];
    const cm = line.match(/^COPY (\w+) \(([^)]+)\) FROM STDIN;$/);
    if (!cm) { i++; continue; }
    copyBlocks++;
    const table = cm[1];
    const cols = cm[2].split(',').map((s) => s.trim());
    if (!tables[table]) errors.push(`dump COPYs unknown table ${table}`);
    else {
      const ddlCols = tables[table].columns;
      const unknown = cols.filter((c) => !ddlCols.includes(c));
      if (unknown.length) errors.push(`dump COPY ${table}: unknown columns ${unknown.join(', ')}`);
    }
    let rows = 0;
    i++;
    while (i < dumpLines.length && dumpLines[i] !== '\\.') {
      const fields = splitCopyLine(dumpLines[i]);
      if (fields.length !== cols.length) {
        errors.push(`dump ${table} row ${rows + 1}: ${fields.length} fields, expected ${cols.length}`);
        if (errors.length > 20) { errors.push('... (truncated, too many errors)'); break; }
      }
      rows++;
      i++;
    }
    if (i >= dumpLines.length) errors.push(`dump ${table}: COPY block never terminated with \\.`);
    dumpCounts[table] = rows;
    i++;
  }
  notes.push(`dump: ${copyBlocks} COPY blocks parsed`);
  // 6. Row counts dump vs source.
  const srcCounts = tableCounts(db);
  for (const t of TABLE_ORDER) {
    const expected = srcCounts[t], got = dumpCounts[t] || 0;
    if (expected !== got) errors.push(`row count mismatch ${t}: source=${expected} dump=${got}`);
  }
  return { errors, notes, dumpCounts, srcCounts };
}

// Split one COPY text-format line on unescaped tabs.
function splitCopyLine(line) {
  const fields = [];
  let cur = '';
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (ch === '\\' && i + 1 < line.length) { cur += line[i + 1]; i++; continue; }
    if (ch === '\t') { fields.push(cur); cur = ''; continue; }
    cur += ch;
  }
  fields.push(cur);
  return fields;
}

function findPsql() {
  const r = spawnSync('which', ['psql'], { encoding: 'utf8' });
  return r.status === 0 ? r.stdout.trim() : null;
}

function runPsql(databaseUrl, file) {
  const env = { ...process.env, PGPASSWORD: process.env.PGPASSWORD || '' };
  const r = spawnSync('psql', [databaseUrl, '-v', 'ON_ERROR_STOP=1', '-f', file], { encoding: 'utf8', env });
  return r;
}

function psqlCount(databaseUrl, table) {
  const r = spawnSync('psql', [databaseUrl, '-t', '-A', '-c', `SELECT count(*) FROM ${table};`], { encoding: 'utf8' });
  if (r.status !== 0) return null;
  return Number(r.stdout.trim());
}

// --- commands ---
function cmdCheck(args) {
  const dbPath = resolveDbPath(args);
  console.log('[migrate] Node ' + process.version);
  const psql = findPsql();
  console.log('[migrate] psql: ' + (psql || 'NOT FOUND on PATH (no PostgreSQL client installed)'));
  console.log('[migrate] pg npm driver: not used by design (zero-dependency policy); loading is via psql.');
  console.log('[migrate] DDL file: ' + DDL_PATH + (fs.existsSync(DDL_PATH) ? ' (present)' : ' (MISSING)'));
  const db = openReadOnly(dbPath);
  const tables = listTables(db);
  console.log(`[migrate] source DB: ${dbPath}`);
  console.log(`[migrate] source tables: ${tables.length} (${tables.join(', ')})`);
  const counts = tableCounts(db);
  const total = Object.values(counts).reduce((a, b) => a + b, 0);
  console.log(`[migrate] source rows total: ${total}`);
  for (const t of TABLE_ORDER) console.log(`[migrate]   ${t}: ${counts[t]}`);
  const missing = TABLE_ORDER.filter((t) => !tables.includes(t));
  if (missing.length) console.log('[migrate] WARNING: expected tables missing from source: ' + missing.join(', '));
  db.close();
  if (!psql) {
    console.log('[migrate] RESULT: dry-run only. No Postgres available on this VM —');
    console.log('[migrate]   run `dump` + `validate` to prove the export is sound, then run');
    console.log('[migrate]   `migrate` on a host with PostgreSQL (see migrations/README.md).');
  }
  return 0;
}

function cmdDump(args) {
  if (!args.out) { console.error('[migrate] ERROR: --out <file.sql> is required for dump'); process.exit(1); }
  const dbPath = resolveDbPath(args);
  const db = openReadOnly(dbPath);
  const outPath = path.resolve(String(args.out));
  const { counts, total, bytes } = dumpData(db, outPath);
  db.close();
  console.log(`[migrate] dumped ${total} rows / ${TABLE_ORDER.length} tables -> ${outPath} (${bytes} bytes)`);
  for (const t of TABLE_ORDER) console.log(`[migrate]   ${t}: ${counts[t]}`);
  console.log('[migrate] NEXT: validate with:');
  console.log(`[migrate]   node scripts/migrate-sqlite-to-pg.js validate --db ${dbPath} --dump ${outPath}`);
  return 0;
}

function cmdValidate(args) {
  if (!args.dump) { console.error('[migrate] ERROR: --dump <file.sql> is required for validate'); process.exit(1); }
  const dbPath = resolveDbPath(args);
  const dumpPath = path.resolve(String(args.dump));
  if (!fs.existsSync(dumpPath)) { console.error('[migrate] ERROR: dump file not found: ' + dumpPath); process.exit(1); }
  const db = openReadOnly(dbPath);
  const { errors, notes, dumpCounts, srcCounts } = validateDump(db, dumpPath);
  db.close();
  for (const n of notes) console.log('[migrate] ' + n);
  const total = Object.values(srcCounts).reduce((a, b) => a + b, 0);
  console.log(`[migrate] source rows: ${total}; dump rows: ${Object.values(dumpCounts).reduce((a, b) => a + b, 0)}`);
  if (errors.length === 0) {
    console.log('[migrate] VALIDATION PASSED: DDL structure, FK targets, column sets, COPY field counts and per-table row counts all match the source SQLite DB.');
    console.log('[migrate] NOTE: this validates the EXPORT only. It does NOT prove Postgres accepts the DDL — that still needs a real Postgres (see migrations/README.md).');
    return 0;
  }
  console.log(`[migrate] VALIDATION FAILED (${errors.length} error(s)):`);
  for (const e of errors) console.log('[migrate]   ERROR: ' + e);
  return 1;
}

function cmdVerifyCounts(args) {
  const dbPath = resolveDbPath(args);
  const db = openReadOnly(dbPath);
  const counts = tableCounts(db);
  db.close();
  console.log('-- Expected per-table row counts (source SQLite: ' + dbPath + ')');
  for (const t of TABLE_ORDER) console.log(`${t}: ${counts[t]}`);
  console.log(`TOTAL: ${Object.values(counts).reduce((a, b) => a + b, 0)}`);
  return 0;
}

function cmdMigrate(args) {
  const databaseUrl = args.database_url || process.env.DATABASE_URL;
  if (!databaseUrl) {
    console.error('[migrate] ERROR: no Postgres URL. Pass --database-url <url> or set DATABASE_URL.');
    console.error('[migrate]   Example: postgresql://bubu:<password>@localhost:5432/bubu');
    process.exit(1);
  }
  const psql = findPsql();
  if (!psql) {
    console.error('[migrate] CANNOT MIGRATE: `psql` is not installed on this machine and this');
    console.error('[migrate] project has no `pg` npm driver by design (zero-dependency policy).');
    console.error('[migrate] To run the migration you need ONE of:');
    console.error('[migrate]   - PostgreSQL client on this host:  apt-get install -y postgresql-client');
    console.error('[migrate]     (or the full server: apt-get install -y postgresql)');
    console.error('[migrate]   - or a host with Postgres (Render/Railway/Fly managed Postgres,');
    console.error('[migrate]     see backend/PRODUCTION.md §1e) and run this script there.');
    console.error('[migrate] The dump itself can still be produced here:');
    console.error('[migrate]   node scripts/migrate-sqlite-to-pg.js dump --db <copy-of-kherja.db> --out /tmp/bubu-pg-data.sql');
    process.exit(2);
  }
  const dbPath = resolveDbPath(args);
  const tmpDump = path.join(fs.mkdtempSync(path.join(require('node:os').tmpdir(), 'bubu-pg-')), 'data.sql');
  console.log('[migrate] psql found: ' + psql);
  console.log('[migrate] step 1/4: dumping SQLite data...');
  const db = openReadOnly(dbPath);
  const { total } = dumpData(db, tmpDump);
  db.close();
  console.log(`[migrate] dumped ${total} rows -> ${tmpDump}`);
  console.log('[migrate] step 2/4: applying schema (postgres.sql)...');
  let r = runPsql(databaseUrl, DDL_PATH);
  if (r.status !== 0) {
    console.error('[migrate] FAILED applying postgres.sql:');
    console.error(r.stderr || r.stdout);
    process.exit(1);
  }
  console.log('[migrate] schema applied.');
  console.log('[migrate] step 3/4: loading data...');
  r = runPsql(databaseUrl, tmpDump);
  if (r.status !== 0) {
    console.error('[migrate] FAILED loading data dump:');
    console.error(r.stderr || r.stdout);
    process.exit(1);
  }
  console.log('[migrate] data loaded.');
  console.log('[migrate] step 4/4: verifying row counts on Postgres...');
  const db2 = openReadOnly(dbPath);
  const expected = tableCounts(db2);
  db2.close();
  let bad = 0;
  for (const t of TABLE_ORDER) {
    const got = psqlCount(databaseUrl, t);
    const ok = got === expected[t];
    if (!ok) bad++;
    console.log(`[migrate]   ${t}: postgres=${got} expected=${expected[t]} ${ok ? 'OK' : 'MISMATCH'}`);
  }
  if (bad > 0) {
    console.error(`[migrate] MIGRATION FAILED verification: ${bad} table(s) mismatch. Do NOT cut over.`);
    process.exit(1);
  }
  console.log('[migrate] MIGRATION COMPLETE + VERIFIED: all row counts match.');
  console.log('[migrate] NEXT (manual, before cutover): re-run test-smoke.js + test-security.js');
  console.log('[migrate] against a db-pg.js build, and seed ONLY the super_admin in production.');
  return 0;
}

function main() {
  const [cmd, ...rest] = process.argv.slice(2);
  const args = parseArgs(rest);
  if (!cmd) usage(1);
  const code =
    cmd === 'check' ? cmdCheck(args)
    : cmd === 'dump' ? cmdDump(args)
    : cmd === 'validate' ? cmdValidate(args)
    : cmd === 'migrate' ? cmdMigrate(args)
    : cmd === 'verify-counts' ? cmdVerifyCounts(args)
    : usage(1);
  process.exit(code || 0);
}
main();
