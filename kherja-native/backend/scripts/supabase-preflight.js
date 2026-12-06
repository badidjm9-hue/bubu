#!/usr/bin/env node
// BUBU Postgres / Supabase preflight. Reads DATABASE_URL (or PG*) + PGSSLROOTCERT from the environment ONLY.
// Never prints the URL, user or password. Read-only except: a TEMP table inside a rolled-back transaction,
// and `--apply` (creates/extends the BUBU schema exactly like a server boot: db.js pgMigrate = postgres.sql + pgReconcile).
//   DATABASE_URL=... [PGSSLROOTCERT=/path/ca.crt] node backend/scripts/supabase-preflight.js [--apply]
// Exit 0 = no FAIL (WARN/NOT-EXERCISED allowed), 1 = at least one FAIL, 2 = could not run.
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const SRV = path.join(__dirname, '..', 'server');
const { PgClient, resolvePgConfig } = require(path.join(SRV, 'pgwire'));

const APPLY = process.argv.includes('--apply');
const rows = [];
const add = (area, check, status, detail) => rows.push({ area, check, status, detail: detail || '' });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const median = (a) => { const s = [...a].sort((x, y) => x - y); return s[Math.floor(s.length / 2)]; };
const pct = (a, p) => { const s = [...a].sort((x, y) => x - y); return s[Math.min(s.length - 1, Math.floor(s.length * p))]; };

function hostKind(h, port) {
  if (/^(127\.|localhost$|::1$|\/)/.test(h)) return 'loopback';
  if (/\.pooler\.supabase\.com$/.test(h)) return 'supabase-shared-pooler' + (port === 6543 ? ' (port 6543 = TRANSACTION mode)' : port === 5432 ? ' (port 5432 = SESSION mode)' : '');
  if (/^db\..+\.supabase\.co$/.test(h)) return 'supabase-direct' + (port === 6543 ? ' (dedicated pooler, transaction mode)' : '');
  return 'other-remote';
}

async function main() {
  let cfg;
  try { cfg = resolvePgConfig(process.env); } catch (e) { console.error('preflight: ' + String(e.message).replace(/postgres(ql)?:\/\/\S+/g, 'postgres://***')); process.exit(2); }
  const loopback = /^(127\.|localhost$|::1$|\/)/.test(cfg.host);
  const kind = hostKind(cfg.host, cfg.port);
  const mode = String(cfg.sslmode || 'prefer').toLowerCase();

  // ---- 1. configuration (no network)
  add('config', 'target kind', 'INFO', kind + ', port ' + cfg.port);
  if (loopback) add('config', 'sslmode', mode === 'verify-full' ? 'PASS' : 'WARN', 'sslmode=' + mode + ' (loopback: TLS not required)');
  else if (mode === 'verify-full') add('config', 'sslmode', 'PASS', 'verify-full');
  else if (mode === 'verify-ca') add('config', 'sslmode', 'WARN', 'verify-ca checks the chain but not the hostname; use verify-full');
  else if (mode === 'require') add('config', 'sslmode', 'WARN', 'require = encrypted but certificate NOT verified (MITM possible); use verify-full + PGSSLROOTCERT');
  else add('config', 'sslmode', 'FAIL', 'sslmode=' + mode + ' on a remote host: the driver would connect WITHOUT TLS (and the server refuses to boot in production)');
  if (cfg.sslrootcert) {
    try { const pem = fs.readFileSync(cfg.sslrootcert, 'utf8'); add('config', 'PGSSLROOTCERT', /BEGIN CERTIFICATE/.test(pem) ? 'PASS' : 'FAIL', /BEGIN CERTIFICATE/.test(pem) ? 'file readable, PEM certificate(s) present' : 'file is not a PEM certificate'); }
    catch (e) { add('config', 'PGSSLROOTCERT', 'FAIL', 'not readable: ' + e.code); }
  } else add('config', 'PGSSLROOTCERT', mode === 'verify-full' || mode === 'verify-ca' ? (loopback ? 'INFO' : 'WARN') : 'INFO', 'not set' + (mode.startsWith('verify') && !loopback ? ' (verification would use the system CA store, which does not contain the Supabase CA)' : ''));
  if (cfg.port === 6543) add('config', 'pooler mode', 'WARN', 'port 6543 = Supavisor TRANSACTION mode: session state (SET TIME ZONE) is not kept; use the SESSION-mode string (port 5432)');

  // ---- 2. connect + TLS
  const c = new PgClient(cfg);
  const t0 = Date.now();
  try { await c.connect(20000); } catch (e) { add('connect', 'connect + auth', 'FAIL', String(e.message).replace(cfg.password || '\u0000', '***').slice(0, 200)); return; }
  add('connect', 'connect + auth (incl. TLS handshake)', 'PASS', (Date.now() - t0) + ' ms');
  try {
    const s = c.socket;
    if (s && s.encrypted) {
      const cert = s.getPeerCertificate();
      const info = TLS_INFO(s, cert);
      if (mode === 'verify-full' || mode === 'verify-ca') add('tls', 'verified TLS', 'PASS', info + '; handshake succeeded with rejectUnauthorized (' + mode + ')');
      else add('tls', 'TLS', 'WARN', info + '; chain ' + (s.authorized ? 'WOULD verify against the loaded CA store' : 'does NOT verify (' + s.authorizationError + ') - unverified connection'));
    } else add('tls', 'TLS', loopback ? 'NOT-EXERCISED' : 'FAIL', loopback ? 'plain TCP to loopback: TLS paths not exercised here' : 'connection is NOT encrypted');
  } catch (e) { add('tls', 'TLS inspection', 'WARN', e.message); }

  const q = async (sql, p) => (await c.query(sql, p || [])).rows;
  try {
    // ---- 3. server
    const v = (await q('SHOW server_version_num'))[0].server_version_num;
    add('server', 'PostgreSQL version', Number(v) >= 140000 ? 'PASS' : 'WARN', 'server_version_num=' + v + ' (suites ran on 16)');
    const who = (await q("SELECT current_user AS u, (SELECT rolsuper FROM pg_roles WHERE rolname=current_user) AS su, (SELECT rolbypassrls FROM pg_roles WHERE rolname=current_user) AS byp, current_database() AS db, current_setting('TimeZone') AS tz"))[0];
    add('server', 'role', 'INFO', 'superuser=' + !!who.su + ' bypassrls=' + !!who.byp + ' (role name not printed)');
    // extensions
    const ext = (await q('SELECT extname FROM pg_extension ORDER BY 1')).map((r) => r.extname);
    add('server', 'extensions', 'PASS', 'BUBU requires NONE (uuid are generated in Node; gen_random_uuid() is core since PG13). Installed: ' + (ext.join(',') || 'none'));
    let g = 'ok'; try { await q('SELECT gen_random_uuid()'); } catch (_) { g = 'missing'; }
    add('server', 'gen_random_uuid()', g === 'ok' ? 'PASS' : 'WARN', g === 'ok' ? 'available (only used by the operator bootstrap SQL)' : 'not available');

    // ---- 4. pooler mode detection (empirical)
    const pids = new Set(), tzs = new Set(); let paramOk = 0;
    for (let i = 0; i < 12; i++) {
      await c.exec('BEGIN');
      pids.add((await q('SELECT pg_backend_pid() AS p'))[0].p);
      tzs.add((await q("SELECT current_setting('TimeZone') AS z"))[0].z);
      if ((await q('SELECT ?::int AS n', [i]))[0].n === i) paramOk++;
      await c.exec('COMMIT');
      await sleep(40);
    }
    add('pooler', 'backend pid stable across 12 transactions', pids.size === 1 ? 'PASS' : 'FAIL', pids.size === 1 ? 'one backend for the whole session (direct or SESSION mode)' : pids.size + ' different backends: this is TRANSACTION pooling; session state is not kept');
    add('pooler', 'session TimeZone stays UTC (driver sets it once at connect)', tzs.size === 1 && tzs.has('UTC') ? 'PASS' : 'FAIL', 'seen: ' + [...tzs].join(','));
    add('pooler', 'unnamed parameterised statements (what the driver uses)', paramOk === 12 ? 'PASS' : 'FAIL', paramOk + '/12 ok');
    let named = 'ok';
    try { await c.exec('PREPARE bubu_pf_stmt AS SELECT 1'); for (let i = 0; i < 3; i++) { await c.exec('BEGIN'); await c.exec('EXECUTE bubu_pf_stmt'); await c.exec('COMMIT'); await sleep(30); } await c.exec('DEALLOCATE bubu_pf_stmt'); }
    catch (e) { named = e.message.slice(0, 80); try { if (c.inTransaction) await c.exec('ROLLBACK'); } catch (_) { /* gone */ } }
    add('pooler', 'named PREPARE/EXECUTE across transactions (NOT used by BUBU)', named === 'ok' ? 'PASS' : 'WARN', named === 'ok' ? 'works (session mode or direct)' : 'fails here (' + named + '): transaction mode. Informational only: the driver never uses named statements');

    // ---- 5. foreign-schema guard + schema dry run
    const have = {};
    for (const r of await q("SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = current_schema()")) (have[r.table_name] = have[r.table_name] || new Set()).add(r.column_name);
    const tables = Object.keys(have);
    let isBubu = false;
    if (have.schema_migrations) isBubu = (await q("SELECT 1 AS x FROM schema_migrations WHERE version = 'phase8-pg-driver-001'")).length > 0;
    if (!tables.length) add('schema', 'database state', 'PASS', 'empty schema: safe target for --apply');
    else if (isBubu) add('schema', 'database state', 'PASS', tables.length + ' tables, BUBU schema marker present');
    else add('schema', 'database state', 'FAIL', tables.length + ' tables exist but this is NOT a BUBU database (no schema_migrations marker). Booting the API here would ADD columns to foreign tables with overlapping names. Use a NEW empty Supabase project.');
    let canon; try { canon = require(path.join(SRV, 'db')).canonicalSchema(); } catch (e) { add('schema', 'canonical schema (db.js)', 'FAIL', 'cannot load db.js: ' + e.message.slice(0, 120)); canon = null; }
    if (canon) {
      const miss = [];
      for (const [t, d] of Object.entries(canon.tables)) { if (!have[t]) miss.push('table ' + t); else for (const col of d.cols) if (!have[t].has(col.name)) miss.push('column ' + t + '.' + col.name); }
      const idx = new Set((await q('SELECT indexname FROM pg_indexes WHERE schemaname = current_schema()')).map((r) => r.indexname));
      for (const ix of canon.indexes) if (!idx.has(ix.name)) miss.push('index ' + ix.name);
      const mt = miss.filter((m) => m.startsWith('table ')).length;
      add('schema', 'reconcile dry-run (what pgMigrate/pgReconcile would create)', miss.length ? (tables.length && !isBubu ? 'FAIL' : 'WARN') : 'PASS',
        miss.length ? mt + ' tables, ' + miss.filter((m) => m.startsWith('column ')).length + ' columns, ' + miss.filter((m) => m.startsWith('index ')).length + ' indexes missing' + (miss.length <= 6 ? ': ' + miss.join('; ') : '') + (APPLY ? '' : ' (run with --apply, or just boot the API)') : 'no drift: Postgres has everything db.js defines');
      if (APPLY) {
        if (tables.length && !isBubu) add('schema', '--apply', 'FAIL', 'refused: foreign schema (see above)');
        else {
          try {
            await c.close(); // pgMigrate uses its own sync handle/connection
            const { PgHandle, pgMigrate, pgSchemaDrift } = require(path.join(SRV, 'db'));
            const h = new PgHandle(cfg);
            try { const log = console.log; console.log = () => {}; try { pgMigrate(h); } finally { console.log = log; } const drift = pgSchemaDrift(h); add('schema', '--apply (pgMigrate = postgres.sql + pgReconcile)', drift.length ? 'FAIL' : 'PASS', drift.length ? 'drift remains: ' + drift.slice(0, 5).join('; ') : 'schema in sync (drift = [])'); } finally { h.close(); }
            await rest(cfg, canon);
          } catch (e) { add('schema', '--apply', 'FAIL', String(e.message).slice(0, 200)); }
          return;
        }
      }
    }
    await rest(cfg, canon, c);
  } catch (e) { add('preflight', 'unexpected error', 'FAIL', String(e.message).slice(0, 200)); } finally { try { await c.close(); } catch (_) { /* closed */ } }
}

const TLS_INFO = (s, cert) => s.getProtocol() + ', cipher ' + (s.getCipher() || {}).name + ', issuer CN=' + (cert && cert.issuer && cert.issuer.CN) + ', valid to ' + (cert && cert.valid_to);

// ---- 6..8: RLS, latency, write/rollback (reopen a connection when --apply closed the first one)
async function rest(cfg, canon, client) {
  const c = client || new PgClient(cfg);
  if (!client) await c.connect(20000);
  const q = async (sql, p) => (await c.query(sql, p || [])).rows;
  try {
    // RLS status per table
    const roles = new Set((await q("SELECT rolname FROM pg_roles WHERE rolname IN ('anon','authenticated','service_role')")).map((r) => r.rolname));
    const tabs = await q("SELECT c.relname AS t, c.relrowsecurity AS rls, c.relforcerowsecurity AS frls, pg_get_userbyid(c.relowner) = current_user AS mine FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 'public' AND c.relkind = 'r' ORDER BY 1");
    const pol = (await q("SELECT tablename FROM pg_policies WHERE schemaname='public'")).map((r) => r.tablename);
    if (!tabs.length) add('rls', 'RLS per table', 'INFO', 'no tables in public yet');
    else {
      const noRls = tabs.filter((t) => !t.rls).map((t) => t.t);
      const exposed = [];
      if (roles.has('anon') || roles.has('authenticated')) for (const t of tabs) for (const r of ['anon', 'authenticated']) if (roles.has(r)) { const p = (await q("SELECT has_table_privilege(?, ('public.' || quote_ident(?))::regclass, 'SELECT') AS ok", [r, t.t]))[0].ok; if (p) exposed.push(r + ':' + t.t); }
      if (!roles.size) add('rls', 'Supabase API roles (anon/authenticated)', 'NOT-EXERCISED', 'roles do not exist here (not a Supabase database): Data API exposure cannot be evaluated');
      if (!noRls.length) add('rls', 'RLS enabled on every public table', 'PASS', tabs.length + '/' + tabs.length + ' tables; policies: ' + pol.length);
      else add('rls', 'RLS enabled on every public table', roles.size ? 'FAIL' : 'WARN', noRls.length + '/' + tabs.length + ' tables without RLS' + (noRls.length <= 5 ? ': ' + noRls.join(',') : '') + ' - run backend/scripts/supabase-rls-lockdown.sql');
      if (roles.size) add('rls', 'anon/authenticated SELECT grants on public tables', exposed.length ? (noRls.length ? 'FAIL' : 'WARN') : 'PASS', exposed.length ? exposed.length + ' grants (harmless only while RLS is on with no policies); lockdown script revokes them' : 'none');
      if (pol.length) add('rls', 'policies present', 'WARN', pol.length + ' policies: BUBU expects deny-all (RLS on, no policies); review them');
      const notOwner = tabs.filter((t) => !t.mine && t.rls).map((t) => t.t);
      if (notOwner.length) add('rls', 'connecting role owns RLS tables or has BYPASSRLS', (await q("SELECT rolbypassrls AS b FROM pg_roles WHERE rolname=current_user"))[0].b ? 'PASS' : 'FAIL', notOwner.length + ' RLS tables not owned by the connecting role: it would read ZERO rows unless it has BYPASSRLS');
    }
    // latency
    const lat = [];
    for (let i = 0; i < 25; i++) { const s = process.hrtime.bigint(); await q('SELECT 1'); lat.push(Number(process.hrtime.bigint() - s) / 1e6); }
    const med = median(lat), p95 = pct(lat, 0.95);
    add('latency', 'round trip (SELECT 1 x25)', med < 40 ? 'PASS' : med < 120 ? 'WARN' : 'FAIL', 'median ' + med.toFixed(1) + ' ms, p95 ' + p95.toFixed(1) + ' ms. The API runs several sequential queries per request: keep Render and the database in the same region (>120 ms makes every request >1 s)');
    // write/rollback in a TEMP table (leaves nothing behind)
    await c.exec('BEGIN');
    await c.exec('CREATE TEMP TABLE bubu_pf_tmp (id text PRIMARY KEY, n integer, at text) ON COMMIT DROP');
    await q('INSERT INTO bubu_pf_tmp (id, n, at) VALUES (?, ?, ?)', ['a', 1, new Date().toISOString()]);
    const up = await c.query('UPDATE bubu_pf_tmp SET n = n + 1 WHERE id = ? AND n = ?', ['a', 1]);
    const back = (await q('SELECT n FROM bubu_pf_tmp WHERE id = ?', ['a']))[0];
    let dup = false; try { await q('INSERT INTO bubu_pf_tmp (id, n, at) VALUES (?, ?, ?)', ['a', 9, 'x']); } catch (_) { dup = true; } // the driver wraps each statement in a savepoint
    await c.exec('ROLLBACK');
    let gone = false; try { await q('SELECT 1 FROM bubu_pf_tmp'); } catch (_) { gone = true; }
    add('write', 'write/rollback transaction (TEMP table)', up.changes === 1 && back.n === 2 && dup && gone ? 'PASS' : 'FAIL', 'insert, conditional update (changes=' + up.changes + '), unique violation caught (per-statement savepoint), rollback left nothing behind');
  } catch (e) { add('preflight', 'unexpected error (rls/latency/write)', 'FAIL', String(e.message).slice(0, 200)); try { await c.exec('ROLLBACK'); } catch (_) { /* none */ } }
  finally { if (!client) await c.close(); }
}

function finish() {
  const w = Math.max(...rows.map((r) => r.check.length), 10);
  console.log('\nBUBU Postgres/Supabase preflight' + (APPLY ? ' (--apply)' : '') + '\n');
  for (const r of rows) console.log(r.status.padEnd(14) + (r.area + ' / ' + r.check).padEnd(w + 12) + ' ' + r.detail);
  const n = (s) => rows.filter((r) => r.status === s).length;
  console.log('\nPASS ' + n('PASS') + '  WARN ' + n('WARN') + '  FAIL ' + n('FAIL') + '  NOT-EXERCISED ' + n('NOT-EXERCISED') + '  INFO ' + n('INFO'));
  console.log('Note: this run says nothing about checks marked NOT-EXERCISED; run it against the real Supabase URL from a machine/Render shell that can reach it.');
  process.exitCode = n('FAIL') ? 1 : 0;
}

main().then(finish).catch((e) => { console.error('preflight crashed: ' + String(e && e.message).replace(/postgres(ql)?:\/\/\S+/g, 'postgres://***')); process.exit(2); });
