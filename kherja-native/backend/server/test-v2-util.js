// Shared helpers for the contracts-v2 suites (test-pin / test-sos / test-mesh / test-pricing-v2). Zero deps.
// Server: PORT=8097 KHERJA_DB=/tmp/be-v2.db DEMO_OTP=true node server.js
// Suites: KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v2.db node test-<name>.js
'use strict';
const crypto = require('node:crypto');
const { DatabaseSync } = require('node:sqlite');
const B = process.env.KHERJA_BASE || 'http://localhost:8080/api/v1';
const DB_PATH = process.env.KHERJA_DB;

function makeChecker(name) {
  const st = { pass: 0, fail: 0 };
  const check = (n, cond, detail) => { console.log((cond ? 'PASS ' : 'FAIL ') + n + (detail !== undefined && !cond ? ' — ' + detail : '')); cond ? st.pass++ : st.fail++; return !!cond; };
  const done = () => { console.log('\n' + name + ': ' + st.pass + ' passed, ' + st.fail + ' failed' + (st.fail ? '' : ' — ALL PASS')); process.exit(st.fail ? 1 : 0); };
  return { check, done, st };
}
async function req(method, path, body, token, headers) {
  const res = await fetch(B + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(headers || {}) },
    body: body !== undefined && body !== null ? JSON.stringify(body) : undefined });
  const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) { /* 204 */ }
  return { status: res.status, json, headers: res.headers };
}
const phone = () => '+2135' + String(crypto.randomInt(10000000, 99999999));
async function login(ph) {
  await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' });
  if (!r.json || !r.json.access_token) throw new Error('login failed ' + ph + ' HTTP ' + r.status);
  return { token: r.json.access_token, user: r.json.user };
}
// The seeded admin phone is subject to the real 5-OTP-sends/hour limit, and several suites share one DB:
// reuse one admin session across suites (cached access + refresh token in the temp dir, keyed by base URL).
async function adminLogin() {
  const file = require('node:path').join(require('node:os').tmpdir(), 'bubu-v2-admin-' + crypto.createHash('sha256').update(B + (DB_PATH || '')).digest('hex').slice(0, 12) + '.json');
  const fs = require('node:fs');
  let c = null; try { c = JSON.parse(fs.readFileSync(file, 'utf8')); } catch (_) { /* none */ }
  if (c && (await req('GET', '/users/me', null, c.access)).status === 200) return c.access;
  if (c && c.refresh) {
    const r = await req('POST', '/auth/refresh', { refresh_token: c.refresh });
    if (r.status === 200 && r.json.access_token) { fs.writeFileSync(file, JSON.stringify({ access: r.json.access_token, refresh: r.json.refresh_token || c.refresh }), { mode: 0o600 }); return r.json.access_token; }
  }
  await req('POST', '/auth/phone/send-otp', { phone: '+213555000000', purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone: '+213555000000', otp: '1234' });
  if (!r.json || !r.json.access_token) throw new Error('admin login failed HTTP ' + r.status);
  fs.writeFileSync(file, JSON.stringify({ access: r.json.access_token, refresh: r.json.refresh_token }), { mode: 0o600 });
  return r.json.access_token;
}
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
async function makeDriver(admin, type) {
  const a = await login(phone());
  const reg = await req('POST', '/drivers/register', { vehicle: { type: type || 'car', make: 'Toyota', model: 'Corolla', plate_number: 'V2-' + crypto.randomInt(1, 99999) }, city: 'Algiers', wilaya: 'Alger' }, a.token);
  for (const d of DOCS) {
    const doc = await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, a.token);
    await req('POST', '/admin/drivers/' + reg.json.id + '/documents/' + doc.json.id + '/review', { status: 'approved' }, admin);
  }
  await req('POST', '/admin/drivers/' + reg.json.id + '/approve', {}, admin);
  const tk = (await login(a.user.phone)).token;
  await fundDriver(admin, reg.json.id, 3125); // wallet V3: prepaid balance needed to go online
  await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, tk);
  return { token: tk, pid: reg.json.id, user: a.user, phone: a.user.phone };
}
// wallet V3: credit a driver's prepaid balance through the staff adjustment endpoint (needs commissions.manage; super_admin has it)
async function fundDriver(admin, pid, dzd) {
  const r = await req('POST', '/admin/wallet/drivers/' + pid + '/adjustments', { kind: 'adjustment', amount_dzd: dzd, reason: 'test credit' }, admin, { 'Idempotency-Key': 'fund-' + pid + '-' + Date.now() + '-' + Math.random().toString(36).slice(2) });
  if (r.status !== 201) throw new Error('fundDriver failed ' + r.status + ' ' + JSON.stringify(r.json));
}
async function makeStaff(admin, perms) {
  const ph = phone();
  const r = await req('POST', '/admin/staff', { phone: ph, full_name: 'Staff ' + perms.join('+'), permissions: perms }, admin);
  if (r.status !== 201) throw new Error('staff create failed ' + r.status + ' ' + JSON.stringify(r.json));
  return (await login(ph)).token;
}
function rawDb() { if (/^(postgres|pg)$/i.test(process.env.DB_DRIVER || '')) return require('./pg-testutil').openTestDb(DB_PATH); const d = new DatabaseSync(DB_PATH); d.exec('PRAGMA busy_timeout = 5000'); return d; }
// ECDSA P-256 device key: SPKI DER base64 + signer (DER or IEEE-P1363 base64 signatures).
function deviceKey() {
  const { publicKey, privateKey } = crypto.generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
  return {
    spki: publicKey.export({ type: 'spki', format: 'der' }).toString('base64'),
    sign: (data, enc) => crypto.sign('sha256', Buffer.from(data, 'utf8'), { key: privateKey, dsaEncoding: enc || 'der' }).toString('base64'),
  };
}
module.exports = { B, DB_PATH, makeChecker, req, phone, login, adminLogin, makeDriver, fundDriver, makeStaff, rawDb, deviceKey };
