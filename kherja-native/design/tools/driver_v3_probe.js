// Driver v3 probe: women-driver filtering, gender profile, jobs/active, cash earnings, offline signed PIN sync (real P-256 signature), PATCH body shapes.
// Server: PORT=18433 DEMO_OTP=true KHERJA_DB=<scratch> node backend/server/server.js     Run: node design/tools/driver_v3_probe.js
'use strict';
const crypto = require('crypto');
const B = 'http://localhost:' + (process.env.PORT || 18433) + '/api/v1';
const log = (s) => console.log(s);
async function req(method, path, body, token) {
  const res = await fetch(B + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) {}
  return { status: res.status, json };
}
const phone = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
async function login(ph) { await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' }); return (await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' })).json; }
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
async function approvedDriver(admin) {
  const a = await login(phone()); let t = a.access_token;
  const reg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Dacia', model: 'Logan', plate_number: '123-45-16' } }, t);
  const ids = []; for (const d of DOCS) ids.push((await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, t)).json.id);
  for (const id of ids) await req('POST', '/admin/drivers/' + reg.json.id + '/documents/' + id + '/review', { status: 'approved' }, admin);
  await req('POST', '/admin/drivers/' + reg.json.id + '/approve', {}, admin);
  t = (await login(a.user.phone)).access_token;
  await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, t);
  return { t, id: reg.json.id };
}
(async () => {
  const admin = (await login('+213555000000')).access_token;
  const d1 = await approvedDriver(admin), d2 = await approvedDriver(admin);
  // ---- gender on the driver profile
  const noCity = await req('PATCH', '/drivers/me', { city: null }, d1.t);
  log('G1 PATCH /drivers/me {"city":null} -> ' + noCity.status + ' (the app now omits null fields)');
  const vOnly = await req('PATCH', '/drivers/me', { vehicle: { type: 'car', make: 'Dacia', model: 'Sandero', plate_number: '123-45-16' } }, d1.t);
  log('G2 PATCH /drivers/me vehicle only -> ' + vOnly.status);
  const g = await req('PATCH', '/drivers/me', { gender: 'female' }, d2.t);
  log('G3 PATCH /drivers/me gender=female -> ' + g.status + ' gender=' + (g.json && g.json.gender) + ' verified=' + (g.json && g.json.gender_verified) + ' eligible=' + (g.json && g.json.women_driver_eligible));
  const me = await req('GET', '/drivers/me', null, d2.t);
  log('G4 GET /drivers/me keys: gender=' + me.json.gender + ' gender_verified=' + me.json.gender_verified + ' women_driver_eligible=' + me.json.women_driver_eligible);
  // women-only ride from a female rider
  const rider = await login(phone()); const rt = rider.access_token;
  await req('PATCH', '/users/me', { gender: 'female' }, rt);
  const place = (n) => ({ address_text: n, latitude: 36.75, longitude: 3.05 });
  const ride = await req('POST', '/rides', { pickup: place('Hydra'), dropoff: place('Grande Poste'), vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700, prefer_female_driver: true }, rt);
  log('W1 female rider POST /rides prefer_female_driver -> ' + ride.status + ' echo=' + (ride.json && ride.json.prefer_female_driver));
  const q1 = await req('GET', '/drivers/requests', null, d1.t), q2 = await req('GET', '/drivers/requests', null, d2.t);
  log('W2 queue for NOT-verified drivers: sees women-only ride = ' + !!q1.json.data.find((x) => x.id === ride.json.id) + ' | gender=female but unverified: ' + !!q2.json.data.find((x) => x.id === ride.json.id));
  const gv = await req('PATCH', '/admin/drivers/' + d2.id + '/gender', { gender: 'female', verified: true }, admin);
  log('W3 admin verify gender -> ' + gv.status + ' eligible=' + (gv.json && gv.json.women_driver_eligible));
  const q3 = await req('GET', '/drivers/requests', null, d2.t);
  const it = q3.json.data.find((x) => x.id === ride.json.id);
  log('W4 verified woman driver sees it = ' + !!it + ' prefer_female_driver=' + (it && it.ride.prefer_female_driver) + ' eta_minutes=' + (it && it.eta_minutes) + ' distance_to_pickup_km=' + (it && it.distance_to_pickup_km));
  const g2 = await req('PATCH', '/drivers/me', { gender: 'male' }, d2.t);
  log('W5 driver changes gender -> ' + g2.status + ' eligible=' + (g2.json && g2.json.women_driver_eligible) + ' (verification reset)');
  // ---- parcel: accept, jobs/active, offline signed PIN
  const par = await req('POST', '/parcels', { pickup: place('El Biar'), dropoff: place('Alger Centre'), recipient_name: 'Amine', recipient_phone: '+213555123456', size: 'small', weight_kg: 1 }, rt);
  log('P1 POST /parcels -> ' + par.status + ' pin_length(sender)=' + (par.json && par.json.pin_length));
  const acc = await req('POST', '/drivers/requests/' + par.json.id + '/accept', {}, d1.t);
  log('P2 driver accept parcel -> ' + acc.status);
  const pd = await req('GET', '/parcels/' + par.json.id, null, d1.t);
  log('P3 driver GET /parcels/:id pin_length=' + (pd.json && pd.json.pin_length) + ' pin_in_body=' + !!(pd.json && pd.json.delivery_pin));
  const ja = await req('GET', '/drivers/jobs/active', null, d1.t);
  log('P4 GET /drivers/jobs/active -> ' + ja.status + ' kind=' + (ja.json && ja.json.job && ja.json.job.kind) + ' parcel.pin_length=' + (ja.json && ja.json.job && ja.json.job.parcel && ja.json.job.parcel.pin_length));
  const pin = (await req('GET', '/parcels/' + par.json.id + '/pin', null, rt)).json.pin;
  const kp = crypto.generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
  const spki = kp.publicKey.export({ type: 'spki', format: 'der' }).toString('base64');
  const dev = 'probe-device';
  const rk = await req('POST', '/devices/keys', { device_id: dev, public_key_spki_b64: spki }, d1.t);
  log('P5 register device key -> ' + rk.status);
  const ev = (eventId, p, oid = par.json.id) => { const at = new Date().toISOString(); const data = [eventId, 'parcel', oid, p, at].join('|'); return { event_id: eventId, order_type: 'parcel', order_id: oid, pin: p, confirmed_at_device: at, device_id: dev, signature: crypto.sign('sha256', Buffer.from(data), { key: kp.privateKey, dsaEncoding: 'der' }).toString('base64') }; };
  const wrong = ev(crypto.randomUUID(), pin === '000000' ? '111111' : '000000');
  const r1 = await req('POST', '/sync/delivery-confirmations', { events: [wrong] }, d1.t);
  log('P6 offline event with WRONG pin -> ' + JSON.stringify(r1.json.results.map((x) => x.result)) + ' (app: REJECTED_PIN + "enter the PIN again online")');
  const good = ev(crypto.randomUUID(), pin);
  const r2 = await req('POST', '/sync/delivery-confirmations', { events: [good] }, d1.t);
  log('P7 offline event with right pin -> ' + JSON.stringify(r2.json.results.map((x) => x.result)));
  const r3 = await req('POST', '/sync/delivery-confirmations', { events: [good] }, d1.t);
  log('P8 SAME event replayed (lost reply) -> ' + JSON.stringify(r3.json.results.map((x) => x.result)) + ' (app: DUPLICATE = delivered, once)');
  const bad = await req('POST', '/sync/delivery-confirmations', { events: [ev(crypto.randomUUID(), pin, 'no-such-order')] }, d1.t);
  log('P9 event for unknown order -> ' + JSON.stringify(bad.json.results.map((x) => x.result)) + ' (app: INVALID, final)');
  const many = await req('POST', '/sync/delivery-confirmations', { events: Array.from({ length: 51 }, () => ev(crypto.randomUUID(), pin)) }, d1.t);
  log('P10 51 events in one request -> ' + many.status + ' (app sends 50 per request)');
  const ja2 = await req('GET', '/drivers/jobs/active', null, d1.t);
  log('P11 jobs/active after delivery -> job=' + JSON.stringify(ja2.json.job));
  // ---- cash earnings
  const ride2 = (await req('POST', '/rides', { pickup: place('A'), dropoff: place('B'), vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rt)).json;
  const th = await req('POST', '/rides/' + ride2.id + '/driver-offers', {}, d1.t);
  await req('POST', '/driver-offers/' + th.json.id + '/accept', {}, rt);
  const tr = (await req('GET', '/trips/active', null, d1.t)).json.trip;
  for (const s of ['driver_en_route', 'arrived', 'in_progress', 'completed']) await req('POST', '/trips/' + tr.id + '/status', { status: s }, d1.t);
  const earn = (await req('GET', '/drivers/earnings?period=week', null, d1.t)).json;
  log('E1 earnings after one 700 DZD CASH ride: gross=' + earn.gross_dzd + ' cash_gross=' + earn.cash_gross_dzd + ' total_gross=' + earn.total_gross_dzd + ' total_commission=' + earn.total_commission_dzd + ' total_net=' + earn.total_net_dzd);
  const caps = (await req('GET', '/config/capabilities')).json;
  log('C1 capabilities: ' + JSON.stringify({ women_driver_option: caps.features.women_driver_option, mesh_sync: caps.features.mesh_sync, food_ordering: caps.features.food_ordering, driver_withdrawals: caps.features.driver_withdrawals, digital_payments_provider: caps.features.digital_payments_provider }));
})().catch((e) => { console.error(e); process.exit(1); });
