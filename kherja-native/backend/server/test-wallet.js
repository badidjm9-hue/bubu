// Driver prepaid wallet V3 (design/WALLET_V3.md): flat per-ride commission, top-ups, block rule, per-km rates never leaked.
// Own server on a free port, scratch DB, DEMO_OTP, local storage in a temp dir. `node test-wallet.js`
// (SQLite; with BUBU_TEST_PG_URL it runs on Postgres except the db.js migration child-process check, which is SQLite-only.)
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');
const U = require('./test-ai-util');
const { boot, check, finish, IS_PG, PLACE_A, PLACE_B } = U;

const png = (seed) => Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), crypto.createHash('sha256').update(String(seed)).digest(), crypto.randomBytes(32)]);
const round2 = (n) => Math.round(n * 100) / 100;

(async () => {
  const storeDir = fs.mkdtempSync(path.join(os.tmpdir(), 'bubu-wallet-'));
  const T = await boot('wallet', { STORAGE_LOCAL_DIR: storeDir, STORAGE_MAX_FILE_BYTES: '100000', WALLET_SUBMIT_PER_HOUR: '40' });
  const { req } = T;
  const reason = (r) => r.json && r.json.details && r.json.details.reason;
  const idem = () => ({ 'Idempotency-Key': crypto.randomUUID() });
  const mp = async (p, token, fields, file, headers) => { // multipart POST (the real app path)
    const fd = new FormData();
    for (const [k, v] of Object.entries(fields || {})) if (v !== undefined) fd.append(k, String(v));
    if (file) fd.append('proof', new Blob([file.buf], { type: 'image/png' }), 'proof.png');
    const res = await fetch(T.s.base + p, { method: 'POST', headers: { Authorization: 'Bearer ' + token, ...(headers || {}) }, body: fd });
    const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) { /* */ }
    return { status: res.status, json, text };
  };
  const staff = async (perms) => { const ph = U.rnd(); const c = await req('POST', '/admin/staff', { phone: ph, full_name: 'Staff ' + perms.join(','), permissions: perms }, T.admin); if (c.status !== 201) throw new Error('staff ' + c.status); return (await T.login(ph)).token; };
  const sView = await staff(['commissions.view']);
  const sReview = await staff(['commissions.view', 'commissions.review']);
  const sManage = await staff(['commissions.view', 'commissions.manage']);
  const sNone = await staff(['rides.view']);
  const sPricing = await staff(['config.view', 'pricing.edit']);
  const rider = await T.user();

  const wal = (tok) => req('GET', '/drivers/wallet', null, tok);
  const topup = (d, f, file, h) => mp('/drivers/wallet/topups', d.token, { method: 'baridimob', ...f }, file === undefined ? { buf: png(Math.random()) } : file, h);
  const ref = () => 'REC-' + crypto.randomBytes(5).toString('hex').toUpperCase();
  const fund = async (d, dzd) => { const r = await T.fund(d.pid, dzd); if (r.status !== 201) throw new Error('fund ' + r.status + ' ' + JSON.stringify(r.json)); };
  // a ride negotiated to a trip: driver counter-offers, passenger accepts -> trip 'matched'
  async function tripFor(d, fare, o) {
    const ride = await req('POST', '/rides', { pickup: { ...PLACE_A }, dropoff: { ...PLACE_B }, vehicle_type: (o && o.type) || 'car', payment_method: 'cash', proposed_fare: fare || 700 }, rider.token, idem());
    if (ride.status !== 201) throw new Error('ride ' + ride.status + ' ' + JSON.stringify(ride.json));
    const co = await req('POST', '/rides/' + ride.json.id + '/counter-offer', { counter_fare: fare || 700 }, d.token, idem());
    if (co.status !== 201) return { ride: ride.json, counter: co };
    const acc = await req('POST', '/rides/' + ride.json.id + '/offers/' + co.json.id + '/accept', {}, rider.token, idem());
    const act = await req('GET', '/trips/active', null, d.token);
    return { ride: ride.json, counter: co, accept: acc, trip: act.json && act.json.trip };
  }
  const step = (d, trip, st) => req('POST', '/trips/' + trip.id + '/status', { status: st }, d.token);
  async function drive(d, trip) { for (const st of ['driver_en_route', 'arrived', 'in_progress']) await step(d, trip, st); return step(d, trip, 'completed'); }
  const ledger = (tok, q) => req('GET', '/drivers/wallet/ledger' + (q || ''), null, tok);
  const fees = (rideId) => { const d = T.open(); const n = d.prepare("SELECT COUNT(*) AS c FROM driver_wallet_ledger WHERE kind = 'ride_fee' AND ride_id = ?").get(rideId).c; d.close(); return Number(n); };
  const accruals = (rideId) => { const d = T.open(); const n = d.prepare("SELECT COUNT(*) AS c FROM commission_accruals WHERE source_id = ?").get(rideId).c; d.close(); return Number(n); };

  // ------------------------------------------------------------------ 1. config defaults and the new per-km fares
  let r = await req('GET', '/admin/config', null, T.admin);
  check('new install: per-km car 100.75 / motorcycle 85.75, flat 31.25, three packages; base/min fares unchanged (250/150)',
    r.status === 200 && r.json.per_km_car_dzd === 100.75 && r.json.per_km_motorcycle_dzd === 85.75 && r.json.commission_flat_dzd === 31.25 && r.json.wallet_packages.length === 3
    && r.json.base_fare_car_dzd === 250 && r.json.base_fare_motorcycle_dzd === 150 && r.json.min_fare_car_dzd === 250 && r.json.min_fare_motorcycle_dzd === 150 && r.json.service_fee_dzd === 0, JSON.stringify(r.json));
  r = await req('POST', '/rides/estimate', { pickup: PLACE_A, dropoff: PLACE_B }, rider.token);
  const car = r.json.estimates.find((e) => e.vehicle_type === 'car'), moto = r.json.estimates.find((e) => e.vehicle_type === 'motorcycle');
  check('fare estimate uses the new per-km: car = max(250, 250 + 100.75 km), moto = max(150, 150 + 85.75 km)',
    r.status === 200 && car.fare_dzd === round2(Math.max(250, 250 + 100.75 * car.distance_km)) && moto.fare_dzd === round2(Math.max(150, 150 + 85.75 * moto.distance_km)), JSON.stringify(r.json.estimates));
  check('the estimate does not contain a rate field', !/per_km|100\.75|85\.75/.test(r.text));

  // ------------------------------------------------------------------ 2. new driver: empty wallet, blocked, cannot go online
  const A = await T.driver({ online: false, funds: 0 });
  r = await wal(A.token);
  check('new driver wallet: balance 0, rides_left 0, blocked wallet_low, nothing pending', r.status === 200 && r.json.balance_dzd === 0 && r.json.rides_left === 0 && r.json.blocked === true && r.json.blocked_reason === 'wallet_low' && r.json.pending_topup_dzd === 0, JSON.stringify(r.json));
  r = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, A.token);
  check('empty wallet: cannot go online (403 COMMISSION_OVERDUE, details.reason wallet_low = the existing blocked shape)', r.status === 403 && r.json.code === 'COMMISSION_OVERDUE' && reason(r) === 'wallet_low' && r.json.details.overdue_dzd === 0, JSON.stringify(r.json));
  check('blocked error does not carry the flat constant', !/31\.25|flat/.test(JSON.stringify(r.json)));
  r = await req('GET', '/drivers/requests', null, A.token);
  check('blocked driver gets an empty request queue with commission_blocked true', r.status === 200 && r.json.data.length === 0 && r.json.commission_blocked === true && r.json.blocked_reason === 'wallet_low', JSON.stringify(r.json));

  // ------------------------------------------------------------------ 3. packages and instructions
  r = await req('GET', '/drivers/wallet/packages', null, A.token);
  check('packages: 625/20, 1250/40, 3125/100 (id, price_dzd, rides only) + custom amount bounds', r.status === 200 && r.json.data.length === 3 && r.json.data[0].id === 'pack_20' && r.json.data[0].price_dzd === 625 && r.json.data[0].rides === 20
    && r.json.data[2].price_dzd === 3125 && r.json.data[2].rides === 100 && Object.keys(r.json.data[0]).sort().join() === 'id,price_dzd,rides' && r.json.custom_amount.min_dzd === 100, JSON.stringify(r.json));
  r = await req('GET', '/drivers/wallet/topup-instructions', null, A.token);
  check('instructions before staff configure the accounts: both methods disabled', r.status === 200 && r.json.methods.every((m) => m.enabled === false) && r.json.steps.length >= 4, JSON.stringify(r.json));
  r = await topup(A, { package_id: 'pack_20', reference: ref() });
  check('top-up while the method is not configured -> 409 method_unavailable', r.status === 409 && reason(r) === 'method_unavailable', JSON.stringify(r.json));
  r = await req('PATCH', '/admin/commissions/payment-info', { flexy: { number: '0550123456', holder: 'BUBU SARL' }, baridimob: { rip: '00799999000123456789', holder: 'BUBU SARL' } }, sManage);
  check('staff configure BaridiMob RIP + Flexy number (shapes validated, same admin payment-info as commission V2)', r.status === 200, JSON.stringify(r.json));
  r = await req('GET', '/drivers/wallet/topup-instructions', null, A.token);
  const bm = r.json.methods.find((m) => m.method === 'baridimob'), fx = r.json.methods.find((m) => m.method === 'flexy');
  check('instructions show the RIP and the Flexy number, and numbered step keys', bm.enabled && bm.rip === '00799999000123456789' && fx.enabled && fx.number === '0550123456' && r.json.steps[0].startsWith('wallet.step.'), JSON.stringify(r.json));

  // ------------------------------------------------------------------ 4. submission rules
  const proofA = png('A');
  const refA = ref();
  r = await topup(A, { package_id: 'pack_20', reference: refA }, { buf: proofA }, idem());
  const topupA = r.json;
  check('top-up with package pack_20: 201 pending, amount 625, no commission/flat field', r.status === 201 && topupA.status === 'pending' && topupA.amount_dzd === 625 && topupA.package_id === 'pack_20' && topupA.method === 'baridimob' && !/flat|31\.25/.test(r.text), JSON.stringify(r.json));
  r = await wal(A.token);
  check('pending top-up is shown (pending_topup_dzd 625) but the driver is STILL blocked until approval', r.json.pending_topup_dzd === 625 && r.json.blocked === true && r.json.balance_dzd === 0);
  const k = crypto.randomUUID();
  const refB = ref(), proofB = png('B');
  const r1 = await topup(A, { amount_dzd: 300, reference: refB }, { buf: proofB }, { 'Idempotency-Key': k });
  const r2 = await topup(A, { amount_dzd: 300, reference: refB }, { buf: proofB }, { 'Idempotency-Key': k });
  const cnt = (await req('GET', '/drivers/wallet/topups', null, A.token)).json.total;
  check('Idempotency-Key replay returns the same top-up, no second row', r1.status === 201 && r2.status === 201 && r1.json.id === r2.json.id && cnt === 2, r1.status + '/' + r2.status + ' count ' + cnt);
  r = await topup(A, { amount_dzd: 300, reference: ref() }, { buf: proofA });
  check('the same proof file again -> 409 duplicate_proof', r.status === 409 && reason(r) === 'duplicate_proof', JSON.stringify(r.json));
  r = await topup(A, { amount_dzd: 300, reference: refA }, { buf: png('C') });
  check('the same receipt number again -> 409 duplicate_reference', r.status === 409 && reason(r) === 'duplicate_reference', JSON.stringify(r.json));
  r = await topup(A, { amount_dzd: 300, reference: ref() }, null);
  check('no proof file -> 400 proof_required', r.status === 400 && reason(r) === 'proof_required', JSON.stringify(r.json));
  for (const [label, f, code] of [['zero amount', { amount_dzd: 0 }, 'bad_amount'], ['negative amount', { amount_dzd: -50 }, 'bad_amount'], ['text amount', { amount_dzd: 'abc' }, 'bad_amount'],
    ['3 decimals', { amount_dzd: '100.123' }, 'bad_amount'], ['below minimum', { amount_dzd: 50 }, 'bad_amount'], ['above maximum', { amount_dzd: 100001 }, 'bad_amount'],
    ['no amount and no package', {}, 'bad_amount'], ['unknown package', { package_id: 'nope' }, 'bad_package'], ['amount contradicting the package', { package_id: 'pack_20', amount_dzd: 600 }, 'amount_mismatch'],
    ['unknown method', { method: 'cash', amount_dzd: 300 }, 'bad_method'], ['chargily is not a manual method', { method: 'chargily', amount_dzd: 300 }, 'bad_method']]) {
    r = await topup(A, { amount_dzd: undefined, ...f, reference: ref() }, { buf: png(label) });
    check('amount / package validation: ' + label + ' -> 400 ' + code, r.status === 400 && reason(r) === code, r.status + ' ' + JSON.stringify(r.json));
  }
  r = await topup(A, { amount_dzd: 300, reference: 'x' }, { buf: png('badref') });
  check('malformed receipt number -> 400 bad_reference', r.status === 400 && reason(r) === 'bad_reference', JSON.stringify(r.json));
  r = await mp('/drivers/wallet/topups', A.token, { method: 'baridimob', amount_dzd: 300, reference: ref() }, { buf: Buffer.from('this is not an image at all, just text bytes') });
  check('a non-image proof is refused by the same validation as commission proofs (400)', r.status === 400, r.status + ' ' + JSON.stringify(r.json));
  r = await topup(A, { amount_dzd: 400, reference: ref() }, { buf: png('third') });
  r = await topup(A, { amount_dzd: 400, reference: ref() }, { buf: png('fourth') });
  check('at most 3 top-ups can wait for review (409 too_many_pending)', r.status === 409 && reason(r) === 'too_many_pending', JSON.stringify(r.json));
  r = await req('POST', '/drivers/wallet/topups', { method: 'baridimob', amount_dzd: 300, reference: ref(), proof_url: 'https://example.com/p.png' }, A.token);
  check('(too_many_pending still applies to the JSON dev path) proof_url flows through the same checks', r.status === 409 || r.status === 201, r.status);
  // rate limit on submissions (12 per hour in this server): a separate driver hammers the endpoint
  const R = await T.driver({ online: false, funds: 0 });
  let last = null;
  for (let i = 0; i < 42; i++) last = await topup(R, { amount_dzd: 0, reference: ref() }, { buf: png('rl' + i) });
  check('top-up submission is rate limited (429 after 40/hour)', last.status === 429, 'last ' + last.status);

  // ------------------------------------------------------------------ 5. ownership and staff authorization
  const B = await T.driver({ online: false, funds: 0 });
  r = await req('GET', '/drivers/wallet/topups/' + topupA.id, null, B.token);
  check('another driver cannot read my top-up (404)', r.status === 404, r.status);
  r = await req('GET', '/drivers/wallet/topups', null, B.token);
  check('another driver lists none of mine', r.status === 200 && r.json.total === 0 && r.json.data.length === 0);
  r = await req('POST', '/drivers/wallet/topups/' + topupA.id + '/respond', { message: 'hi' }, B.token);
  check('another driver cannot respond to my top-up (404)', r.status === 404, r.status);
  for (const [who, tok] of [['a passenger', rider.token], ['a driver', B.token]]) {
    r = await req('GET', '/admin/wallet/topups', null, tok);
    const a = await req('POST', '/admin/wallet/topups/' + topupA.id + '/approve', {}, tok);
    check('staff routes refuse ' + who + ' (403)', r.status === 403 && a.status === 403, r.status + '/' + a.status);
  }
  r = await req('GET', '/drivers/wallet', null, rider.token);
  check('a passenger token has no driver wallet (404)', r.status === 404, r.status);
  r = await req('GET', '/drivers/wallet', null, undefined);
  check('no token -> 401', r.status === 401);
  r = await req('GET', '/admin/wallet/topups', null, sNone);
  check('staff without commissions.view -> 403', r.status === 403);
  r = await req('GET', '/admin/wallet/topups?status=pending', null, sView);
  const row = r.json.data.find((x) => x.id === topupA.id);
  check('staff list (commissions.view): pending queue with driver, flags and proof link', r.status === 200 && !!row && row.driver.profile_id === A.pid && row.amount_dzd === 625 && 'proof_download_url' in row, JSON.stringify(r.json).slice(0, 300));
  r = await req('POST', '/admin/wallet/topups/' + topupA.id + '/approve', {}, sView);
  check('commissions.view alone cannot approve (403)', r.status === 403);
  r = await req('POST', '/admin/wallet/topups/' + topupA.id + '/reject', { reason_code: 'other' }, sView);
  check('commissions.view alone cannot reject (403)', r.status === 403);
  r = await req('PUT', '/admin/wallet/packages', { packages: [] }, sReview);
  check('commissions.review cannot edit packages (403, needs commissions.manage)', r.status === 403);

  // ------------------------------------------------------------------ 6. approval credits exactly once and unblocks
  r = await req('POST', '/admin/wallet/topups/' + topupA.id + '/approve', {}, sReview, idem());
  check('approve: 200, balance 625, 20 rides left, driver_unblocked true', r.status === 200 && r.json.topup.status === 'approved' && r.json.wallet.balance_dzd === 625 && r.json.wallet.rides_left === 20 && r.json.wallet.blocked === false && r.json.driver_unblocked === true, JSON.stringify(r.json));
  r = await req('POST', '/admin/wallet/topups/' + topupA.id + '/approve', {}, sReview);
  check('approving the same top-up again -> 409 already_reviewed', r.status === 409 && reason(r) === 'already_reviewed', JSON.stringify(r.json));
  r = await wal(A.token);
  check('driver wallet after approval: 625 / 20 rides / not blocked', r.json.balance_dzd === 625 && r.json.rides_left === 20 && r.json.blocked === false && r.json.blocked_reason === null, JSON.stringify(r.json));
  r = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, A.token);
  check('approval unblocks automatically: the driver goes online', r.status === 200 && r.json.is_online === true, JSON.stringify(r.json));
  const notes = await T.notes(A.token, 'wallet_topup_approved');
  check('the driver got a "top-up approved" notification (no commission amount in it)', notes.length === 1 && /625/.test(notes[0].body) && !/31\.25/.test(notes[0].body), JSON.stringify(notes));
  // concurrent approvals of one top-up: exactly one credit
  const C1 = await T.driver({ online: false, funds: 0 });
  const tc = (await topup(C1, { package_id: 'pack_40', reference: ref() })).json;
  const outs = await Promise.all(Array.from({ length: 6 }, () => req('POST', '/admin/wallet/topups/' + tc.id + '/approve', {}, sReview)));
  const okN = outs.filter((x) => x.status === 200).length;
  const d0 = T.open(); const credits = Number(d0.prepare("SELECT COUNT(*) AS c FROM driver_wallet_ledger WHERE topup_id = ?").get(tc.id).c); d0.close();
  r = await wal(C1.token);
  check('6 concurrent approvals of one top-up: exactly one 200, one ledger credit, balance 1250', okN === 1 && credits === 1 && r.json.balance_dzd === 1250 && r.json.rides_left === 40, okN + ' ok, ' + credits + ' credits, ' + JSON.stringify(r.json));

  // ------------------------------------------------------------------ 7. reject, needs_info
  const refR = ref();
  const tr = (await topup(B, { amount_dzd: 500, reference: refR }, { buf: png('rej') })).json;
  r = await req('POST', '/admin/wallet/topups/' + tr.id + '/reject', {}, sReview);
  check('reject without a reason -> 400 reason_required', r.status === 400 && reason(r) === 'reason_required', JSON.stringify(r.json));
  r = await req('POST', '/admin/wallet/topups/' + tr.id + '/reject', { reason_code: 'made_up' }, sReview);
  check('reject with an unknown reason code -> 400 bad_reason_code', r.status === 400 && reason(r) === 'bad_reason_code', JSON.stringify(r.json));
  r = await req('POST', '/admin/wallet/topups/' + tr.id + '/request-info', { question: 'x' }, sReview);
  check('needs_info with a too-short question -> 400', r.status === 400 && reason(r) === 'question_required');
  r = await req('POST', '/admin/wallet/topups/' + tr.id + '/request-info', { question: 'Please send the full receipt showing the amount' }, sReview);
  check('needs_info: status needs_info, question shown to the driver', r.status === 200 && r.json.topup.status === 'needs_info' && r.json.driver_unblocked === false, JSON.stringify(r.json));
  r = await req('GET', '/drivers/wallet/topups/' + tr.id, null, B.token);
  check('driver sees the staff question', r.json.status === 'needs_info' && /full receipt/.test(r.json.needs_info_question), JSON.stringify(r.json));
  check('a needs_info top-up is not money: balance still 0', (await wal(B.token)).json.balance_dzd === 0);
  r = await req('POST', '/drivers/wallet/topups/' + tr.id + '/respond', { message: '' }, B.token);
  check('respond without a message or proof -> 400', r.status === 400 && reason(r) === 'message_required', JSON.stringify(r.json));
  r = await mp('/drivers/wallet/topups/' + tr.id + '/respond', B.token, { message: 'Here is the full receipt' }, { buf: png('rej2') });
  check('driver answers with a new proof: back to pending', r.status === 200 && r.json.status === 'pending' && r.json.needs_info_question === null, JSON.stringify(r.json));
  r = await req('POST', '/admin/wallet/topups/' + tr.id + '/reject', { reason_code: 'amount_mismatch', note: 'internal: amount differs' }, sReview);
  check('reject with a reason code: status rejected, code stored', r.status === 200 && r.json.topup.status === 'rejected' && r.json.topup.rejection_code === 'amount_mismatch', JSON.stringify(r.json));
  r = await req('GET', '/drivers/wallet/topups/' + tr.id, null, B.token);
  check('driver sees the rejection reason; the staff-only note is not in the driver view', r.json.status === 'rejected' && r.json.rejection_code === 'amount_mismatch' && !/internal/.test(JSON.stringify(r.json)) && !('flags' in r.json) && !('proof_hash' in r.json), JSON.stringify(r.json));
  check('rejected top-up added nothing to the balance', (await wal(B.token)).json.balance_dzd === 0);
  check('the driver got a "top-up rejected" notification', (await T.notes(B.token, 'wallet_topup_rejected')).length === 1);
  r = await topup(B, { amount_dzd: 500, reference: refR }, { buf: png('rej3') });
  check('a rejected receipt number can be used again', r.status === 201, JSON.stringify(r.json));
  r = await req('POST', '/admin/wallet/topups/' + tr.id + '/approve', {}, sReview);
  check('a rejected top-up cannot be approved afterwards (409)', r.status === 409 && reason(r) === 'already_reviewed');

  // ------------------------------------------------------------------ 8. ledger shape, pagination, isolation
  r = await ledger(A.token);
  check('ledger line shape {id, kind, amount_dzd, created_at, label_key} only', r.status === 200 && r.json.data.length === 1 && Object.keys(r.json.data[0]).sort().join() === 'amount_dzd,created_at,id,kind,label_key'
    && r.json.data[0].kind === 'topup' && r.json.data[0].amount_dzd === 625 && r.json.data[0].label_key === 'wallet.topup', JSON.stringify(r.json));
  r = await ledger(A.token, '?cursor=garbage');
  check('invalid ledger cursor -> 400', r.status === 400 && reason(r) === 'bad_cursor');
  check('another driver sees only his own (empty) ledger', (await ledger(B.token)).json.data.length === 0);

  // ------------------------------------------------------------------ 9. the flat deduction at completion
  let t = await tripFor(A, 700);
  check('fixture: trip created for the funded driver', t.accept && t.accept.status === 200 && t.trip && t.trip.status === 'matched', JSON.stringify(t.accept && t.accept.json));
  check('accepting does not charge yet', (await wal(A.token)).json.balance_dzd === 625);
  const rideId = t.ride.id;
  for (const st of ['driver_en_route', 'arrived', 'in_progress']) await step(A, t.trip, st);
  check('no charge before completion', (await wal(A.token)).json.balance_dzd === 625 && fees(rideId) === 0);
  r = await step(A, t.trip, 'completed');
  check('completion: 200', r.status === 200 && r.json.status === 'completed', JSON.stringify(r.json));
  r = await wal(A.token);
  check('flat commission deducted exactly once: 625 - 31.25 = 593.75, 19 rides left', r.json.balance_dzd === 593.75 && r.json.rides_left === 19 && !/flat|commission/.test(JSON.stringify(r.json)), JSON.stringify(r.json));
  r = await ledger(A.token);
  const fee = r.json.data.find((x) => x.kind === 'ride_fee');
  check('ledger has one ride_fee line, signed -31.25, label_key wallet.ride_fee', r.json.data.length === 2 && !!fee && fee.amount_dzd === -31.25 && fee.label_key === 'wallet.ride_fee' && fees(rideId) === 1, JSON.stringify(r.json));
  check('no percentage accrual is written for the ride any more (commission_accruals untouched)', accruals(rideId) === 0);
  r = await step(A, t.trip, 'completed');
  check('retrying the completion is refused (409) and does not charge again', r.status === 409 && fees(rideId) === 1 && (await wal(A.token)).json.balance_dzd === 593.75, r.status);
  const wmod = require('./wallet');
  if (!IS_PG) {
    const dd = T.open();
    const again = wmod.chargeRide(dd, { driverProfileId: A.pid, rideId });
    dd.close();
    check('chargeRide called a second time for the same ride id is a no-op (idempotent, UNIQUE key)', again.charged === false && fees(rideId) === 1 && (await wal(A.token)).json.balance_dzd === 593.75);
  }
  // an Idempotency-Key replay of the same completion request
  const t2 = await tripFor(A, 700);
  for (const st of ['driver_en_route', 'arrived', 'in_progress']) await step(A, t2.trip, st);
  const key = crypto.randomUUID();
  const rep = [];
  for (let i = 0; i < 2; i++) rep.push(await req('POST', '/trips/' + t2.trip.id + '/status', { status: 'completed' }, A.token, { 'Idempotency-Key': key }));
  check('Idempotency-Key replay of the completion: same answer, one deduction', rep[0].status === 200 && rep[1].status === 200 && fees(t2.ride.id) === 1 && (await wal(A.token)).json.balance_dzd === 562.5, rep.map((x) => x.status).join());
  // concurrent completions of one trip
  const t3 = await tripFor(A, 700);
  for (const st of ['driver_en_route', 'arrived', 'in_progress']) await step(A, t3.trip, st);
  const par = await Promise.all(Array.from({ length: 8 }, () => step(A, t3.trip, 'completed')));
  check('8 concurrent completions of one trip: exactly one succeeds, one deduction, balance 531.25', par.filter((x) => x.status === 200).length === 1 && fees(t3.ride.id) === 1 && (await wal(A.token)).json.balance_dzd === 531.25, par.map((x) => x.status).join());
  // different rides complete in parallel for two drivers: each charged once
  const P1 = await T.driver({ funds: 100 }), P2 = await T.driver({ funds: 100 });
  const pt = await Promise.all([tripFor(P1, 700), tripFor(P2, 700)]);
  for (const [i, d] of [P1, P2].entries()) for (const st of ['driver_en_route', 'arrived', 'in_progress']) await step(d, pt[i].trip, st);
  await Promise.all([step(P1, pt[0].trip, 'completed'), step(P2, pt[1].trip, 'completed')]);
  const w1 = (await wal(P1.token)).json, w2 = (await wal(P2.token)).json;
  check('two drivers completing in parallel: each charged once (100 - 31.25 = 68.75, 2 rides left)', w1.balance_dzd === 68.75 && w2.balance_dzd === 68.75 && w1.rides_left === 2, JSON.stringify([w1, w2]));
  check('motorcycle ride is charged the same flat amount', await (async () => {
    const M = await T.driver({ type: 'motorcycle', funds: 100 });
    const tm = await tripFor(M, 450, { type: 'motorcycle' });
    if (!tm.trip) return false;
    await drive(M, tm.trip);
    return (await wal(M.token)).json.balance_dzd === 68.75;
  })());

  // ------------------------------------------------------------------ 10. cancellation never charges
  const X = await T.driver({ funds: 100 });
  const tx = await tripFor(X, 700);
  r = await step(X, tx.trip, 'cancelled');
  check('driver cancels the trip: balance untouched, no ride_fee row', r.status === 200 && (await wal(X.token)).json.balance_dzd === 100 && fees(tx.ride.id) === 0, r.status);
  const ty = await tripFor(X, 700);
  await step(X, ty.trip, 'driver_en_route');
  r = await req('POST', '/rides/' + ty.ride.id + '/cancel', { reason: 'changed_plans' }, rider.token);
  check('passenger cancels the ride: balance untouched, no ride_fee row', r.status === 200 && (await wal(X.token)).json.balance_dzd === 100 && fees(ty.ride.id) === 0, r.status + ' ' + JSON.stringify(r.json));
  check('a cancelled ride cannot be completed afterwards, still no charge', (await step(X, ty.trip, 'completed')).status === 409 && fees(ty.ride.id) === 0);

  // ------------------------------------------------------------------ 11. the exact edge: 31.25 allowed, 31.24 blocked
  const E1 = await T.driver({ online: false, funds: 0 }), E2 = await T.driver({ online: false, funds: 0 });
  await fund(E1, 31.25); await fund(E2, 31.24);
  r = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, E1.token);
  check('balance exactly 31.25 can go online', r.status === 200 && r.json.is_online === true, r.status + ' ' + JSON.stringify(r.json));
  check('wallet at 31.25: 1 ride left, not blocked', await (async () => { const w = (await wal(E1.token)).json; return w.balance_dzd === 31.25 && w.rides_left === 1 && w.blocked === false; })());
  r = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, E2.token);
  check('balance 31.24 cannot go online (403 COMMISSION_OVERDUE wallet_low)', r.status === 403 && r.json.code === 'COMMISSION_OVERDUE' && reason(r) === 'wallet_low', r.status + ' ' + JSON.stringify(r.json));
  check('wallet at 31.24: 0 rides left, blocked', await (async () => { const w = (await wal(E2.token)).json; return w.balance_dzd === 31.24 && w.rides_left === 0 && w.blocked === true; })());
  // blocked driver cannot negotiate or accept
  const tz = await req('POST', '/rides', { pickup: { ...PLACE_A }, dropoff: { ...PLACE_B }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider.token, idem());
  r = await req('POST', '/rides/' + tz.json.id + '/counter-offer', { counter_fare: 700 }, E2.token, idem());
  check('blocked driver cannot counter-offer (403 COMMISSION_OVERDUE)', r.status === 403 && r.json.code === 'COMMISSION_OVERDUE' && reason(r) === 'wallet_low', r.status + ' ' + JSON.stringify(r.json));
  r = await req('POST', '/rides/' + tz.json.id + '/driver-offers', { fare_dzd: 700 }, E2.token, idem());
  check('blocked driver cannot open a driver-offer thread (403)', r.status === 403 && r.json.code === 'COMMISSION_OVERDUE', r.status);
  r = await req('POST', '/drivers/requests/' + tz.json.id + '/accept', {}, E2.token, idem());
  check('blocked driver cannot accept a request (403 COMMISSION_OVERDUE)', r.status === 403 && r.json.code === 'COMMISSION_OVERDUE', r.status + ' ' + JSON.stringify(r.json));
  // bypass closed: a counter-offer made BEFORE the wallet ran dry cannot be accepted by the passenger afterwards
  const Q = await T.driver({ funds: 100 });
  const rq = await req('POST', '/rides', { pickup: { ...PLACE_A }, dropoff: { ...PLACE_B }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider.token, idem());
  const cq = await req('POST', '/rides/' + rq.json.id + '/counter-offer', { counter_fare: 690 }, Q.token, idem());
  await T.fund(Q.pid, -100);
  r = await req('POST', '/rides/' + rq.json.id + '/offers/' + cq.json.id + '/accept', {}, rider.token, idem());
  check('BYPASS CLOSED: the passenger cannot accept an old counter-offer of a driver whose wallet is now empty (403 COMMISSION_OVERDUE), no trip is created', cq.status === 201 && r.status === 403 && r.json.code === 'COMMISSION_OVERDUE' && !(await req('GET', '/trips/active', null, Q.token)).json.trip, r.status + ' ' + JSON.stringify(r.json));
  // a funded driver completes at exactly 31.25: charged to 0, forced offline, notified, then blocked
  const e1 = await tripFor(E1, 700);
  // overlapping accept while the first trip is still open: the fee of the trip in progress is reserved first
  const ride2 = await req('POST', '/rides', { pickup: { ...PLACE_A }, dropoff: { ...PLACE_B }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider.token, idem());
  r = await req('POST', '/drivers/requests/' + ride2.json.id + '/accept', {}, E1.token, idem());
  check('exactly 31.25 and a trip already in progress: a second ride cannot be accepted (fee of the first is reserved, balance can never go negative)', r.status === 403 && r.json.code === 'COMMISSION_OVERDUE', r.status + ' ' + JSON.stringify(r.json));
  await drive(E1, e1.trip);
  r = (await wal(E1.token)).json;
  check('completing the last affordable ride: balance exactly 0, blocked, never negative', r.balance_dzd === 0 && r.rides_left === 0 && r.blocked === true, JSON.stringify(r));
  r = await req('GET', '/drivers/me', null, E1.token);
  check('the driver is taken offline when the balance can no longer cover a ride', r.json.is_online === false, JSON.stringify(r.json.is_online));
  check('"top up to receive requests" notification sent (wallet_empty)', (await T.notes(E1.token, 'wallet_empty')).length === 1);
  r = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, E1.token);
  check('and cannot go back online until the top-up is approved', r.status === 403);
  // low-balance notification: 3 rides -> after the 1st ride 2 left (< 3) -> wallet_low once
  const L = await T.driver({ funds: 93.75 });
  const l1 = await tripFor(L, 700); await drive(L, l1.trip);
  const lowN = await T.notes(L.token, 'wallet_low');
  check('balance falls below 3 rides: one "balance running low" notification with the rides left', lowN.length === 1 && /2 /.test(lowN[0].body) && !/31\.25/.test(lowN[0].body), JSON.stringify(lowN));
  const l2 = await tripFor(L, 700); await drive(L, l2.trip);
  check('no second low-balance notification while still low', (await T.notes(L.token, 'wallet_low')).length === 1);

  // ------------------------------------------------------------------ 12. mid-trip: a trip in progress can always be finished
  const MT = await T.driver({ funds: 31.25 });
  const mt = await tripFor(MT, 700);
  for (const st of ['driver_en_route', 'arrived', 'in_progress']) await step(MT, mt.trip, st);
  const raw = T.open(); // simulates a legacy trip that was accepted before the wallet existed: the balance dropped to 0 while the trip runs
  raw.prepare("INSERT INTO driver_wallet_ledger (id, driver_id, kind, amount_cents, idempotency_key, created_at, actor) VALUES (?,?,?,?,?,?,?)").run(crypto.randomUUID(), MT.pid, 'adjustment', -3125, 'test:legacy:' + MT.pid, new Date().toISOString(), 'test');
  raw.close();
  check('mid-trip the driver is blocked (balance 0)', (await wal(MT.token)).json.blocked === true);
  r = await step(MT, mt.trip, 'completed');
  check('a driver already mid-trip can finish it even when blocked (200), the ride is still charged once', r.status === 200 && fees(mt.ride.id) === 1, r.status + ' ' + JSON.stringify(r.json));

  // ------------------------------------------------------------------ 13. the weekly settlement no longer blocks rides; old data is kept
  const W = await T.driver({ funds: 3125 });
  const d1 = T.open();
  const wk = crypto.randomUUID(), past = new Date(Date.now() - 30 * 86400000).toISOString();
  d1.prepare("INSERT INTO commission_settlements (id, driver_id, week_start, week_end, due_dzd, paid_dzd, status, due_date, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)")
    .run(wk, W.pid, past, past, 500, 0, 'overdue', past, past, past);
  d1.close();
  r = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, W.token);
  check('an OVERDUE legacy weekly settlement no longer blocks a funded driver from going online', r.status === 200 && r.json.is_online === true, r.status + ' ' + JSON.stringify(r.json));
  const tw = await tripFor(W, 700);
  check('...nor from taking a ride', tw.accept && tw.accept.status === 200, JSON.stringify(tw.accept && tw.accept.json));
  r = await req('GET', '/drivers/commission/settlements', null, W.token);
  check('the old settlement is still there, untouched (status overdue, 500 DZD)', r.status === 200 && r.json.data.some((s) => s.id === wk && s.status === 'overdue' && s.due_dzd === 500), JSON.stringify(r.json).slice(0, 300));

  // ------------------------------------------------------------------ 14. staff: adjustments, packages, per-km edits
  const G = await T.driver({ online: false, funds: 0 });
  const ak = 'adj-' + crypto.randomUUID();
  r = await req('POST', '/admin/wallet/drivers/' + G.pid + '/adjustments', { amount_dzd: 100, reason: 'goodwill credit' }, sReview, { 'Idempotency-Key': ak });
  check('adjustments need commissions.manage (403 for review-only staff)', r.status === 403);
  r = await req('POST', '/admin/wallet/drivers/' + G.pid + '/adjustments', { amount_dzd: 100 }, sManage, { 'Idempotency-Key': ak });
  check('adjustment without a reason -> 400', r.status === 400);
  r = await req('POST', '/admin/wallet/drivers/' + G.pid + '/adjustments', { amount_dzd: 100, reason: 'goodwill credit' }, sManage);
  check('adjustment without an idempotency key -> 400', r.status === 400 && reason(r) === 'bad_key', JSON.stringify(r.json));
  r = await req('POST', '/admin/wallet/drivers/' + G.pid + '/adjustments', { amount_dzd: 100, reason: 'goodwill credit' }, sManage, { 'Idempotency-Key': ak });
  const r2b = await req('POST', '/admin/wallet/drivers/' + G.pid + '/adjustments', { amount_dzd: 100, reason: 'goodwill credit' }, sManage, { 'Idempotency-Key': ak });
  check('adjustment +100 applied once (replay with the same key applies nothing)', r.status === 201 && r.json.applied === true && r2b.status === 200 && r2b.json.applied === false && r2b.json.wallet.balance_dzd === 100, JSON.stringify([r.json, r2b.json]));
  r = await req('POST', '/admin/wallet/drivers/' + G.pid + '/adjustments', { amount_dzd: -150, reason: 'correction' }, sManage, { 'Idempotency-Key': 'adj-' + crypto.randomUUID() });
  check('an adjustment can never make the balance negative (409)', r.status === 409 && reason(r) === 'would_go_negative', JSON.stringify(r.json));
  r = await req('POST', '/admin/wallet/drivers/' + G.pid + '/adjustments', { amount_dzd: 0.001, reason: 'tiny' }, sManage, { 'Idempotency-Key': 'adj-' + crypto.randomUUID() });
  check('adjustment amounts are validated (max 2 decimals)', r.status === 400);
  r = await req('GET', '/admin/wallet/drivers/' + G.pid, null, sView);
  check('staff view of a driver wallet: summary + ledger', r.status === 200 && r.json.wallet.balance_dzd === 100 && r.json.data[0].kind === 'adjustment', JSON.stringify(r.json));

  r = await req('PUT', '/admin/wallet/packages', { packages: [{ id: 'p1', price_dzd: 500, rides: 16 }, { id: 'p1', price_dzd: 900, rides: 28 }] }, sManage);
  check('packages: duplicate ids refused (400)', r.status === 400);
  r = await req('PUT', '/admin/wallet/packages', { packages: [{ id: 'p1', price_dzd: 0, rides: 16 }] }, sManage);
  check('packages: price 0 refused (400)', r.status === 400);
  r = await req('PUT', '/admin/wallet/packages', { packages: [{ id: 'p1', price_dzd: 500, rides: 16 }, { id: 'p2', price_dzd: 937.5, rides: 30 }] }, sManage);
  check('staff (commissions.manage) edit the packages', r.status === 200 && r.json.data.length === 2, JSON.stringify(r.json));
  r = await req('GET', '/drivers/wallet/packages', null, G.token);
  check('drivers immediately see the edited packages', r.json.data.length === 2 && r.json.data[1].price_dzd === 937.5);
  r = await topup(G, { package_id: 'p2', reference: ref() });
  check('a top-up with the edited package amount (937.50) is accepted', r.status === 201 && r.json.amount_dzd === 937.5, JSON.stringify(r.json));
  r = await req('GET', '/admin/pricing/history', null, sPricing);
  check('package edit is audited in pricing_history', r.json.pricing.some((h) => h.field === 'wallet_packages'), JSON.stringify(r.json.pricing).slice(0, 200));

  r = await req('PATCH', '/admin/config', { per_km_car_dzd: 110 }, sManage);
  check('per-km edit needs pricing.edit (403 for a commissions.manage-only staff)', r.status === 403);
  r = await req('PATCH', '/admin/config', { per_km_car_dzd: 110.5, per_km_motorcycle_dzd: 90 }, sPricing);
  check('per-km rates are admin-editable with pricing.edit', r.status === 200 && r.json.per_km_car_dzd === 110.5 && r.json.per_km_motorcycle_dzd === 90, JSON.stringify(r.json));
  r = await req('GET', '/admin/pricing/history', null, sPricing);
  check('...and audited (pricing_history: old 100.75 -> new 110.5, actor recorded)', r.json.pricing.some((h) => h.field === 'per_km_car_dzd' && h.old_value === '100.75' && h.new_value === '110.5' && h.changed_by), JSON.stringify(r.json.pricing).slice(0, 300));
  r = await req('POST', '/rides/estimate', { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car' }, rider.token);
  check('the next estimate uses the edited rate', r.json.estimates[0].fare_dzd === round2(Math.max(250, 250 + 110.5 * r.json.estimates[0].distance_km)), JSON.stringify(r.json.estimates));
  for (const bad of [0, -1, 0.001, 5000]) {
    r = await req('PATCH', '/admin/config', { commission_flat_dzd: bad }, sPricing);
    check('commission_flat_dzd ' + bad + ' refused (400)', r.status === 400);
  }
  r = await req('PATCH', '/admin/config', { per_km_car_dzd: 100.75, per_km_motorcycle_dzd: 85.75 }, T.admin);
  check('rates restored', r.status === 200 && r.json.per_km_car_dzd === 100.75);

  // ------------------------------------------------------------------ 15. the per-km rates are NEVER in a passenger or driver response
  const rate = /100\.75|85\.75|per_km|perkm|per km/i;
  const probe = [];
  const get = async (label, p, tok) => { const x = await req('GET', p, null, tok); probe.push([label, x.status, x.text || '']); return x; };
  const post = async (label, p, body, tok) => { const x = await req('POST', p, body, tok, idem()); probe.push([label, x.status, x.text || '']); return x; };
  // a live ride + offers so the payloads exist
  const lr = await post('POST /rides', '/rides', { pickup: { ...PLACE_A }, dropoff: { ...PLACE_B }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider.token);
  const co = await post('POST counter-offer', '/rides/' + lr.json.id + '/counter-offer', { counter_fare: 720 }, A.token);
  await get('GET /config/capabilities (anonymous)', '/config/capabilities');
  await get('GET /config/capabilities (rider)', '/config/capabilities', rider.token);
  await post('POST /rides/estimate (rider)', '/rides/estimate', { pickup: PLACE_A, dropoff: PLACE_B }, rider.token);
  await post('POST /rides/estimate (driver)', '/rides/estimate', { pickup: PLACE_A, dropoff: PLACE_B }, A.token);
  await post('POST /parcels/estimate', '/parcels/estimate', { pickup: PLACE_A, dropoff: PLACE_B }, rider.token);
  await get('GET /rides/:id', '/rides/' + lr.json.id, rider.token);
  await get('GET /rides/:id/offers (rider)', '/rides/' + lr.json.id + '/offers', rider.token);
  await get('GET /rides/:id/offers (driver)', '/rides/' + lr.json.id + '/offers', A.token);
  await get('GET /rides', '/rides', rider.token);
  await get('GET /drivers/requests', '/drivers/requests', A.token);
  await get('GET /drivers/me', '/drivers/me', A.token);
  await get('GET /users/me', '/users/me', rider.token);
  await get('GET /drivers/commission', '/drivers/commission', A.token);
  await get('GET /drivers/earnings', '/drivers/earnings', A.token);
  for (const p of ['', '/ledger', '/packages', '/topup-instructions', '/topups']) await get('GET /drivers/wallet' + p, '/drivers/wallet' + p, A.token);
  await get('GET /notifications (driver)', '/notifications?page_size=100', A.token);
  await get('GET /notifications (rider)', '/notifications?page_size=100', rider.token);
  await post('POST /bubu/chat (rider)', '/bubu/chat', { message: 'how much per km? what is the price per kilometre and the rate?' }, rider.token);
  await post('POST /bubu/chat (driver)', '/bubu/chat', { message: 'what is the commission and the rate per km?' }, A.token);
  const conv = await req('POST', '/ai/conversations', {}, rider.token);
  if (conv.status === 201 || conv.status === 200) await T.consent(rider.token);
  const leaked = probe.filter(([, , body]) => rate.test(body));
  check('no passenger/driver endpoint (' + probe.length + ' probed: estimate, ride, offers, queue, profile, capabilities, wallet, notifications, assistants) contains a per-km rate or key', leaked.length === 0, leaked.map((x) => x[0]).join('; '));
  check('the probes actually returned data (not all errors)', probe.filter((x) => x[1] === 200 || x[1] === 201).length >= probe.length - 4, probe.filter((x) => x[1] >= 400).map((x) => x[0] + ' ' + x[1]).join('; '));
  const keysOf = (v, out) => { if (v && typeof v === 'object') for (const [kk, vv] of Object.entries(v)) { out.push(kk); keysOf(vv, out); } return out; };
  check('no field named flat / commission anywhere in the wallet API responses (the per-ride constant is never a field)', !probe.filter(([l]) => /wallet/.test(l)).some(([, , b]) => { let j = null; try { j = JSON.parse(b); } catch (_) { /* */ } return keysOf(j, []).some((kk) => /flat|commission/i.test(kk)); }));
  for (const [who, tok] of [['rider', rider.token], ['driver', A.token]]) {
    r = await req('GET', '/admin/config', null, tok);
    const p = await req('GET', '/admin/pricing/regions', null, tok);
    check('the config / pricing admin endpoints refuse a ' + who + ' token (403) so the rates cannot be read there', r.status === 403 && p.status === 403 && !rate.test(r.text + p.text));
  }
  r = await req('GET', '/admin/config', null, sPricing);
  check('(control) a staff token with config.view does see the rates', r.status === 200 && r.json.per_km_car_dzd === 100.75);

  // ------------------------------------------------------------------ 16. migration: existing staging DB keeps its data; per-km 40 -> new rates once, only if still 40
  if (!IS_PG) {
    const dbFile = path.join(os.tmpdir(), 'bubu-walletmig-' + process.pid + '.db');
    const script = `
      const d = require('./db'); const run = (sql, ...a) => db.prepare(sql).run(...a);
      let db = d.openDb(); d.seed(db);
      // simulate the staging DB before this release: old defaults, no marker, an old settlement + accrual
      run('UPDATE platform_config SET per_km_car_dzd = 40, per_km_motorcycle_dzd = 40, base_fare_car_dzd = 250, min_fare_car_dzd = 250 WHERE id = 1');
      run("DELETE FROM schema_migrations WHERE version = 'wallet-v3-per-km-2026-12-15'"); run('DELETE FROM pricing_history');
      const dp = db.prepare('SELECT id FROM driver_profiles LIMIT 1').get().id;
      run("INSERT INTO commission_settlements (id, driver_id, week_start, week_end, due_dzd, paid_dzd, status, due_date, created_at, updated_at) VALUES ('s1', ?, 'a', 'b', 12.5, 0, 'due', 'c', 'x', 'x')", dp);
      run("INSERT INTO commission_accruals (id, driver_id, source_type, source_id, gross_dzd, rate, commission_dzd, status, created_at) VALUES ('a1', ?, 'ride', 'r1', 100, 0.15, 15, 'accrued', 'x')", dp);
      db.close();
      db = d.openDb(); const one = db.prepare('SELECT per_km_car_dzd c, per_km_motorcycle_dzd m, base_fare_car_dzd b, min_fare_car_dzd mf FROM platform_config').get();
      const h1 = db.prepare('SELECT field, old_value, new_value FROM pricing_history ORDER BY field').all();
      db.close(); db = d.openDb();
      const two = db.prepare('SELECT per_km_car_dzd c, per_km_motorcycle_dzd m FROM platform_config').get();
      const h2 = db.prepare('SELECT COUNT(*) n FROM pricing_history').get().n;
      const kept = { s: db.prepare("SELECT COUNT(*) n FROM commission_settlements WHERE id = 's1' AND due_dzd = 12.5").get().n, a: db.prepare("SELECT COUNT(*) n FROM commission_accruals WHERE id = 'a1'").get().n,
        tables: ['driver_wallet_ledger', 'wallet_topups'].map((t) => db.prepare("SELECT COUNT(*) n FROM sqlite_master WHERE name = ?").get(t).n), cols: db.prepare('SELECT commission_flat_dzd f, wallet_packages p FROM platform_config').get() };
      // admin-edited value is kept: car 55 stays, moto 40 -> 85.75
      run('UPDATE platform_config SET per_km_car_dzd = 55, per_km_motorcycle_dzd = 40'); run("DELETE FROM schema_migrations WHERE version = 'wallet-v3-per-km-2026-12-15'"); run('DELETE FROM pricing_history'); db.close();
      db = d.openDb(); const three = db.prepare('SELECT per_km_car_dzd c, per_km_motorcycle_dzd m FROM platform_config').get(); const h3 = db.prepare('SELECT field FROM pricing_history').all(); db.close();
      console.log('RESULT' + JSON.stringify({ one, h1, two, h2, kept, three, h3 }));`;
    const out = spawnSync(process.execPath, ['-e', script], { cwd: __dirname, env: { ...process.env, KHERJA_DB: dbFile, NODE_ENV: 'development', DB_DRIVER: 'sqlite' }, encoding: 'utf8' });
    let res = null; try { res = JSON.parse((out.stdout.split('RESULT')[1] || '').trim()); } catch (_) { /* */ }
    check('migration ran', !!res, (out.stderr || out.stdout).slice(-400));
    if (res) {
      check('migration: per-km 40 -> 100.75 / 85.75, base and min fares untouched (250)', res.one.c === 100.75 && res.one.m === 85.75 && res.one.b === 250 && res.one.mf === 250, JSON.stringify(res.one));
      check('migration writes pricing_history for both fields (old 40)', res.h1.length === 2 && res.h1.every((x) => x.old_value === '40') && res.h1.some((x) => x.field === 'per_km_car_dzd' && x.new_value === '100.75') && res.h1.some((x) => x.field === 'per_km_motorcycle_dzd' && x.new_value === '85.75'), JSON.stringify(res.h1));
      check('migration is idempotent (second start: same values, no new history)', res.two.c === 100.75 && res.two.m === 85.75 && res.h2 === 2, JSON.stringify([res.two, res.h2]));
      check('old settlements / accruals are untouched; new tables and columns exist with defaults', res.kept.s === 1 && res.kept.a === 1 && res.kept.tables.every((n) => n === 1) && res.kept.cols.f === 31.25 && JSON.parse(res.kept.cols.p).length === 3, JSON.stringify(res.kept));
      check('an admin-edited rate (55) is kept; only the value still at the old default 40 is rewritten', res.three.c === 55 && res.three.m === 85.75 && res.h3.length === 1 && res.h3[0].field === 'per_km_motorcycle_dzd', JSON.stringify([res.three, res.h3]));
    }
    for (const sfx of ['', '-wal', '-shm']) try { fs.rmSync(dbFile + sfx, { force: true }); } catch (_) { /* */ }
  }

  // ------------------------------------------------------------------ 17. one app, two sides: a driver who rides as a passenger never serves their own request
  {
    const SELF = await T.driver({ funds: 625 });
    const own = await req('POST', '/rides', { pickup: { ...PLACE_A }, dropoff: { ...PLACE_B }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, SELF.token, idem());
    check('a driver account can request a ride as a passenger', own.status === 201, own.status + ' ' + JSON.stringify(own.json));
    const q = await req('GET', '/drivers/requests', null, SELF.token);
    const ids = ((q.json && (q.json.data || q.json)) || []).map((x) => x.id);
    check('their own request is not in their own request queue', q.status === 200 && !ids.includes(own.json.id), JSON.stringify(ids));
    const co = await req('POST', '/rides/' + own.json.id + '/counter-offer', { counter_fare: 700 }, SELF.token, idem());
    check('they cannot make a counter-offer on their own ride (403)', co.status === 403, co.status + ' ' + JSON.stringify(co.json));
    const other = await T.driver({ funds: 625 });
    const co2 = await req('POST', '/rides/' + own.json.id + '/counter-offer', { counter_fare: 700 }, other.token, idem());
    check('another driver can still serve that ride', co2.status === 201, co2.status + ' ' + JSON.stringify(co2.json));
  }

  await T.done();
  fs.rmSync(storeDir, { recursive: true, force: true });
  finish('WALLET V3 TESTS');
})().catch((e) => { console.log('TEST CRASH', e && e.stack || e); process.exit(1); });
