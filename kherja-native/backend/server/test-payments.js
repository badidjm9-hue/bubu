// KHERJA payment-webhook + idempotency test harness (Phase 7, workstream F).
// Zero dependencies, no real payment account, no real money.
//
// What it does:
//   1. Starts a LOCAL fake payment provider (in this file) on 127.0.0.1.
//      The fake answers POST /checkout with a checkout_url + provider_reference
//      and GET /checkout/<ref> with a status. It is a stub: nothing here is
//      a real charge, a real merchant account, or a real provider.
//   2. Starts a scratch copy of the real server (node server.js) on a fresh
//      temp SQLite DB (KHERA_DB -> tmp file; seeded Samira/Ahmed/admin),
//      with PAYMENTS_PROVIDER=http pointed at the fake provider and
//      PAYMENTS_WEBHOOK_SECRET set to a local test secret.
//   3. Drives the real API end-to-end: POST /payments (createPaymentIntent
//      against the fake provider), GET /payments/:id (client polling path),
//      POST /payments/webhook (signed stub events), and reads the ledger
//      (transactions table) straight from the scratch DB as ground truth.
//
// Covered cases (numbered as in the Phase 7 brief):
//   (1) paid event -> payment paid + ledger posted exactly once + commission
//   (2) failed event -> payment failed, no ledger
//   (3) pending event -> payment stays pending, no ledger
//   (4) refunded event (after paid) -> payment refunded + ledger reversal
//   (5) duplicated delivery of the same event -> single ledger posting
//   (6) replay of an already-paid event -> already_paid, no double posting
//   (7) bad signature -> 401, no state change (incl. tampered body)
//   (8) missing signature -> 401, no state change
//   (9) unknown provider_reference -> 200 received:false, no crash, no posting
//  (10) out-of-order events (refund before paid) -> safe, no negative ledger
//
// Signature shapes exercised: raw hex (most cases), "sha256=" (case 4),
// "t=<unix>,v1=" Chargily-style (case 4 paid leg).
//
// KNOWN GAPS (server.js, not this harness): the current webhook handler only
// transitions payments on PAID events. Failed/refunded events are acknowledged
// with received:false and change nothing, so cases (2), (4) and (10) FAIL
// here until the handler is extended — see PATCH_SPEC in the summary output
// and in the final report. This harness asserts the specified end states, so
// a FAIL on those cases is the evidence for the patch, not a harness bug.
//
// Usage: node test-payments.js   (from backend/server/)
// Exit 0 only when every case passes; otherwise exit 1.
'use strict';
const http = require('node:http');
const crypto = require('node:crypto');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawn } = require('node:child_process');
const { DatabaseSync } = require('node:sqlite');

const WEBHOOK_SECRET = 'whsec-test-payments-harness-only';
const COMMISSION_RATE = 0.15; // seeded platform_config value
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

let passes = 0, failures = 0;
const failedNames = [];
const gapNames = [];
function check(name, cond, detail, opts) {
  const isGap = opts && opts.gap === true;
  console.log((cond ? 'PASS' : 'FAIL') + (cond ? '' : (isGap ? ' (KNOWN GAP — server.js patch needed)' : '')) + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++;
  else {
    failures++;
    failedNames.push(name);
    if (isGap) gapNames.push(name);
  }
}
const moneyEq = (a, b) => Math.abs(Number(a) - Number(b)) < 0.005;
const round2 = (n) => Math.round(n * 100) / 100;

function freePort() {
  return new Promise((resolve, reject) => {
    const s = http.createServer();
    s.once('error', reject);
    s.listen(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => resolve(p)); });
  });
}

// ---- Local fake payment provider (stub only — no real provider) -----------
const fakeSeen = [];
const fake = http.createServer((req, res) => {
  let body = '';
  req.on('data', (c) => { body += c; });
  req.on('end', () => {
    fakeSeen.push({ method: req.method, url: req.url, body });
    res.setHeader('Content-Type', 'application/json');
    if (req.method === 'POST' && req.url === '/checkout') {
      let b = {};
      try { b = JSON.parse(body); } catch (_) { /* ignore */ }
      const ref = 'ord_' + String(b.reference || 'unknown').slice(0, 8);
      res.writeHead(200);
      res.end(JSON.stringify({ checkout_url: 'https://pay.example/checkout/' + ref, provider_reference: ref }));
    } else if (req.method === 'GET' && req.url.startsWith('/checkout/')) {
      const ref = decodeURIComponent(req.url.slice('/checkout/'.length));
      res.writeHead(200);
      res.end(JSON.stringify({ id: ref, status: 'paid' }));
    } else {
      res.writeHead(404);
      res.end(JSON.stringify({ error: 'not found' }));
    }
  });
});

(async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'kherja-payments-'));
  const scratchDb = path.join(tmpDir, 'kherja-test.db');
  const serverLogPath = path.join(tmpDir, 'server.log');
  const serverLog = fs.openSync(serverLogPath, 'w');
  let server = null;
  let db = null;
  try {
    await new Promise((r, rej) => { fake.once('error', rej); fake.listen(0, '127.0.0.1', r); });
    const fakePort = fake.address().port;
    const apiPort = await freePort();
    const BASE = 'http://127.0.0.1:' + apiPort + '/api/v1';

    // ---- Start scratch server -------------------------------------------
    // Phase 8: in Postgres mode the server ignores KHERJA_DB, so the
    // scratch database must be reset (fresh) first; the server then
    // creates the schema + seed on it. SQLite mode is unchanged.
    if (process.env.DB_DRIVER === 'postgres' || process.env.DB_DRIVER === 'pg') {
      if (!process.env.DATABASE_URL) throw new Error('DB_DRIVER=postgres but DATABASE_URL is not set (needed for the payments suite scratch DB)');
      const { resetPgDatabase } = require('./pg-testutil');
      await resetPgDatabase(process.env.DATABASE_URL);
    }
    server = spawn(process.execPath, ['server.js'], {
      cwd: __dirname,
      env: {
        ...process.env,
        PORT: String(apiPort),
        KHERJA_DB: scratchDb,
        DEMO_OTP: 'true',
        PAYMENTS_PROVIDER: 'http',
        PAYMENTS_PROVIDER_URL: 'http://127.0.0.1:' + fakePort + '/checkout',
        PAYMENTS_API_KEY: 'test-key',
        PAYMENTS_WEBHOOK_SECRET: WEBHOOK_SECRET,
      },
      stdio: ['ignore', serverLog, serverLog],
    });
    const healthOk = await (async () => {
      for (let i = 0; i < 75; i++) {
        try {
          const r = await fetch('http://127.0.0.1:' + apiPort + '/health');
          if (r.ok) return true;
        } catch (_) { /* not up yet */ }
        await sleep(200);
      }
      return false;
    })();
    check('scratch server starts on fresh DB (health ok)', healthOk === true, healthOk ? 'port ' + apiPort : 'server did not come up; see ' + serverLogPath);
    if (!healthOk) throw new Error('server failed to start');

    // Phase 8: driver-aware direct DB reads (ledger verification). In
    // Postgres mode this is a PgHandle on DATABASE_URL; the PRAGMA below
    // is a no-op there. SQLite mode is unchanged.
    const { openTestDb } = require('./pg-testutil');
    db = openTestDb(scratchDb, { readOnly: true });
    db.exec('PRAGMA busy_timeout = 5000');

    // ---- API helpers -----------------------------------------------------
    async function req(method, p, body, token, extraHeaders) {
      const res = await fetch(BASE + p, {
        method,
        headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(extraHeaders || {}) },
        body: body ? JSON.stringify(body) : undefined,
      });
      const text = await res.text();
      let json = null;
      try { json = JSON.parse(text); } catch (_) { /* empty */ }
      return { status: res.status, json, text };
    }
    async function login(phone) {
      await req('POST', '/auth/phone/send-otp', { phone, purpose: 'login' });
      const r = await req('POST', '/auth/phone/verify-otp', { phone, otp: '1234' });
      if (!r.json || !r.json.access_token) throw new Error('login failed for ' + phone + ': HTTP ' + r.status + ' ' + JSON.stringify(r.json));
      return r.json;
    }
    async function getPayment(id, token) {
      const r = await req('GET', '/payments/' + id, null, token);
      return r;
    }
    // Ledger ground truth, straight from the scratch DB.
    function ledger(paymentId) {
      const rows = db.prepare('SELECT user_id, kind, amount_dzd, description FROM transactions WHERE payment_id = ? ORDER BY created_at, rowid').all(paymentId);
      const sum = rows.reduce((s, r) => s + Number(r.amount_dzd), 0);
      return { rows, count: rows.length, sum: round2(sum) };
    }
    function totalTransactions() {
      return db.prepare('SELECT COUNT(*) AS c FROM transactions').get().c;
    }

    // ---- Webhook helpers (stub events, HMAC-signed like a real provider) --
    function sign(raw, style) {
      if (style === 'v1') {
        const t = String(Math.floor(Date.now() / 1000));
        return 't=' + t + ',v1=' + crypto.createHmac('sha256', WEBHOOK_SECRET).update(t + '.' + raw).digest('hex');
      }
      const hex = crypto.createHmac('sha256', WEBHOOK_SECRET).update(raw).digest('hex');
      return style === 'sha256' ? 'sha256=' + hex : hex;
    }
    async function webhook(event, opts) {
      const o = opts || {};
      const raw = JSON.stringify(event);
      const headers = { 'Content-Type': 'application/json' };
      if (!o.omitSignature) headers['X-Payment-Signature'] = o.signature || sign(o.signRaw || raw, o.style);
      const res = await fetch(BASE + '/payments/webhook', { method: 'POST', headers, body: o.bodyOverride || raw });
      const text = await res.text();
      let json = null;
      try { json = JSON.parse(text); } catch (_) { /* empty */ }
      return { status: res.status, json, text };
    }
    const evt = (providerRef, status, eventId) => ({ event_id: eventId, provider_reference: providerRef, status, amount: 0, currency: 'DZD' });

    // ---- Log in as seeded users ------------------------------------------
    const samiraAuth = await login('+213555123456');
    const ahmedAuth = await login('+213555987654');
    const samira = samiraAuth.access_token;
    const ahmed = ahmedAuth.access_token;
    const samiraId = samiraAuth.user.id;
    const ahmedId = ahmedAuth.user.id;
    check('login as seeded Samira (rider) + Ahmed (driver)', !!samira && !!ahmed, 'samira=' + samiraId.slice(0, 8) + ' ahmed=' + ahmedId.slice(0, 8));

    // ---- Fixture: ride with a driver assigned, digital payment -----------
    // create ride (propose fare-50) -> Ahmed counter-offers fare -> Samira
    // accepts (ride.driver_id set, so the ledger can post driver net +
    // commission). No trip completion: completing would auto-create a cash/
    // digital payment row for the ride and block POST /payments.
    async function makeRideWithDriver(fare) {
      const ride = await req('POST', '/rides', {
        pickup: { address_text: 'Hay Hydra, Algiers' }, dropoff: { address_text: 'Grande Poste, Algiers' },
        vehicle_type: 'car', payment_method: 'digital', proposed_fare: fare - 50,
      }, samira);
      if (ride.status !== 201) throw new Error('ride create failed: HTTP ' + ride.status + ' ' + JSON.stringify(ride.json));
      const offer = await req('POST', '/rides/' + ride.json.id + '/counter-offer', { counter_fare: fare }, ahmed);
      if (offer.status !== 201) throw new Error('counter-offer failed: HTTP ' + offer.status + ' ' + JSON.stringify(offer.json));
      const accept = await req('POST', '/rides/' + ride.json.id + '/offers/' + offer.json.id + '/accept', {}, samira);
      if (accept.status !== 200 || accept.json.fare_dzd !== fare) throw new Error('accept failed: HTTP ' + accept.status + ' ' + JSON.stringify(accept.json).slice(0, 200));
      return ride.json.id;
    }
    // POST /payments (createPaymentIntent vs the fake provider) then poll
    // GET /payments/:id until checkout_url + provider_reference land.
    async function makeDigitalPayment(fare) {
      const rideId = await makeRideWithDriver(fare);
      const created = await req('POST', '/payments', { reference_type: 'ride', reference_id: rideId, amount_dzd: fare, method: 'digital' }, samira);
      if (created.status !== 201) throw new Error('POST /payments failed: HTTP ' + created.status + ' ' + JSON.stringify(created.json));
      const paymentId = created.json.id;
      let polled = null;
      for (let i = 0; i < 50; i++) {
        const r = await getPayment(paymentId, samira);
        if (r.status === 200 && r.json.provider_reference) { polled = r.json; break; }
        await sleep(100);
      }
      return { paymentId, rideId, polled };
    }

    // ================= (0) createPaymentIntent via the fake provider ======
    const payA = await makeDigitalPayment(850);
    check('createPaymentIntent: POST /payments 201 pending, fake provider called',
      !!payA.polled && payA.polled.status === 'pending' && fakeSeen.some((s) => s.url === '/checkout' && s.body.includes(payA.paymentId)),
      'provider_reference=' + (payA.polled && payA.polled.provider_reference));
    check('createPaymentIntent: polling GET /payments/:id returns checkout_url + provider_reference',
      !!payA.polled && payA.polled.checkout_url === 'https://pay.example/checkout/' + payA.polled.provider_reference
      && payA.polled.provider_reference === 'ord_' + payA.paymentId.slice(0, 8),
      'checkout_url=' + (payA.polled && payA.polled.checkout_url));
    const refA = payA.polled.provider_reference;
    // wallet V3 (2026-12-15): a RIDE payment carries no percentage commission any more (the flat fee comes from the driver's prepaid wallet): driver credit = full amount, no 'commission' row
    const netA = 850;

    // ================= (1) successful payment event =======================
    const paidA = await webhook(evt(refA, 'paid', 'evt_paid_A'));
    check('(1) paid event -> 200 received:true', paidA.status === 200 && paidA.json && paidA.json.received === true && !paidA.json.already_paid, JSON.stringify(paidA.json));
    const afterPaidA = await getPayment(payA.paymentId, samira);
    check('(1) polling GET /payments/:id shows paid', afterPaidA.status === 200 && afterPaidA.json.status === 'paid', 'status=' + (afterPaidA.json && afterPaidA.json.status));
    const ledA = ledger(payA.paymentId);
    const payerRowA = ledA.rows.find((r) => r.user_id === samiraId && r.kind === 'ride_fare');
    const driverNetA = ledA.rows.find((r) => r.user_id === ahmedId && r.kind === 'ride_fare');
    const commissionRowA = ledA.rows.find((r) => r.user_id === ahmedId && r.kind === 'commission');
    check('(1) ledger posted exactly once: 2 rows (payer debit, driver earning), no commission row for a ride',
      ledA.count === 2 && !!payerRowA && !!driverNetA && !commissionRowA, 'rows=' + ledA.count + ' ' + JSON.stringify(ledA.rows.map((r) => [r.kind, r.amount_dzd])));
    check('(1) no percentage on a ride: payer -850, driver +850 (full amount)',
      payerRowA && moneyEq(payerRowA.amount_dzd, -850) && driverNetA && moneyEq(driverNetA.amount_dzd, netA) && !commissionRowA,
      'payer=' + (payerRowA && payerRowA.amount_dzd) + ' net=' + (driverNetA && driverNetA.amount_dzd) + ' commission=' + (commissionRowA && commissionRowA.amount_dzd));

    // ================= (5) duplicate delivery, same event ================
    const dupA = await webhook(evt(refA, 'paid', 'evt_paid_A'));
    check('(5) duplicate delivery of same event id -> already_paid:true', dupA.status === 200 && dupA.json && dupA.json.already_paid === true, JSON.stringify(dupA.json));
    const ledA2 = ledger(payA.paymentId);
    check('(5) duplicate delivery posts nothing extra (ledger still 2 rows, sums unchanged)',
      ledA2.count === 2 && moneyEq(ledA2.sum, ledA.sum), 'rows=' + ledA2.count + ' sum=' + ledA2.sum);

    // ================= (6) replay, new event id, same reference ==========
    const replayA = await webhook(evt(refA, 'paid', 'evt_paid_A_replay'));
    check('(6) replay of already-paid event (new event id) -> already_paid:true', replayA.status === 200 && replayA.json && replayA.json.already_paid === true, JSON.stringify(replayA.json));
    const ledA3 = ledger(payA.paymentId);
    check('(6) replay posts nothing extra (ledger still 2 rows)', ledA3.count === 2 && moneyEq(ledA3.sum, ledA.sum), 'rows=' + ledA3.count);

    // ================= (2) failed event ===================================
    const payB = await makeDigitalPayment(700);
    const refB = payB.polled.provider_reference;
    const failedB = await webhook(evt(refB, 'failed', 'evt_failed_B'));
    const afterFailedB = await getPayment(payB.paymentId, samira);
    const ledB = ledger(payB.paymentId);
    check('(2) failed event -> payment failed, no ledger',
      failedB.status === 200 && afterFailedB.json.status === 'failed' && ledB.count === 0,
      'webhook=' + JSON.stringify(failedB.json) + ' status=' + afterFailedB.json.status + ' ledgerRows=' + ledB.count,
      { gap: true });

    // ================= (3) pending event ==================================
    const payC = await makeDigitalPayment(600);
    const refC = payC.polled.provider_reference;
    const pendingC = await webhook(evt(refC, 'pending', 'evt_pending_C'));
    const afterPendingC = await getPayment(payC.paymentId, samira);
    const ledC = ledger(payC.paymentId);
    check('(3) pending event -> payment stays pending, no ledger',
      pendingC.status === 200 && afterPendingC.json.status === 'pending' && ledC.count === 0,
      'webhook=' + JSON.stringify(pendingC.json) + ' status=' + afterPendingC.json.status + ' ledgerRows=' + ledC.count);

    // ================= (4) refunded event (after paid) ====================
    const payD = await makeDigitalPayment(800);
    const refD = payD.polled.provider_reference;
    const paidD = await webhook(evt(refD, 'paid', 'evt_paid_D'), { style: 'v1' });
    check('(4) paid leg (t,v1 signature) -> received:true', paidD.status === 200 && paidD.json && paidD.json.received === true, JSON.stringify(paidD.json));
    const ledD1 = ledger(payD.paymentId);
    check('(4) paid leg posts ledger once (2 rows)', ledD1.count === 2, 'rows=' + ledD1.count);
    const refundD = await webhook(evt(refD, 'refunded', 'evt_refund_D'), { style: 'sha256' });
    const afterRefundD = await getPayment(payD.paymentId, samira);
    const ledD2 = ledger(payD.paymentId);
    const refundRowD = ledD2.rows.find((r) => r.user_id === samiraId && r.kind === 'refund');
    check('(4) refunded event -> payment refunded + ledger reversal nets to zero',
      refundD.status === 200 && afterRefundD.json.status === 'refunded' && moneyEq(ledD2.sum, 0)
      && !!refundRowD && moneyEq(refundRowD.amount_dzd, 800),
      'webhook=' + JSON.stringify(refundD.json) + ' status=' + afterRefundD.json.status + ' ledgerSum=' + ledD2.sum + ' rows=' + ledD2.count,
      { gap: true });
    const dupRefundD = await webhook(evt(refD, 'refunded', 'evt_refund_D'), { style: 'sha256' });
    const ledD3 = ledger(payD.paymentId);
    check('(4) duplicate refund delivery is idempotent (no extra rows)',
      moneyEq(ledD3.sum, 0) && ledD3.count === ledD2.count,
      'rows before=' + ledD2.count + ' after=' + ledD3.count + ' sum=' + ledD3.sum,
      { gap: true });

    // Restored from remote ca43c43: a refunded payment can never be re-confirmed into the ledger by a manual admin confirm.
    const adminAuthR = await login('+213555000000');
    const reconfirmD = await req('POST', '/admin/payments/' + payD.paymentId + '/confirm', {}, adminAuthR.access_token);
    const ledD4 = ledger(payD.paymentId);
    check('(4) refunded payment cannot be re-confirmed by admin (409, ledger unchanged)', reconfirmD.status === 409 && ledD4.count === ledD2.count && moneyEq(ledD4.sum, 0), 'HTTP ' + reconfirmD.status + ' rows=' + ledD4.count);
    // ================= (10) out-of-order: refund BEFORE paid =============
    const payE = await makeDigitalPayment(900);
    const refE = payE.polled.provider_reference;
    const earlyRefundE = await webhook(evt(refE, 'refunded', 'evt_refund_E_early'));
    const afterEarlyRefundE = await getPayment(payE.paymentId, samira);
    const ledE1 = ledger(payE.paymentId);
    check('(10) refund arriving before paid -> payment refunded, no ledger, no negative rows',
      earlyRefundE.status === 200 && afterEarlyRefundE.json.status === 'refunded' && ledE1.count === 0,
      'webhook=' + JSON.stringify(earlyRefundE.json) + ' status=' + afterEarlyRefundE.json.status + ' ledgerRows=' + ledE1.count,
      { gap: true });
    const latePaidE = await webhook(evt(refE, 'paid', 'evt_paid_E_late'));
    const afterLatePaidE = await getPayment(payE.paymentId, samira);
    const ledE2 = ledger(payE.paymentId);
    check('(10) late paid event must NOT resurrect a refunded payment (stays refunded, ledger still empty)',
      afterLatePaidE.json.status === 'refunded' && ledE2.count === 0,
      'webhook=' + JSON.stringify(latePaidE.json) + ' status=' + afterLatePaidE.json.status + ' ledgerRows=' + ledE2.count,
      { gap: true });

    // ================= (7) bad signature ==================================
    const beforeBad = await getPayment(payC.paymentId, samira);
    const txBeforeBad = totalTransactions();
    const badSig = await webhook(evt(refC, 'paid', 'evt_bad_sig'), { signature: sign(JSON.stringify(evt(refC, 'paid', 'evt_bad_sig')), 'hex').split('').reverse().join('') });
    // Tampered body: signature computed over the original body, body sent differs.
    const origEvent = evt(refC, 'paid', 'evt_tampered');
    const tamperedRaw = JSON.stringify({ ...origEvent, amount: 99999 });
    const tampered = await webhook(origEvent, { bodyOverride: tamperedRaw, signature: sign(JSON.stringify(origEvent)) });
    const afterBad = await getPayment(payC.paymentId, samira);
    const txAfterBad = totalTransactions();
    check('(7) bad signature -> 401 INVALID_WEBHOOK_SIGNATURE, no state change',
      badSig.status === 401 && badSig.json && badSig.json.code === 'INVALID_WEBHOOK_SIGNATURE'
      && afterBad.json.status === beforeBad.json.status && txAfterBad === txBeforeBad,
      'badSig=' + badSig.status + ' tampered=' + tampered.status + ' status before=' + beforeBad.json.status + ' after=' + afterBad.json.status);
    check('(7) tampered body (valid JSON, signature of original) -> 401',
      tampered.status === 401, 'HTTP ' + tampered.status);

    // ================= (8) missing signature ==============================
    const missingSig = await webhook(evt(refC, 'paid', 'evt_no_sig'), { omitSignature: true });
    const afterMissing = await getPayment(payC.paymentId, samira);
    check('(8) missing signature -> 401, no state change',
      missingSig.status === 401 && afterMissing.json.status === 'pending',
      'HTTP ' + missingSig.status + ' status=' + afterMissing.json.status);

    // ================= (9) unknown provider_reference =====================
    const txBeforeUnknown = totalTransactions();
    const unknown = await webhook(evt('ord_nosuchpay', 'paid', 'evt_unknown_ref'));
    const txAfterUnknown = totalTransactions();
    const stillPendingC = await getPayment(payC.paymentId, samira);
    check('(9) unknown provider_reference -> 200 received:false, no crash, no posting',
      unknown.status === 200 && unknown.json && unknown.json.received === false
      && txAfterUnknown === txBeforeUnknown && stillPendingC.json.status === 'pending',
      'webhook=' + JSON.stringify(unknown.json) + ' tx before=' + txBeforeUnknown + ' after=' + txAfterUnknown);
  } catch (e) {
    console.error('HARNESS ERROR: ' + (e && e.stack ? e.stack : e));
    failures++;
    failedNames.push('harness crashed: ' + (e && e.message ? e.message : e));
  } finally {
    try { if (db) db.close(); } catch (_) { /* ignore */ }
    if (server) {
      try { server.kill('SIGTERM'); } catch (_) { /* ignore */ }
      await sleep(300);
      try { server.kill('SIGKILL'); } catch (_) { /* ignore */ }
    }
    try { fake.close(); } catch (_) { /* ignore */ }
    if (failures > 0) {
      console.log('\n[debug] scratch files kept in ' + tmpDir + ' (server log: ' + serverLogPath + ')');
    } else {
      try { fs.rmSync(tmpDir, { recursive: true, force: true }); } catch (_) { /* ignore */ }
    }
  }

  console.log('\nPAYMENT WEBHOOK TESTS: ' + passes + ' passed, ' + failures + ' failed' + (failures ? ' — ' + failedNames.join('; ') : ' — ALL PASS'));
  if (gapNames.length) {
    console.log('\nKNOWN GAPS (' + gapNames.length + ' checks) — server.js webhook handler only transitions on PAID events;');
    console.log('failed/refunded events are acknowledged (200 received:false) and change nothing.');
    console.log('PATCH SPEC for the coordinator (server.js, POST /payments/webhook only — no other file):');
    console.log('  1. After signature verification, classify status into paid / failed / pending / refunded');
    console.log('     (reuse the paid synonyms already there; add failed/cancelled, refunded/chargeback).');
    console.log('  2. failed: if payment is pending -> status=failed (+ audit payment_failed_via_webhook);');
    console.log('     if already paid/refunded/failed -> 200 received:true, already_<status>:true; never post ledger.');
    console.log('  3. pending: no state change (200 received:true, still_pending:true); never post ledger.');
    console.log('  4. refunded: if payment is paid -> status=refunded AND post a reversal in one transaction');
    console.log('     (payer +amount kind=refund; driver -(amount-commission) kind=ride_fare/parcel_fee;');
    console.log('     driver +commission kind=commission) so the payment ledger nets to zero; audit it.');
    console.log('     If already refunded -> 200 received:true, already_refunded:true (idempotent).');
    console.log('  5. refunded while pending (out-of-order): status=refunded, NO ledger rows (nothing to reverse);');
    console.log('     a later paid event for a refunded payment must NOT flip it back to paid or post');
    console.log('     ledger (200 received:true, already_refunded:true). Same guard for failed payments.');
    console.log('  6. Keep: unknown provider_reference -> 200 received:false; bad/missing signature -> 401;');
    console.log('     no webhook secret -> 503. No new tables needed: payments.status already allows');
    console.log("     pending/paid/failed/refunded and transactions.kind already allows 'refund'.");
    console.log('  NOTE: this is a stub-only harness. Live verification needs a real Chargily/SATIM');
    console.log('  merchant account in test mode; no real payment was (or can be) made here.');
  }
  process.exit(failures ? 1 : 0);
})().catch((e) => { console.error('HARNESS CRASHED:', e); process.exit(1); });
