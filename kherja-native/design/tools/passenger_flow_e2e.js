// Passenger request-flow API script (Node, zero deps). Proves the server side of the simplified flows.
//   KHERJA_DB=/tmp/pax/e2e.db PORT=18931 DEMO_OTP=true node backend/server/server.js &
//   KHERJA_BASE=http://localhost:18931/api/v1 node design/tools/passenger_flow_e2e.js
'use strict';
const B = process.env.KHERJA_BASE || 'http://localhost:18931/api/v1';
let pass = 0, fail = 0;
async function req(method, path, body, token, extra) {
  const res = await fetch(B + path, { method, headers: { 'Content-Type': 'application/json', 'X-Bubu-App': 'passenger', ...(extra || {}), ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) {}
  return { status: res.status, json };
}
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (d ? ' — ' + d : '')); c ? pass++ : fail++; };
const phone = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
async function login(ph) {
  await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' });
  if (!r.json || !r.json.access_token) throw new Error('login failed ' + JSON.stringify(r));
  return r.json;
}
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
const HYDRA = { address_text: 'Hay Hydra, Algiers', latitude: 36.745, longitude: 3.035, place_name: 'Hay Hydra' };
const POSTE = { address_text: 'Grande Poste, Algiers', latitude: 36.773, longitude: 3.059, place_name: 'Grande Poste' };
(async () => {
  const admin = (await login('+213555000000')).access_token;
  const a = await login(phone());
  const reg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Renault', model: 'Clio', plate_number: 'N-' + Math.floor(Math.random() * 1e6), year: 2020, color: 'white' } }, a.access_token);
  const ids = [];
  for (const d of DOCS) ids.push((await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, a.access_token)).json.id);
  for (const id of ids) await req('POST', '/admin/drivers/' + reg.json.id + '/documents/' + id + '/review', { status: 'approved' }, admin);
  await req('POST', '/admin/drivers/' + reg.json.id + '/approve', {}, admin);
  const drv = (await login(a.user.phone)).access_token;
  await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, drv);
  const rider = (await login(phone())).access_token;

  // ---- ride: NEW 2-screen flow = estimate (both vehicles at once) -> book with proposed fare
  const est = await req('POST', '/rides/estimate', { pickup: HYDRA, dropoff: POSTE }, rider);
  check('estimate WITHOUT vehicle_type returns BOTH vehicles in one call (one confirm screen needs one request)', est.status === 200 && est.json.estimates.length === 2, JSON.stringify(est.json.estimates && est.json.estimates.map((e) => [e.vehicle_type, e.fare_dzd, e.eta_minutes])));
  check('estimate with coordinates has a real distance', est.json.estimates.every((e) => e.distance_km > 0), est.json.estimates[0].distance_km);
  const noCoords = await req('POST', '/rides/estimate', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' } }, rider);
  check('typed address WITHOUT coordinates -> distance unknown (client must say so, not show a precise price)', noCoords.status === 200 && noCoords.json.estimates.every((e) => e.distance_km == null && e.distance_unknown === true));
  const car = est.json.estimates.find((e) => e.vehicle_type === 'car');
  const tooLow = await req('POST', '/rides', { pickup: HYDRA, dropoff: POSTE, vehicle_type: 'car', payment_method: 'cash', proposed_fare: Math.floor(car.fare_dzd * 0.2) }, rider, { 'Idempotency-Key': 'k-low-' + Date.now() });
  check('own price below 50% of the server estimate is refused (400)', tooLow.status === 400, tooLow.status);
  const own = Math.round(car.fare_dzd * 0.9 / 10) * 10;
  const ride = await req('POST', '/rides', { pickup: HYDRA, dropoff: POSTE, vehicle_type: 'car', payment_method: 'cash', proposed_fare: own }, rider, { 'Idempotency-Key': 'k-ok-' + Date.now() });
  check('ride requested in one call with own price (cash)', ride.status === 201 && ride.json.status === 'offered' && ride.json.fare_dzd === own, ride.json.status + ' ' + ride.json.fare_dzd);
  const idemA = await req('POST', '/rides', { pickup: HYDRA, dropoff: POSTE, vehicle_type: 'car', payment_method: 'cash', proposed_fare: own }, rider, { 'Idempotency-Key': 'k-dbl' });
  const idemB = await req('POST', '/rides', { pickup: HYDRA, dropoff: POSTE, vehicle_type: 'car', payment_method: 'cash', proposed_fare: own }, rider, { 'Idempotency-Key': 'k-dbl' });
  check('double tap / retry with the same idempotency key creates ONE ride', idemA.json.id === idemB.json.id, idemA.json.id);
  // offers: driver counters, rider accepts (ONE accept; passenger-only confirmation)
  const t = await req('POST', '/rides/' + ride.json.id + '/driver-offers', { fare_dzd: own + 50 }, drv);
  check('driver opens a thread with a counter', t.status === 201, t.status);
  const list = await req('GET', '/rides/' + ride.json.id + '/driver-offers', null, rider);
  const th = list.json.data[0];
  check('rider sees the driver card data (name, vehicle, price, who spoke last, expiry)', th && th.driver && th.driver.full_name && th.current_fare_dzd === own + 50 && th.last_actor === 'driver' && th.expires_at, JSON.stringify({ n: th.driver && th.driver.full_name, v: th.driver && (th.driver.vehicle_label || th.driver.vehicle), f: th.current_fare_dzd }));
  check('NO eta in the offer thread (UI must not invent one)', th.eta_minutes === undefined && th.driver.eta_minutes === undefined);
  const drvAccept = await req('POST', '/driver-offers/' + th.id + '/accept', {}, drv);
  check('a driver can NOT confirm the ride himself (passenger-only confirmation)', drvAccept.status >= 400, drvAccept.status);
  const acc = await req('POST', '/driver-offers/' + th.id + '/accept', {}, rider);
  check('rider confirms with ONE accept', acc.status === 200, acc.status);
  const after = await req('GET', '/rides/' + ride.json.id, null, rider);
  check('ride is now accepted with the driver attached', ['accepted', 'matched'].includes(after.json.status) && !!after.json.driver_id, after.json.status);
  const cancel = await req('POST', '/rides/' + ride.json.id + '/cancel', { reason: 'changed_plans' }, rider, { 'Idempotency-Key': 'k-c-' + Date.now() });
  check('cancel is always possible before the trip starts', cancel.status === 200 || cancel.status === 204 || cancel.status === 201, cancel.status);

  // ---- parcel: one form -> estimate -> create -> PIN (6 digits) shown once
  const pe = await req('POST', '/parcels/estimate', { pickup: HYDRA, dropoff: POSTE, size: 'medium' }, rider);
  check('parcel estimate from the server', pe.status === 200 && pe.json.price_dzd > 0, pe.json.price_dzd);
  const parcel = await req('POST', '/parcels', { pickup: HYDRA, dropoff: POSTE, recipient_name: 'Amine', recipient_phone: '+213555123456', size: 'medium', weight_kg: 1, description: 'Documents', payment_method: 'cash' }, rider, { 'Idempotency-Key': 'k-p-' + Date.now() });
  check('parcel created in one call; sender gets a 6-digit PIN', parcel.status === 201 && /^\d{6}$/.test(String(parcel.json.delivery_pin)), parcel.status);
  const pin = await req('GET', '/parcels/' + parcel.json.id + '/pin', null, rider);
  check('sender can re-show the PIN later', pin.status === 200 && pin.json.pin === parcel.json.delivery_pin);

  // ---- goods: create in one call (price comes back from the server; there is no goods estimate route)
  const ge = await req('POST', '/goods-deliveries/estimate', { pickup: HYDRA, dropoff: POSTE, category: 'shopping' }, rider);
  check('GAP: /goods-deliveries/estimate does not exist (client cannot show a goods price before requesting)', ge.status === 404, ge.status);
  const goods = await req('POST', '/goods-deliveries', { pickup: HYDRA, dropoff: POSTE, category: 'shopping', description: 'Groceries', weight_kg: 3, payment_method: 'cash' }, rider, { 'Idempotency-Key': 'k-g-' + Date.now() });
  check('goods delivery created in one call, server-priced', goods.status === 201 && goods.json.fare_dzd > 0 && /^\d{6}$/.test(String(goods.json.delivery_pin)), goods.json.fare_dzd);

  // ---- food: list -> menu -> estimate -> order
  const rs = await req('GET', '/restaurants', null, rider);
  const rest = (rs.json.data || rs.json)[0];
  check('restaurants listed', !!rest, rest && rest.name);
  if (rest) {
    const menu = await req('GET', '/restaurants/' + rest.id + '/menu', null, rider);
    const item = (menu.json.data || menu.json)[0];
    const fe = await req('POST', '/food-orders/estimate', { restaurant_id: rest.id, delivery_latitude: 36.76, delivery_longitude: 3.05 }, rider);
    check('food delivery fee quote from the server', fe.status === 200 && fe.json.delivery_fee_dzd >= 0, JSON.stringify(fe.json).slice(0, 120));
    const fo = await req('POST', '/food-orders', { restaurant_id: rest.id, items: [{ menu_item_id: item.id, quantity: 1 }], delivery_address: 'Hay Hydra', delivery_latitude: 36.76, delivery_longitude: 3.05, payment_method: 'cash' }, rider, { 'Idempotency-Key': 'k-f-' + Date.now() });
    check('food order placed in one call, 6-digit PIN', fo.status === 201 && /^\d{6}$/.test(String(fo.json.delivery_pin)), fo.status);
  }
  console.log(`\n${pass} passed, ${fail} failed`);
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2); });
