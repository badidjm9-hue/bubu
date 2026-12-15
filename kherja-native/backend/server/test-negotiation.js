// Multi-driver competitive negotiation tests (Node, zero deps). Server: DEMO_OTP=true KHERJA_DB=<file> node server.js; same KHERJA_DB here.
//   KHERJA_DB=/tmp/neg.db node test-negotiation.js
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
  if (!r.json || !r.json.access_token) throw new Error('login failed ' + ph);
  return r.json;
}
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
(async () => {
  const admin = (await login('+213555000000')).access_token;
  async function makeDriver(type) {
    const a = await login(phone());
    const reg = await req('POST', '/drivers/register', { vehicle: { type: type || 'car', make: 'Toyota', model: 'Corolla', plate_number: 'N-' + Math.floor(Math.random() * 99999) }, city: 'Algiers', wilaya: 'Alger' }, a.access_token);
    const ids = [];
    for (const d of DOCS) ids.push((await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, a.access_token)).json.id);
    for (const id of ids) await req('POST', '/admin/drivers/' + reg.json.id + '/documents/' + id + '/review', { status: 'approved' }, admin);
    await req('POST', '/admin/drivers/' + reg.json.id + '/approve', {}, admin);
    const tk = (await login(a.user.phone)).access_token;
    await req('POST', '/admin/wallet/drivers/' + reg.json.id + '/adjustments', { kind: 'adjustment', amount_dzd: 3125, reason: 'test credit', idempotency_key: 'fund-' + reg.json.id }, admin); // wallet V3: balance needed to go online
    await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, tk);
    return { token: tk, pid: reg.json.id, name: a.user.full_name };
  }
  const D = []; for (let i = 0; i < 5; i++) D.push(await makeDriver());
  const rider = (await login(phone())).access_token;
  const stranger = (await login(phone())).access_token;
  const newRide = async (fare) => (await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: fare || 700 }, rider)).json;

  // 1 — five drivers answer simultaneously
  const ride = await newRide(700);
  const opened = await Promise.all(D.map((d, i) => req('POST', '/rides/' + ride.id + '/driver-offers', i === 0 ? {} : { fare_dzd: 600 + i * 50 }, d.token)));
  check('5 drivers open offers concurrently (all 201)', opened.every((o) => o.status === 201), opened.map((o) => o.status).join(','));
  let list = await req('GET', '/rides/' + ride.id + '/driver-offers', null, rider);
  check('rider sees 5 independent threads with isolated histories', list.status === 200 && list.json.data.length === 5 && list.json.data.every((o) => o.events.length === 1 && o.driver && o.driver.vehicle), list.json.data && list.json.data.length);
  const byDriver = (id) => list.json.data.find((o) => o.driver_id === id);
  const first = byDriver(D[0].pid);
  check('driver 1 answered "as is": thread driver_accepted at the passenger fare, ride NOT confirmed', first.status === 'driver_accepted' && first.current_fare_dzd === 700);
  const rideNow = await req('GET', '/rides/' + ride.id, null, rider);
  check('INVARIANT: no driver action confirms the ride (still open)', ['searching', 'offered', 'counter_offered'].includes(rideNow.json.status), rideNow.json.status);
  const own = await req('GET', '/rides/' + ride.id + '/driver-offers', null, D[1].token);
  check('a driver sees only HIS thread', own.status === 200 && own.json.data.length === 1 && own.json.data[0].driver_id === D[1].pid);
  const snoop = await req('GET', '/rides/' + ride.id + '/driver-offers', null, stranger);
  check('a stranger (no driver profile) cannot read the offers', snoop.status === 403);

  // 2 — passenger counters driver B only; turn-taking; versions
  const B = byDriver(D[1].pid), A = byDriver(D[0].pid), C = byDriver(D[2].pid);
  const cB = await req('POST', '/driver-offers/' + B.id + '/counter', { fare_dzd: 620, expected_version: B.version }, rider);
  check('passenger counters driver B', cB.status === 200 && cB.json.current_fare_dzd === 620 && cB.json.last_actor === 'passenger' && cB.json.status === 'countered');
  list = await req('GET', '/rides/' + ride.id + '/driver-offers', null, rider);
  const A2 = byDriver(D[0].pid), C2 = byDriver(D[2].pid);
  check('countering B does NOT change A or C (fare, status, version, events)', A2.version === A.version && A2.current_fare_dzd === A.current_fare_dzd && A2.status === A.status && C2.version === C.version && C2.current_fare_dzd === C.current_fare_dzd && C2.events.length === C.events.length);
  const again = await req('POST', '/driver-offers/' + B.id + '/counter', { fare_dzd: 610 }, rider);
  check('passenger cannot counter twice in a row (409, waiting for driver)', again.status === 409);
  const stale = await req('POST', '/driver-offers/' + B.id + '/counter', { fare_dzd: 640, expected_version: B.version }, D[1].token);
  check('stale expected_version is refused (409)', stale.status === 409);
  const bCounter = await req('POST', '/driver-offers/' + B.id + '/counter', { fare_dzd: 650, expected_version: cB.json.version }, D[1].token);
  check('driver B counters back (his turn)', bCounter.status === 200 && bCounter.json.last_actor === 'driver' && bCounter.json.events.length === 3);
  const tooLow = await req('POST', '/driver-offers/' + C.id + '/counter', { fare_dzd: 5 }, rider);
  check('server bounds every counter (below 50% of estimate → 400)', tooLow.status === 400);
  const foreign = await req('POST', '/driver-offers/' + B.id + '/counter', { fare_dzd: 600 }, D[3].token);
  check('a third driver cannot act on B\'s thread (403)', foreign.status === 403);
  const strangerAcc = await req('POST', '/driver-offers/' + B.id + '/accept', {}, stranger);
  check('a stranger cannot accept (403)', strangerAcc.status === 403);

  // 3 — driver accepting the passenger's counter does NOT confirm
  const cD = await req('POST', '/driver-offers/' + C.id + '/counter', { fare_dzd: 640 }, rider);
  check('passenger counters driver C', cD.status === 200);
  const dAcc = await req('POST', '/driver-offers/' + C.id + '/accept', {}, D[2].token);
  check('driver C accepts the passenger counter → driver_accepted only', dAcc.status === 200 && dAcc.json.status === 'driver_accepted');
  const r2 = await req('GET', '/rides/' + ride.id, null, rider);
  check('INVARIANT: ride still not confirmed after the driver agreed', ['searching', 'offered', 'counter_offered'].includes(r2.json.status));
  const rejD = await req('POST', '/driver-offers/' + (byDriver(D[3].pid).id) + '/reject', {}, rider);
  list = await req('GET', '/rides/' + ride.id + '/driver-offers', null, rider);
  check('rejecting driver D closes only D', rejD.status === 200 && byDriver(D[3].pid).status === 'rejected' && byDriver(D[4].pid).status === 'pending' && byDriver(D[0].pid).status === 'driver_accepted');

  // 4 — passenger cannot confirm while waiting on the driver; then the atomic race
  const waiting = await req('POST', '/driver-offers/' + (byDriver(D[1].pid).id) + '/counter', { fare_dzd: 630 }, rider);
  const accWhileWaiting = await req('POST', '/driver-offers/' + (byDriver(D[1].pid).id) + '/accept', {}, rider);
  check('passenger cannot accept a thread where HE acted last (409)', accWhileWaiting.status === 409, 'counter=' + waiting.status);
  const offA = byDriver(D[0].pid), offC = byDriver(D[2].pid);
  const [x, y] = await Promise.all([req('POST', '/driver-offers/' + offA.id + '/accept', {}, rider), req('POST', '/driver-offers/' + offC.id + '/accept', {}, rider)]);
  const codes = [x.status, y.status].sort();
  check('RACE: two parallel accepts → exactly one 200 and one 409', codes[0] === 200 && codes[1] === 409, codes.join(','));
  list = await req('GET', '/rides/' + ride.id + '/driver-offers', null, rider);
  const winners = list.json.data.filter((o) => o.status === 'accepted');
  const closed = list.json.data.filter((o) => o.status === 'closed_other_selected');
  check('exactly one accepted thread; every other open thread closed_other_selected', winners.length === 1 && closed.length >= 2, 'accepted=' + winners.length + ' closed=' + closed.length);
  const rFinal = await req('GET', '/rides/' + ride.id, null, rider);
  check('ride confirmed with the winner and his agreed fare', rFinal.json.status === 'accepted' && rFinal.json.driver_id === winners[0].driver_id && rFinal.json.fare_dzd === winners[0].current_fare_dzd, rFinal.json.status + ' ' + rFinal.json.fare_dzd);
  const raw = (/^(postgres|pg)$/i.test(process.env.DB_DRIVER || '') ? require('./pg-testutil').openTestDb(DB_PATH) : new DatabaseSync(DB_PATH)); raw.exec('PRAGMA busy_timeout = 5000');
  check('exactly one trip created', raw.prepare('SELECT COUNT(*) c FROM trips WHERE ride_id = ?').get(ride.id).c === 1);
  const lateOffer = await req('POST', '/rides/' + ride.id + '/driver-offers', { fare_dzd: 600 }, D[4].token);
  check('a late offer on a confirmed ride is refused (409)', lateOffer.status === 409);
  const loser = D.find((d) => d.pid !== winners[0].driver_id && list.json.data.find((o) => o.driver_id === d.pid && o.status === 'closed_other_selected'));
  const loserNotifs = await req('GET', '/notifications', null, loser.token);
  check('losing drivers are told the passenger chose another driver', (loserNotifs.json.data || []).some((n) => n.type === 'offer_closed_other_selected'));

  // 5 — expiry
  const ride2 = await newRide(700);
  const o1 = (await req('POST', '/rides/' + ride2.id + '/driver-offers', { fare_dzd: 650 }, D[0].token)).json;
  raw.prepare("UPDATE driver_offers SET expires_at = ? WHERE id = ?").run(new Date(Date.now() - 1000).toISOString(), o1.id);
  const accExpired = await req('POST', '/driver-offers/' + o1.id + '/accept', {}, rider);
  check('late accept on an expired offer is refused (410/409)', [409, 410].includes(accExpired.status), 'HTTP ' + accExpired.status);
  const l2 = await req('GET', '/rides/' + ride2.id + '/driver-offers', null, rider);
  check('stale offer is marked expired with an event', l2.json.data[0].status === 'expired' && l2.json.data[0].events.some((e) => e.event_type === 'expired'));
  const reopen = await req('POST', '/rides/' + ride2.id + '/driver-offers', { fare_dzd: 660 }, D[0].token);
  check('driver can re-open his thread after expiry (new version)', reopen.status === 201 && reopen.json.status === 'pending' && reopen.json.version > 1);

  // 6 — cancellation closes every thread
  await req('POST', '/rides/' + ride2.id + '/driver-offers', { fare_dzd: 640 }, D[1].token);
  const cancel = await req('POST', '/rides/' + ride2.id + '/cancel', { reason: 'other' }, rider);
  const l3 = await req('GET', '/rides/' + ride2.id + '/driver-offers', null, rider);
  check('cancelling the request closes all open threads', cancel.status === 200 && l3.json.data.every((o) => o.status === 'closed_ride_cancelled'), l3.json.data.map((o) => o.status).join(','));

  // 7 — ineligible drivers
  const ride3 = await newRide(700);
  await req('POST', '/drivers/offline', {}, D[4].token);
  const offlineTry = await req('POST', '/rides/' + ride3.id + '/driver-offers', { fare_dzd: 650 }, D[4].token);
  check('an offline driver cannot open an offer', offlineTry.status >= 400 && offlineTry.status < 500, 'HTTP ' + offlineTry.status);
  const riderAsDriver = await req('POST', '/rides/' + ride3.id + '/driver-offers', { fare_dzd: 650 }, rider);
  check('a rider (no driver profile) cannot open an offer', riderAsDriver.status >= 400 && riderAsDriver.status < 500);

  // 8 — wallet V3: an empty wallet stops negotiating (same 403 COMMISSION_OVERDUE shape). The old weekly settlement no longer blocks rides.
  await req('POST', '/admin/wallet/drivers/' + D[2].pid + '/adjustments', { kind: 'adjustment', amount_dzd: -3125, reason: 'test drain', idempotency_key: 'drain-' + D[2].pid }, admin);
  const blocked = await req('POST', '/rides/' + ride3.id + '/driver-offers', { fare_dzd: 650 }, D[2].token);
  check('a driver whose wallet is below the flat commission cannot open an offer (403 COMMISSION_OVERDUE)', blocked.status === 403 && blocked.json.code === 'COMMISSION_OVERDUE', 'HTTP ' + blocked.status);
  raw.prepare("INSERT INTO commission_accruals (id, driver_id, source_type, source_id, gross_dzd, rate, commission_dzd, status, created_at) VALUES (?,?,?,?,?,?,?,?,?)")
    .run('neg-acc-1', D[3].pid, 'ride', 'neg-old-ride', 1000, 0.15, 150, 'accrued', new Date(Date.now() - 21 * 86400000).toISOString());
  await req('POST', '/admin/commissions/run-settlement', {}, admin);
  const weekly = await req('POST', '/rides/' + ride3.id + '/driver-offers', { fare_dzd: 650 }, D[3].token);
  check('an OVERDUE legacy weekly settlement no longer blocks a funded driver from negotiating', weekly.status !== 403, 'HTTP ' + weekly.status);

  // 9 — admin sees the threads
  const adm = await req('GET', '/admin/rides/' + ride.id, null, admin);
  check('admin ride detail includes every driver thread with events', adm.status === 200 && adm.json.driver_offers && adm.json.driver_offers.length === 5 && adm.json.driver_offers.every((o) => o.events.length >= 1));

  raw.close();
  console.log('\nNEGOTIATION TESTS: ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS'));
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
