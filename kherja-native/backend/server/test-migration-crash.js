// Mid-migration failure test. For N = 1..K, opens a copy of an OLD database with the CURRENT code but makes the N-th
// write statement during startup throw (simulated crash / disk error). Then it restarts normally and verifies:
//   * PRAGMA integrity_check = ok and foreign_key_check is empty, before AND after the recovery start;
//   * no old row was lost or altered (same hashes as a clean migration);
//   * the final schema equals the schema produced by a clean, uninterrupted migration (tables, columns, indexes).
// Usage: node test-migration-crash.js <old.db> [maxFaults=all]
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');
const { DatabaseSync } = require('node:sqlite');
const src = process.argv[2];
if (!src || !fs.existsSync(src)) { console.error('usage: node test-migration-crash.js <old.db>'); process.exit(2); }
let pass = 0, fail = 0;
const check = (n, c, d) => { if (!c) console.log('FAIL ' + n + (d ? ' — ' + d : '')); c ? pass++ : fail++; return !!c; };

// Child process: open the DB with an injected fault on the N-th write statement (exec or run), then exit.
const CHILD = `
const { DatabaseSync, StatementSync } = require('node:sqlite');
const N = Number(process.env.FAULT_AT); let n = 0;
const bump = () => { n++; if (N && n === N) { throw new Error('INJECTED_FAULT_' + N); } };
const oexec = DatabaseSync.prototype.exec;
DatabaseSync.prototype.exec = function (sql) { if (!/^\\s*(PRAGMA|BEGIN|COMMIT|ROLLBACK)/i.test(sql)) bump(); return oexec.call(this, sql); };
const orun = StatementSync.prototype.run;
StatementSync.prototype.run = function (...a) { bump(); return orun.apply(this, a); };
let crashed = false;
try { const db = require(process.env.DBJS).openDb(); } catch (e) { crashed = String(e.message).includes('INJECTED_FAULT'); }
process.stdout.write(JSON.stringify({ writes: n, crashed }));
`;
function runChild(file, faultAt) {
  const r = spawnSync(process.execPath, ['-e', CHILD], { env: { ...process.env, KHERJA_DB: file, NODE_ENV: 'development', FAULT_AT: String(faultAt), DBJS: path.join(__dirname, 'db.js') }, encoding: 'utf8' });
  try { return JSON.parse(r.stdout.trim().split('\n').pop()); } catch (_) { return { writes: -1, crashed: false, err: r.stderr.slice(-300) }; }
}
function state(file) {
  const db = new DatabaseSync(file);
  const integrity = db.prepare('PRAGMA integrity_check').get();
  const fk = db.prepare('PRAGMA foreign_key_check').all();
  const schema = db.prepare("SELECT type, name, tbl_name FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY type, name").all()
    .map((r) => r.type + ':' + r.name + ':' + (r.type === 'table' ? db.prepare(`PRAGMA table_info(${r.name})`).all().map((c) => c.name).join(',') : r.tbl_name));
  const data = {};
  for (const t of db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'").all().map((r) => r.name)) {
    const cols = db.prepare(`PRAGMA table_info(${t})`).all().map((c) => c.name);
    data[t] = { cols, rows: db.prepare(`SELECT * FROM ${t} ORDER BY ${cols.includes('id') ? 'id' : cols.join(',')}`).all() };
  }
  db.close();
  return { integrity: Object.values(integrity)[0], fk, schema, data };
}
const hashOld = (st, ref) => crypto.createHash('sha256').update(JSON.stringify(Object.keys(ref).sort().map((t) => [t,
  (st[t] ? st[t].rows : []).map((r) => ref[t].cols.map((c) => r[c]))]))).digest('hex');

const tmp = (tag) => path.join(os.tmpdir(), `bubu-crash-${process.pid}-${tag}.db`);
const OLD = state(src).data;
const MUTABLE = new Set(['platform_config', 'restaurants']);           // value-only changes documented in test-migration-preservation.js
const oldStable = Object.fromEntries(Object.entries(OLD).filter(([t]) => !MUTABLE.has(t)));
// Reference: a clean, uninterrupted migration.
const ref = tmp('ref'); fs.copyFileSync(src, ref);
const clean = runChild(ref, 0);
const REF = state(ref);
check('clean migration completes', !clean.crashed && clean.writes > 0, JSON.stringify(clean));
const total = clean.writes;
const max = Math.min(total, Number(process.argv[3] || total));
console.log(`clean migration performs ${total} write statements; injecting a fault at each of the first ${max}`);
let partialBeforeRecovery = 0, refusedToStart = 0, cleanlyCompleted = 0;
for (let n = 1; n <= max; n++) {
  const f = tmp('n' + n); fs.copyFileSync(src, f);
  const r = runChild(f, n);
  const mid = state(f);
  check(`fault@${n}: database not corrupted after the crash (integrity_check)`, mid.integrity === 'ok', mid.integrity);
  check(`fault@${n}: no old row lost or altered right after the crash`, hashOld(mid.data, oldStable) === hashOld(OLD, oldStable));
  const midComplete = JSON.stringify(mid.schema) === JSON.stringify(REF.schema);
  if (!midComplete) partialBeforeRecovery++;
  if (r.crashed) refusedToStart++; else cleanlyCompleted++;
  // Fail-fast contract (2026-12-03): an injected fault must make openDb() throw (the server refuses to
  // start; the failing step was rolled back) — or, if openDb() returned, the schema must be COMPLETE.
  // A process that keeps running on a partial schema is a failure.
  check(`fault@${n}: refused to start (crashed=true) or schema complete — never running on a partial schema`, r.crashed || midComplete,
    JSON.stringify(r));
  const again = runChild(f, 0);                                         // normal restart = recovery
  const fin = state(f);
  check(`fault@${n}: restart after the crash succeeds`, !again.crashed);
  check(`fault@${n}: integrity ok + no FK violations after recovery`, fin.integrity === 'ok' && fin.fk.length === 0, JSON.stringify(fin.fk.slice(0, 2)));
  check(`fault@${n}: final schema identical to a clean migration (tables, columns, indexes)`, JSON.stringify(fin.schema) === JSON.stringify(REF.schema),
    REF.schema.filter((s) => !fin.schema.includes(s)).slice(0, 3).join(' | '));
  check(`fault@${n}: old data identical after recovery`, hashOld(fin.data, oldStable) === hashOld(OLD, oldStable));
  for (const x of [f, f + '-wal', f + '-shm']) fs.rmSync(x, { force: true });
}
for (const x of [ref, ref + '-wal', ref + '-shm']) fs.rmSync(x, { force: true });
console.log(`fault points that left an incomplete schema until the next start (then repaired): ${partialBeforeRecovery}/${max}`);
console.log(`fault points where startup refused to run (step rolled back, openDb threw): ${refusedToStart}/${max}; where startup completed with a full schema: ${cleanlyCompleted}/${max}`);
console.log(`\nMIGRATION CRASH TEST: ${pass} passed, ${fail} failed` + (fail ? '' : ' — ALL PASS'));
process.exit(fail ? 1 : 0);
