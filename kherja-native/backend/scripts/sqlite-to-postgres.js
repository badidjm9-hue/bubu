#!/usr/bin/env node
// BUBU: copy a SQLite database (kherja.db) into Postgres using the SAME code the server uses (no psql, no extra dependency).
//   DATABASE_URL='postgresql://USER:PASSWORD@HOST:5432/DB?sslmode=require' \
//     node scripts/sqlite-to-postgres.js --from server/kherja.db [--dry-run] [--allow-nonempty]
// 1. the source is opened READ-ONLY and never modified;
// 2. the target schema is created/reconciled by db.js (pgMigrate + pgReconcile) — it cannot drift from the SQLite schema;
// 3. the target must be FRESH (no users) unless --allow-nonempty; on a fresh target the demo seed rows are removed first so the
//    source's rows win; with --allow-nonempty rows are inserted with ON CONFLICT DO NOTHING (existing rows are kept);
// 4. tables are copied in foreign-key order inside one transaction PER TABLE; counts are verified per table; exit 1 on any mismatch.
// Credentials come only from the environment (DATABASE_URL / PG*), never from files.
'use strict';
const path = require('node:path');
const { DatabaseSync } = require('node:sqlite');
process.env.DB_DRIVER = 'postgres';
const { openDb, canonicalSchema, withTransaction } = require('../server/db');

const args = process.argv.slice(2);
const flag = (n) => args.includes(n);
const from = args[args.indexOf('--from') + 1];
if (!from || from.startsWith('--') || flag('--help')) { console.error('usage: DATABASE_URL=... node scripts/sqlite-to-postgres.js --from <sqlite file> [--dry-run] [--allow-nonempty]'); process.exit(2); }

const src = new DatabaseSync(path.resolve(from), { readOnly: true });
const pg = openDb(); // Postgres (DB_DRIVER=postgres): schema bootstrap + reconcile happen here
const want = canonicalSchema();
const tables = Object.keys(want.tables).filter((t) => t !== 'schema_migrations');
const srcTables = new Set(src.prepare("SELECT name FROM sqlite_master WHERE type = 'table'").all().map((r) => r.name));

// FK order: parents first.
const deps = Object.fromEntries(tables.map((t) => [t, new Set(want.tables[t].fks.map((f) => f.table).filter((x) => x !== t && tables.includes(x)))]));
const order = []; const left = new Set(tables);
while (left.size) {
  const ready = [...left].filter((t) => [...deps[t]].every((d) => !left.has(d)));
  if (!ready.length) { console.error('FK cycle among: ' + [...left].join(', ')); process.exit(1); }
  ready.sort().forEach((t) => { order.push(t); left.delete(t); });
}
const users = pg.prepare('SELECT COUNT(*) AS c FROM users').get().c;
if (users > 0 && !flag('--allow-nonempty')) { console.error('ABORT: target already has ' + users + ' user(s). Use a fresh database (or --allow-nonempty to add missing rows only).'); process.exit(1); }
const fresh = users === 0;

const pgCols = {};
for (const r of pg.prepare("SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = current_schema()").all()) (pgCols[r.table_name] = pgCols[r.table_name] || new Set()).add(r.column_name);
let bad = 0;
const report = [];
if (!flag('--dry-run') && fresh) {
  withTransaction(pg, () => { for (const t of [...order].reverse()) pg.prepare('DELETE FROM ' + t).run(); }); // drop the demo seed rows
}
for (const t of order) {
  if (!srcTables.has(t)) { report.push([t, 0, 0, 'not in source']); continue; }
  const srcCols = src.prepare('PRAGMA table_info(' + t + ')').all().map((c) => c.name).filter((c) => pgCols[t] && pgCols[t].has(c));
  const rows = src.prepare('SELECT ' + srcCols.join(', ') + ' FROM ' + t).all();
  if (!flag('--dry-run') && rows.length) {
    const sql = 'INSERT INTO ' + t + ' (' + srcCols.join(', ') + ') VALUES (' + srcCols.map(() => '?').join(', ') + ')' + (fresh ? '' : ' ON CONFLICT DO NOTHING');
    withTransaction(pg, () => { const st = pg.prepare(sql); for (const r of rows) st.run(...srcCols.map((c) => (r[c] === undefined ? null : r[c]))); });
  }
  const got = flag('--dry-run') ? '-' : pg.prepare('SELECT COUNT(*) AS c FROM ' + t).get().c;
  const ok = flag('--dry-run') || (fresh ? got === rows.length : got >= rows.length);
  if (!ok) bad++;
  report.push([t, rows.length, got, ok ? 'ok' : 'MISMATCH']);
}
const w = Math.max(...report.map((r) => r[0].length));
for (const [t, a, b, s] of report) console.log(t.padEnd(w) + '  source=' + String(a).padStart(6) + '  target=' + String(b).padStart(6) + '  ' + s);
console.log(flag('--dry-run') ? 'dry run: nothing written' : (bad ? 'FAILED: ' + bad + ' table(s) mismatch' : 'OK: all ' + report.length + ' tables copied and counted'));
pg.close(); src.close();
process.exit(bad ? 1 : 0);
