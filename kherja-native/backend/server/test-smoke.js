// KHERJA server smoke + Phase 2 regression test (Node.js, zero dependencies).
// Requires the server running on http://localhost:8080 (or KHERJA_BASE) with
// DEMO_OTP=true explicitly set (local-dev only; demo OTP defaults OFF since
// Phase 2, so this suite refuses to run against a server without it).
// Usage: node test-smoke.js
'use strict';
const fs = require('node:fs');
const B = process.env.KHERJA_BASE || 'http://localhost:8080/api/v1';
const TOKEN_CACHE = '/tmp/kherja-smoke-tokens.json';
let failures = 0;
let passes = 0;
async function req(method, path, body, token, extraHeaders) {
  const res = await fetch(B + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(extraHeaders || {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json = null;
  try { json = JSON.parse(text); } catch (_) { /* empty body (204) */ }
  return { status: res.status, json, headers: res.headers };
}
function check(name, cond, detail) {
  console.log((cond ? 'PASS' : 'FAIL') + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++; else failures++;
}
const freshPhone = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
async function login(phone) {
  await req('POST', '/auth/phone/send-otp', { phone, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone, otp: '1234' });
  if (!r.json || !r.json.access_token) throw new Error('login failed for ' + phone + ': HTTP ' + r.status + ' ' + JSON.stringify(r.json));
  return r.json; // { access_token, refresh_token, user, ... }
}
async function adminLogin() {
  try {
    const cache = JSON.parse(fs.readFileSync(TOKEN_CACHE, 'utf8'));
    if (cache.admin_refresh) {
      const r = await req('POST', '/auth/refresh', { refresh_token: cache.admin_refresh });
      if (r.status === 200 && r.json.access_token) {
        fs.writeFileSync(TOKEN_CACHE, JSON.stringify({ admin_refresh: r.json.refresh_token }));
        return r.json.access_token;
      }
    }
  } catch (_) { /* fall through to OTP login */ }
  const j = await login('+213555000000');
  if (j.refresh_token) fs.writeFileSync(TOKEN_CACHE, JSON.stringify({ admin_refresh: j.refresh_token }));
  return j.access_token;
}
(async () => {
  const health = await fetch(B.replace(/\/api\/v1$/, '') + '/health').then((r) => r.json()).catch(() => null);
  check('health', health && health.status === 'ok', JSON.stringify(health));
  if (!health || health.demo_otp !== true) {
    console.log('ABORT: this suite needs DEMO_OTP=true on the server (local dev only). Start with DEMO_OTP=true node server.js');
    process.exit(1);
  }
  const riderPhone = freshPhone();
  const strangerPhone = freshPhone();
  const otp = await req('POST', '/auth/phone/send-otp', { phone: freshPhone(), purpose: 'login' });
  check('send-otp returns demo_otp in demo mode', otp.status === 200 && otp.json.demo_otp === '1234', 'HTTP ' + otp.status);
  const riderAuth = await login(riderPhone);
  const samira = riderAuth.access_token;
  const strangerAuth = await login(strangerPhone);
  const stranger = strangerAuth.access_token;
  const ahmedAuth = await login('+213555987654');
  const ahmed = ahmedAuth.access_token;
  const ahmedMe = await req('GET', '/users/me', null, ahmed);
  const ahmedUserId = ahmedMe.json.id;
  const ahmedProfile = await req('GET', '/drivers/me', null, ahmed);
  const ahmedProfileId = ahmedProfile.json.id;
  const admin = await adminLogin();
  const me = await req('GET', '/users/me', null, samira);
  check('GET /users/me as rider', me.status === 200 && me.json.phone === riderPhone, 'HTTP ' + me.status);
  // B8: malformed bearer tokens are 401, never 500.
  const bad1 = await req('GET', '/users/me', null, 'not-a-token');
  check('B8 malformed token -> 401', bad1.status === 401, 'HTTP ' + bad1.status);
  const bad2 = await req('GET', '/users/me', null, 'aaa.bbb');
  check('B8 short token -> 401', bad2.status === 401, 'HTTP ' + bad2.status);
  const bad3 = await req('GET', '/users/me', null, 'eyJhbGciOiJub25lIn0.eyJzdWIiOiJ4In0.aaaa');
  check('B8 forged token -> 401', bad3.status === 401, 'HTTP ' + bad3.status);

  // ---- Register (fix round 2026-12-01): send-otp (purpose=register) ->
  // verify-otp -> register used to 409 because verify-otp auto-creates the
  // account (placeholder 'BUBU User') before register runs. Register now
  // completes that placeholder account (200 with tokens).
  const regPhone = freshPhone();
  const regSend = await req('POST', '/auth/phone/send-otp', { phone: regPhone, purpose: 'register' });
  check('register flow: send-otp purpose=register', regSend.status === 200 && regSend.json.demo_otp === '1234', 'HTTP ' + regSend.status);
  const regVerify = await req('POST', '/auth/phone/verify-otp', { phone: regPhone, otp: '1234', purpose: 'register' });
  check('register flow: verify-otp auto-creates placeholder account', regVerify.status === 200 && regVerify.json.user && regVerify.json.user.full_name === 'BUBU User', 'HTTP ' + regVerify.status + ' ' + JSON.stringify(regVerify.json && regVerify.json.user));
  const regComplete = await req('POST', '/auth/register', { phone: regPhone, full_name: 'Test Rider', role: 'rider', language: 'ar', email: 'test@example.com' });
  check('register flow: register completes placeholder -> 200 with tokens', regComplete.status === 200 && !!regComplete.json.access_token && regComplete.json.user.full_name === 'Test Rider' && regComplete.json.user.email === 'test@example.com', 'HTTP ' + regComplete.status + ' ' + JSON.stringify(regComplete.json && regComplete.json.user));
  const regMe = await req('GET', '/users/me', null, regComplete.json.access_token);
  check('register flow: completed profile reads back', regMe.status === 200 && regMe.json.full_name === 'Test Rider' && regMe.json.role === 'rider', 'HTTP ' + regMe.status);
  // A genuinely completed account still 409s on re-register, even with a
  // fresh register-purpose OTP (it must sign in instead).
  await req('POST', '/auth/phone/send-otp', { phone: regPhone, purpose: 'register' });
  await req('POST', '/auth/phone/verify-otp', { phone: regPhone, otp: '1234', purpose: 'register' });
  const regAgain = await req('POST', '/auth/register', { phone: regPhone, full_name: 'Someone Else', role: 'rider' });
  check('register flow: completed account re-register -> 409', regAgain.status === 409, 'HTTP ' + regAgain.status);
  // Register without a verified register-purpose OTP is still rejected.
  const regNoOtp = await req('POST', '/auth/register', { phone: freshPhone(), full_name: 'No Otp', role: 'rider' });
  check('register flow: no verified OTP -> 400', regNoOtp.status === 400, 'HTTP ' + regNoOtp.status);

  // ---- Food (fix round 2026-12-01): restaurants expose address + the flat
  // delivery fee from platform config before checkout.
  const rests = await req('GET', '/restaurants', null, samira);
  const pizza = rests.json && rests.json.data && rests.json.data.find((r) => r.name === 'Pizza House');
  const burger = rests.json && rests.json.data && rests.json.data.find((r) => r.name === 'Burger King');
  check('restaurants list: both demo restaurants with address + per-km delivery (90 DZD/km x 5.2 km default = 468)',
    rests.status === 200 && pizza && pizza.address === '12 Rue Didouche Mourad, Alger Centre' && pizza.delivery_fee_dzd === 468 && pizza.delivery_per_km_dzd === 90
    && burger && burger.address === '24 Rue Hassiba Ben Bouali, Alger' && burger.delivery_fee_dzd === 468 && burger.delivery_per_km_dzd === 90,
    'HTTP ' + rests.status + ' ' + JSON.stringify(rests.json && rests.json.data && rests.json.data.map((r) => [r.name, r.address, r.delivery_fee_dzd])));
  const restOne = await req('GET', '/restaurants/' + (pizza && pizza.id), null, samira);
  check('restaurant detail has address + delivery fee', restOne.status === 200 && restOne.json.address === '12 Rue Didouche Mourad, Alger Centre' && restOne.json.delivery_fee_dzd === 468 && restOne.json.delivery_per_km_dzd === 90, 'HTTP ' + restOne.status);

  // ---- Rides: estimate, create, counter-offer (B2), accept (B11), trip lifecycle
  const estBad = await req('POST', '/rides/estimate', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'truck' }, samira);
  check('estimate rejects bad vehicle_type', estBad.status === 400, 'HTTP ' + estBad.status);
  const estNoCoords = await req('POST', '/rides/estimate', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' } }, samira);
  check('estimate without coords reports distance_unknown', estNoCoords.status === 200 && estNoCoords.json.estimates[0].distance_unknown === true && estNoCoords.json.estimates[0].distance_km === null, 'HTTP ' + estNoCoords.status);
  const ride = await req('POST', '/rides', {
    pickup: { address_text: 'Hay Hydra, Algiers' }, dropoff: { address_text: 'Grande Poste, Algiers' },
    vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700,
  }, samira);
  check('negotiated ride created as offered/700', ride.status === 201 && ride.json.status === 'offered' && ride.json.fare_dzd === 700, 'HTTP ' + ride.status);
  const rideId = ride.json.id;
  const privReqOpen = await req('GET', '/drivers/requests', null, ahmed);
  const openItem = privReqOpen.json && (privReqOpen.json.data || []).find((x) => x.ride && x.ride.id === rideId);
  check('privacy: open ride IS listed in driver requests (test is meaningful)', !!openItem, 'HTTP ' + privReqOpen.status);
  const counterByRider = await req('POST', '/rides/' + rideId + '/counter-offer', { counter_fare: 650 }, samira);
  check('B2 non-driver counter-offer -> 403', counterByRider.status === 403, 'HTTP ' + counterByRider.status);
  const counter = await req('POST', '/rides/' + rideId + '/counter-offer', { counter_fare: 750, driver_id: '00000000-0000-0000-0000-000000000000' }, ahmed);
  check('counter-offer ignores body driver_id, uses caller profile', counter.status === 201 && counter.json.driver_id === ahmedProfileId && counter.json.fare_dzd === 750, 'HTTP ' + counter.status + ' ' + JSON.stringify(counter.json).slice(0, 200));
  const offerId = counter.json.id;
  const offersForbidden = await req('GET', '/rides/' + rideId + '/offers', null, stranger);
  check('B3 stranger cannot list ride offers -> 403', offersForbidden.status === 403, 'HTTP ' + offersForbidden.status);
  const accept = await req('POST', '/rides/' + rideId + '/offers/' + offerId + '/accept', {}, samira);
  check('B11 counter-offer accept creates trip', accept.status === 200 && accept.json.status === 'accepted' && accept.json.trip && accept.json.trip.status === 'matched' && accept.json.trip.driver_id === ahmedProfileId, 'HTTP ' + accept.status + ' ' + JSON.stringify(accept.json).slice(0, 300));
  const tripId = accept.json.trip.id;
  // NOTE (OWNER DECISION, see design/status/MERGE_DIFF_REVIEW.md): the remote also asserted that ride/driver-request payloads blank the OTHER party's
  // phone. v5 clients dial that number (passenger 'call driver', driver 'call rider'), so that rule is NOT restored; the assertions below that still hold are kept.
  const privOne = await req('GET', '/rides/' + rideId, null, samira);
  const privList = await req('GET', '/rides', null, samira);
  const privAdmin = await req('GET', '/rides/' + rideId, null, admin);
  check('privacy: admin still sees driver phone', privAdmin.status === 200 && privAdmin.json.driver.user.phone === '+213555987654', 'HTTP ' + privAdmin.status);
  // Rider contact privacy: drivers never receive the rider's personal number; rider and admin do.
  const ridePhoneOf = (j) => j && j.rider && j.rider.phone;
  check('privacy: create-ride response keeps rider phone for the rider', ridePhoneOf(ride.json) === riderPhone, String(ridePhoneOf(ride.json)));
  check('privacy: accept response shows rider their own phone', ridePhoneOf(accept.json) === riderPhone, String(ridePhoneOf(accept.json)));
  const privDrvOne = await req('GET', '/rides/' + rideId, null, ahmed);
  const privDrvList = await req('GET', '/rides', null, ahmed);
  check('privacy: driver ride list hides rider phone', privDrvList.status === 200 && privDrvList.json.data.every((r) => ridePhoneOf(r) !== riderPhone), 'HTTP ' + privDrvList.status);
  const privRiderOne = await req('GET', '/rides/' + rideId, null, samira);
  check('privacy: rider ride detail shows own phone', ridePhoneOf(privRiderOne.json) === riderPhone, String(ridePhoneOf(privRiderOne.json)));
  check('privacy: admin ride detail sees rider phone', ridePhoneOf(privAdmin.json) === riderPhone, String(ridePhoneOf(privAdmin.json)));
  const privTripDrv = await req('GET', '/trips/' + tripId, null, ahmed);
  check('privacy: trip detail (driver) carries no phone numbers', privTripDrv.status === 200 && !JSON.stringify(privTripDrv.json).includes(riderPhone), 'HTTP ' + privTripDrv.status);
  const privTripRider = await req('GET', '/trips/' + tripId, null, samira);
  check('privacy: trip detail (rider) carries no driver phone', privTripRider.status === 200 && !JSON.stringify(privTripRider.json).includes('+213555987654'), 'HTTP ' + privTripRider.status);
  const privOffers = await req('GET', '/rides/' + rideId + '/offers', null, samira);
  check('privacy: offers list (rider) carries no driver phone', privOffers.status === 200 && !JSON.stringify(privOffers.json).includes('+213555987654'), 'HTTP ' + privOffers.status);
  const cancelByStranger = await req('POST', '/rides/' + rideId + '/cancel', { reason: 'other' }, stranger);
  check('B4 stranger cannot cancel ride -> 403', cancelByStranger.status === 403, 'HTTP ' + cancelByStranger.status);
  const cancelBadReason = await req('POST', '/rides/' + rideId + '/cancel', { reason: 'nope' }, samira);
  check('cancel rejects invalid reason enum', cancelBadReason.status === 400, 'HTTP ' + cancelBadReason.status);
  // Admin cannot accept a passenger offer (no driver profile).
  const ride2 = await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 600 }, samira);
  const offers2 = await req('GET', '/rides/' + ride2.json.id + '/offers', null, samira);
  const adminAccept = await req('POST', '/rides/' + ride2.json.id + '/offers/' + offers2.json.data[0].id + '/accept', {}, admin);
  check('B11 admin accept with no driver -> 403', adminAccept.status === 403, 'HTTP ' + adminAccept.status);
  // Trip lifecycle on the accepted ride.
  for (const [from, to] of [['matched', 'driver_en_route'], ['driver_en_route', 'arrived'], ['arrived', 'in_progress'], ['in_progress', 'completed']]) {
    const s = await req('POST', '/trips/' + tripId + '/status', { status: to }, ahmed);
    check('trip ' + from + ' -> ' + to, s.status === 200 && s.json.status === to, 'HTTP ' + s.status);
  }
  const rideDone = await req('GET', '/rides/' + rideId, null, samira);
  check('ride completed after trip completion', rideDone.json.status === 'completed', rideDone.json.status);
  const tripForbidden = await req('GET', '/trips/' + tripId, null, stranger);
  check('B3 stranger cannot read trip -> 403', tripForbidden.status === 403, 'HTTP ' + tripForbidden.status);
  // Trip cancel transition on a second trip (driver accepts a plain ride).
  const ride3 = await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash' }, samira);
  const drvAccept = await req('POST', '/drivers/requests/' + ride3.json.id + '/accept', {}, ahmed);
  check('driver-request accept creates trip', drvAccept.status === 200 && drvAccept.json.status === 'matched', 'HTTP ' + drvAccept.status);
  const tripCancel = await req('POST', '/trips/' + drvAccept.json.id + '/status', { status: 'cancelled' }, ahmed);
  check('trip cancel transition works', tripCancel.status === 200 && tripCancel.json.status === 'cancelled', 'HTTP ' + tripCancel.status);
  const ride3After = await req('GET', '/rides/' + ride3.json.id, null, samira);
  check('ride cancelled with trip', ride3After.json.status === 'cancelled', ride3After.json.status);
  // Driver requests list: real distance, expiry, correct total.
  const reqs = await req('GET', '/drivers/requests', null, ahmed);
  check('driver requests list has expiry + total', reqs.status === 200 && reqs.json.total === reqs.json.data.length && reqs.json.data.every((d) => d.expires_at), 'HTTP ' + reqs.status + ' total=' + (reqs.json && reqs.json.total));
  // Decline records the decline.
  const ride4 = await req('POST', '/rides', { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash' }, samira);
  const decline = await req('POST', '/drivers/requests/' + ride4.json.id + '/decline', { reason: 'too_far' }, ahmed);
  check('driver decline recorded (204)', decline.status === 204, 'HTTP ' + decline.status);

  // ---- Payments from the completed trip: trip completion auto-creates a
  // pending payment for the ride (fare 750 after the accepted counter-offer),
  // so a fresh POST /payments for the same ride must 409 as a duplicate.
  const dupRidePay = await req('POST', '/payments', { reference_type: 'ride', reference_id: rideId, amount_dzd: 750, method: 'cash' }, samira);
  check('trip completion auto-created payment (duplicate -> 409)', dupRidePay.status === 409, 'HTTP ' + dupRidePay.status);

  // Ride cash-payment contract (ported from remote 205cc08; what the Android trip-completion screen relies on).
  const ridePayGet = await req('GET', '/rides/' + rideId + '/payment', null, samira);
  check('ride payment lookup: pending, right ride/amount/method', ridePayGet.status === 200 && ridePayGet.json.status === 'pending' && ridePayGet.json.reference_id === rideId && ridePayGet.json.amount_dzd === 750 && ridePayGet.json.method === 'cash', 'HTTP ' + ridePayGet.status);
  const ridePayDriver = await req('GET', '/rides/' + rideId + '/payment', null, ahmed);
  check('ride payment lookup: the ride\'s driver -> 200', ridePayDriver.status === 200 && ridePayDriver.json.id === ridePayGet.json.id, 'HTTP ' + ridePayDriver.status);
  const ridePayAdmin = await req('GET', '/rides/' + rideId + '/payment', null, admin);
  check('ride payment lookup: admin -> 200', ridePayAdmin.status === 200, 'HTTP ' + ridePayAdmin.status);
  check('ride payment lookup: no unauthenticated access -> 401', (await req('GET', '/rides/' + rideId + '/payment')).status === 401);
  const ridePayStranger = await req('GET', '/rides/' + rideId + '/payment', null, stranger);
  check('ride payment lookup: stranger -> 403 (no body leak)', ridePayStranger.status === 403 && !JSON.stringify(ridePayStranger.json).includes('amount_dzd'), 'HTTP ' + ridePayStranger.status);
  const ridePayGhost = await req('GET', '/rides/00000000-0000-0000-0000-000000000000/payment', null, samira);
  check('ride payment lookup: no payment -> 404', ridePayGhost.status === 404, 'HTTP ' + ridePayGhost.status);
  const rpId = ridePayGet.json.id;
  const rpStranger = await req('POST', '/payments/' + rpId + '/confirm-cash', {}, stranger, { 'Idempotency-Key': 'rp-stranger-1' });
  check('ride cash confirm: stranger rejected -> 403, still pending', rpStranger.status === 403, 'HTTP ' + rpStranger.status);
  const rpConfirm = await req('POST', '/payments/' + rpId + '/confirm-cash', {}, samira, { 'Idempotency-Key': 'rp-confirm-1' });
  check('ride cash confirm: 200 status=paid with cash_confirmed_at', rpConfirm.status === 200 && rpConfirm.json.status === 'paid' && !!rpConfirm.json.cash_confirmed_at, 'HTTP ' + rpConfirm.status);
  const rpReplay = await req('POST', '/payments/' + rpId + '/confirm-cash', {}, samira, { 'Idempotency-Key': 'rp-confirm-1' });
  check('ride cash confirm: same Idempotency-Key replays the 200', rpReplay.status === 200 && rpReplay.json.status === 'paid', 'HTTP ' + rpReplay.status);
  const rpAgain = await req('POST', '/payments/' + rpId + '/confirm-cash', {}, samira, { 'Idempotency-Key': 'rp-confirm-2' });
  check('ride cash confirm: new key on already-paid -> 409', rpAgain.status === 409, 'HTTP ' + rpAgain.status);
  const rpAfter = await req('GET', '/rides/' + rideId + '/payment', null, samira);
  check('ride payment lookup after confirm: paid', rpAfter.status === 200 && rpAfter.json.status === 'paid', 'HTTP ' + rpAfter.status);

  // ---- Parcels: PIN flow + B1 bypass negative + IDOR
  const parcel = await req('POST', '/parcels', {
    pickup: { address_text: 'Hay Hydra, Algiers' }, dropoff: { address_text: 'Grande Poste, Algiers' },
    recipient_name: 'Ahmed B.', recipient_phone: '+213555987654', size: 'medium', weight_kg: 2, payment_method: 'cash',
  }, samira);
  check('parcel created with PIN returned once (6 digits, contracts v2)', parcel.status === 201 && /^\d{6}$/.test(parcel.json.delivery_pin || ''), 'HTTP ' + parcel.status);
  const parcelId = parcel.json.id;
  const parcelPin = parcel.json.delivery_pin;
  const parcelIdor = await req('GET', '/parcels/' + parcelId, null, stranger);
  check('B3 stranger cannot read parcel -> 403', parcelIdor.status === 403, 'HTTP ' + parcelIdor.status);
  const evBySender = await req('POST', '/parcels/' + parcelId + '/events', { stage: 'delivered' }, samira);
  check('B1 sender cannot mark delivered via events -> 403', evBySender.status === 403, 'HTTP ' + evBySender.status);
  const assignByRider = await req('POST', '/parcels/' + parcelId + '/assign', { driver_id: ahmedProfileId }, samira);
  check('B5 non-admin cannot assign parcel -> 403', assignByRider.status === 403, 'HTTP ' + assignByRider.status);
  const assign = await req('POST', '/parcels/' + parcelId + '/assign', { driver_id: ahmedProfileId }, admin);
  check('B5 admin assigns approved driver', assign.status === 200 && assign.json.driver_id === ahmedProfileId, 'HTTP ' + assign.status);
  const assignDup = await req('POST', '/parcels/' + parcelId + '/assign', { driver_id: ahmedProfileId }, admin);
  check('B5 duplicate assign -> 409', assignDup.status === 409, 'HTTP ' + assignDup.status);
  const evDelivered = await req('POST', '/parcels/' + parcelId + '/events', { stage: 'delivered' }, ahmed);
  check('B1 driver cannot mark delivered via events -> 400', evDelivered.status === 400, 'HTTP ' + evDelivered.status);
  const evOk = await req('POST', '/parcels/' + parcelId + '/events', { stage: 'picked_up' }, ahmed);
  check('assigned driver records picked_up', evOk.status === 201 && evOk.json.stage === 'picked_up', 'HTTP ' + evOk.status);
  const evStranger = await req('POST', '/parcels/' + parcelId + '/events', { stage: 'in_transit' }, stranger);
  check('B1 stranger cannot record parcel event -> 403', evStranger.status === 403, 'HTTP ' + evStranger.status);
  const wrongPin = await req('POST', '/parcels/' + parcelId + '/confirm-delivery', { pin: parcelPin === '000000' ? '111111' : '000000' }, ahmed);
  check('parcel wrong PIN -> 401', wrongPin.status === 401, 'HTTP ' + wrongPin.status);
  const confirm = await req('POST', '/parcels/' + parcelId + '/confirm-delivery', { pin: parcelPin }, ahmed);
  check('parcel PIN confirm delivers', confirm.status === 200 && confirm.json.status === 'delivered', 'HTTP ' + confirm.status);
  const tracking = await req('GET', '/parcels/' + parcelId + '/tracking', null, samira);
  check('parcel tracking lists stages incl delivered', tracking.status === 200 && tracking.json.events.some((e) => e.stage === 'delivered'), 'HTTP ' + tracking.status);
  // Parcel payment: exact amount, duplicate rejected, wrong amount rejected.
  const parcelPay = await req('POST', '/payments', { reference_type: 'parcel', reference_id: parcelId, amount_dzd: parcel.json.price_dzd, method: 'cash' }, samira);
  check('parcel payment created (exact amount)', parcelPay.status === 201 && parcelPay.json.status === 'pending', 'HTTP ' + parcelPay.status);
  const parcelPayDup = await req('POST', '/payments', { reference_type: 'parcel', reference_id: parcelId, amount_dzd: parcel.json.price_dzd, method: 'cash' }, samira);
  check('duplicate payment -> 409', parcelPayDup.status === 409, 'HTTP ' + parcelPayDup.status);
  const parcelPayWrong = await req('POST', '/payments', { reference_type: 'parcel', reference_id: parcelId, amount_dzd: 1, method: 'cash' }, stranger);
  check('payment by non-owner/wrong amount -> 403 or 400', [400, 403].includes(parcelPayWrong.status), 'HTTP ' + parcelPayWrong.status);
  const payIdor = await req('GET', '/payments/' + parcelPay.json.id, null, stranger);
  check('B3 stranger cannot read payment -> 403', payIdor.status === 403, 'HTTP ' + payIdor.status);
  const receipt1 = await req('GET', '/payments/' + parcelPay.json.id + '/receipt', null, samira);
  check('receipt number from payment id', receipt1.status === 200 && receipt1.json.receipt_number.startsWith('KHJ-'), 'HTTP ' + receipt1.status);
  const confirmCashStranger = await req('POST', '/payments/' + parcelPay.json.id + '/confirm-cash', {}, stranger);
  check('confirm-cash by stranger -> 403', confirmCashStranger.status === 403, 'HTTP ' + confirmCashStranger.status);
  const confirmCash = await req('POST', '/payments/' + parcelPay.json.id + '/confirm-cash', {}, samira);
  check('confirm-cash pays + posts ledger', confirmCash.status === 200 && confirmCash.json.status === 'paid', 'HTTP ' + confirmCash.status);

  // ---- Goods lifecycle + digital payment manual confirm
  const goods = await req('POST', '/goods-deliveries', { category: 'food', pickup_address: 'Hay Hydra', dropoff_address: 'Grande Poste', description: 'Lunch order', fare: 500, payment_method: 'cash' }, samira);
  check('goods delivery created with PIN (6 digits, contracts v2)', goods.status === 201 && /^\d{6}$/.test(goods.json.delivery_pin || ''), 'HTTP ' + goods.status);
  const goodsId = goods.json.id;
  const goodsPin = goods.json.delivery_pin;
  const goodsAssign = await req('POST', '/goods-deliveries/' + goodsId + '/assign', { driver_id: ahmedProfileId }, admin);
  check('goods assign (admin)', goodsAssign.status === 200 && goodsAssign.json.status === 'matched', 'HTTP ' + goodsAssign.status);
  const goodsPicked = await req('POST', '/goods-deliveries/' + goodsId + '/status', { status: 'picked_up' }, ahmed);
  check('goods picked_up', goodsPicked.status === 200 && goodsPicked.json.status === 'picked_up', 'HTTP ' + goodsPicked.status);
  const goodsInTransit = await req('POST', '/goods-deliveries/' + goodsId + '/status', { status: 'in_transit' }, ahmed);
  check('goods in_transit', goodsInTransit.status === 200, 'HTTP ' + goodsInTransit.status);
  const goodsDeliveredViaStatus = await req('POST', '/goods-deliveries/' + goodsId + '/status', { status: 'delivered' }, ahmed);
  check('goods delivered via status -> 400 (PIN only)', goodsDeliveredViaStatus.status === 400, 'HTTP ' + goodsDeliveredViaStatus.status);
  const goodsWrongPin = await req('POST', '/goods-deliveries/' + goodsId + '/confirm-delivery', { pin: goodsPin === '000000' ? '111111' : '000000' }, ahmed);
  check('goods wrong PIN -> 401', goodsWrongPin.status === 401, 'HTTP ' + goodsWrongPin.status);
  const goodsConfirm = await req('POST', '/goods-deliveries/' + goodsId + '/confirm-delivery', { pin: goodsPin }, ahmed);
  check('goods PIN confirm delivers', goodsConfirm.status === 200 && goodsConfirm.json.status === 'delivered', 'HTTP ' + goodsConfirm.status);
  const goodsPay = await req('POST', '/payments', { reference_type: 'goods_delivery', reference_id: goodsId, amount_dzd: 500, method: 'digital' }, samira);
  check('goods digital payment recorded pending', goodsPay.status === 201 && goodsPay.json.status === 'pending', 'HTTP ' + goodsPay.status);
  const digitalConfirm = await req('POST', '/admin/payments/' + goodsPay.json.id + '/confirm', { provider_reference: 'manual-test-1' }, admin);
  check('digital payment completes via admin manual confirm', digitalConfirm.status === 200 && digitalConfirm.json.status === 'paid', 'HTTP ' + digitalConfirm.status);

  // ---- Ratings
  const rating = await req('POST', '/ratings', { target_type: 'driver', target_id: ahmedUserId, stars: 5, comment: 'Great ride' }, samira);
  check('rider rates driver after completed trip', rating.status === 201 && rating.json.stars === 5, 'HTTP ' + rating.status);
  const ratingDup = await req('POST', '/ratings', { target_type: 'driver', target_id: ahmedUserId, stars: 4 }, samira);
  check('duplicate rating -> 409', ratingDup.status === 409, 'HTTP ' + ratingDup.status);
  const ratingStranger = await req('POST', '/ratings', { target_type: 'driver', target_id: ahmedUserId, stars: 1 }, stranger);
  check('stranger rating without participation -> 403', ratingStranger.status === 403, 'HTTP ' + ratingStranger.status);
  const ratingGhost = await req('POST', '/ratings', { target_type: 'driver', target_id: '00000000-0000-0000-0000-000000000000', stars: 5 }, samira);
  check('rating unknown driver -> 404', ratingGhost.status === 404, 'HTTP ' + ratingGhost.status);

  const tripRateBad = await req('POST', '/ratings', { target_type: 'trip', target_id: tripId, stars: 0 }, samira);
  check('rating: stars 0 rejected -> 400', tripRateBad.status === 400, 'HTTP ' + tripRateBad.status);
  const tripRateStranger = await req('POST', '/ratings', { target_type: 'trip', target_id: tripId, stars: 5 }, stranger);
  check('rating: non-participant cannot rate trip -> 403', tripRateStranger.status === 403, 'HTTP ' + tripRateStranger.status);
  const tripRateGhost = await req('POST', '/ratings', { target_type: 'trip', target_id: '00000000-0000-0000-0000-000000000000', stars: 5 }, samira);
  check('rating: unknown trip -> 404', tripRateGhost.status === 404, 'HTTP ' + tripRateGhost.status);
  const mineBefore = await req('GET', '/ratings?target_type=trip&target_id=' + tripId + '&mine=true', null, samira);
  check('rating: mine=true is empty before rating', mineBefore.status === 200 && mineBefore.json.total === 0, 'HTTP ' + mineBefore.status);
  const tripRate = await req('POST', '/ratings', { target_type: 'trip', target_id: tripId, stars: 4, comment: 'ok' }, samira);
  check('rating: trip rating accepted -> 201 with stars echoed', tripRate.status === 201 && tripRate.json.stars === 4 && tripRate.json.target_id === tripId && !!tripRate.json.id, 'HTTP ' + tripRate.status);
  const tripRateDup = await req('POST', '/ratings', { target_type: 'trip', target_id: tripId, stars: 5 }, samira);
  check('rating: duplicate trip rating -> 409', tripRateDup.status === 409, 'HTTP ' + tripRateDup.status);
  const mineAfter = await req('GET', '/ratings?target_type=trip&target_id=' + tripId + '&mine=true', null, samira);
  check('rating: mine=true shows exactly the caller rating, stars unchanged by duplicate', mineAfter.status === 200 && mineAfter.json.total === 1 && mineAfter.json.data[0].stars === 4, 'HTTP ' + mineAfter.status);
  const mineOther = await req('GET', '/ratings?target_type=trip&target_id=' + tripId + '&mine=true', null, stranger);
  check('rating: mine=true is per-caller (stranger sees none)', mineOther.status === 200 && mineOther.json.total === 0, 'HTTP ' + mineOther.status);

  // ---- BUBU chat + history
  const bubu = await req('POST', '/bubu/chat', { message: 'I want to book a ride please', language: 'en' }, samira);
  check('BUBU chat replies', bubu.status === 200 && typeof bubu.json.reply === 'string' && bubu.json.reply.length > 0, 'HTTP ' + bubu.status);
  const bubuHist = await req('GET', '/bubu/chat/history?limit=5', null, samira);
  check('BUBU history stores the exchange', bubuHist.status === 200 && bubuHist.json.data.length >= 2, 'HTTP ' + bubuHist.status);

  // ---- Refresh / logout
  const refreshed = await req('POST', '/auth/refresh', { refresh_token: riderAuth.refresh_token });
  check('refresh rotates tokens', refreshed.status === 200 && refreshed.json.access_token && refreshed.json.refresh_token !== riderAuth.refresh_token, 'HTTP ' + refreshed.status);
  const oldRefresh = await req('POST', '/auth/refresh', { refresh_token: riderAuth.refresh_token });
  check('old refresh token rejected after rotation', oldRefresh.status === 401, 'HTTP ' + oldRefresh.status);
  const logout = await req('POST', '/auth/logout', { refresh_token: refreshed.json.refresh_token }, refreshed.json.access_token);
  check('logout with refresh_token -> 204', logout.status === 204, 'HTTP ' + logout.status);
  check('204 has no Content-Type (an empty body labelled JSON got a 502 from the Cloudflare/Render edge on staging)', logout.status === 204 && !logout.headers.get('content-type'), logout.headers.get('content-type'));
  const afterLogout = await req('POST', '/auth/refresh', { refresh_token: refreshed.json.refresh_token });
  check('refresh after logout -> 401', afterLogout.status === 401, 'HTTP ' + afterLogout.status);

  // ---- Sync queue + idempotency
  const sync1 = await req('POST', '/sync/queue', { operations: [{ client_mutation_id: 'smoke-addr-1', method: 'POST', path: '/users/me/addresses', body: { label: 'home', address_text: 'Hay Hydra, Algiers' } }] }, samira);
  check('sync queue confirms op', sync1.status === 200 && sync1.json.results[0].status === 'confirmed', 'HTTP ' + sync1.status + ' ' + JSON.stringify(sync1.json).slice(0, 200));
  const addrCount1 = (await req('GET', '/users/me/addresses', null, samira)).json.data.length;
  const syncReplay = await req('POST', '/sync/queue', { operations: [{ client_mutation_id: 'smoke-addr-1', method: 'POST', path: '/users/me/addresses', body: { label: 'home', address_text: 'Hay Hydra, Algiers' } }] }, samira);
  const addrCount2 = (await req('GET', '/users/me/addresses', null, samira)).json.data.length;
  check('sync replay short-circuits (no duplicate)', syncReplay.json.results[0].status === 'confirmed' && addrCount2 === addrCount1, 'counts ' + addrCount1 + ' -> ' + addrCount2);
  const syncBad = await req('POST', '/sync/queue', { operations: [{ method: 'POST', path: '/users/me/addresses', body: {} }, { client_mutation_id: 'smoke-addr-2', method: 'POST', path: '/users/me/addresses', body: { label: 'work', address_text: 'Bab Ezzouar' } }] }, samira);
  check('sync bad op fails per-op, good op still confirms', syncBad.status === 200 && syncBad.json.results[0].status === 'failed' && syncBad.json.results[1].status === 'confirmed', 'HTTP ' + syncBad.status);
  const idemKey = 'smoke-idem-' + Date.now();
  const rideBody = { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, vehicle_type: 'car', payment_method: 'cash' };
  const idem1 = await req('POST', '/rides', rideBody, samira, { 'Idempotency-Key': idemKey });
  const idem2 = await req('POST', '/rides', rideBody, samira, { 'Idempotency-Key': idemKey });
  check('idempotency replay returns same ride', idem1.status === 201 && idem2.status === 201 && idem1.json.id === idem2.json.id && idem2.headers.get('idempotency-replayed') === 'true', 'HTTP ' + idem1.status + '/' + idem2.status);

  // ---- Support tickets: get / reply / close (ownership-checked)
  const ticket = await req('POST', '/support/tickets', { subject: 'Test ticket', category: 'ride', message: 'Hello support' }, samira);
  check('support ticket created', ticket.status === 201, 'HTTP ' + ticket.status);
  const ticketId = ticket.json.id;
  const ticketGet = await req('GET', '/support/tickets/' + ticketId, null, samira);
  check('support ticket get (owner)', ticketGet.status === 200 && ticketGet.json.messages.length === 1, 'HTTP ' + ticketGet.status);
  const ticketStranger = await req('GET', '/support/tickets/' + ticketId, null, stranger);
  check('support ticket get (stranger) -> 403', ticketStranger.status === 403, 'HTTP ' + ticketStranger.status);
  const ticketReply = await req('POST', '/support/tickets/' + ticketId + '/reply', { message: 'More info' }, samira);
  check('user replies to own ticket', ticketReply.status === 200 && ticketReply.json.messages.length === 2, 'HTTP ' + ticketReply.status);
  const ticketClose = await req('POST', '/support/tickets/' + ticketId + '/close', {}, samira);
  check('user closes own ticket', ticketClose.status === 200 && ticketClose.json.status === 'closed', 'HTTP ' + ticketClose.status);
  const ticketList = await req('GET', '/support/tickets?status=closed&page=1&page_size=5', null, samira);
  check('ticket list filters by status + paginates', ticketList.status === 200 && ticketList.json.total >= 1 && ticketList.json.data.every((t) => t.status === 'closed'), 'HTTP ' + ticketList.status);
  const adminReplyBad = await req('POST', '/admin/support-tickets/' + ticketId + '/reply', { message: 'x', new_status: 'bogus' }, admin);
  check('admin reply rejects invalid new_status', adminReplyBad.status === 400, 'HTTP ' + adminReplyBad.status);

  // ---- Offline requests: auth required + dispatch/accept/expire
  const offNoAuth = await req('POST', '/offline-requests', { phone: riderPhone, pickup: 'Hay Hydra', dropoff: 'Grande Poste', vehicle_type: 'car', proposed_fare: 700, channel: 'sms' });
  check('offline intake without auth -> 401', offNoAuth.status === 401, 'HTTP ' + offNoAuth.status);
  const offline = await req('POST', '/offline-requests', { phone: riderPhone, pickup: 'Hay Hydra', dropoff: 'Grande Poste', vehicle_type: 'car', proposed_fare: 700, channel: 'sms' }, samira);
  check('offline request stored pending_sms', offline.status === 201 && offline.json.status === 'pending_sms' && offline.json.sms_text === 'KHERJA Hay Hydra > Grande Poste 700 DA', 'HTTP ' + offline.status);
  const offId = offline.json.id;
  const offDispatch = await req('POST', '/offline-requests/' + offId + '/dispatch', {}, admin);
  check('offline dispatch -> dispatched', offDispatch.status === 200 && offDispatch.json.status === 'dispatched', 'HTTP ' + offDispatch.status);
  const offAccept = await req('POST', '/offline-requests/' + offId + '/accept', {}, ahmed);
  check('offline accept -> matched with ride_id', offAccept.status === 200 && offAccept.json.status === 'matched' && !!offAccept.json.ride_id, 'HTTP ' + offAccept.status + ' ' + JSON.stringify(offAccept.json).slice(0, 200));

  // ---- Admin: stats, finance (fixed filter + net), new endpoints, user patch
  const stats = await req('GET', '/admin/stats', null, admin);
  check('GET /admin/stats as admin', stats.status === 200 && typeof stats.json.total_users === 'number', 'HTTP ' + stats.status);
  const forbidden = await req('GET', '/admin/stats', null, samira);
  check('GET /admin/stats as rider -> 403', forbidden.status === 403, 'HTTP ' + forbidden.status);
  const finance = await req('GET', '/admin/finance?from=2026-01-01&to=2026-12-31', null, admin);
  check('admin finance date filter works + net_dzd', finance.status === 200 && typeof finance.json.net_dzd === 'number' && Math.abs(finance.json.net_dzd - (finance.json.gross_dzd - finance.json.commission_dzd)) < 0.01, 'HTTP ' + finance.status + ' ' + JSON.stringify(finance.json));
  const adminGoods = await req('GET', '/admin/goods-deliveries', null, admin);
  check('GET /admin/goods-deliveries', adminGoods.status === 200 && adminGoods.json.total >= 1, 'HTTP ' + adminGoods.status);
  const adminOffline = await req('GET', '/admin/offline-requests', null, admin);
  check('GET /admin/offline-requests', adminOffline.status === 200 && adminOffline.json.total >= 1, 'HTTP ' + adminOffline.status);
  const adminDocs = await req('GET', '/admin/drivers/' + ahmedProfileId + '/documents', null, admin);
  check('GET /admin/drivers/:id/documents', adminDocs.status === 200 && adminDocs.json.data.length === 5, 'HTTP ' + adminDocs.status + ' n=' + (adminDocs.json.data && adminDocs.json.data.length));
  const adminAudit = await req('GET', '/admin/audit', null, admin);
  check('GET /admin/audit', adminAudit.status === 200 && Array.isArray(adminAudit.json.data), 'HTTP ' + adminAudit.status);
  const adminUserBad = await req('PATCH', '/admin/users/' + me.json.id, { status: 'bogus' }, admin);
  check('admin user patch invalid enum -> 400', adminUserBad.status === 400, 'HTTP ' + adminUserBad.status);
  const userPatchBad = await req('PATCH', '/users/me', { language: 'xx' }, samira);
  check('PATCH /users/me invalid language -> 400', userPatchBad.status === 400, 'HTTP ' + userPatchBad.status);
  const docReupload = await req('POST', '/drivers/documents', { type: 'driving_licence', file_url: 'https://example.com/licence2.pdf' }, ahmed);
  check('document re-upload supersedes old row (same id)', docReupload.status === 201 && docReupload.json.id === adminDocs.json.data.find((d) => d.type === 'driving_licence').id, 'HTTP ' + docReupload.status);
  const docBadUrl = await req('POST', '/drivers/documents', { type: 'insurance', file_url: 'not-a-url' }, ahmed);
  check('document upload rejects invalid file_url', docBadUrl.status === 400, 'HTTP ' + docBadUrl.status);
  const privacy = await req('GET', '/privacy?lang=en');
  check('GET /privacy (en)', privacy.status === 200 && privacy.json.lang === 'en' && privacy.json.body.length > 500, 'HTTP ' + privacy.status);
  const privacyDz = await req('GET', '/privacy?lang=dz');
  check('GET /privacy (?lang=dz falls back to ar)', privacyDz.status === 200 && privacyDz.json.lang === 'ar', 'HTTP ' + privacyDz.status + ' lang=' + (privacyDz.json && privacyDz.json.lang));

  // ---- Driver approval flow: no bulk auto-approve, per-document review
  const driverPhone = freshPhone();
  const driverAuth = await login(driverPhone);
  const newDriver = driverAuth.access_token;
  const reg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Toyota', model: 'Corolla', plate_number: 'TEST 123' }, city: 'Algiers', wilaya: 'Alger' }, newDriver);
  check('new driver registers (pending_documents)', reg.status === 201 && reg.json.approval_status === 'pending_documents', 'HTTP ' + reg.status);
  const newProfileId = reg.json.id;
  const approveEarly = await req('POST', '/admin/drivers/' + newProfileId + '/approve', {}, admin);
  check('approve before under_review -> 409', approveEarly.status === 409, 'HTTP ' + approveEarly.status);
  const docTypes = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
  const docIds = [];
  for (const dt of docTypes) {
    const d = await req('POST', '/drivers/documents', { type: dt, file_url: 'https://example.com/' + dt + '.pdf' }, newDriver);
    if (d.status !== 201) { check('upload doc ' + dt, false, 'HTTP ' + d.status); continue; }
    docIds.push(d.json.id);
  }
  check('5 documents uploaded', docIds.length === 5, 'n=' + docIds.length);
  const apprStatus = await req('GET', '/drivers/approval-status', null, newDriver);
  check('driver under_review after 5 docs', apprStatus.json.status === 'under_review', apprStatus.json.status);
  for (const docId of docIds) {
    const rev = await req('POST', '/admin/drivers/' + newProfileId + '/documents/' + docId + '/review', { status: 'approved' }, admin);
    if (rev.status !== 200) check('review doc ' + docId, false, 'HTTP ' + rev.status);
  }
  check('all 5 documents individually approved', docIds.length === 5, '');
  const approve = await req('POST', '/admin/drivers/' + newProfileId + '/approve', {}, admin);
  check('driver approved after 5 approved docs', approve.status === 200 && approve.json.approval_status === 'approved', 'HTTP ' + approve.status);
  const approveAgain = await req('POST', '/admin/drivers/' + newProfileId + '/approve', {}, admin);
  check('re-approve -> 409', approveAgain.status === 409, 'HTTP ' + approveAgain.status);

  // ---- Phase 3: roles & staff permissions ----
  const adminMe = await req('GET', '/users/me', null, admin);
  check('P3 seeded admin is now super_admin', adminMe.status === 200 && adminMe.json.role === 'super_admin', 'role=' + (adminMe.json && adminMe.json.role));
  const superId = adminMe.json.id;
  const staffPhone = freshPhone();
  const staffCreate = await req('POST', '/admin/staff', { phone: staffPhone, full_name: 'Staff Tester', permissions: ['stats.view', 'drivers.view'] }, admin);
  check('P3 super_admin creates staff (201, role admin)', staffCreate.status === 201 && staffCreate.json.role === 'admin' && JSON.stringify(staffCreate.json.permissions) === JSON.stringify(['drivers.view', 'stats.view']), 'HTTP ' + staffCreate.status + ' ' + JSON.stringify(staffCreate.json).slice(0, 200));
  const staffId = staffCreate.json.id;
  const staffDup = await req('POST', '/admin/staff', { phone: staffPhone, full_name: 'Staff Tester', permissions: [] }, admin);
  check('P3 duplicate staff phone -> 409', staffDup.status === 409, 'HTTP ' + staffDup.status);
  const staffBadPerm = await req('POST', '/admin/staff', { phone: freshPhone(), full_name: 'Bad Perm', permissions: ['nope.view'] }, admin);
  check('P3 unknown permission -> 400', staffBadPerm.status === 400, 'HTTP ' + staffBadPerm.status);
  const staffAuth = await login(staffPhone);
  const staff = staffAuth.access_token;
  const staffMe = await req('GET', '/users/me', null, staff);
  check('P3 staff logs in via phone+OTP as admin', staffMe.status === 200 && staffMe.json.role === 'admin', 'HTTP ' + staffMe.status);
  const staffStats = await req('GET', '/admin/stats', null, staff);
  check('P3 staff with stats.view reads stats', staffStats.status === 200, 'HTTP ' + staffStats.status);
  const staffDrivers = await req('GET', '/admin/drivers', null, staff);
  check('P3 staff with drivers.view lists drivers', staffDrivers.status === 200, 'HTTP ' + staffDrivers.status);
  const staffFinance = await req('GET', '/admin/finance', null, staff);
  check('P3 staff without finance.view -> 403 on finance', staffFinance.status === 403, 'HTTP ' + staffFinance.status);
  const staffAudit = await req('GET', '/admin/audit', null, staff);
  check('P3 staff without audit.view -> 403 on audit', staffAudit.status === 403, 'HTTP ' + staffAudit.status);
  const staffPricing = await req('PATCH', '/admin/config', { base_fare_car_dzd: 999 }, staff);
  check('P3 staff pricing change -> 403', staffPricing.status === 403, 'HTTP ' + staffPricing.status);
  const cfgAfterStaff = await req('GET', '/admin/config', null, admin);
  check('P3 pricing unchanged after staff 403', cfgAfterStaff.json.base_fare_car_dzd === 250, 'base=' + cfgAfterStaff.json.base_fare_car_dzd);
  const staffNonPricing = await req('PATCH', '/admin/config', { support_phone: '+21323000001' }, staff);
  check('P3 staff without config.edit cannot edit non-pricing config -> 403', staffNonPricing.status === 403, 'HTTP ' + staffNonPricing.status);
  const staffApprove = await req('POST', '/admin/drivers/' + newProfileId + '/approve', {}, staff);
  check('P3 staff without drivers.approve -> 403 on driver approve', staffApprove.status === 403, 'HTTP ' + staffApprove.status);
  // Self-escalation attempts (all must be 403).
  const selfRole = await req('PATCH', '/admin/users/' + staffId, { role: 'super_admin' }, staff);
  check('P3 self-escalation via PATCH /admin/users -> 403', selfRole.status === 403, 'HTTP ' + selfRole.status);
  const selfPerms = await req('PATCH', '/admin/staff/' + staffId + '/permissions', { permissions: ['config.edit'] }, staff);
  check('P3 self-escalation via PATCH /admin/staff permissions -> 403', selfPerms.status === 403, 'HTTP ' + selfPerms.status);
  const staffCreateByStaff = await req('POST', '/admin/staff', { phone: freshPhone(), full_name: 'Nope', permissions: [] }, staff);
  check('P3 staff cannot create staff -> 403', staffCreateByStaff.status === 403, 'HTTP ' + staffCreateByStaff.status);
  const riderCreateStaff = await req('POST', '/admin/staff', { phone: freshPhone(), full_name: 'Nope', permissions: [] }, samira);
  check('P3 rider cannot create staff -> 403', riderCreateStaff.status === 403, 'HTTP ' + riderCreateStaff.status);
  // Digital payment confirm: staff 403, super_admin 200.
  const goods2 = await req('POST', '/goods-deliveries', { category: 'food', pickup_address: 'Hay Hydra', dropoff_address: 'Grande Poste', description: 'P3 test', fare: 500, payment_method: 'digital' }, samira);
  const goodsPay2 = await req('POST', '/payments', { reference_type: 'goods_delivery', reference_id: goods2.json.id, amount_dzd: 500, method: 'digital' }, samira);
  const staffPayConfirm = await req('POST', '/admin/payments/' + goodsPay2.json.id + '/confirm', { provider_reference: 'p3-staff' }, staff);
  check('P3 staff payment confirm -> 403', staffPayConfirm.status === 403, 'HTTP ' + staffPayConfirm.status);
  const superPayConfirm = await req('POST', '/admin/payments/' + goodsPay2.json.id + '/confirm', { provider_reference: 'p3-super' }, admin);
  check('P3 super_admin payment confirm -> 200 paid', superPayConfirm.status === 200 && superPayConfirm.json.status === 'paid', 'HTTP ' + superPayConfirm.status);
  // Last-super-admin guard.
  const demoteLast = await req('PATCH', '/admin/users/' + superId, { role: 'rider' }, admin);
  check('P3 demoting last super_admin -> 409', demoteLast.status === 409, 'HTTP ' + demoteLast.status);
  const suspendLast = await req('PATCH', '/admin/users/' + superId, { status: 'suspended' }, admin);
  check('P3 suspending last super_admin -> 409', suspendLast.status === 409, 'HTTP ' + suspendLast.status);
  const adminMeAfter = await req('GET', '/users/me', null, admin);
  check('P3 super_admin still super_admin after guard', adminMeAfter.json.role === 'super_admin', 'role=' + adminMeAfter.json.role);
  // Staff permission update grants access; suspend/reactivate works.
  const permUpdate = await req('PATCH', '/admin/staff/' + staffId + '/permissions', { permissions: ['stats.view', 'drivers.view', 'finance.view', 'config.edit'] }, admin);
  check('P3 super_admin updates staff permissions', permUpdate.status === 200 && permUpdate.json.permissions.includes('finance.view'), 'HTTP ' + permUpdate.status);
  const staffFinance2 = await req('GET', '/admin/finance', null, staff);
  check('P3 staff with finance.view now reads finance', staffFinance2.status === 200, 'HTTP ' + staffFinance2.status);
  const staffCfgEdit = await req('PATCH', '/admin/config', { support_phone: '+21323000001' }, staff);
  check('P3 staff with config.edit edits non-pricing config', staffCfgEdit.status === 200 && staffCfgEdit.json.support_phone === '+21323000001', 'HTTP ' + staffCfgEdit.status);
  const staffPricing2 = await req('PATCH', '/admin/config', { commission_rate: 0.2 }, staff);
  check('P3 staff with config.edit still cannot change pricing -> 403', staffPricing2.status === 403, 'HTTP ' + staffPricing2.status);
  const cfgRestore = await req('PATCH', '/admin/config', { support_phone: '+21323000000', base_fare_car_dzd: 250 }, admin);
  check('P3 super_admin restores config (pricing + support phone)', cfgRestore.status === 200 && cfgRestore.json.support_phone === '+21323000000' && cfgRestore.json.base_fare_car_dzd === 250, 'HTTP ' + cfgRestore.status);
  const staffList = await req('GET', '/admin/staff', null, admin);
  check('P3 super_admin lists staff incl new staff', staffList.status === 200 && staffList.json.data.some((u) => u.id === staffId), 'HTTP ' + staffList.status);
  const staffListByStaff = await req('GET', '/admin/staff', null, staff);
  check('P3 staff cannot list staff -> 403', staffListByStaff.status === 403, 'HTTP ' + staffListByStaff.status);
  const suspendStaff = await req('PATCH', '/admin/staff/' + staffId + '/suspend', {}, admin);
  check('P3 super_admin suspends staff', suspendStaff.status === 200 && suspendStaff.json.status === 'suspended', 'HTTP ' + suspendStaff.status);
  const suspendedMe = await req('GET', '/users/me', null, staff);
  check('P3 suspended staff token -> 401', suspendedMe.status === 401, 'HTTP ' + suspendedMe.status);
  const reactivateStaff = await req('PATCH', '/admin/staff/' + staffId + '/reactivate', {}, admin);
  check('P3 super_admin reactivates staff', reactivateStaff.status === 200 && reactivateStaff.json.status === 'active', 'HTTP ' + reactivateStaff.status);
  const reactivatedMe = await req('GET', '/users/me', null, staff);
  check('P3 reactivated staff token works again', reactivatedMe.status === 200, 'HTTP ' + reactivatedMe.status);
  // Audit trail: both logs record the actions.
  const auditStaff = await req('GET', '/admin/audit?action=staff_created&admin_user_id=' + superId, null, admin);
  check('P3 audit_log has staff_created (filtered)', auditStaff.status === 200 && auditStaff.json.data.some((a) => a.action === 'staff_created'), 'HTTP ' + auditStaff.status + ' total=' + (auditStaff.json && auditStaff.json.total));
  check('P3 admin_actions has staff_created (filtered)', auditStaff.status === 200 && Array.isArray(auditStaff.json.admin_actions) && auditStaff.json.admin_actions.some((a) => a.action === 'staff_created'), 'admin_actions_total=' + (auditStaff.json && auditStaff.json.admin_actions_total));
  const auditPay = await req('GET', '/admin/audit?action=payment_confirmed', null, admin);
  check('P3 both logs record payment_confirmed', auditPay.status === 200 && auditPay.json.data.some((a) => a.action === 'payment_confirmed') && auditPay.json.admin_actions.some((a) => a.action === 'payment_confirmed'), 'HTTP ' + auditPay.status);
  const auditConfig = await req('GET', '/admin/audit?action=config_updated', null, admin);
  check('P3 both logs record config_updated', auditConfig.status === 200 && auditConfig.json.data.some((a) => a.action === 'config_updated') && auditConfig.json.admin_actions.some((a) => a.action === 'config_updated'), 'HTTP ' + auditConfig.status);

  // ---- Phase 5: external-service providers (defaults = pre-Phase-5 behaviour)
  const health2 = await fetch(B.replace(/\/api\/v1$/, '') + '/health').then((r) => r.json()).catch(() => null);
  check('P5 health reports provider status (no secrets)', health2 && health2.providers
    && health2.providers.sms.provider === 'log' && health2.providers.sms.configured === true
    && health2.providers.payments.provider === 'manual' && health2.providers.push.provider === 'log'
    && health2.providers.maps.provider === 'haversine' && health2.providers.maps.configured === true,
    JSON.stringify(health2 && health2.providers));
  // Digital payment with the default manual provider: still 201 pending,
  // checkout_url null (no provider invented, no charge).
  const ridePay = await req('POST', '/rides', {
    pickup: { address_text: 'Hay Hydra, Algiers' }, dropoff: { address_text: 'Grande Poste, Algiers' },
    vehicle_type: 'car', payment_method: 'digital',
  }, samira);
  const pay5 = await req('POST', '/payments', { reference_type: 'ride', reference_id: ridePay.json.id, amount_dzd: ridePay.json.fare_dzd, method: 'digital' }, samira);
  check('P5 digital payment with manual provider -> 201 pending, checkout_url null', pay5.status === 201 && pay5.json.status === 'pending' && pay5.json.checkout_url === null, 'HTTP ' + pay5.status + ' ' + JSON.stringify(pay5.json).slice(0, 200));
  // Webhook without a configured secret must refuse everything (503), never
  // trust an unsigned body — and never 500.
  const whNoSecret = await req('POST', '/payments/webhook', { provider_reference: 'ord_x', status: 'paid' });
  check('P5 webhook without PAYMENTS_WEBHOOK_SECRET -> 503 WEBHOOK_NOT_CONFIGURED', whNoSecret.status === 503 && whNoSecret.json.code === 'WEBHOOK_NOT_CONFIGURED', 'HTTP ' + whNoSecret.status);
  // Offline intake still works through the SMS interface (log provider).
  const off5 = await req('POST', '/offline-requests', { phone: riderPhone, pickup: 'Hay Hydra', dropoff: 'Grande Poste', vehicle_type: 'car', proposed_fare: 700, channel: 'sms' }, samira);
  check('P5 offline intake still 201 pending_sms via sms interface', off5.status === 201 && off5.json.status === 'pending_sms', 'HTTP ' + off5.status);
  // Estimate with coordinates still returns a haversine-based distance.
  const est5 = await req('POST', '/rides/estimate', { pickup: { address_text: 'Hay Hydra', latitude: 36.745, longitude: 3.05 }, dropoff: { address_text: 'Grande Poste', latitude: 36.771, longitude: 3.059 } }, samira);
  check('P5 estimate with coords uses maps interface (~3.0 km)', est5.status === 200 && est5.json.estimates[0].distance_km !== null && est5.json.estimates[0].distance_km > 2.9 && est5.json.estimates[0].distance_km < 3.1, 'HTTP ' + est5.status + ' ' + JSON.stringify(est5.json).slice(0, 200));

  // ---- Account deletion (fresh user, OTP re-check)
  const delPhone = freshPhone();
  const delAuth = await login(delPhone);
  await req('POST', '/auth/phone/send-otp', { phone: delPhone, purpose: 'login' });
  const del = await req('DELETE', '/users/me', { otp: '1234' }, delAuth.access_token);
  check('account deletion with OTP', del.status === 200 && del.json.deleted === true, 'HTTP ' + del.status + ' ' + JSON.stringify(del.json));
  const afterDel = await req('GET', '/users/me', null, delAuth.access_token);
  check('deleted account token rejected', afterDel.status === 401, 'HTTP ' + afterDel.status);

  console.log('PASSED ' + passes + ' / ' + (passes + failures));
  console.log(failures === 0 ? 'SMOKE TEST: ALL PASS' : 'SMOKE TEST: ' + failures + ' FAILURE(S)');
  process.exit(failures === 0 ? 0 : 1);
})().catch((e) => { console.error('SMOKE TEST ERROR', e); process.exit(1); });
