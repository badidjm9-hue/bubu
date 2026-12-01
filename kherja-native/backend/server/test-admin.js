// BUBU Admin dashboard backend tests: authorization matrix, per-driver
// commission, commission settlements, admin job cancel, stats.
// Self-contained: starts its OWN server on a scratch DB + port (never :8080,
// never the live DB). Needs node:sqlite (Node >= 22.13 / 24) and DEMO_OTP.
// Usage: node test-admin.js
'use strict';
const fs = require('node:fs');
const { spawn } = require('node:child_process');
const path = require('node:path');

const PORT = 8093;
const DB = '/tmp/bubu-admin-test.db';
const B = 'http://localhost:' + PORT + '/api/v1';
let passes = 0, failures = 0;
const check = (name, cond, detail) => {
  console.log((cond ? 'PASS' : 'FAIL') + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++; else failures++;
};
async function req(method, p, body, token, headers) {
  const res = await fetch(B + p, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(headers || {}) }, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) {}
  return { status: res.status, json };
}
const freshPhone = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
async function login(phone) {
  await req('POST', '/auth/phone/send-otp', { phone, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone, otp: '123456' });
  if (!r.json || !r.json.access_token) throw new Error('login failed ' + phone + ' HTTP ' + r.status);
  return r.json.access_token;
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function completedCashRide(samira, karim) {
  const ride = await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash' }, samira);
  const acc = await req('POST', '/drivers/requests/' + ride.json.id + '/accept', {}, karim);
  for (const to of ['driver_en_route', 'arrived', 'in_progress', 'completed']) await req('POST', '/trips/' + acc.json.id + '/status', { status: to }, karim);
  const pay = await req('GET', '/rides/' + ride.json.id + '/payment', null, samira);
  const conf = await req('POST', '/payments/' + pay.json.id + '/confirm-cash', {}, karim, { 'Idempotency-Key': 'adm-' + ride.json.id });
  return { rideId: ride.json.id, fare: pay.json.amount_dzd, paid: conf.json && conf.json.status === 'paid' };
}

(async () => {
  try { fs.rmSync(DB, { force: true }); fs.rmSync(DB + '-wal', { force: true }); fs.rmSync(DB + '-shm', { force: true }); } catch (_) {}
  const srv = spawn(process.execPath, [path.join(__dirname, 'server.js')], { env: { ...process.env, PORT: String(PORT), KHERJA_DB: DB, DEMO_OTP: 'true', TOKEN_SECRET: 'bubu-admin-test-secret-only' }, stdio: ['ignore', 'pipe', 'pipe'] });
  let log = ''; srv.stdout.on('data', (d) => log += d); srv.stderr.on('data', (d) => log += d);
  try {
    let up = false;
    for (let i = 0; i < 50 && !up; i++) { await sleep(200); try { up = (await fetch('http://localhost:' + PORT + '/health')).ok; } catch (_) {} }
    check('scratch server up', up, up ? '' : log.slice(-300));
    if (!up) throw new Error('server did not start');

    const admin = await login('+213555000000');
    const samira = await login('+213555123456');
    const karim = await login('+213555987654');
    const karimProfile = (await req('GET', '/drivers/me', null, karim)).json;
    const driverId = karimProfile.id;

    // ---- admin console page: CSP nonce must match the inline script (page was blank without it)
    const page = await fetch('http://localhost:' + PORT + '/admin');
    const csp = page.headers.get('content-security-policy') || '';
    const html = await page.text();
    const nonce = (csp.match(/'nonce-([^']+)'/) || [])[1];
    check('admin page: CSP carries a nonce and every <script> uses it', page.status === 200 && !!nonce && /<script nonce="/.test(html) && !/<script>/.test(html) && html.includes('nonce="' + nonce + '"'), csp.slice(0, 80));
    check('admin page: no unsafe-inline for script elements', !/script-src [^;]*'unsafe-inline'/.test(csp));
    const page2 = await fetch('http://localhost:' + PORT + '/admin');
    check('admin page: nonce changes per response', (page2.headers.get('content-security-policy') || '').match(/'nonce-([^']+)'/)[1] !== nonce);

    // ---- staff with limited permissions (backend enforcement)
    const mkStaff = async (perms) => {
      const phone = freshPhone();
      const c = await req('POST', '/admin/staff', { phone, full_name: 'Staff ' + perms.join(','), permissions: perms }, admin);
      return { token: await login(phone), id: c.json && c.json.id, status: c.status };
    };
    const fin = await mkStaff(['finance.view']);
    const finMgr = await mkStaff(['finance.view', 'finance.manage']);
    const ridesMgr = await mkStaff(['rides.view', 'rides.manage']);
    const none = await mkStaff(['stats.view']);
    check('staff created (201) x4', [fin, finMgr, ridesMgr, none].every((s) => s.status === 201));

    const noAuth = await req('GET', '/admin/commissions');
    check('commissions: no token -> 401', noAuth.status === 401, 'HTTP ' + noAuth.status);
    const asRider = await req('GET', '/admin/commissions', null, samira);
    check('commissions: rider -> 403', asRider.status === 403, 'HTTP ' + asRider.status);
    const asDriver = await req('GET', '/admin/commissions', null, karim);
    check('commissions: driver -> 403', asDriver.status === 403, 'HTTP ' + asDriver.status);
    check('commissions: staff without finance.view -> 403', (await req('GET', '/admin/commissions', null, none.token)).status === 403);
    check('commissions: staff finance.view -> 200', (await req('GET', '/admin/commissions', null, fin.token)).status === 200);
    check('settlements list: finance.view -> 200', (await req('GET', '/admin/commissions/settlements', null, fin.token)).status === 200);
    check('driver commission PATCH: finance.manage staff -> 403 (super_admin only)', (await req('PATCH', '/admin/drivers/' + driverId + '/commission', { commission_rate: 0.1 }, finMgr.token)).status === 403);
    check('driver commission PATCH: rider -> 403', (await req('PATCH', '/admin/drivers/' + driverId + '/commission', { commission_rate: 0.1 }, samira)).status === 403);
    check('settlement POST: finance.view only -> 403', (await req('POST', '/admin/commissions/settlements', { driver_id: driverId, amount_dzd: 1 }, fin.token)).status === 403);
    check('permissions catalogue: staff -> 403', (await req('GET', '/admin/permissions', null, finMgr.token)).status === 403);
    const cat = await req('GET', '/admin/permissions', null, admin);
    check('permissions catalogue: super_admin -> 200 with finance.manage', cat.status === 200 && cat.json.permissions.includes('finance.manage'));
    check('overview stats: staff without stats.view -> 403', (await req('GET', '/admin/stats/overview', null, fin.token)).status === 403);
    check('overview stats: stats.view -> 200', (await req('GET', '/admin/stats/overview', null, none.token)).status === 200);

    // ---- per-driver commission validation
    for (const bad of [0.9, -0.1, 'abc', true, '']) {
      const r = await req('PATCH', '/admin/drivers/' + driverId + '/commission', { commission_rate: bad }, admin);
      check('commission override rejects ' + JSON.stringify(bad), r.status === 400, 'HTTP ' + r.status);
    }
    check('commission override: missing field -> 400', (await req('PATCH', '/admin/drivers/' + driverId + '/commission', {}, admin)).status === 400);
    check('commission override: unknown driver -> 404', (await req('PATCH', '/admin/drivers/nope/commission', { commission_rate: 0.1 }, admin)).status === 404);

    // ---- platform rate (default) ledger
    const cfg = (await req('GET', '/admin/config', null, admin)).json;
    const base = (await req('GET', '/admin/commissions', null, admin)).json.data.find((x) => x.driver_id === driverId);
    const r1 = await completedCashRide(samira, karim);
    check('ride 1 cash payment confirmed paid', r1.paid, 'fare ' + r1.fare);
    const c1 = (await req('GET', '/admin/commissions', null, admin)).json.data.find((x) => x.driver_id === driverId);
    check('ride 1 commission = fare x platform rate', Math.abs((c1.cash_commission_dzd - base.cash_commission_dzd) - r1.fare * cfg.commission_rate) < 0.01, JSON.stringify(c1));
    check('ride 1 outstanding grew by the same amount', Math.abs((c1.outstanding_dzd - base.outstanding_dzd) - (c1.cash_commission_dzd - base.cash_commission_dzd)) < 0.01);

    // ---- per-driver override applies to the NEXT payment only
    const set = await req('PATCH', '/admin/drivers/' + driverId + '/commission', { commission_rate: 0.25 }, admin);
    check('commission override 0.25 -> 200, effective 0.25', set.status === 200 && set.json.effective_commission_rate === 0.25, JSON.stringify(set.json));
    const list = await req('GET', '/admin/drivers', null, admin);
    const row = list.json.data.find((d) => d.id === driverId);
    check('admin drivers list shows override', row && row.commission_rate_override === 0.25 && row.effective_commission_rate === 0.25);
    const r2 = await completedCashRide(samira, karim);
    const c2 = (await req('GET', '/admin/commissions', null, admin)).json.data.find((x) => x.driver_id === driverId);
    const expected = r1.fare * cfg.commission_rate + r2.fare * 0.25;
    check('ride 2 commission uses 25% (delta = r1@platform + r2@25%)', Math.abs((c2.cash_commission_dzd - base.cash_commission_dzd) - expected) < 0.02, (c2.cash_commission_dzd - base.cash_commission_dzd) + ' vs ' + expected);
    const clear = await req('PATCH', '/admin/drivers/' + driverId + '/commission', { commission_rate: null }, admin);
    check('override cleared with null -> platform rate', clear.status === 200 && clear.json.commission_rate_override === null && clear.json.effective_commission_rate === cfg.commission_rate, JSON.stringify(clear.json));

    // ---- settlements
    const owed = c2.outstanding_dzd;
    check('settlement: missing driver -> 404', (await req('POST', '/admin/commissions/settlements', { driver_id: 'nope', amount_dzd: 1 }, finMgr.token)).status === 404);
    for (const bad of [0, -5, 'x', true, null]) {
      const r = await req('POST', '/admin/commissions/settlements', { driver_id: driverId, amount_dzd: bad }, finMgr.token);
      check('settlement rejects amount ' + JSON.stringify(bad), r.status === 400, 'HTTP ' + r.status);
    }
    check('settlement: bad method -> 400', (await req('POST', '/admin/commissions/settlements', { driver_id: driverId, amount_dzd: 1, method: 'bitcoin' }, finMgr.token)).status === 400);
    const over = await req('POST', '/admin/commissions/settlements', { driver_id: driverId, amount_dzd: owed + 1 }, finMgr.token);
    check('settlement above outstanding -> 409, nothing recorded', over.status === 409 && (await req('GET', '/admin/commissions/settlements', null, admin)).json.total === 0, 'HTTP ' + over.status);
    const part = Math.round(owed / 2 * 100) / 100;
    const s1 = await req('POST', '/admin/commissions/settlements', { driver_id: driverId, amount_dzd: part, method: 'ccp', reference: 'CCP-1' }, finMgr.token, { 'Idempotency-Key': 'settle-1' });
    check('settlement partial -> 201 status paid', s1.status === 201 && s1.json.status === 'paid' && s1.json.amount_dzd === part, 'HTTP ' + s1.status);
    const s1b = await req('POST', '/admin/commissions/settlements', { driver_id: driverId, amount_dzd: part, method: 'ccp', reference: 'CCP-1' }, finMgr.token, { 'Idempotency-Key': 'settle-1' });
    check('settlement retry with same Idempotency-Key replays (no double record)', s1b.status === 201 && s1b.json.id === s1.json.id && (await req('GET', '/admin/commissions/settlements', null, admin)).json.total === 1, 'HTTP ' + s1b.status);
    const c3 = (await req('GET', '/admin/commissions', null, admin)).json.data.find((x) => x.driver_id === driverId);
    check('outstanding reduced by the settlement', Math.abs(c3.outstanding_dzd - (owed - part)) < 0.02 && Math.abs(c3.settled_dzd - part) < 0.01, JSON.stringify(c3));
    const outOnly = await req('GET', '/admin/commissions?outstanding_only=true', null, admin);
    check('outstanding_only filter lists the driver', outOnly.json.data.some((x) => x.driver_id === driverId));
    const rest = Math.round((owed - part) * 100) / 100;
    const s2 = await req('POST', '/admin/commissions/settlements', { driver_id: driverId, amount_dzd: rest }, finMgr.token);
    check('settle the remainder -> 201', s2.status === 201, 'HTTP ' + s2.status);
    const c4 = (await req('GET', '/admin/commissions', null, admin)).json.data.find((x) => x.driver_id === driverId);
    check('fully settled -> outstanding 0', Math.abs(c4.outstanding_dzd) < 0.01, String(c4.outstanding_dzd));
    check('settlement void: staff without finance.manage -> 403', (await req('POST', '/admin/commissions/settlements/' + s2.json.id + '/void', { reason: 'x' }, fin.token)).status === 403);
    check('settlement void: reason required -> 400', (await req('POST', '/admin/commissions/settlements/' + s2.json.id + '/void', {}, finMgr.token)).status === 400);
    const v = await req('POST', '/admin/commissions/settlements/' + s2.json.id + '/void', { reason: 'bounced' }, finMgr.token);
    check('settlement void -> 200 status voided', v.status === 200 && v.json.status === 'voided', 'HTTP ' + v.status);
    check('settlement void twice -> 409', (await req('POST', '/admin/commissions/settlements/' + s2.json.id + '/void', { reason: 'again' }, finMgr.token)).status === 409);
    const c5 = (await req('GET', '/admin/commissions', null, admin)).json.data.find((x) => x.driver_id === driverId);
    check('voided settlement is owed again', Math.abs(c5.outstanding_dzd - rest) < 0.02, String(c5.outstanding_dzd));
    const audit = await req('GET', '/admin/audit?action=commission_settlement_recorded', null, admin);
    check('audit trail records settlements', audit.status === 200 && audit.json.total >= 2, 'total ' + (audit.json && audit.json.total));

    // ---- admin cancel of jobs
    const live = await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash' }, samira);
    check('admin cancel ride: no reason -> 400', (await req('POST', '/admin/rides/' + live.json.id + '/cancel', {}, ridesMgr.token)).status === 400);
    check('admin cancel ride: staff without rides.manage -> 403', (await req('POST', '/admin/rides/' + live.json.id + '/cancel', { reason: 'x' }, fin.token)).status === 403);
    check('admin cancel ride: rider -> 403', (await req('POST', '/admin/rides/' + live.json.id + '/cancel', { reason: 'x' }, samira)).status === 403);
    check('admin cancel ride: unknown -> 404', (await req('POST', '/admin/rides/nope/cancel', { reason: 'x' }, ridesMgr.token)).status === 404);
    const cx = await req('POST', '/admin/rides/' + live.json.id + '/cancel', { reason: 'fraud check' }, ridesMgr.token);
    check('admin cancel ride -> 200 cancelled', cx.status === 200 && cx.json.status === 'cancelled', 'HTTP ' + cx.status);
    check('admin cancel ride again -> 409', (await req('POST', '/admin/rides/' + live.json.id + '/cancel', { reason: 'x' }, ridesMgr.token)).status === 409);
    check('admin cancel completed ride -> 409', (await req('POST', '/admin/rides/' + r1.rideId + '/cancel', { reason: 'x' }, admin)).status === 409);
    check('rider sees ride cancelled', (await req('GET', '/rides/' + live.json.id, null, samira)).json.status === 'cancelled');
    check('parcel cancel: unknown -> 404 (parcels.manage perm)', (await req('POST', '/admin/parcels/nope/cancel', { reason: 'x' }, admin)).status === 404);
    check('parcel cancel: staff without parcels.manage -> 403', (await req('POST', '/admin/parcels/nope/cancel', { reason: 'x' }, ridesMgr.token)).status === 403);
    check('goods cancel: staff without goods.manage -> 403', (await req('POST', '/admin/goods-deliveries/nope/cancel', { reason: 'x' }, ridesMgr.token)).status === 403);
    check('goods cancel: unknown -> 404', (await req('POST', '/admin/goods-deliveries/nope/cancel', { reason: 'x' }, admin)).status === 404);

    // ---- stats overview
    const ov = await req('GET', '/admin/stats/overview', null, admin);
    check('overview has status breakdowns + 7-day series', ov.status === 200 && ov.json.rides_by_status.completed >= 2 && ov.json.rides_by_status.cancelled >= 1 && ov.json.last_7_days.length === 7, JSON.stringify(ov.json).slice(0, 200));
    check('overview outstanding matches commissions totals', Math.abs(ov.json.commission_outstanding_dzd - (await req('GET', '/admin/commissions', null, admin)).json.totals.outstanding_dzd) < 0.01);

    // ---- existing pricing rule still super_admin only
    const priceStaff = await req('PATCH', '/admin/config', { per_km_car_dzd: 99 }, finMgr.token);
    check('per-km price change by staff -> 403 (existing rule intact)', priceStaff.status === 403, 'HTTP ' + priceStaff.status);
    const priceAdmin = await req('PATCH', '/admin/config', { per_km_car_dzd: cfg.per_km_car_dzd }, admin);
    check('per-km price change by super_admin -> 200', priceAdmin.status === 200);
  } catch (e) {
    console.log('FAIL harness error — ' + e.message); failures++;
  } finally {
    srv.kill();
  }
  console.log('\n' + passes + ' passed, ' + failures + ' failed');
  process.exit(failures ? 1 : 0);
})();
