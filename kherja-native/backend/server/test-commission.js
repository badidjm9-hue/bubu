// BUBU weekly-commission + admin-power HTTP test (Node, zero dependencies).
// Needs the server on http://localhost:8080 with DEMO_OTP=true and KHERJA_DB pointing at a
// throwaway DB, and the same KHERJA_DB exported here (to back-date accruals — the only way to
// simulate "last week" over HTTP).
//   KHERJA_DB=/tmp/bubu-test.db DEMO_OTP=true node server.js &
//   KHERJA_DB=/tmp/bubu-test.db node test-commission.js
'use strict';
const { DatabaseSync } = require('node:sqlite');
const B = process.env.KHERJA_BASE || 'http://localhost:8080/api/v1';
const DB_PATH = process.env.KHERJA_DB;
let pass = 0, fail = 0;
async function req(method, path, body, token) {
  const res = await fetch(B + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) { /* 204 */ }
  return { status: res.status, json };
}
function check(name, cond, detail) { console.log((cond ? 'PASS ' : 'FAIL ') + name + (detail ? ' — ' + detail : '')); cond ? pass++ : fail++; }
const phone = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
async function login(ph) {
  await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' });
  if (!r.json || !r.json.access_token) throw new Error('login failed ' + ph + ' ' + r.status);
  return r.json;
}
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];

(async () => {
  if (!DB_PATH) { console.log('ABORT: export KHERJA_DB (same file the server uses)'); process.exit(1); }
  const admin = (await login('+213555000000')).access_token;

  // ---------- fixtures: approved online driver, rider
  async function makeDriver(role) {
    const a = await login(phone());
    const reg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Toyota', model: 'Corolla', plate_number: 'T-' + Math.floor(Math.random() * 9999) }, city: 'Algiers', wilaya: 'Alger', role: role || 'driver' }, a.access_token);
    const pid = reg.json.id;
    const ids = [];
    for (const d of DOCS) { const up = await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, a.access_token); ids.push(up.json.id); }
    for (const id of ids) await req('POST', '/admin/drivers/' + pid + '/documents/' + id + '/review', { status: 'approved' }, admin);
    const ap = await req('POST', '/admin/drivers/' + pid + '/approve', {}, admin);
    const refreshed = await login(a.user.phone); // role may change after register
    return { token: refreshed.access_token, pid, userId: a.user.id, phone: a.user.phone, approve: ap.status };
  }
  const drv = await makeDriver();
  check('fixture: driver approved', drv.approve === 200);
  const on0 = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, drv.token);
  check('driver goes online', on0.status === 200 && on0.json.is_online === true, 'HTTP ' + on0.status);
  const rider = (await login(phone())).access_token;

  // ---------- staff accounts with different permission sets
  async function makeStaff(perms) {
    const ph = phone();
    const c = await req('POST', '/admin/staff', { phone: ph, full_name: 'Staff ' + perms.join(','), permissions: perms }, admin);
    const t = (await login(ph)).access_token;
    return { token: t, create: c.status };
  }
  const staffView = await makeStaff(['commissions.view']);
  const staffReview = await makeStaff(['commissions.view', 'commissions.review']);
  const staffManage = await makeStaff(['commissions.view', 'commissions.manage']);
  const staffCancel = await makeStaff(['rides.view', 'rides.cancel', 'parcels.view', 'parcels.cancel']);
  const staffNoCancel = await makeStaff(['rides.view', 'parcels.view', 'config.view', 'config.edit']);
  const staffPricing = await makeStaff(['config.view', 'pricing.edit']);
  check('staff accounts created with chosen permissions', [staffView, staffReview, staffManage, staffCancel, staffNoCancel, staffPricing].every((s) => s.create === 201));

  // ---------- accrual on a completed parcel (PIN-only) via driver self-accept
  const parcel = await req('POST', '/parcels', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, recipient_name: 'R', recipient_phone: '+213555000111', size: 'small', weight_kg: 1, payment_method: 'cash' }, rider);
  check('parcel created (price = 60 DZD/km, server side)', parcel.status === 201 && parcel.json.price_dzd > 0, 'price=' + (parcel.json && parcel.json.price_dzd));
  const queue = await req('GET', '/drivers/requests', null, drv.token);
  check('driver queue lists the parcel and reports commission_blocked=false', queue.status === 200 && queue.json.data.some((x) => x.kind === 'parcel' && x.id === parcel.json.id) && queue.json.commission_blocked === false);
  const acc = await req('POST', '/drivers/requests/' + parcel.json.id + '/accept', {}, drv.token);
  check('driver can accept a parcel request himself', acc.status === 200 && acc.json.status === 'matched', 'HTTP ' + acc.status);
  const wrong = await req('POST', '/parcels/' + parcel.json.id + '/confirm-delivery', { pin: '000000' === parcel.json.delivery_pin ? '111111' : '000000' }, drv.token);
  check('wrong PIN refused (PIN-only)', wrong.status === 401);
  const done = await req('POST', '/parcels/' + parcel.json.id + '/confirm-delivery', { pin: parcel.json.delivery_pin }, drv.token);
  check('correct PIN delivers the parcel', done.status === 200 && done.json.status === 'delivered');
  let sum = await req('GET', '/drivers/commission', null, drv.token);
  const expected = Math.round(parcel.json.price_dzd * 0.15 * 100) / 100;
  check('commission accrued = 15% of the parcel price, current week', sum.status === 200 && sum.json.current_week.jobs === 1 && Math.abs(sum.json.current_week.accrued_commission_dzd - expected) < 0.01 && sum.json.outstanding_dzd === 0, JSON.stringify(sum.json && sum.json.current_week));
  const again = await req('POST', '/parcels/' + parcel.json.id + '/confirm-delivery', { pin: parcel.json.delivery_pin }, drv.token);
  check('re-confirming does not double-count (409)', again.status === 409);
  sum = await req('GET', '/drivers/commission', null, drv.token);
  check('still exactly one accrual', sum.json.current_week.jobs === 1);

  // ---------- rate change by pricing.edit only; history kept
  const noPerm = await req('PATCH', '/admin/config', { commission_rate: 0.1 }, staffNoCancel.token);
  check('staff with config.edit but no pricing.edit cannot change commission (403)', noPerm.status === 403);
  const pr = await req('PATCH', '/admin/config', { commission_rate: 0.2, food_delivery_per_km_dzd: 95 }, staffPricing.token);
  check('staff granted pricing.edit CAN change commission + food per-km', pr.status === 200 && pr.json.commission_rate === 0.2 && pr.json.food_delivery_per_km_dzd === 95, 'HTTP ' + pr.status);
  const hist = await req('GET', '/admin/pricing/history', null, staffPricing.token);
  check('pricing + commission history recorded with the actor', hist.status === 200 && hist.json.pricing.some((h) => h.field === 'food_delivery_per_km_dzd' && h.old_value === '90' && h.new_value === '95') && hist.json.commission.some((h) => h.scope === 'global' && h.new_rate === 0.2));
  const bad = await req('PATCH', '/admin/config', { commission_rate: 0.9 }, admin);
  check('commission above 50% rejected', bad.status === 400);
  await req('PATCH', '/admin/config', { commission_rate: 0.15, food_delivery_per_km_dzd: 90 }, admin); // restore

  // ---------- per-driver independent rate
  const dr = await req('PATCH', '/admin/drivers/' + drv.pid + '/commission-rate', { rate: 0.1, note: 'promo' }, admin);
  check('per-driver commission override set', dr.status === 200 && dr.json.commission_rate === 0.1 && dr.json.is_override === true);
  const drv2 = await req('GET', '/drivers/commission', null, drv.token);
  check('driver sees his own effective rate', drv2.json.rate === 0.1 && drv2.json.rate_is_override === true);
  await req('PATCH', '/admin/drivers/' + drv.pid + '/commission-rate', { rate: null }, admin); // back to global

  // ---------- a counter-offer made BEFORE the block (must not become a bypass later)
  const rideX = await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider);
  const coX = await req('POST', '/rides/' + rideX.json.id + '/counter-offer', { counter_fare: 650 }, drv.token);
  check('unblocked driver can counter-offer', coX.status === 201, 'HTTP ' + coX.status);
  // ---------- simulate last week: back-date the accrual, then settle
  const raw = (/^(postgres|pg)$/i.test(process.env.DB_DRIVER || '') ? require('./pg-testutil').openTestDb(DB_PATH) : new DatabaseSync(DB_PATH));
  raw.exec('PRAGMA busy_timeout = 5000');
  const old = new Date(Date.now() - 21 * 86400000).toISOString(); // 3 weeks ago: well past week end + 3d grace
  raw.prepare('UPDATE commission_accruals SET created_at = ? WHERE driver_id = ?').run(old, drv.pid);
  const noRun = await req('POST', '/admin/commissions/run-settlement', {}, staffView.token);
  check('commissions.view alone cannot run settlement (403)', noRun.status === 403);
  const run = await req('POST', '/admin/commissions/run-settlement', {}, staffManage.token);
  check('settlement run creates the weekly settlement and flags it overdue', run.status === 200 && run.json.settlements_created >= 1 && run.json.drivers_blocked >= 1, JSON.stringify(run.json));
  sum = await req('GET', '/drivers/commission', null, drv.token);
  check('driver summary: outstanding = accrued commission, blocked', sum.json.blocked === true && Math.abs(sum.json.outstanding_dzd - expected) < 0.01 && sum.json.overdue_dzd > 0, JSON.stringify({ o: sum.json.outstanding_dzd, b: sum.json.blocked }));
  const settlementId = (await req('GET', '/drivers/commission/settlements', null, drv.token)).json.data[0].id;

  // ---------- enforcement: blocked driver cannot work
  const offNow = await req('GET', '/drivers/me', null, drv.token);
  check('blocked driver was forced offline', offNow.json.is_online === false);
  const blockedOn = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, drv.token);
  check('blocked driver cannot go online (403 COMMISSION_OVERDUE, with the overdue amount)', blockedOn.status === 403 && blockedOn.json.code === 'COMMISSION_OVERDUE' && blockedOn.json.details && blockedOn.json.details.overdue_dzd > 0, 'HTTP ' + blockedOn.status + ' ' + JSON.stringify(blockedOn.json));
  const p2 = await req('POST', '/parcels', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, recipient_name: 'R', recipient_phone: '+213555000222', size: 'small', weight_kg: 1, payment_method: 'cash' }, rider);
  const blockedAccept = await req('POST', '/drivers/requests/' + p2.json.id + '/accept', {}, drv.token);
  check('blocked driver cannot accept work (403)', blockedAccept.status === 403, 'HTTP ' + blockedAccept.status);
  const blockedQueue = await req('GET', '/drivers/requests', null, drv.token);
  check('blocked driver queue is empty and flagged', blockedQueue.json.commission_blocked === true && blockedQueue.json.data.length === 0);
  const rideY = await req('POST', '/rides', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider);
  const coBlocked = await req('POST', '/rides/' + rideY.json.id + '/counter-offer', { counter_fare: 650 }, drv.token);
  check('BYPASS CLOSED: blocked driver cannot counter-offer (403 COMMISSION_OVERDUE)', coBlocked.status === 403 && coBlocked.json.code === 'COMMISSION_OVERDUE', 'HTTP ' + coBlocked.status + ' ' + JSON.stringify(coBlocked.json));
  const offersX = await req('GET', '/rides/' + rideX.json.id + '/offers', null, rider);
  const pendingCo = (offersX.json.data || offersX.json || []).find((o) => o.kind === 'counter_offer' && o.status === 'pending');
  const riderAcceptsOld = await req('POST', '/rides/' + rideX.json.id + '/offers/' + pendingCo.id + '/accept', {}, rider);
  check('BYPASS CLOSED: rider cannot accept an old counter-offer of a now-blocked driver (403)', riderAcceptsOld.status === 403, 'HTTP ' + riderAcceptsOld.status);
  const tripsBlocked = await req('GET', '/trips/active', null, drv.token);
  check('no trip was created for the blocked driver by that attempt', tripsBlocked.status !== 200 || !tripsBlocked.json || !tripsBlocked.json.id || tripsBlocked.json.ride_id !== rideX.json.id);
  const adminAssign = await req('POST', '/parcels/' + p2.json.id + '/assign', { driver_id: drv.pid }, admin);
  check('admin cannot assign work to a blocked driver either (403)', adminAssign.status === 403);

  // ---------- payment flow: proof required, reject, resubmit, approve, unblock
  const noProof = await req('POST', '/drivers/commission/settlements/' + settlementId + '/payments', { method: 'flexy', amount_dzd: expected }, drv.token);
  check('payment without proof refused (flexy)', noProof.status === 400);
  const tooMuch = await req('POST', '/drivers/commission/settlements/' + settlementId + '/payments', { method: 'flexy', amount_dzd: expected + 50, proof_url: 'https://example.com/p.png' }, drv.token);
  check('payment above outstanding refused', tooMuch.status === 400);
  const badMethod = await req('POST', '/drivers/commission/settlements/' + settlementId + '/payments', { method: 'paypal', amount_dzd: 10, proof_url: 'https://example.com/p.png' }, drv.token);
  check('unsupported method refused', badMethod.status === 400);
  const pay1 = await req('POST', '/drivers/commission/settlements/' + settlementId + '/payments', { method: 'flexy', amount_dzd: expected, reference: 'FX-1', proof_url: 'https://example.com/p.png' }, drv.token);
  check('payment submitted, pending review', pay1.status === 201 && pay1.json.status === 'pending');
  const other = await makeDriver();
  const steal = await req('POST', '/drivers/commission/settlements/' + settlementId + '/payments', { method: 'flexy', amount_dzd: 1, proof_url: 'https://example.com/p.png' }, other.token);
  check("another driver cannot pay (or see) someone else's settlement", steal.status === 404);
  const peek = await req('GET', '/drivers/commission/settlements/' + settlementId, null, other.token);
  check("another driver cannot read my settlement (404)", peek.status === 404);
  const viewerApprove = await req('POST', '/admin/commissions/payments/' + pay1.json.id + '/approve', {}, staffView.token);
  check('staff without commissions.review cannot approve (403)', viewerApprove.status === 403);
  const noReason = await req('POST', '/admin/commissions/payments/' + pay1.json.id + '/reject', {}, staffReview.token);
  check('rejection needs a reason (400)', noReason.status === 400);
  const rej = await req('POST', '/admin/commissions/payments/' + pay1.json.id + '/reject', { reason: 'proof unreadable' }, staffReview.token);
  check('reviewer rejects the payment with a reason', rej.status === 200 && rej.json.payment.status === 'rejected' && rej.json.driver_unblocked === false);
  const stillBlocked = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, drv.token);
  check('rejected payment leaves the driver blocked', stillBlocked.status === 403);
  const pay2 = await req('POST', '/drivers/commission/settlements/' + settlementId + '/payments', { method: 'baridimob', amount_dzd: expected, reference: 'BM-7', proof_url: 'https://example.com/p2.png' }, drv.token);
  const ok = await req('POST', '/admin/commissions/payments/' + pay2.json.id + '/approve', {}, staffReview.token);
  check('reviewer approves → settlement paid and driver unblocked', ok.status === 200 && ok.json.settlement.status === 'paid' && ok.json.driver_unblocked === true, JSON.stringify(ok.json && ok.json.settlement));
  const reOn = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, drv.token);
  check('driver can go online again after confirmed payment', reOn.status === 200 && reOn.json.is_online === true);
  const reAcc = await req('POST', '/drivers/requests/' + p2.json.id + '/accept', {}, drv.token);
  check('and can accept work again', reAcc.status === 200);
  const notifs = await req('GET', '/notifications', null, drv.token);
  check('driver was notified (rejected, approved, reactivated)', ['commission_payment_rejected', 'commission_payment_approved', 'commission_unblocked'].every((t) => (notifs.json.data || []).some((n) => n.type === t)));
  const overview = await req('GET', '/admin/commissions/overview', null, staffView.token);
  check('admin overview: paid total includes the settlement, nothing overdue', overview.status === 200 && overview.json.total_paid_dzd >= expected && overview.json.blocked_drivers === 0, JSON.stringify(overview.json));
  const detailAdmin = await req('GET', '/admin/commissions/settlements/' + settlementId, null, staffView.token);
  check('admin settlement detail shows accruals + both payments + driver', detailAdmin.status === 200 && detailAdmin.json.accruals.length === 1 && detailAdmin.json.payments.length === 2 && detailAdmin.json.driver.profile_id === drv.pid);
  const pinfo = await req('PATCH', '/admin/commissions/payment-info', { flexy: { number: '0550123456', holder: 'BUBU SARL' }, baridimob: { rip: '00799999000123456789', holder: 'BUBU SARL' }, chargily: { enabled: true } }, staffManage.token);
  const methods = await req('GET', '/drivers/commission', null, drv.token);
  check('payment instructions set by staff are shown to the driver', pinfo.status === 200 && methods.json.payment_methods.find((m) => m.method === 'flexy').number === '0550123456' && methods.json.payment_methods.find((m) => m.method === 'chargily').enabled === true);

  // ---------- admin cancellation + by-id detail + permissions
  const ride = await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider);
  const detail = await req('GET', '/admin/rides/' + ride.json.id, null, staffCancel.token);
  check('admin ride detail by ID (ride, offers, rider)', detail.status === 200 && detail.json.ride.id === ride.json.id && Array.isArray(detail.json.offers) && !!detail.json.rider);
  const noCancelPerm = await req('POST', '/admin/rides/' + ride.json.id + '/cancel', { reason: 'test cancel' }, staffNoCancel.token);
  check('staff without rides.cancel cannot cancel (403, backend-enforced)', noCancelPerm.status === 403);
  const noReason2 = await req('POST', '/admin/rides/' + ride.json.id + '/cancel', {}, staffCancel.token);
  check('cancellation requires a reason (400)', noReason2.status === 400);
  const canc = await req('POST', '/admin/rides/' + ride.json.id + '/cancel', { reason: 'fraud suspected' }, staffCancel.token);
  check('staff with rides.cancel cancels the ride', canc.status === 200 && canc.json.status === 'cancelled');
  const cancAgain = await req('POST', '/admin/rides/' + ride.json.id + '/cancel', { reason: 'again' }, staffCancel.token);
  check('cancelling twice → 409', cancAgain.status === 409);
  const rn = await req('GET', '/notifications', null, rider);
  check('rider notified of the admin cancellation', (rn.json.data || []).some((n) => n.type === 'ride_cancelled_by_admin'));
  const aud = await req('GET', '/admin/audit', null, admin);
  check('audit log has the cancellation with its reason', JSON.stringify(aud.json).includes('admin_ride_cancelled') && JSON.stringify(aud.json).includes('fraud suspected'));
  const pDetail = await req('GET', '/admin/parcels/' + parcel.json.id, null, staffCancel.token);
  check('parcel detail: events + PIN status, PIN itself never exposed', pDetail.status === 200 && pDetail.json.pin_status.confirmed === true && !JSON.stringify(pDetail.json).includes(parcel.json.delivery_pin) && pDetail.json.commission && pDetail.json.commission.commission_dzd > 0);
  const pCancel = await req('POST', '/admin/parcels/' + p2.json.id + '/cancel', { reason: 'customer request' }, staffCancel.token);
  check('admin parcel cancellation', pCancel.status === 200 && pCancel.json.status === 'cancelled');
  const drvDetail = await req('GET', '/admin/drivers/' + drv.pid, null, admin);
  check('admin driver detail: vehicle, docs, job counts, commission', drvDetail.status === 200 && drvDetail.json.documents.length === 5 && drvDetail.json.jobs.parcels >= 1 && !!drvDetail.json.commission);

  // ---------- food + goods per-km pricing (owner-approved 90 / 60)
  const rests = await req('GET', '/restaurants', null, rider);
  const pizza = rests.json.data.find((r) => r.name === 'Pizza House');
  const q1 = await req('POST', '/food-orders/estimate', { restaurant_id: pizza.id, delivery_latitude: 36.7538, delivery_longitude: 3.0588 }, rider);
  check('food delivery quote = 90 DZD/km x distance (server-computed)', q1.status === 200 && q1.json.per_km_dzd === 90 && Math.abs(q1.json.delivery_fee_dzd - 90 * q1.json.distance_km) < 0.02 && q1.json.distance_unknown === false, JSON.stringify(q1.json));
  const q2 = await req('POST', '/food-orders/estimate', { restaurant_id: pizza.id }, rider);
  check('food quote without a destination falls back to the 5.2 km default and says so', q2.status === 200 && q2.json.distance_unknown === true && q2.json.delivery_fee_dzd === 468);
  const goodsCourier = await req('POST', '/goods-deliveries', { category: 'documents', pickup_address: 'A', dropoff_address: 'B', description: 'x', payment_method: 'cash' }, rider);
  check('courier/goods delivery = 60 DZD/km (5.2 km default = 312)', goodsCourier.status === 201 && goodsCourier.json.fare_dzd === 312, 'fare=' + (goodsCourier.json && goodsCourier.json.fare_dzd));

  // ---------- driver history + admin vehicle management
  const hist2 = await req('GET', '/drivers/history?kind=parcels', null, drv.token);
  check('driver history lists the delivered parcel with the commission taken', hist2.status === 200 && hist2.json.data.some((x) => x.id === parcel.json.id && x.status === 'delivered' && x.commission && x.commission.commission_dzd > 0), JSON.stringify(hist2.json && hist2.json.total));
  const badKind = await req('GET', '/drivers/history?kind=nope', null, drv.token);
  check('history rejects an unknown kind (400)', badKind.status === 400);
  const riderHist = await req('GET', '/drivers/history', null, rider);
  check('a rider (no driver profile) cannot read driver history', riderHist.status >= 400 && riderHist.status < 500);
  const vehNo = await req('PATCH', '/admin/drivers/' + drv.pid + '/vehicle', { color: 'Blue' }, staffCancel.token);
  check('vehicle edit needs drivers.manage (403)', vehNo.status === 403);
  const staffDrivers = await makeStaff(['drivers.view', 'drivers.manage']);
  const vehOk = await req('PATCH', '/admin/drivers/' + drv.pid + '/vehicle', { color: 'Blue', year: 2020 }, staffDrivers.token);
  check('staff with drivers.manage edits the vehicle', vehOk.status === 200 && vehOk.json.color === 'Blue' && vehOk.json.year === 2020);
  const vehBad = await req('PATCH', '/admin/drivers/' + drv.pid + '/vehicle', { year: 1900 }, staffDrivers.token);
  check('invalid vehicle year rejected (400)', vehBad.status === 400);

  raw.close();
  console.log('\nCOMMISSION HTTP TESTS: ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS'));
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
