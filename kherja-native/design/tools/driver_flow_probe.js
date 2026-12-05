// Scripted driver-flow probe: replays the calls the Android driver app makes, counting taps/calls per flow.
// Server: PORT=18431 DEMO_OTP=true KHERJA_DB=<scratch> node backend/server/server.js
'use strict';
const B = 'http://localhost:18431/api/v1';
const out = [];
const log = (s) => { out.push(s); console.log(s); };
async function req(method, path, body, token) {
  const res = await fetch(B + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) {}
  return { status: res.status, json };
}
const phone = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
async function login(ph) {
  await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' });
  return r.json;
}
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
(async () => {
  const admin = (await login('+213555000000')).access_token;
  // ---- A: onboarding
  const a = await login(phone());
  let t = a.access_token;
  log('A1 new account role=' + a.user.role);
  let me = await req('GET', '/drivers/me', null, t);
  log('A2 GET /drivers/me before register -> ' + me.status + ' (app: new driver sees welcome/role)');
  const reg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Dacia', model: 'Logan', plate_number: '123-45-16' }, city: 'Algiers', wilaya: 'Alger' }, t);
  log('A3 POST /drivers/register -> ' + reg.status + ' approval=' + (reg.json && reg.json.approval_status));
  const rereg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Dacia', model: 'Logan', plate_number: '123-45-16' }, city: 'Algiers', wilaya: 'Alger' }, t);
  log('A4 SECOND register (what a returning driver triggers via welcome->continue->submit) -> ' + rereg.status + ' ' + JSON.stringify(rereg.json && rereg.json.message));
  const onEarly = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, t);
  log('A5 go online before approval -> ' + onEarly.status + ' code=' + (onEarly.json && onEarly.json.code));
  const ap0 = await req('GET', '/drivers/approval-status', null, t);
  log('A6 approval-status -> ' + ap0.status + ' ' + JSON.stringify(ap0.json));
  const ids = [];
  for (const d of DOCS) ids.push((await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, t)).json.id);
  for (const id of ids) await req('POST', '/admin/drivers/' + reg.json.id + '/documents/' + id + '/review', { status: 'approved' }, admin);
  const apr = await req('POST', '/admin/drivers/' + reg.json.id + '/approve', {}, admin);
  log('A7 admin approve -> ' + apr.status);
  t = (await login(a.user.phone)).access_token;
  me = await req('GET', '/drivers/me', null, t);
  log('A8 returning login: GET /drivers/me -> ' + me.status + ' approval=' + (me.json && me.json.approval_status) + ' (a client MUST skip registration here)');
  const on = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, t);
  log('A9 go online (approved) -> ' + on.status + ' is_online=' + (on.json && on.json.is_online));

  // ---- B: ride with negotiation
  const rider = (await login(phone())).access_token;
  const ride = (await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra', latitude: 36.74, longitude: 3.04 }, dropoff: { address_text: 'Grande Poste', latitude: 36.77, longitude: 3.06 }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider)).json;
  const q = await req('GET', '/drivers/requests', null, t);
  const item = q.json.data.find((x) => x.id === ride.id);
  const secs = item ? Math.round((new Date(item.expires_at) - Date.now()) / 1000) : null;
  log('B1 driver queue -> ' + q.status + ' items=' + q.json.data.length + ' expires_in_s=' + secs + ' (app ring window was 18 s)');
  log('B2 request ride fields: ' + JSON.stringify({ rider_name: item.ride.rider && item.ride.rider.full_name, rider_phone: !!(item.ride.rider && item.ride.rider.phone), payment: item.ride.payment_method, dist: item.ride.distance_km, dur: item.ride.duration_minutes, d_to_pickup: item.distance_to_pickup_km }));
  const acc = await req('POST', '/rides/' + ride.id + '/driver-offers', {}, t);
  log('B3 driver ACCEPT as-is (1 call) -> ' + acc.status + ' thread=' + (acc.json && acc.json.status) + ' expires_in_s=' + (acc.json && Math.round((new Date(acc.json.expires_at) - Date.now()) / 1000)));
  const rideNow = await req('GET', '/rides/' + ride.id, null, rider);
  log('B4 ride after driver accept -> ' + rideNow.json.status + ' (invariant: only the passenger can confirm)');
  const mine = await req('GET', '/driver-offers/mine', null, t);
  log('B5 GET /driver-offers/mine -> ' + mine.status + ' threads=' + mine.json.data.length);
  const pick = await req('POST', '/driver-offers/' + acc.json.id + '/accept', {}, rider);
  log('B6 passenger confirms -> ' + pick.status);
  const act = await req('GET', '/trips/active', null, t);
  log('B7 driver GET /trips/active -> ' + act.status + ' trip.status=' + (act.json && act.json.trip && act.json.trip.status));
  const tripId = act.json.trip.id;
  let steps = 0;
  for (const s of ['driver_en_route', 'arrived', 'in_progress', 'completed']) { const r = await req('POST', '/trips/' + tripId + '/status', { status: s }, t); steps++; log('B8.' + steps + ' trip -> ' + s + ' = ' + r.status); }
  const comm = await req('GET', '/drivers/commission', null, t);
  log('B9 commission after 700 DZD cash ride: ' + JSON.stringify({ rate: comm.json.rate, accrued: comm.json.current_week && comm.json.current_week.accrued_commission_dzd, blocked: comm.json.blocked, methods: (comm.json.payment_methods || []).map((m) => m.method + ':' + m.enabled) }));
  const earn = await req('GET', '/drivers/earnings?period=week', null, t);
  log('B10 earnings week -> ' + earn.status + ' gross=' + earn.json.gross_dzd + ' net=' + earn.json.net_dzd + ' trips=' + earn.json.trips_count);
  const hist = await req('GET', '/drivers/history?kind=all', null, t);
  log('B11 history -> ' + hist.status + ' rows=' + (hist.json.data || []).length);

  // ---- C: counter-offer
  const ride2 = (await req('POST', '/rides', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider)).json;
  const co = await req('POST', '/rides/' + ride2.id + '/driver-offers', { fare_dzd: 900 }, t);
  log('C1 driver counters 900 -> ' + co.status + ' thread=' + (co.json && co.json.status));
  const tooLow = await req('POST', '/rides/' + (await (async () => (await req('POST', '/rides', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, rider)).json.id)()) + '/driver-offers', { fare_dzd: 5 }, t);
  log('C2 driver counter 5 DZD (out of bounds) -> ' + tooLow.status + ' ' + JSON.stringify(tooLow.json && tooLow.json.message));
  const c2 = await req('POST', '/driver-offers/' + co.json.id + '/counter', { fare_dzd: 800, expected_version: co.json.version }, t);
  log('C3 driver counters again out of turn -> ' + c2.status + ' ' + JSON.stringify(c2.json && c2.json.code));

  // ---- D: parcel with 6-digit PIN
  const parcel = (await req('POST', '/parcels', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, recipient_name: 'Rec', recipient_phone: '+213555000111', size: 'small', weight_kg: 1, payment_method: 'cash' }, rider)).json;
  log('D1 parcel pin len=' + (parcel.delivery_pin || '').length + ' pin_length=' + parcel.pin_length);
  const pacc = await req('POST', '/drivers/requests/' + parcel.id + '/accept', {}, t);
  log('D2 driver accept parcel (1 call) -> ' + pacc.status + ' status=' + (pacc.json && pacc.json.status));
  const pdrv = await req('GET', '/parcels/' + parcel.id, null, t);
  log('D3 driver GET parcel exposes pin? ' + JSON.stringify(Object.keys(pdrv.json).filter((k) => /pin/i.test(k))));
  let n = 0;
  for (const st of ['pickup_confirmed', 'in_transit', 'out_for_delivery']) { const r = await req('POST', '/parcels/' + parcel.id + '/events', { stage: st }, t); n++; log('D4.' + n + ' parcel event ' + st + ' -> ' + r.status); }
  const bad = await req('POST', '/parcels/' + parcel.id + '/confirm-delivery', { pin: '12' }, t);
  log('D5 wrong-length PIN -> ' + bad.status);
  const wrong = await req('POST', '/parcels/' + parcel.id + '/confirm-delivery', { pin: parcel.delivery_pin === '000000' ? '111111' : '000000' }, t);
  log('D6 wrong PIN -> ' + wrong.status);
  const good = await req('POST', '/parcels/' + parcel.id + '/confirm-delivery', { pin: parcel.delivery_pin }, t);
  log('D7 correct PIN -> ' + good.status + ' ' + (good.json && good.json.status));

  // ---- E: sos / emergency contacts / withdrawals
  const sos = await req('POST', '/sos', { captured_at: new Date().toISOString(), source: 'online', client_event_id: 'probe-' + Date.now(), trip_id: tripId }, t);
  log('E1 SOS as driver -> ' + sos.status + ' channels=' + JSON.stringify((sos.json && sos.json.channels || []).map((c) => c.channel + ':' + c.status)));
  const wd = await req('POST', '/drivers/withdrawals', { amount_dzd: 100, method: 'bank_transfer' }, t);
  log('E2 withdrawal request -> ' + wd.status + ' ' + JSON.stringify(wd.json && (wd.json.message || wd.json.status)));
  require('fs').writeFileSync(process.argv[2] || '/dev/null', out.join('\n') + '\n');
})().catch((e) => { console.error('PROBE ERROR', e); process.exit(1); });
