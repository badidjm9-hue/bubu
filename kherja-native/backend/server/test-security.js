// KHERJA backend security test battery (Phase 4).
// Self-contained: copies the pristine pre-Phase-3 backup DB to a scratch
// file, starts its OWN server on a scratch port (never :8080, never the
// live DB), runs the checks, kills the server, exits non-zero on failure.
// Requires: node >= 24 (node:sqlite for the OTP-purge + suspended-OTP
// setup rows). DEMO_OTP=true is explicit local-dev only, as in test-smoke.
// Usage: node test-security.js
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const http = require('node:http');
const { spawn } = require('node:child_process');
const { DatabaseSync } = require('node:sqlite');

const SERVER_DIR = __dirname;
// The historical pre-Phase-3 backup is a dev artefact that is not committed. When it is absent
// (CI, fresh clone) build an equivalent pristine baseline: schema + migrations + demo seed.
const LEGACY_BACKUP_DB = path.join(SERVER_DIR, 'kherja.db.bak-phase3-cleanup');
const BACKUP_DB = (() => {
  if (fs.existsSync(LEGACY_BACKUP_DB)) return LEGACY_BACKUP_DB;
  const baseline = '/tmp/kherja-security-baseline.db';
  for (const f of [baseline, baseline + '-wal', baseline + '-shm']) { try { fs.unlinkSync(f); } catch (_) { /* absent */ } }
  const r = require('node:child_process').spawnSync(process.execPath, ['-e',
    "const d=require('./db.js');const db=d.openDb();d.seed(db);db.close&&db.close();"],
    { cwd: SERVER_DIR, env: { ...process.env, KHERJA_DB: baseline, NODE_ENV: 'development' }, encoding: 'utf8' });
  if (r.status !== 0) { console.error('SETUP FAIL: could not build baseline DB: ' + (r.stderr || r.stdout)); process.exit(2); }
  return baseline;
})();
const SCRATCH_DB = '/tmp/kherja-p4-security.db';
const PORT = 8091;
const B = 'http://localhost:' + PORT + '/api/v1';
const TOKEN_SECRET = 'kherja-phase4-test-secret-only';
const LOG_FILE = '/tmp/kherja-p4-security-server.log';

let passes = 0, failures = 0;
const failedNames = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS' : 'FAIL') + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++; else { failures++; failedNames.push(name); }
}
const freshPhone = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
const sha256 = (s) => crypto.createHash('sha256').update(String(s)).digest('hex');

async function req(method, path, body, token, extraHeaders) {
  const res = await fetch(B + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(extraHeaders || {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json = null;
  try { json = JSON.parse(text); } catch (_) { /* empty body (204) */ }
  return { status: res.status, json, text, headers: res.headers };
}
// Raw HTTP (fetch forbids setting Origin); used for CORS/preflight checks.
function rawReq(method, path, headers) {
  return new Promise((resolve, reject) => {
    const r = http.request({ host: 'localhost', port: PORT, path: (path.startsWith('/api') || path === '/health' || path === '/admin') ? path : '/api/v1' + path, method, headers: headers || {} }, (res) => {
      let data = '';
      res.on('data', (c) => { data += c; });
      res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, text: data }));
    });
    r.on('error', reject);
    r.end();
  });
}
async function login(phone) {
  await req('POST', '/auth/phone/send-otp', { phone, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone, otp: '1234' });
  if (!r.json || !r.json.access_token) throw new Error('login failed for ' + phone + ': HTTP ' + r.status + ' ' + JSON.stringify(r.json));
  return r.json;
}
function craftToken(userId, role, expOffsetSec) {
  const payload = { sub: userId, role, typ: 'access', iat: Math.floor(Date.now() / 1000) - 3600, exp: Math.floor(Date.now() / 1000) + expOffsetSec };
  const head = Buffer.from(JSON.stringify(payload)).toString('base64url');
  const sig = crypto.createHmac('sha256', TOKEN_SECRET).update(head).digest().toString('base64url');
  return head + '.' + sig;
}
function openDbPath(p) {
  const db = new DatabaseSync(p);
  db.exec('PRAGMA busy_timeout = 5000');
  return db;
}
function openScratchDb() {
  // Phase 8: in Postgres mode the scratch state lives in DATABASE_URL,
  // not in the SQLite file — return a driver handle for it. The SQLite
  // path below is untouched and still used for the file itself.
  if (process.env.DB_DRIVER === 'postgres' || process.env.DB_DRIVER === 'pg') {
    const { openTestDb } = require('./pg-testutil');
    return openTestDb(SCRATCH_DB);
  }
  const db = new DatabaseSync(SCRATCH_DB);
  db.exec('PRAGMA busy_timeout = 5000');
  return db;
}
// Insert a fresh, valid, unverified OTP code row for a phone (test-only
// setup on the COPY DB — the suspended-OTP checks need a code even though
// send-otp refuses suspended accounts).
function insertOtp(phone, code) {
  const db = openScratchDb();
  try {
    db.prepare('INSERT INTO otp_codes (id, phone, purpose, code_hash, expires_at, created_at) VALUES (?,?,?,?,?,?)')
      .run(crypto.randomUUID(), phone, 'login', sha256(code + '|kherja-otp-salt'),
        new Date(Date.now() + 5 * 60 * 1000).toISOString(), new Date().toISOString());
  } finally { db.close(); }
}
function countOtpRows(where, ...vals) {
  const db = openScratchDb();
  try { return db.prepare('SELECT COUNT(*) AS c FROM otp_codes WHERE ' + where).get(...vals).c; }
  finally { db.close(); }
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const { pinHash, pinVerify, pinNeedsRehash, otpHash, otpVerify } = require('./db');
// Old (pre-Phase-7) salted-SHA-256 format, for the dual-format checks.
function oldSaltedSha256(pin) {
  const salt = crypto.randomBytes(16).toString('hex');
  return salt + '$' + crypto.createHash('sha256').update(salt + '|' + String(pin)).digest('hex');
}
function setPinHash(table, id, hash) {
  const db = openScratchDb();
  try { db.prepare('UPDATE ' + table + ' SET delivery_pin_hash = ? WHERE id = ?').run(hash, id); }
  finally { db.close(); }
}
function getPinHash(table, id) {
  const db = openScratchDb();
  try { return db.prepare('SELECT delivery_pin_hash AS h FROM ' + table + ' WHERE id = ?').get(id).h; }
  finally { db.close(); }
}
function countAudit(action, targetId) {
  const db = openScratchDb();
  try { return db.prepare('SELECT COUNT(*) AS c FROM audit_log WHERE action = ? AND target_id = ?').get(action, targetId).c; }
  finally { db.close(); }
}

let serverProc = null;
async function startServer() {
  if (fs.existsSync(SCRATCH_DB)) fs.unlinkSync(SCRATCH_DB);
  fs.copyFileSync(BACKUP_DB, SCRATCH_DB);
  // OTP-purge setup rows (must be gone after the server's startup purge):
  // one expired code, one spent code verified 2 h ago.
  // NOTE (Phase 8): this deliberately opens the SQLite FILE directly,
  // even in Postgres mode — these rows are part of the file that is
  // migrated into DATABASE_URL below. openScratchDb() would return the
  // (not yet reset) Postgres handle here, which would be wrong.
  const db = new DatabaseSync(SCRATCH_DB);
  db.exec('PRAGMA busy_timeout = 5000');
  try {
    db.prepare('INSERT INTO otp_codes (id, phone, purpose, code_hash, expires_at, created_at) VALUES (?,?,?,?,?,?)')
      .run(crypto.randomUUID(), '+213555000001', 'login', sha256('1234|kherja-otp-salt'),
        new Date(Date.now() - 60 * 1000).toISOString(), new Date(Date.now() - 10 * 60 * 1000).toISOString());
    db.prepare('INSERT INTO otp_codes (id, phone, purpose, code_hash, expires_at, verified_at, created_at) VALUES (?,?,?,?,?,?,?)')
      .run(crypto.randomUUID(), '+213555000002', 'login', sha256('1234|kherja-otp-salt'),
        new Date(Date.now() + 5 * 60 * 1000).toISOString(), new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString(),
        new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString());
  } finally { db.close(); }
  // Phase 8: in Postgres mode the server ignores KHERJA_DB, so the
  // prepared SQLite scratch file must be migrated into DATABASE_URL
  // (fresh scratch DB) before the server boots on it. SQLite mode is
  // unchanged: the server opens the file directly.
  if (process.env.DB_DRIVER === 'postgres' || process.env.DB_DRIVER === 'pg') {
    if (!process.env.DATABASE_URL) throw new Error('DB_DRIVER=postgres but DATABASE_URL is not set (needed for the security suite scratch DB)');
    const { resetPgDatabase, migrateSqliteFileToPg } = require('./pg-testutil');
    await resetPgDatabase(process.env.DATABASE_URL);
    migrateSqliteFileToPg(SCRATCH_DB, process.env.DATABASE_URL);
  }
  const logFd = fs.openSync(LOG_FILE, 'w');
  serverProc = spawn('node', ['server.js'], {
    cwd: SERVER_DIR,
    env: { ...process.env, PORT: String(PORT), KHERJA_DB: SCRATCH_DB, DEMO_OTP: 'true',
      TOKEN_SECRET, CORS_ORIGINS: 'http://localhost:3000,https://app.kherja.dz',
      OTP_PURGE_INTERVAL_MS: '2000', NODE_ENV: 'development' },
    stdio: ['ignore', logFd, logFd],
  });
  for (let i = 0; i < 50; i++) {
    try {
      const h = await fetch('http://localhost:' + PORT + '/health').then((r) => r.json());
      if (h && h.status === 'ok') return;
    } catch (_) { /* not up yet */ }
    await sleep(200);
  }
  throw new Error('scratch server did not come up; see ' + LOG_FILE);
}

(async () => {
  try { await startServer(); } catch (e) { console.error('SETUP FAIL', e.message); process.exit(1); }
  try {
    const health = await fetch('http://localhost:' + PORT + '/health').then((r) => r.json());
    check('scratch server healthy on :' + PORT + ' (copy DB, DEMO_OTP on)', health && health.status === 'ok' && health.demo_otp === true, JSON.stringify(health));

    // ---- 0. OTP cleanup job: startup purge removed both setup rows ----
    check('OTP purge (startup): expired setup row gone', countOtpRows('phone = ?', '+213555000001') === 0);
    check('OTP purge (startup): spent 2h-old setup row gone', countOtpRows('phone = ?', '+213555000002') === 0);
    // Interval purge: insert an expired row while running, wait > interval.
    insertOtp('+213555000003', '1234');
    {
      const db = openScratchDb();
      try { db.prepare('UPDATE otp_codes SET expires_at = ? WHERE phone = ?').run(new Date(Date.now() - 1000).toISOString(), '+213555000003'); }
      finally { db.close(); }
    }
    check('OTP purge (interval): expired row present before purge', countOtpRows('phone = ?', '+213555000003') === 1);
    await sleep(3500);
    check('OTP purge (interval): expired row purged within ~3.5s (2s interval)', countOtpRows('phone = ?', '+213555000003') === 0);

    const admin = (await login('+213555000000')).access_token;
    const ahmed = (await login('+213555987654')).access_token;
    const samira = (await login('+213555123456')).access_token;
    const samiraMe = await req('GET', '/users/me', null, samira);
    const samiraId = samiraMe.json.id;

    // ---- 1. Auth bypass ----
    const noTok1 = await req('GET', '/users/me');
    check('auth: no token on GET /users/me -> 401 + code', noTok1.status === 401 && noTok1.json && noTok1.json.code === 'UNAUTHORIZED', 'HTTP ' + noTok1.status);
    const noTok2 = await req('POST', '/rides', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, vehicle_type: 'car', payment_method: 'cash' });
    check('auth: no token on POST /rides -> 401', noTok2.status === 401, 'HTTP ' + noTok2.status);
    const noTok3 = await req('GET', '/admin/stats');
    check('auth: no token on GET /admin/stats -> 401', noTok3.status === 401, 'HTTP ' + noTok3.status);
    const wrongRole1 = await req('GET', '/admin/stats', null, samira);
    check('auth: rider token on admin stats -> 403', wrongRole1.status === 403, 'HTTP ' + wrongRole1.status);
    const wrongRole2 = await req('POST', '/admin/staff', { phone: freshPhone(), full_name: 'X', permissions: [] }, samira);
    check('auth: rider token on POST /admin/staff -> 403', wrongRole2.status === 403, 'HTTP ' + wrongRole2.status);
    const wrongRole3 = await req('GET', '/admin/finance', null, ahmed);
    check('auth: driver token on admin finance -> 403', wrongRole3.status === 403, 'HTTP ' + wrongRole3.status);
    const goodTok = (await login(freshPhone())).access_token;
    const tampered = goodTok.slice(0, -1) + (goodTok.slice(-1) === 'A' ? 'B' : 'A');
    const tamp = await req('GET', '/users/me', null, tampered);
    check('auth: tampered token signature -> 401', tamp.status === 401, 'HTTP ' + tamp.status);
    const garbage = await req('GET', '/users/me', null, 'not-a-token');
    check('auth: garbage token -> 401 (never 500)', garbage.status === 401, 'HTTP ' + garbage.status);
    const expiredTok = craftToken(samiraId, 'rider', -60);
    const exp = await req('GET', '/users/me', null, expiredTok);
    check('auth: expired token (crafted with test secret) -> 401', exp.status === 401, 'HTTP ' + exp.status);
    const wrongSecret = (() => {
      const payload = { sub: samiraId, role: 'rider', typ: 'access', iat: Math.floor(Date.now() / 1000), exp: Math.floor(Date.now() / 1000) + 900 };
      const head = Buffer.from(JSON.stringify(payload)).toString('base64url');
      return head + '.' + crypto.createHmac('sha256', 'wrong-secret').update(head).digest().toString('base64url');
    })();
    const wrongSec = await req('GET', '/users/me', null, wrongSecret);
    check('auth: token signed with wrong secret -> 401', wrongSec.status === 401, 'HTTP ' + wrongSec.status);

    // ---- 2. Suspended-login gap (Phase 3 carry-over) ----
    // (a) suspended STAFF
    const staffPhone = freshPhone();
    const staffCreate = await req('POST', '/admin/staff', { phone: staffPhone, full_name: 'Sec Staff', permissions: ['stats.view', 'drivers.view'] }, admin);
    check('suspend: staff created (201)', staffCreate.status === 201, 'HTTP ' + staffCreate.status);
    const staffId = staffCreate.json.id;
    const staffAuth = await login(staffPhone);
    const staffTok = staffAuth.access_token, staffRefresh = staffAuth.refresh_token;
    const suspStaff = await req('PATCH', '/admin/staff/' + staffId + '/suspend', {}, admin);
    check('suspend: staff suspended (200)', suspStaff.status === 200 && suspStaff.json.status === 'suspended', 'HTTP ' + suspStaff.status);
    const suspTok = await req('GET', '/users/me', null, staffTok);
    check('suspend: suspended staff access token -> 401', suspTok.status === 401, 'HTTP ' + suspTok.status);
    const suspRef = await req('POST', '/auth/refresh', { refresh_token: staffRefresh });
    check('suspend: suspended staff refresh token revoked -> 401', suspRef.status === 401, 'HTTP ' + suspRef.status);
    const suspSend = await req('POST', '/auth/phone/send-otp', { phone: staffPhone, purpose: 'login' });
    check('suspend: send-otp for suspended staff -> 403 ACCOUNT_SUSPENDED', suspSend.status === 403 && suspSend.json && suspSend.json.code === 'ACCOUNT_SUSPENDED', 'HTTP ' + suspSend.status + ' ' + JSON.stringify(suspSend.json));
    insertOtp(staffPhone, '1234');
    const suspWrong = await req('POST', '/auth/phone/verify-otp', { phone: staffPhone, otp: '0000' });
    check('suspend: verify-otp with WRONG otp for suspended staff -> 401 (no status leak)', suspWrong.status === 401, 'HTTP ' + suspWrong.status);
    insertOtp(staffPhone, '1234');
    const suspVerify = await req('POST', '/auth/phone/verify-otp', { phone: staffPhone, otp: '1234' });
    check('suspend: verify-otp with correct OTP for suspended staff -> 403 ACCOUNT_SUSPENDED, no token', suspVerify.status === 403 && suspVerify.json && suspVerify.json.code === 'ACCOUNT_SUSPENDED' && !suspVerify.json.access_token, 'HTTP ' + suspVerify.status + ' ' + JSON.stringify(suspVerify.json));
    const react = await req('PATCH', '/admin/staff/' + staffId + '/reactivate', {}, admin);
    check('suspend: staff reactivated (200)', react.status === 200 && react.json.status === 'active', 'HTTP ' + react.status);
    const staffBack = await login(staffPhone);
    check('suspend: reactivated staff can log in again', !!staffBack.access_token);
    // (b) suspended RIDER (via PATCH /admin/users)
    const riderPhone = freshPhone();
    const riderAuth = await login(riderPhone);
    const riderId = riderAuth.user.id;
    const riderRefresh = riderAuth.refresh_token;
    const suspRider = await req('PATCH', '/admin/users/' + riderId, { status: 'suspended' }, admin);
    check('suspend: rider suspended via PATCH /admin/users (200)', suspRider.status === 200 && suspRider.json.status === 'suspended', 'HTTP ' + suspRider.status);
    const suspRiderRef = await req('POST', '/auth/refresh', { refresh_token: riderRefresh });
    check('suspend: suspended rider refresh token revoked -> 401', suspRiderRef.status === 401, 'HTTP ' + suspRiderRef.status);
    const suspRiderSend = await req('POST', '/auth/phone/send-otp', { phone: riderPhone, purpose: 'login' });
    check('suspend: send-otp for suspended rider -> 403 ACCOUNT_SUSPENDED', suspRiderSend.status === 403 && suspRiderSend.json && suspRiderSend.json.code === 'ACCOUNT_SUSPENDED', 'HTTP ' + suspRiderSend.status);
    insertOtp(riderPhone, '1234');
    const suspRiderVerify = await req('POST', '/auth/phone/verify-otp', { phone: riderPhone, otp: '1234' });
    check('suspend: verify-otp for suspended rider -> 403 ACCOUNT_SUSPENDED, no token', suspRiderVerify.status === 403 && suspRiderVerify.json && suspRiderVerify.json.code === 'ACCOUNT_SUSPENDED' && !suspRiderVerify.json.access_token, 'HTTP ' + suspRiderVerify.status);
    // (c) banned rider
    const banPhone = freshPhone();
    const banAuth = await login(banPhone);
    const banId = banAuth.user.id;
    await req('PATCH', '/admin/users/' + banId, { status: 'banned' }, admin);
    insertOtp(banPhone, '1234');
    const banVerify = await req('POST', '/auth/phone/verify-otp', { phone: banPhone, otp: '1234' });
    check('suspend: verify-otp for banned rider -> 403 ACCOUNT_BANNED, no token', banVerify.status === 403 && banVerify.json && banVerify.json.code === 'ACCOUNT_BANNED' && !banVerify.json.access_token, 'HTTP ' + banVerify.status);
    const banSend = await req('POST', '/auth/phone/send-otp', { phone: banPhone, purpose: 'login' });
    check('suspend: send-otp for banned rider -> 403 ACCOUNT_BANNED', banSend.status === 403 && banSend.json && banSend.json.code === 'ACCOUNT_BANNED', 'HTTP ' + banSend.status);
    // (d) /auth/login path also rejects suspended accounts
    insertOtp(riderPhone, '1234');
    const suspLogin = await req('POST', '/auth/login', { phone: riderPhone, otp: '1234' });
    check('suspend: POST /auth/login for suspended rider -> 403 ACCOUNT_SUSPENDED', suspLogin.status === 403 && suspLogin.json && suspLogin.json.code === 'ACCOUNT_SUSPENDED', 'HTTP ' + suspLogin.status);

    // ---- 3. IDOR re-test ----
    const riderA = (await login(freshPhone())).access_token;
    const riderB = (await login(freshPhone())).access_token;
    const rideA = await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra, Algiers', latitude: 36.745, longitude: 3.05 }, dropoff: { address_text: 'Grande Poste, Algiers', latitude: 36.771, longitude: 3.059 }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, riderA);
    check('idor: rider A creates ride (201)', rideA.status === 201, 'HTTP ' + rideA.status);
    const rideAId = rideA.json.id;
    const idorRide = await req('GET', '/rides/' + rideAId, null, riderB);
    check('idor: rider B reads rider A ride -> 403', idorRide.status === 403, 'HTTP ' + idorRide.status);
    const parcelA = await req('POST', '/parcels', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, recipient_name: 'Ahmed B.', recipient_phone: '+213555987654', size: 'medium', payment_method: 'cash' }, riderA);
    const parcelAId = parcelA.json.id;
    const idorParcel = await req('GET', '/parcels/' + parcelAId, null, riderB);
    check('idor: rider B reads rider A parcel -> 403', idorParcel.status === 403, 'HTTP ' + idorParcel.status);
    const payA = await req('POST', '/payments', { reference_type: 'parcel', reference_id: parcelAId, amount_dzd: parcelA.json.price_dzd, method: 'cash' }, riderA);
    check('idor: rider A parcel payment created (201)', payA.status === 201, 'HTTP ' + payA.status);
    const idorPay = await req('GET', '/payments/' + payA.json.id, null, riderB);
    check('idor: rider B reads rider A payment -> 403', idorPay.status === 403, 'HTTP ' + idorPay.status);
    const ticketA = await req('POST', '/support/tickets', { subject: 'A ticket', category: 'ride', message: 'help' }, riderA);
    const idorTicket = await req('GET', '/support/tickets/' + ticketA.json.id, null, riderB);
    check('idor: rider B reads rider A ticket -> 403', idorTicket.status === 403, 'HTTP ' + idorTicket.status);
    // Trip: Ahmed accepts A's ride (counter-offer path), then B must not read it.
    const counter = await req('POST', '/rides/' + rideAId + '/counter-offer', { counter_fare: 750 }, ahmed);
    const accept = await req('POST', '/rides/' + rideAId + '/offers/' + counter.json.id + '/accept', {}, riderA);
    const tripAId = accept.json.trip.id;
    const idorTrip = await req('GET', '/trips/' + tripAId, null, riderB);
    check('idor: rider B reads rider A trip -> 403', idorTrip.status === 403, 'HTTP ' + idorTrip.status);
    // Driver earnings isolation: a fresh driver (no trips) must see only
    // their own (empty) earnings, and must not read Ahmed's trip.
    const freshDriver = (await login(freshPhone())).access_token;
    await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Toyota', model: 'Corolla', plate_number: 'SEC 001' }, city: 'Algiers', wilaya: 'Alger' }, freshDriver);
    const earnB = await req('GET', '/drivers/earnings', null, freshDriver);
    check('idor: fresh driver earnings are own-only (0 trips, no Ahmed trip)', earnB.status === 200 && earnB.json.trips_count === 0 && !JSON.stringify(earnB.json.trips).includes(tripAId), 'HTTP ' + earnB.status);
    const idorTripDriver = await req('GET', '/trips/' + tripAId, null, freshDriver);
    check('idor: unassigned driver reads another driver trip -> 403', idorTripDriver.status === 403, 'HTTP ' + idorTripDriver.status);
    const idorDocs = await req('GET', '/admin/drivers/' + (await req('GET', '/drivers/me', null, ahmed)).json.id + '/documents', null, riderA);
    check('idor: rider reads admin driver-documents -> 403', idorDocs.status === 403, 'HTTP ' + idorDocs.status);

    // ---- 4. Price / commission tampering ----
    const rideBody = { pickup: { address_text: 'Hay Hydra, Algiers', latitude: 36.745, longitude: 3.05 }, dropoff: { address_text: 'Grande Poste, Algiers', latitude: 36.771, longitude: 3.059 }, vehicle_type: 'car', payment_method: 'cash' };
    const est = await req('POST', '/rides/estimate', { pickup: rideBody.pickup, dropoff: rideBody.dropoff, vehicle_type: 'car' }, riderA);
    const estFare = est.json.estimates[0].fare_dzd;
    check('fare: estimate baseline sane (250-700 DZD for ~3km car; wallet V3 rate 100.75/km)', estFare >= 250 && estFare <= 700, 'estimate=' + estFare);
    for (const [label, fare] of [['far below estimate (1 DA)', 1], ['zero fare', 0], ['negative fare', -50], ['huge fare (1,000,000 DA)', 1000000], ['far above estimate (10x)', estFare * 10]]) {
      const r = await req('POST', '/rides', { ...rideBody, proposed_fare: fare }, riderA);
      check('fare: ride create ' + label + ' -> 400', r.status === 400 && r.json && r.json.code === 'VALIDATION_ERROR', 'HTTP ' + r.status);
    }
    const fareInject = await req('POST', '/rides', { ...rideBody, fare_dzd: 1 }, riderA);
    check('fare: fare_dzd injection ignored (fare == server estimate, not 1)', fareInject.status === 201 && fareInject.json.fare_dzd === estFare, 'HTTP ' + fareInject.status + ' fare=' + (fareInject.json && fareInject.json.fare_dzd));
    const commInject = await req('POST', '/rides', { ...rideBody, proposed_fare: 700, commission_rate: 0 }, riderA);
    const cfgAfterComm = await req('GET', '/admin/config', null, admin);
    check('fare: commission_rate injection ignored (config still 0.15, no commission in ride)', commInject.status === 201 && !('commission_rate' in commInject.json) && cfgAfterComm.json.commission_rate === 0.15, 'HTTP ' + commInject.status + ' commission=' + cfgAfterComm.json.commission_rate);
    const statusInject = await req('POST', '/rides', { ...rideBody, proposed_fare: 700, status: 'completed' }, riderA);
    check('fare: status injection ignored (ride not completed)', statusInject.status === 201 && statusInject.json.status !== 'completed', 'HTTP ' + statusInject.status + ' status=' + statusInject.json.status);
    // Counter-offer bounds.
    const rideC = await req('POST', '/rides', { ...rideBody, proposed_fare: 700 }, riderA);
    const coLow = await req('POST', '/rides/' + rideC.json.id + '/counter-offer', { counter_fare: 10 }, ahmed);
    check('fare: counter-offer 10 DA -> 400', coLow.status === 400, 'HTTP ' + coLow.status);
    const coHigh = await req('POST', '/rides/' + rideC.json.id + '/counter-offer', { counter_fare: 100000 }, ahmed);
    check('fare: counter-offer 100000 DA -> 400', coHigh.status === 400, 'HTTP ' + coHigh.status);
    const coOk = await req('POST', '/rides/' + rideC.json.id + '/counter-offer', { counter_fare: 750 }, ahmed);
    check('fare: counter-offer 750 DA (in range) -> 201', coOk.status === 201, 'HTTP ' + coOk.status);
    // Goods fare manipulation.
    const goodsBody = { category: 'food', pickup_address: 'Hay Hydra', dropoff_address: 'Grande Poste', description: 'Lunch', payment_method: 'cash' };
    for (const [label, fare] of [['goods fare 1 DA', 1], ['goods fare 0', 0], ['goods fare -5', -5], ['goods fare 999999', 999999], ['goods fare "abc"', 'abc']]) {
      const g = await req('POST', '/goods-deliveries', { ...goodsBody, fare }, riderA);
      check('fare: ' + label + ' -> 400', g.status === 400, 'HTTP ' + g.status);
    }
    const goodsOk = await req('POST', '/goods-deliveries', { ...goodsBody, fare: 500 }, riderA);
    check('fare: goods fare 500 DA (in range) -> 201', goodsOk.status === 201 && goodsOk.json.fare === 500, 'HTTP ' + goodsOk.status);
    // Staff pricing change -> 403, config unchanged (staff token from §2, reactivated).
    const staffTok2 = (await login(staffPhone)).access_token;
    const staffPricing = await req('PATCH', '/admin/config', { base_fare_car_dzd: 999 }, staffTok2);
    check('fare: staff PATCH /admin/config pricing -> 403', staffPricing.status === 403, 'HTTP ' + staffPricing.status);
    const cfgAfterStaff = await req('GET', '/admin/config', null, admin);
    check('fare: pricing unchanged after staff 403 (base 250)', cfgAfterStaff.json.base_fare_car_dzd === 250, 'base=' + cfgAfterStaff.json.base_fare_car_dzd);
    // Role escalation via profile patch is ignored.
    const roleEsc = await req('PATCH', '/users/me', { role: 'admin' }, riderA);
    const meAfterRole = await req('GET', '/users/me', null, riderA);
    check('fare: PATCH /users/me role=admin ignored (still rider)', roleEsc.status === 200 && meAfterRole.json.role === 'rider', 'role=' + meAfterRole.json.role);

    // ---- 5. Input validation: enums, missing fields, oversized, SQLi, XSS ----
    const badEnum1 = await req('POST', '/rides/estimate', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, vehicle_type: 'truck' }, riderA);
    check('input: bad vehicle_type enum -> 400', badEnum1.status === 400, 'HTTP ' + badEnum1.status);
    const badEnum2 = await req('POST', '/support/tickets', { subject: 'x', category: 'nope', message: 'm' }, riderA);
    check('input: bad ticket category enum -> 400', badEnum2.status === 400, 'HTTP ' + badEnum2.status);
    for (const [label, method, path, body] of [
      ['POST /rides {}', 'POST', '/rides', {}],
      ['POST /parcels {}', 'POST', '/parcels', {}],
      ['POST /goods-deliveries {}', 'POST', '/goods-deliveries', {}],
      ['POST /payments {}', 'POST', '/payments', {}],
      ['POST /ratings {}', 'POST', '/ratings', {}],
      ['POST /support/tickets {}', 'POST', '/support/tickets', {}],
      ['POST /bubu/chat {}', 'POST', '/bubu/chat', {}],
      ['POST /auth/phone/send-otp {}', 'POST', '/auth/phone/send-otp', {}],
      ['POST /auth/phone/verify-otp {}', 'POST', '/auth/phone/verify-otp', {}],
    ]) {
      const r = await req(method, path, body, riderA);
      check('input: missing fields ' + label + ' -> 400 (never 500)', r.status === 400 && r.json && typeof r.json.code === 'string', 'HTTP ' + r.status);
    }
    const overName = await req('PATCH', '/users/me', { full_name: 'x'.repeat(5000) }, riderA);
    check('input: full_name 5000 chars -> 400', overName.status === 400, 'HTTP ' + overName.status);
    const overSubject = await req('POST', '/support/tickets', { subject: 'x'.repeat(500), category: 'other', message: 'm' }, riderA);
    check('input: ticket subject 500 chars -> 400', overSubject.status === 400, 'HTTP ' + overSubject.status);
    const overComment = await req('POST', '/ratings', { target_type: 'driver', target_id: samiraId, stars: 5, comment: 'x'.repeat(501) }, riderA);
    check('input: rating comment 501 chars -> 400', overComment.status === 400, 'HTTP ' + overComment.status);
    const overAddr = await req('POST', '/users/me/addresses', { label: 'home', address_text: 'x'.repeat(2000) }, riderA);
    check('input: address_text 2000 chars -> 400', overAddr.status === 400, 'HTTP ' + overAddr.status);
    // SQL injection strings are stored literally (parameterised SQL) and leak nothing.
    const sqli = "' OR '1'='1";
    const sqliName = await req('PATCH', '/users/me', { full_name: sqli }, riderA);
    const meSqli = await req('GET', '/users/me', null, riderA);
    check('input: SQLi string in full_name stored literally, login intact', sqliName.status === 200 && meSqli.json.full_name === sqli, 'HTTP ' + sqliName.status);
    const sqliSearch = await req('GET', '/admin/users?q=' + encodeURIComponent(sqli), null, admin);
    check("input: SQLi string in admin search matches literally only (total 1, that user — not all users)", sqliSearch.status === 200 && sqliSearch.json.total === 1 && sqliSearch.json.data[0].full_name === sqli, 'HTTP ' + sqliSearch.status + ' total=' + (sqliSearch.json && sqliSearch.json.total));
    const sqliTicket = await req('POST', '/support/tickets', { subject: sqli, category: 'other', message: 'test' }, riderA);
    const sqliTicketGet = await req('GET', '/support/tickets/' + sqliTicket.json.id, null, riderA);
    check('input: SQLi string in ticket subject stored literally', sqliTicket.status === 201 && sqliTicketGet.json.subject === sqli, 'HTTP ' + sqliTicket.status);
    // XSS payloads: stored as data, returned only as JSON (never HTML).
    const xss = '<script>alert(1)</script>';
    await req('PATCH', '/users/me', { full_name: xss }, riderA);
    const meXss = await req('GET', '/users/me', null, riderA);
    check('input: XSS payload in full_name returned as JSON string, content-type application/json', meXss.status === 200 && meXss.json.full_name === xss && (meXss.headers.get('content-type') || '').includes('application/json'), 'ct=' + meXss.headers.get('content-type'));
    const xssTicket = await req('POST', '/support/tickets', { subject: 'xss test', category: 'other', message: '<img src=x onerror=alert(1)>' }, riderA);
    const xssTicketGet = await req('GET', '/support/tickets/' + xssTicket.json.id, null, riderA);
    check('input: XSS payload in ticket message stored, returned as JSON only', xssTicket.status === 201 && xssTicketGet.json.messages[0].message === '<img src=x onerror=alert(1)>', 'HTTP ' + xssTicket.status);

    // ---- 6. Rate limits (fresh random phones — seeded phones untouched) ----
    const otpPhone = freshPhone();
    let otpOk = true;
    for (let i = 0; i < 5; i++) { const r = await req('POST', '/auth/phone/send-otp', { phone: otpPhone, purpose: 'login' }); if (r.status !== 200) otpOk = false; }
    check('ratelimit: OTP send 5/hour allowed (5x 200)', otpOk);
    const otp6 = await req('POST', '/auth/phone/send-otp', { phone: otpPhone, purpose: 'login' });
    check('ratelimit: OTP send 6th in an hour -> 429 RATE_LIMITED', otp6.status === 429 && otp6.json && otp6.json.code === 'RATE_LIMITED', 'HTTP ' + otp6.status);
    const bubuUser = (await login(freshPhone())).access_token;
    let bubuOk = true, bubu21 = null;
    for (let i = 0; i < 21; i++) {
      const r = await req('POST', '/bubu/chat', { message: 'hello bubu ' + i, language: 'en' }, bubuUser);
      if (i < 20 && r.status !== 200) bubuOk = false;
      if (i === 20) bubu21 = r;
    }
    check('ratelimit: BUBU chat 20/min allowed (20x 200)', bubuOk);
    check('ratelimit: BUBU chat 21st in a minute -> 429 RATE_LIMITED + retry_after_seconds', bubu21 && bubu21.status === 429 && bubu21.json && bubu21.json.code === 'RATE_LIMITED' && typeof (bubu21.json.details && bubu21.json.details.retry_after_seconds) === 'number', 'HTTP ' + (bubu21 && bubu21.status) + ' ' + JSON.stringify(bubu21 && bubu21.json));
    const offPhone = freshPhone();
    const offAuth = await login(offPhone);
    let offOk = true;
    for (let i = 0; i < 5; i++) {
      const r = await req('POST', '/offline-requests', { phone: offPhone, pickup: 'Hay Hydra', dropoff: 'Grande Poste', vehicle_type: 'car', proposed_fare: 700, channel: 'sms' }, offAuth.access_token);
      if (r.status !== 201) offOk = false;
    }
    check('ratelimit: offline intake 5/hour allowed (5x 201)', offOk);
    const off6 = await req('POST', '/offline-requests', { phone: offPhone, pickup: 'Hay Hydra', dropoff: 'Grande Poste', vehicle_type: 'car', proposed_fare: 700, channel: 'sms' }, offAuth.access_token);
    check('ratelimit: offline intake 6th in an hour -> 429 RATE_LIMITED', off6.status === 429 && off6.json && off6.json.code === 'RATE_LIMITED', 'HTTP ' + off6.status);

    // ---- 7. Security headers + CORS ----
    const h1 = await rawReq('GET', '/health');
    check('headers: /health has nosniff + DENY + referrer-policy', h1.headers['x-content-type-options'] === 'nosniff' && h1.headers['x-frame-options'] === 'DENY' && !!h1.headers['referrer-policy'], JSON.stringify(h1.headers));
    check('headers: no ACAO without Origin (same-origin default)', !h1.headers['access-control-allow-origin']);
    const h2 = await rawReq('GET', '/users/me', { Authorization: 'Bearer ' + samira, Origin: 'https://evil.example' });
    check('headers: disallowed Origin gets no ACAO', !h2.headers['access-control-allow-origin'], 'acao=' + h2.headers['access-control-allow-origin']);
    const h3 = await rawReq('GET', '/users/me', { Authorization: 'Bearer ' + samira, Origin: 'http://localhost:3000' });
    check('headers: allow-listed Origin gets ACAO echo', h3.headers['access-control-allow-origin'] === 'http://localhost:3000', 'acao=' + h3.headers['access-control-allow-origin']);
    const h4 = await rawReq('OPTIONS', '/users/me', { Origin: 'https://app.kherja.dz', 'Access-Control-Request-Method': 'GET' });
    check('headers: preflight from allow-listed origin -> 204 + ACAO', h4.status === 204 && h4.headers['access-control-allow-origin'] === 'https://app.kherja.dz', 'HTTP ' + h4.status + ' acao=' + h4.headers['access-control-allow-origin']);
    const h5 = await rawReq('OPTIONS', '/users/me', { Origin: 'https://evil.example', 'Access-Control-Request-Method': 'GET' });
    check('headers: preflight from disallowed origin -> 204 WITHOUT ACAO', h5.status === 204 && !h5.headers['access-control-allow-origin'], 'HTTP ' + h5.status);
    const h6 = await rawReq('GET', '/admin');
    check('headers: /admin has CSP + DENY + nosniff', !!h6.headers['content-security-policy'] && h6.headers['x-frame-options'] === 'DENY' && h6.headers['x-content-type-options'] === 'nosniff', 'csp=' + (h6.headers['content-security-policy'] || '').slice(0, 60));
    const h7 = await rawReq('GET', '/api/v1/nope');
    check('headers: 404 error also carries nosniff + JSON error shape', h7.headers['x-content-type-options'] === 'nosniff' && JSON.parse(h7.text).code === 'NOT_FOUND', 'HTTP ' + h7.status);

    // ---- 8. Error-shape fuzz: every 4xx/5xx is JSON {code,message}, no stack, no 500 ----
    const fuzzCases = [
      ['POST', '/rides', {}], ['POST', '/parcels', {}], ['POST', '/goods-deliveries', {}],
      ['POST', '/payments', {}], ['POST', '/ratings', {}], ['POST', '/support/tickets', {}],
      ['POST', '/bubu/chat', { message: 123 }], ['POST', '/sync/queue', {}],
      ['POST', '/drivers/register', {}], ['POST', '/drivers/documents', { type: 'nope' }],
      ['POST', '/offline-requests', {}], ['POST', '/auth/refresh', { refresh_token: 'zzz' }],
      ['GET', '/rides/00000000-0000-0000-0000-000000000000', undefined],
      ['GET', '/parcels/not-a-uuid', undefined], ['GET', '/trips/xyz', undefined],
      ['POST', '/parcels/00000000-0000-0000-0000-000000000000/confirm-delivery', { pin: '12' }],
      ['PATCH', '/users/me', { language: 123 }],
      ['GET', '/admin/users?page=abc&page_size=99999', undefined],
    ];
    for (const [method, path, body] of fuzzCases) {
      const r = await req(method, path, body, riderA);
      const okShape = r.json && typeof r.json.code === 'string' && typeof r.json.message === 'string' && !r.text.includes('stack');
      check('fuzz: ' + method + ' ' + path + ' -> ' + r.status + ' JSON {code,message}, no stack, no 500',
        r.status >= 400 && r.status < 500 && okShape, 'HTTP ' + r.status + ' ' + r.text.slice(0, 120));
    }
    const badJson = await fetch(B + '/rides', { method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + riderA }, body: '{not json' });
    const badJsonText = await badJson.text();
    check('fuzz: malformed JSON body -> 400 JSON {code,message}', badJson.status === 400 && JSON.parse(badJsonText).code === 'VALIDATION_ERROR', 'HTTP ' + badJson.status);
    const unknown = await req('GET', '/definitely-not-a-route', null, riderA);
    check('fuzz: unknown route -> 404 JSON NOT_FOUND', unknown.status === 404 && unknown.json && unknown.json.code === 'NOT_FOUND', 'HTTP ' + unknown.status);

    // ---- 9. Sync replay + idempotency still hold ----
    const sync1 = await req('POST', '/sync/queue', { operations: [{ client_mutation_id: 'sec-addr-1', method: 'POST', path: '/users/me/addresses', body: { label: 'home', address_text: 'Sec Test St' } }] }, riderA);
    const addrN1 = (await req('GET', '/users/me/addresses', null, riderA)).json.data.length;
    const sync2 = await req('POST', '/sync/queue', { operations: [{ client_mutation_id: 'sec-addr-1', method: 'POST', path: '/users/me/addresses', body: { label: 'home', address_text: 'Sec Test St' } }] }, riderA);
    const addrN2 = (await req('GET', '/users/me/addresses', null, riderA)).json.data.length;
    check('sync: replay short-circuits (no duplicate address)', sync1.json.results[0].status === 'confirmed' && sync2.json.results[0].status === 'confirmed' && addrN2 === addrN1, 'counts ' + addrN1 + ' -> ' + addrN2);
    const idemKey = 'sec-idem-' + Date.now();
    const idem1 = await req('POST', '/rides', rideBody, riderA, { 'Idempotency-Key': idemKey });
    const idem2 = await req('POST', '/rides', rideBody, riderA, { 'Idempotency-Key': idemKey });
    check('idempotency: replay returns same ride + header', idem1.status === 201 && idem2.status === 201 && idem1.json.id === idem2.json.id && idem2.headers.get('idempotency-replayed') === 'true', 'HTTP ' + idem1.status + '/' + idem2.status);

    // ---- 10. Legal text no longer over-claims OTP deletion ----
    const privEn = await req('GET', '/privacy?lang=en');
    check('legal: privacy EN states periodic purge (every 10 min), not instant deletion', privEn.status === 200 && privEn.json.body.includes('purged periodically (every 10 minutes)') && !privEn.json.body.includes('deleted after expiry'), 'HTTP ' + privEn.status);
    const privAr = await req('GET', '/privacy?lang=ar');
    check('legal: privacy AR states 10-minute purge, no password claim', privAr.status === 200 && privAr.json.body.includes('كل 10 دقائق') && !privAr.json.body.includes('كلمات المرور'), 'HTTP ' + privAr.status);
    const privFr = await req('GET', '/privacy?lang=fr');
    check('legal: privacy FR states periodic purge', privFr.status === 200 && privFr.json.body.includes('toutes les 10 minutes'), 'HTTP ' + privFr.status);

    // ---- 11. Phase 7 (BUBU): scrypt PIN migration + lazy upgrade ----
    // (a) New hashes are versioned scrypt, verify, wrong PIN fails,
    //     and two hashes of the same PIN differ (random salt).
    const t0 = Date.now();
    const scryptH1 = pinHash('4821');
    const hashMs = Date.now() - t0;
    check('pin: pinHash format is scrypt$v1$16384$8$1$salt$key', /^scrypt\$v1\$16384\$8\$1\$[0-9a-f]{32}\$[0-9a-f]{64}$/.test(scryptH1), scryptH1.slice(0, 40) + '...');
    check('pin: scrypt hash verifies correct PIN', pinVerify('4821', scryptH1) === true);
    check('pin: scrypt hash rejects wrong PIN', pinVerify('4822', scryptH1) === false);
    check('pin: two hashes of same PIN differ (random salt)', pinHash('4821') !== scryptH1);
    check('pin: scrypt pinHash is fast enough for the confirm path (<500ms)', hashMs < 500, hashMs + 'ms');
    check('pin: scrypt hash does not need rehash', pinNeedsRehash(scryptH1) === false);
    // (b) Old salted-SHA-256 format still verifies, needs rehash.
    const oldH = oldSaltedSha256('1357');
    check('pin: old salted-SHA-256 hash still verifies', pinVerify('1357', oldH) === true);
    check('pin: old salted-SHA-256 hash rejects wrong PIN', pinVerify('1358', oldH) === false);
    check('pin: old salted-SHA-256 hash needs rehash', pinNeedsRehash(oldH) === true);
    // (c) Malformed / empty stored values never verify.
    check('pin: null / empty / garbage stored hash never verifies',
      pinVerify('1234', null) === false && pinVerify('1234', '') === false &&
      pinVerify('1234', 'garbage') === false && pinVerify('1234', 'scrypt$v1$bad') === false &&
      pinVerify('1234', 'scrypt$v1$999999999$8$1$00$00') === false);
    // (d) Seed PIN 4821: the seeded parcel keeps its legacy unsalted
    //     hash and still verifies (exercises the legacy path).
    const seedRow = (() => {
      const db = openScratchDb();
      try { return db.prepare("SELECT delivery_pin_hash AS h FROM parcels WHERE description = 'Documents in an envelope'").get(); }
      finally { db.close(); }
    })();
    check('pin: seed parcel hash is legacy unsalted format (kept deliberately)', !!seedRow && !seedRow.h.includes('$') && /^[0-9a-f]{64}$/.test(seedRow.h));
    check('pin: seed PIN 4821 verifies against legacy hash', !!seedRow && pinVerify('4821', seedRow.h) === true);
    check('pin: seed PIN wrong value rejected', !!seedRow && pinVerify('4822', seedRow.h) === false);
    check('pin: legacy seed hash needs rehash', !!seedRow && pinNeedsRehash(seedRow.h) === true);
    // (e) Lazy upgrade, end to end (parcel): create parcel (new PIN is
    //     scrypt), downgrade its stored hash to old salted-SHA-256,
    //     confirm via HTTP -> 200, stored hash is now scrypt, and the
    //     confirmation left an audit entry.
    const ahmedProfileId = (await req('GET', '/drivers/me', null, ahmed)).json.id;
    const upParcel = await req('POST', '/parcels', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, recipient_name: 'Ahmed B.', recipient_phone: '+213555987654', size: 'medium', payment_method: 'cash' }, riderA);
    const upParcelId = upParcel.json.id, upPin = upParcel.json.delivery_pin;
    check('pin: upgrade parcel created, PIN is scrypt', upParcel.status === 201 && pinNeedsRehash(getPinHash('parcels', upParcelId)) === false);
    setPinHash('parcels', upParcelId, oldSaltedSha256(upPin)); // simulate a pre-Phase-7 row
    check('pin: downgraded parcel hash is old format', pinNeedsRehash(getPinHash('parcels', upParcelId)) === true);
    await req('POST', '/parcels/' + upParcelId + '/assign', { driver_id: ahmedProfileId }, admin);
    const upWrong = await req('POST', '/parcels/' + upParcelId + '/confirm-delivery', { pin: upPin === '000000' ? '111111' : '000000' }, ahmed); // 6-digit PIN (contracts v2)
    check('pin: old-format parcel, wrong PIN -> 401 and NOT upgraded', upWrong.status === 401 && pinNeedsRehash(getPinHash('parcels', upParcelId)) === true, 'HTTP ' + upWrong.status);
    const upConfirm = await req('POST', '/parcels/' + upParcelId + '/confirm-delivery', { pin: upPin }, ahmed);
    const upHashAfter = getPinHash('parcels', upParcelId);
    check('pin: old-format parcel, correct PIN -> 200 delivered', upConfirm.status === 200 && upConfirm.json.status === 'delivered', 'HTTP ' + upConfirm.status);
    check('pin: lazy upgrade re-hashed to scrypt on success', upHashAfter.startsWith('scrypt$v1$') && pinVerify(upPin, upHashAfter) === true, upHashAfter.slice(0, 30) + '...');
    check('pin: parcel PIN confirm wrote audit_log entry', countAudit('parcel_delivered_pin', upParcelId) === 1);
    // (f) Lazy upgrade, end to end (goods): same downgrade -> confirm
    //     -> scrypt flow on the goods table.
    const upGoods = await req('POST', '/goods-deliveries', { category: 'food', pickup_address: 'Hay Hydra', dropoff_address: 'Grande Poste', description: 'Lunch', fare: 500, payment_method: 'cash' }, riderA);
    const upGoodsId = upGoods.json.id, upGoodsPin = upGoods.json.delivery_pin;
    setPinHash('goods_deliveries', upGoodsId, oldSaltedSha256(upGoodsPin));
    await req('POST', '/goods-deliveries/' + upGoodsId + '/assign', { driver_id: ahmedProfileId }, admin);
    await req('POST', '/goods-deliveries/' + upGoodsId + '/status', { status: 'picked_up' }, ahmed);
    await req('POST', '/goods-deliveries/' + upGoodsId + '/status', { status: 'in_transit' }, ahmed);
    const upGoodsConfirm = await req('POST', '/goods-deliveries/' + upGoodsId + '/confirm-delivery', { pin: upGoodsPin }, ahmed);
    const upGoodsHashAfter = getPinHash('goods_deliveries', upGoodsId);
    check('pin: old-format goods, correct PIN -> 200 delivered', upGoodsConfirm.status === 200 && upGoodsConfirm.json.status === 'delivered', 'HTTP ' + upGoodsConfirm.status);
    check('pin: goods lazy upgrade re-hashed to scrypt on success', upGoodsHashAfter.startsWith('scrypt$v1$') && pinVerify(upGoodsPin, upGoodsHashAfter) === true);
    check('pin: goods PIN confirm wrote audit_log entry', countAudit('goods_delivered_pin', upGoodsId) === 1);
    // P-H1 (Phase 7): production + DEMO_OTP=true must refuse to boot.
    // Spawns a second server (own scratch DB copy, own port) and asserts
    // it exits 1 with the FATAL line and never serves /health.
    {
      const prodDb = '/tmp/kherja-p4-security-prod.db';
      if (fs.existsSync(prodDb)) fs.unlinkSync(prodDb);
      fs.copyFileSync(BACKUP_DB, prodDb);
      const prodLog = '/tmp/kherja-p4-security-prod.log';
      const prodFd = fs.openSync(prodLog, 'w');
      const prodProc = spawn('node', ['server.js'], {
        cwd: SERVER_DIR,
        env: { ...process.env, PORT: '8099', KHERJA_DB: prodDb, DEMO_OTP: 'true',
          TOKEN_SECRET: 'prod-refusal-test-secret-long-enough-1234', NODE_ENV: 'production' },
        stdio: ['ignore', prodFd, prodFd],
      });
      const prodExit = await new Promise((resolve) => {
        let done = false;
        const to = setTimeout(() => { if (!done) { done = true; prodProc.kill('SIGKILL'); resolve(null); } }, 10000);
        prodProc.on('exit', (code) => { if (!done) { done = true; clearTimeout(to); resolve(code); } });
      });
      fs.closeSync(prodFd);
      let prodHealthUp = false;
      try { const h = await fetch('http://localhost:8099/health').then((r) => r.json()); prodHealthUp = !!(h && h.status === 'ok'); } catch (_) { /* refused: expected */ }
      const prodLogText = fs.existsSync(prodLog) ? fs.readFileSync(prodLog, 'utf8') : '';
      check('prod guard: NODE_ENV=production + DEMO_OTP=true refuses to start (exit 1)', prodExit === 1, 'exit=' + prodExit);
      check('prod guard: refused server never serves /health', prodHealthUp === false);
      check('prod guard: FATAL line logged', prodLogText.includes('FATAL: DEMO_OTP=true and NODE_ENV=production'));
      if (fs.existsSync(prodDb)) fs.unlinkSync(prodDb);
    }

    // ---- 12. Phase 8 (P6): logout actually revokes, OTPs are scrypt,
    //      offline GET enforces ownership, production seeds no demo data ----
    // (a) Plain logout (empty body, as iOS sent it) must kill BOTH tokens.
    {
      const loPhone = freshPhone();
      const lo = await login(loPhone);
      const loOut = await req('POST', '/auth/logout', {}, lo.access_token);
      check('logout: plain logout (empty body) -> 204', loOut.status === 204, 'HTTP ' + loOut.status);
      const loMe = await req('GET', '/users/me', null, lo.access_token);
      check('logout: access token dead after plain logout -> 401', loMe.status === 401, 'HTTP ' + loMe.status);
      const loRef = await req('POST', '/auth/refresh', { refresh_token: lo.refresh_token });
      check('logout: paired refresh token dead after plain logout -> 401', loRef.status === 401, 'HTTP ' + loRef.status);
    }
    // (b) Logout with refresh_token in the body (old-client path) still works.
    {
      const lo2 = await login(freshPhone());
      const lo2Out = await req('POST', '/auth/logout', { refresh_token: lo2.refresh_token }, lo2.access_token);
      check('logout: logout with refresh_token in body -> 204', lo2Out.status === 204, 'HTTP ' + lo2Out.status);
      check('logout: access token dead after body logout -> 401',
        (await req('GET', '/users/me', null, lo2.access_token)).status === 401);
      check('logout: refresh token dead after body logout -> 401',
        (await req('POST', '/auth/refresh', { refresh_token: lo2.refresh_token })).status === 401);
    }
    // (c) all_devices logout kills a second live session (access + refresh).
    {
      const multiPhone = freshPhone();
      const sessA = await login(multiPhone);
      const sessB = await login(multiPhone);
      const allOut = await req('POST', '/auth/logout', { all_devices: true }, sessA.access_token);
      check('logout: all_devices logout -> 204', allOut.status === 204, 'HTTP ' + allOut.status);
      check('logout: other session access token dead after all_devices -> 401',
        (await req('GET', '/users/me', null, sessB.access_token)).status === 401);
      check('logout: other session refresh token dead after all_devices -> 401',
        (await req('POST', '/auth/refresh', { refresh_token: sessB.refresh_token })).status === 401);
      const afterAll = await login(multiPhone);
      check('logout: fresh login still works after all_devices logout', !!afterAll.access_token);
    }
    // (d) OTP codes are scrypt-hashed now; legacy rows still verify.
    {
      check('otp: otpHash format is scrypt$v1$', /^scrypt\$v1\$16384\$8\$1\$[0-9a-f]{32}\$[0-9a-f]{64}$/.test(otpHash('1234')));
      check('otp: otpVerify accepts correct code', otpVerify('1234', otpHash('1234')) === true);
      check('otp: otpVerify rejects wrong code', otpVerify('1235', otpHash('1234')) === false);
      check('otp: otpVerify accepts legacy sha256 row', otpVerify('1234', sha256('1234|kherja-otp-salt')) === true);
      const otpPhone = freshPhone();
      await req('POST', '/auth/phone/send-otp', { phone: otpPhone, purpose: 'login' });
      const stored = (() => { const db = openScratchDb(); try { return db.prepare('SELECT code_hash AS h FROM otp_codes WHERE phone = ? ORDER BY created_at DESC LIMIT 1').get(otpPhone).h; } finally { db.close(); } })();
      check('otp: stored OTP hash is scrypt (not fast SHA-256)', typeof stored === 'string' && stored.startsWith('scrypt$v1$'), String(stored).slice(0, 30) + '...');
      const otpLogin = await req('POST', '/auth/phone/verify-otp', { phone: otpPhone, otp: '1234' });
      check('otp: scrypt-hashed OTP verifies over HTTP -> 200', otpLogin.status === 200 && !!otpLogin.json.access_token, 'HTTP ' + otpLogin.status);
      const legPhone = freshPhone();
      insertOtp(legPhone, '1234'); // legacy sha256 row, direct insert
      const legLogin = await req('POST', '/auth/phone/verify-otp', { phone: legPhone, otp: '1234' });
      check('otp: legacy sha256 OTP row still verifies -> 200', legLogin.status === 200 && !!legLogin.json.access_token, 'HTTP ' + legLogin.status);
    }
    // (e) GET /offline-requests/:id enforces ownership (was open to any
    //     logged-in user); gateway secret still required without auth.
    {
      const offA = await login(freshPhone());
      const offB = await login(freshPhone());
      const offCreate = await req('POST', '/offline-requests', { phone: offA.user.phone, pickup: 'Hay Hydra', dropoff: 'Grande Poste', vehicle_type: 'car', proposed_fare: 700, channel: 'sms' }, offA.access_token);
      const offId = offCreate.json.id;
      check('offline-get: owner reads own request -> 200', (await req('GET', '/offline-requests/' + offId, null, offA.access_token)).status === 200);
      check('offline-get: stranger reading another user request -> 403',
        (await req('GET', '/offline-requests/' + offId, null, offB.access_token)).status === 403);
      check('offline-get: admin reads any request -> 200', (await req('GET', '/offline-requests/' + offId, null, admin)).status === 200);
      check('offline-get: wrong gateway secret, no auth -> 401',
        (await req('POST', '/offline-requests', { phone: offA.user.phone, pickup: 'Hay Hydra', dropoff: 'Grande Poste', vehicle_type: 'car' }, null, { 'X-SMS-Gateway-Secret': 'wrong-secret' })).status === 401);
    }
    // (f) Production seed gate: a fresh production DB gets platform_config
    //     only — no demo super_admin, Samira, Ahmed, ride or parcel.
    {
      const seedDb = '/tmp/kherja-p4-security-prodseed.db';
      if (fs.existsSync(seedDb)) fs.unlinkSync(seedDb);
      const seedLog = '/tmp/kherja-p4-security-prodseed.log';
      // Phase 8: in Postgres mode the fresh production database is a
      // scratch PG database (named after seedDb), reset before boot.
      // In SQLite mode there is no fresh production database: a
      // production boot on SQLite is refused by design (see below).
      let seedUrl = null;
      if (process.env.DB_DRIVER === 'postgres' || process.env.DB_DRIVER === 'pg') {
        const { resetPgDatabase, withDatabase, pgDbNameFor } = require('./pg-testutil');
        seedUrl = withDatabase(process.env.DATABASE_URL, pgDbNameFor(seedDb));
        await resetPgDatabase(seedUrl);
      }
      const seedProc = spawn('node', ['server.js'], {
        cwd: SERVER_DIR,
        env: { ...process.env, PORT: '8099', KHERJA_DB: seedDb, ...(seedUrl ? { DATABASE_URL: seedUrl } : {}),
          TOKEN_SECRET: 'prod-seed-test-secret-long-enough-1234', NODE_ENV: 'production', PIN_ENC_KEY: 'pin-enc-key-for-prod-seed-test-0123456789' },
        stdio: ['ignore', fs.openSync(seedLog, 'w'), fs.openSync(seedLog, 'w')],
      });
      try {
        // Phase 8: in SQLite mode a production boot is REFUSED by design
        // (NODE_ENV=production requires DB_DRIVER=postgres — the old
        // behaviour of booting production on a fresh SQLite file is
        // gone, deliberately). Verify the refusal, not a boot. The
        // seed gate itself (platform_config only, no demo users) is
        // verified in Postgres mode below.
        if (!seedUrl) {
          const seedExit = await new Promise((resolve) => {
            if (seedProc.exitCode !== null) return resolve(seedProc.exitCode);
            let done = false;
            const to = setTimeout(() => { if (!done) { done = true; try { seedProc.kill('SIGKILL'); } catch (_) {} resolve(null); } }, 10000);
            seedProc.on('exit', (code) => { if (!done) { done = true; clearTimeout(to); resolve(code); } });
          });
          await sleep(200);
          const seedLogText = fs.existsSync(seedLog) ? fs.readFileSync(seedLog, 'utf8') : '';
          check('prod seed: production + SQLite refuses to start (exit 1)', seedExit === 1, 'exit=' + seedExit);
          check('prod seed: refusal names the DB_DRIVER=postgres requirement', seedLogText.includes('requires DB_DRIVER=postgres'));
          check('prod seed: no production DB file was created', !fs.existsSync(seedDb));
        } else {
        let seedUp = false;
        for (let i = 0; i < 50; i++) {
          try { const h = await fetch('http://localhost:8099/health').then((r) => r.json()); if (h && h.status === 'ok') { seedUp = true; break; } } catch (_) { /* not up yet */ }
          await sleep(200);
        }
        check('prod seed: production server starts on a fresh DB (demo_otp:false)', seedUp);
        if (seedUp) {
          const h = await fetch('http://localhost:8099/health').then((r) => r.json());
          check('prod seed: /health demo_otp is false', h.demo_otp === false);
          const soProd = await fetch('http://localhost:8099/api/v1/auth/phone/send-otp', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ phone: freshPhone(), purpose: 'login' }) }).then((r) => r.json());
          check('prod seed: send-otp in production returns no code', soProd && !('demo_otp' in soProd), JSON.stringify(soProd));
        }
        // Phase 8: in Postgres mode there is no file — verify the fresh
        // scratch PG database directly.
        if (seedUrl) {
          const { openTestDb } = require('./pg-testutil');
          const sdb = openTestDb(seedDb, { databaseUrl: seedUrl });
          try {
            check('prod seed: zero users in fresh production DB', sdb.prepare('SELECT COUNT(*) AS c FROM users').get().c === 0);
            check('prod seed: platform_config row exists', sdb.prepare('SELECT COUNT(*) AS c FROM platform_config').get().c === 1);
            check('prod seed: no seed rides/parcels', sdb.prepare('SELECT COUNT(*) AS c FROM rides').get().c === 0 && sdb.prepare('SELECT COUNT(*) AS c FROM parcels').get().c === 0);
          } finally { sdb.close(); }
        }
        }
      } finally {
        seedProc.kill('SIGKILL');
        await sleep(300);
        if (seedUrl) {
          const { dropPgDatabase } = require('./pg-testutil');
          try { await dropPgDatabase(seedUrl); } catch (_) { /* scratch cleanup is best-effort */ }
        }
        if (fs.existsSync(seedDb)) fs.unlinkSync(seedDb);
      }
    }
  } catch (e) {
    console.error('SECURITY TEST ERROR', e);
    failures++;
    failedNames.push('harness error: ' + e.message);
  } finally {
    if (serverProc) { serverProc.kill('SIGTERM'); await sleep(500); }
  }
  console.log('PASSED ' + passes + ' / ' + (passes + failures));
  if (failures) { console.log('FAILURES:'); for (const n of failedNames) console.log('  - ' + n); }
  console.log(failures === 0 ? 'SECURITY TEST: ALL PASS' : 'SECURITY TEST: ' + failures + ' FAILURE(S)');
  process.exit(failures === 0 ? 0 : 1);
})();
