// Backend v3 app-request tests: pin_length, cash earnings split, active job/request, goods estimate, ETA on offers, client_event_id replay, offline queue guards.
//   KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v3.db node test-requests-v3.js
'use strict';
const { makeChecker, req, phone, login, adminLogin, makeDriver, rawDb } = require('./test-v2-util');
const { check, done } = makeChecker('APP REQUESTS V3 TESTS');
const PICK = { address_text: 'Hay Hydra', latitude: 36.77, longitude: 3.06 }, DROP = { address_text: 'Grande Poste', latitude: 36.79, longitude: 3.07 };
const rideBody = (x) => ({ pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', ...(x || {}) });
(async () => {
  const admin = await adminLogin();
  const pass = await login(phone());
  const drv = await makeDriver(admin);

  // ---- 1. pin_length
  const par = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'Amina', recipient_phone: '+213555111222', size: 'small' }, pass.token);
  const gd = await req('POST', '/goods-deliveries', { pickup_address: 'Hydra', dropoff_address: 'Poste', pickup: PICK, dropoff: DROP, category: 'parcel' }, pass.token);
  const rests = await req('GET', '/restaurants', null, pass.token);
  const rid = rests.json.data[0].id;
  const menu = await req('GET', '/restaurants/' + rid + '/menu', null, pass.token);
  const fo = await req('POST', '/food-orders', { restaurant_id: rid, items: [{ menu_item_id: (menu.json.data || menu.json.items || menu.json)[0].id, quantity: 1 }], delivery_address: 'Grande Poste', payment_method: 'cash' }, pass.token);
  check('create responses carry pin_length 6 (parcel, goods, food)', par.json.pin_length === 6 && gd.json.pin_length === 6 && fo.json.pin_length === 6, [par.status, gd.status, fo.status].join());
  const dPar = await req('POST', '/drivers/requests/' + par.json.id + '/accept', {}, drv.token);
  const seenPar = await req('GET', '/parcels/' + par.json.id, null, drv.token);
  check('driver reading the parcel gets pin_length 6 and NO pin', seenPar.status === 200 && seenPar.json.pin_length === 6 && !('delivery_pin' in seenPar.json) && !/"delivery_pin"/.test(JSON.stringify(seenPar.json)), seenPar.status);
  const dGd = await req('POST', '/drivers/requests/' + gd.json.id + '/accept', {}, drv.token);
  const seenGd = await req('GET', '/goods-deliveries/' + gd.json.id, null, drv.token);
  check('driver reading goods gets pin_length 6', seenGd.status === 200 && seenGd.json.pin_length === 6 && !('delivery_pin' in seenGd.json));
  const db0 = rawDb(); db0.prepare('UPDATE parcels SET pin_length = 4 WHERE id = ?').run(par.json.id); db0.close();
  check('legacy 4-digit rows report pin_length 4', (await req('GET', '/parcels/' + par.json.id, null, drv.token)).json.pin_length === 4);

  // ---- 2. active job (driver) + active request (passenger)
  let aj = await req('GET', '/drivers/jobs/active', null, drv.token);
  check('driver active job: parcel/goods currently held', aj.status === 200 && aj.json.job && ['parcel', 'goods'].includes(aj.json.job.kind) && aj.json.others.length === 1, JSON.stringify(aj.json).slice(0, 160));
  let ar = await req('GET', '/requests/active', null, pass.token);
  check('passenger active request exists (newest of parcel/goods/food)', ar.status === 200 && ar.json.request && ['parcel', 'goods', 'food'].includes(ar.json.request.kind) && ar.json.others.length === 2, JSON.stringify(ar.json).slice(0, 160));
  check('active endpoints need auth and are per-user', (await req('GET', '/drivers/jobs/active')).status === 401 && (await req('GET', '/requests/active')).status === 401
    && (await req('GET', '/drivers/jobs/active', null, pass.token)).status === 404 && (await req('GET', '/requests/active', null, (await login(phone())).token)).json.request === null);
  for (const [t, id, pin] of [['parcels', par.json.id, null], ['goods-deliveries', gd.json.id, gd.json.delivery_pin]]) {
    if (t === 'parcels') { const dbx = rawDb(); dbx.prepare('UPDATE parcels SET pin_length = 6 WHERE id = ?').run(id); dbx.close(); await req('POST', '/parcels/' + id + '/events', { stage: 'picked_up' }, drv.token); }
    else await req('POST', '/' + t + '/' + id + '/status', { status: 'picked_up' }, drv.token);
  }
  await req('POST', '/goods-deliveries/' + gd.json.id + '/status', { status: 'in_transit' }, drv.token);
  const cgd = await req('POST', '/goods-deliveries/' + gd.json.id + '/confirm-delivery', { pin: gd.json.delivery_pin }, drv.token);
  check('goods delivered by PIN', cgd.status === 200, cgd.status);
  aj = await req('GET', '/drivers/jobs/active', null, drv.token);
  check('active job moves on after delivery (goods gone, parcel remains)', aj.json.job && aj.json.job.kind === 'parcel' && aj.json.others.length === 0, JSON.stringify(aj.json).slice(0, 120));

  // ---- 3. goods estimate
  let ge = await req('POST', '/goods-deliveries/estimate', { pickup_address: 'Hydra', dropoff_address: 'Poste', pickup: PICK, dropoff: DROP, category: 'food' }, pass.token);
  check('goods estimate with coordinates: fare, distance, eta, no creation', ge.status === 200 && ge.json.fare_dzd > 0 && ge.json.distance_km > 0 && ge.json.distance_unknown === false && ge.json.eta_minutes > 0 && ge.json.currency === 'DZD', JSON.stringify(ge.json));
  ge = await req('POST', '/goods-deliveries/estimate', { pickup_address: 'Hydra', dropoff_address: 'Poste', category: 'documents' }, pass.token);
  check('goods estimate without coordinates is honest: distance_unknown true, eta null', ge.status === 200 && ge.json.distance_unknown === true && ge.json.distance_km === null && ge.json.eta_minutes === null);
  check('goods estimate validation 400 / auth 401', (await req('POST', '/goods-deliveries/estimate', { pickup_address: 'a', dropoff_address: 'b', category: 'weapons' }, pass.token)).status === 400 && (await req('POST', '/goods-deliveries/estimate', {})).status === 401);
  const eq = await req('POST', '/goods-deliveries/estimate', { pickup_address: 'Hydra', dropoff_address: 'Poste', pickup: PICK, dropoff: DROP, category: 'food' }, pass.token);
  const real = await req('POST', '/goods-deliveries', { pickup_address: 'Hydra', dropoff_address: 'Poste', pickup: PICK, dropoff: DROP, category: 'food' }, pass.token);
  check('estimate equals the price of the real request', real.status === 201 && real.json.fare_dzd === eq.json.fare_dzd, eq.json.fare_dzd + ' vs ' + real.json.fare_dzd);

  // ---- 4. ETA on offers
  const pass2 = await login(phone());
  const ride = await req('POST', '/rides', rideBody({ proposed_fare: 700 }), pass2.token);
  const off = await req('POST', '/rides/' + ride.json.id + '/driver-offers', {}, drv.token);
  const lst = await req('GET', '/rides/' + ride.json.id + '/driver-offers', null, pass2.token);
  const o = lst.json.data[0];
  check('offer carries distance_to_pickup_km + eta_minutes (+ eta_min alias) computed from the driver position', off.status === 201 && o.distance_to_pickup_km > 1 && o.distance_to_pickup_km < 4 && o.eta_minutes >= 3 && o.eta_minutes === o.eta_min, JSON.stringify([o.distance_to_pickup_km, o.eta_minutes]));
  const noCoord = await req('POST', '/rides', { pickup: { address_text: 'Somewhere' }, dropoff: { address_text: 'Else' }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, pass2.token);
  await req('POST', '/rides/' + noCoord.json.id + '/driver-offers', {}, drv.token);
  const lst2 = await req('GET', '/rides/' + noCoord.json.id + '/driver-offers', null, pass2.token);
  check('no pickup coordinates -> eta null (never invented)', lst2.json.data[0].eta_minutes === null && lst2.json.data[0].distance_to_pickup_km === null);
  const q = await req('GET', '/drivers/requests?page_size=100', null, drv.token);
  check('driver queue items carry eta_minutes', q.json.data.filter((x) => x.kind === 'ride').every((x) => 'eta_minutes' in x));

  // ---- 5. cash earnings (ledger vs cash split)
  const pass3 = await login(phone());
  const dr3 = await makeDriver(admin);
  const ride3 = await req('POST', '/rides', rideBody({ proposed_fare: 800 }), pass3.token);
  const acc = await req('POST', '/drivers/requests/' + ride3.json.id + '/accept', {}, dr3.token);
  for (const st of ['driver_en_route', 'arrived', 'in_progress', 'completed']) await req('POST', '/trips/' + acc.json.id + '/status', { status: st }, dr3.token);
  let e = await req('GET', '/drivers/earnings?period=all', null, dr3.token);
  check('cash ride shows in earnings: cash_gross 800, no percentage commission (wallet V3: the flat fee is taken from the prepaid wallet, not from earnings), net 800; ledger still 0', e.status === 200 && e.json.cash_gross_dzd === 800 && e.json.cash_commission_dzd === 0 && e.json.cash_net_dzd === 800 && e.json.cash_jobs_count === 1 && e.json.ledger_gross_dzd === 0 && e.json.gross_dzd === 0, JSON.stringify(e.json).slice(0, 300));
  check('total_* = ledger + cash', e.json.total_gross_dzd === 800 && e.json.total_commission_dzd === 0 && e.json.total_net_dzd === 800);
  const dbp = rawDb(); const pay = dbp.prepare("SELECT id FROM payments WHERE reference_type = 'ride' AND reference_id = ?").get(ride3.json.id); dbp.close();
  const cf = await req('POST', '/payments/' + pay.id + '/confirm-cash', {}, pass3.token);
  e = await req('GET', '/drivers/earnings?period=all', null, dr3.token);
  check('after the cash payment is confirmed the job moves from the cash bucket to the ledger (no double counting)', cf.status === 200 && e.json.cash_jobs_count === 0 && e.json.cash_gross_dzd === 0 && e.json.ledger_net_dzd > 0 && e.json.total_gross_dzd === e.json.gross_dzd, JSON.stringify(e.json).slice(0, 300));
  const fresh = await makeDriver(admin);
  e = await req('GET', '/drivers/earnings', null, fresh.token);
  check('a driver with no jobs sees zeros in the split (own data only)', e.json.cash_jobs_count === 0 && e.json.total_gross_dzd === 0 && e.json.trips_count === 0);

  // ---- 6. client_event_id: replay-safe offline creation
  const ev = 'evt-' + Date.now() + '-aaaa';
  const r1 = await req('POST', '/rides', rideBody({ client_event_id: ev }), pass.token);
  const r2 = await req('POST', '/rides', rideBody({ client_event_id: ev }), pass.token);
  const r3 = await req('POST', '/rides', rideBody({ client_event_id: ev }), pass2.token);
  check('same client_event_id -> same ride (201 then 200), no duplicate; another user gets its own', r1.status === 201 && r2.status === 200 && r1.json.id === r2.json.id && r3.status === 201 && r3.json.id !== r1.json.id, [r1.status, r2.status, r3.status].join());
  check('malformed client_event_id -> 400', (await req('POST', '/rides', rideBody({ client_event_id: 'x' }), pass.token)).status === 400);
  const p1 = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'A', recipient_phone: '+213555111222', size: 'small', client_event_id: ev }, pass.token);
  const p2 = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'A', recipient_phone: '+213555111222', size: 'small', client_event_id: ev }, pass.token);
  check('parcel replay -> same parcel, PIN only on the first answer (re-show via GET /parcels/:id/pin)', p1.status === 201 && !!p1.json.delivery_pin && p2.status === 200 && p2.json.id === p1.json.id && !p2.json.delivery_pin && (await req('GET', '/parcels/' + p1.json.id + '/pin', null, pass.token)).status === 200);
  const g1 = await req('POST', '/goods-deliveries', { pickup_address: 'a', dropoff_address: 'b', category: 'parcel', client_event_id: ev }, pass.token);
  const g2 = await req('POST', '/goods-deliveries', { pickup_address: 'a', dropoff_address: 'b', category: 'parcel', client_event_id: ev }, pass.token);
  check('goods replay -> same delivery', g1.status === 201 && g2.status === 200 && g1.json.id === g2.json.id);
  const dbc = rawDb(); const nRides = dbc.prepare('SELECT COUNT(*) AS c FROM rides WHERE client_event_id = ?').get(ev).c; dbc.close();
  check('exactly 2 ride rows for that event id (one per user)', nRides === 2, nRides);

  // ---- 7. sync queue guards
  const ev2 = 'q-' + Date.now();
  const sq = await req('POST', '/sync/queue', { operations: [
    { client_mutation_id: ev2 + '-1', method: 'POST', path: '/rides', body: rideBody({ client_event_id: ev2 + '-evt-1' }) },
    { client_mutation_id: ev2 + '-2', method: 'POST', path: '/sync/queue', body: { operations: [] } },
    { client_mutation_id: ev2 + '-3', method: 'DELETE', path: '/users/me', body: { otp: '1234' } },
    { client_mutation_id: ev2 + '-4', method: 'POST', path: '/auth/logout', body: {} },
    { client_mutation_id: ev2 + '-5', method: 'GET', path: '/admin/stats' },
  ] }, pass.token);
  const rs = sq.json.results;
  check('queue replays a ride; nested queue / account deletion / auth / admin paths are refused (400)', rs[0].status === 'confirmed' && [1, 2, 3, 4].every((i) => rs[i].status === 'failed' && rs[i].http_status === 400), JSON.stringify(rs.map((x) => x.http_status)));
  const sq2 = await req('POST', '/sync/queue', { operations: [{ client_mutation_id: ev2 + '-1', method: 'POST', path: '/rides', body: rideBody({ client_event_id: ev2 + '-evt-1' }) }] }, pass.token);
  check('replaying the same mutation id returns the stored result, no new ride', sq2.json.results[0].status === 'confirmed' && sq2.json.results[0].resource_id === rs[0].resource_id);
  // ---- 8. offline delivery confirmation: crash recovery of a stuck reservation
  const { deviceKey } = require('./test-v2-util');
  const dk = deviceKey(); const devId = 'dev-' + Date.now();
  const kreg = await req('POST', '/devices/keys', { device_id: devId, public_key_spki_b64: dk.spki }, dr3.token);
  const op = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'Amina', recipient_phone: '+213555111222', size: 'small' }, pass3.token);
  await req('POST', '/parcels/' + op.json.id + '/assign', { driver_id: dr3.pid }, admin);
  const mkEvt = () => { const e = { event_id: require('node:crypto').randomUUID(), order_type: 'parcel', order_id: op.json.id, pin: op.json.delivery_pin, confirmed_at_device: new Date().toISOString(), device_id: devId }; e.signature = dk.sign([e.event_id, e.order_type, e.order_id, e.pin, e.confirmed_at_device].join('|')); return e; };
  const ev1 = mkEvt();
  const dbs = rawDb();
  dbs.prepare("INSERT INTO offline_delivery_confirmations (user_id, event_id, device_id, order_type, order_id, confirmed_at_device, result, received_at) VALUES (?,?,?,?,?,?, 'processing', ?)").run(kreg.json.user_id || (await req('GET', '/users/me', null, dr3.token)).json.id, ev1.event_id, devId, 'parcel', op.json.id, ev1.confirmed_at_device, new Date().toISOString());
  let sy = await req('POST', '/sync/delivery-confirmations', { events: [ev1] }, dr3.token);
  check('a FRESH in-flight reservation is still a duplicate (no double processing)', sy.json.results[0].result === 'duplicate', JSON.stringify(sy.json));
  dbs.prepare("UPDATE offline_delivery_confirmations SET received_at = ? WHERE event_id = ?").run(new Date(Date.now() - 10 * 60 * 1000).toISOString(), ev1.event_id);
  sy = await req('POST', '/sync/delivery-confirmations', { events: [ev1] }, dr3.token);
  check('a reservation stuck in "processing" for >2 min (server crashed) is taken over by the resubmission -> verified, parcel delivered', sy.json.results[0].result === 'verified' && (await req('GET', '/parcels/' + op.json.id, null, pass3.token)).json.status === 'delivered', JSON.stringify(sy.json));
  sy = await req('POST', '/sync/delivery-confirmations', { events: [ev1, mkEvt()] }, dr3.token);
  check('replaying the same event afterwards -> duplicate; the already-delivered order -> duplicate/rejected, never a second delivery', sy.json.results[0].result === 'duplicate' && ['duplicate', 'rejected_pin', 'invalid'].includes(sy.json.results[1].result), JSON.stringify(sy.json.results.map((r) => r.result)));
  dbs.close();
  done();
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
