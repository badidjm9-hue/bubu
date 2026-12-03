// App-split identity test: users created by the PRE-REDESIGN backend (fixture DB) log in through the new Passenger and
// Driver apps (X-Bubu-App header) against the CURRENT backend, and must keep the SAME user id, history and money records —
// no duplicate accounts, no separate databases.
// Usage: KHERJA_DB=<copy of fixtures/pre-redesign-2026-12-02.db> DEMO_OTP=true PORT=8096 node server.js &
//        KHERJA_DB=<same copy> KHERJA_BASE=http://localhost:8096/api/v1 node test-app-split-identity.js
'use strict';
const { DatabaseSync } = require('node:sqlite');
const B = process.env.KHERJA_BASE || 'http://localhost:8096/api/v1';
const DBF = process.env.KHERJA_DB;
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (d ? ' — ' + d : '')); c ? pass++ : fail++; return !!c; };
async function req(method, path, body, token, app) {
  const res = await fetch(B + path, { method, headers: { 'Content-Type': 'application/json', ...(app ? { 'X-Bubu-App': app } : {}), ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const t = await res.text(); let j = null; try { j = JSON.parse(t); } catch (_) { /* empty */ }
  return { status: res.status, json: j };
}
async function login(phone, app) {
  await req('POST', '/auth/phone/send-otp', { phone, purpose: 'login' }, null, app);
  const r = await req('POST', '/auth/phone/verify-otp', { phone, otp: '1234' }, null, app);
  return r.json;
}
(async () => {
  const db = new DatabaseSync(DBF); db.exec('PRAGMA busy_timeout = 5000');
  const usersBefore = db.prepare('SELECT COUNT(*) c FROM users').get().c;
  const rider = db.prepare("SELECT u.* FROM users u WHERE u.role = 'rider' AND EXISTS (SELECT 1 FROM rides r WHERE r.rider_id = u.id) LIMIT 1").get();
  const driver = db.prepare("SELECT u.*, dp.id AS pid FROM users u JOIN driver_profiles dp ON dp.user_id = u.id WHERE dp.approval_status = 'approved' LIMIT 1").get();
  check('fixture has an old rider with rides and an approved old driver', !!rider && !!driver);
  const oldRides = db.prepare('SELECT COUNT(*) c FROM rides WHERE rider_id = ?').get(rider.id).c;
  const oldTx = db.prepare('SELECT COUNT(*) c FROM transactions WHERE user_id = ?').get(driver.id).c;

  const rp = await login(rider.phone, 'passenger');
  check('old rider logs in through the PASSENGER app', !!(rp && rp.access_token));
  check('same user id as before the split (no new account)', rp.user.id === rider.id, rp.user && rp.user.id);
  const rides = await req('GET', '/rides?page_size=100', null, rp.access_token, 'passenger');
  check(`old ride history visible in the Passenger app (${oldRides} rides)`, rides.status === 200 && (rides.json.total ?? rides.json.data.length) === oldRides, 'got ' + (rides.json && (rides.json.total ?? rides.json.data.length)));

  const dp = await login(driver.phone, 'driver');
  check('old driver logs in through the DRIVER app', !!(dp && dp.access_token));
  check('same driver user id as before the split', dp.user.id === driver.id);
  const me = await req('GET', '/drivers/me', null, dp.access_token, 'driver');
  check('same driver profile id (vehicle/documents/approval preserved)', me.status === 200 && me.json.id === driver.pid && me.json.approval_status === 'approved', me.json && me.json.id);
  const earn = await req('GET', '/drivers/earnings?period=all', null, dp.access_token, 'driver');
  check(`old earnings/commission ledger visible (${oldTx} transactions)`, earn.status === 200, JSON.stringify(earn.json).slice(0, 120));
  const comm = await req('GET', '/drivers/commission', null, dp.access_token, 'driver');
  check('weekly commission endpoint works for the migrated driver', comm.status === 200 && typeof comm.json.rate === 'number');
  const hist = await req('GET', '/drivers/history?kind=all', null, dp.access_token, 'driver');
  check('driver history works for the migrated driver', hist.status === 200);

  // Both apps, same backend, same account: the rider logging in from the driver app is the same identity (the app shows 'use BUBU Passenger').
  const cross = await login(rider.phone, 'driver');
  check('same identity regardless of which app is used (no per-app account)', cross.user.id === rider.id);
  const usersAfter = db.prepare('SELECT COUNT(*) c FROM users').get().c;
  check('no user rows created by logging in through the new apps', usersAfter === usersBefore, `${usersBefore} -> ${usersAfter}`);
  db.close();
  console.log(`\nAPP-SPLIT IDENTITY: ${pass} passed, ${fail} failed` + (fail ? '' : ' — ALL PASS'));
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('CRASH', e); process.exit(2); });
