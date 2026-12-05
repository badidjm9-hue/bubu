// Helpers for suites that start their OWN servers (own port, scratch DB). Zero deps.
'use strict';
const { spawn, spawnSync } = require('node:child_process');
const net = require('node:net');
const path = require('node:path');
const fs = require('node:fs');
const os = require('node:os');
const crypto = require('node:crypto');
const { DatabaseSync } = require('node:sqlite');
// BUBU_TEST_PG_URL=postgresql://user:pw@host:port runs these suites against Postgres: each scratch "db path" maps to its own scratch PG database.
const PG_BASE = process.env.BUBU_TEST_PG_URL ? process.env.BUBU_TEST_PG_URL.replace(/\/+$/, '') : null;
const pgMade = new Set();
// pg-testutil's helpers are async; run them in a child so this module stays synchronous.
function pgAdmin(fn, url) {
  const r = spawnSync(process.execPath, ['-e', "require('./pg-testutil')." + fn + "(process.argv[1]).then(() => process.exit(0), (e) => { console.error(e && e.message); process.exit(1); })", url], { cwd: __dirname, encoding: 'utf8' });
  if (r.status !== 0) throw new Error('pg ' + fn + ' failed: ' + r.stderr);
}
function pgUrlFor(dbPath) {
  const url = PG_BASE + '/bubu_t_' + crypto.createHash('sha256').update(dbPath).digest('hex').slice(0, 16);
  if (!pgMade.has(url)) { pgAdmin('resetPgDatabase', url); pgMade.add(url); }
  return url;
}
function pgEnvFor(dbPath) { return PG_BASE ? { DB_DRIVER: 'postgres', DATABASE_URL: pgUrlFor(dbPath) } : {}; }
// Read access to a scratch DB (SQLite file or its Postgres twin): same prepare().get/all/run API.
function openRead(dbPath, opts) { return PG_BASE ? new (require('./db').PgHandle)(require('./pgwire').resolvePgConfig({ ...process.env, DATABASE_URL: pgUrlFor(dbPath) })) : (opts ? new DatabaseSync(dbPath, opts) : new DatabaseSync(dbPath)); }
const IS_PG = !!PG_BASE;

function freePort() {
  return new Promise((res, rej) => { const s = net.createServer(); s.listen(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => res(p)); }); s.on('error', rej); });
}
const BASE_ENV = () => { const e = { ...process.env }; for (const k of ['DEMO_OTP', 'TESTER_MODE', 'TESTER_OTP', 'NODE_ENV', 'TOKEN_SECRET', 'PIN_ENC_KEY', 'DATABASE_URL', 'DB_DRIVER', 'SMS_PROVIDER', 'TRUST_PROXY', 'KHERJA_DB',
  'BUBU_TEST_PG_URL', 'OTP_PHONE_HOURLY_LIMIT', 'OTP_IP_HOURLY_LIMIT', 'OTP_IP_PHONE_10MIN_LIMIT', 'OTP_VERIFY_PHONE_10MIN_LIMIT', 'OTP_VERIFY_IP_10MIN_LIMIT', 'CORS_ORIGINS', 'PAYMENTS_PROVIDER', 'SMS_GATEWAY_SECRET']) delete e[k]; return e; };
function tmpDb(tag) { const d = path.join(os.tmpdir(), 'bubu-v3-' + tag + '-' + process.pid + '-' + Date.now() + '.db'); return d; }
// Starts server.js; resolves { base, port, dbPath, stop(), log() }. exitEarly resolves with { exited: code, log } when the process dies before /health (FATAL tests).
async function startServer(env, dbPath) {
  const port = await freePort();
  const db = dbPath || tmpDb('srv');
  const child = spawn(process.execPath, [path.join(__dirname, 'server.js')], { env: { ...BASE_ENV(), PORT: String(port), KHERJA_DB: db, ...pgEnvFor(db), ...(env || {}) }, stdio: ['ignore', 'pipe', 'pipe'] });
  let out = '';
  child.stdout.on('data', (d) => { out += d; }); child.stderr.on('data', (d) => { out += d; });
  let stopping = false;
  const exited = new Promise((r) => child.on('exit', (c, sig) => { if (c !== 0 && c !== null && !stopping && process.env.BUBU_TEST_VERBOSE) console.error('[test-util] server exited ' + c + '\n' + out.slice(-1500)); r(c); }));
  for (let i = 0; i < 100; i++) {
    const code = await Promise.race([exited, new Promise((r) => setTimeout(() => r(undefined), 100))]);
    if (code !== undefined) return { exited: code, log: () => out };
    try { const h = await fetch('http://127.0.0.1:' + port + '/health'); if (h.ok) break; } catch (_) { /* not up yet */ }
  }
  return {
    base: 'http://127.0.0.1:' + port + '/api/v1', root: 'http://127.0.0.1:' + port, port, dbPath: db, log: () => out,
    stop: () => new Promise((r) => { stopping = true; if (child.exitCode !== null) return r(); child.once('exit', () => r()); child.kill('SIGTERM'); setTimeout(() => child.kill('SIGKILL'), 4000).unref(); }),
  };
}
function makeApi(base) {
  return async function req(method, p, body, token, headers) {
    const res = await fetch(base + p, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(headers || {}) }, body: body !== undefined && body !== null ? JSON.stringify(body) : undefined });
    const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) { /* empty/non-JSON */ }
    return { status: res.status, json, text, headers: res.headers };
  };
}
function runScript(script, args, env) { const e = env || {}; return spawnSync(process.execPath, [path.join(__dirname, script), ...(args || [])], { env: { ...BASE_ENV(), ...(e.KHERJA_DB ? pgEnvFor(e.KHERJA_DB) : {}), ...e }, encoding: 'utf8' }); }
function cleanup(dbPath) { if (PG_BASE) { try { pgAdmin('dropPgDatabase', pgUrlFor(dbPath)); } catch (_) { /* best effort */ } return; } for (const s of ['', '-wal', '-shm']) try { fs.rmSync(dbPath + s, { force: true }); } catch (_) { /* ignore */ } }
module.exports = { startServer, makeApi, runScript, tmpDb, cleanup, freePort, openRead, IS_PG };
