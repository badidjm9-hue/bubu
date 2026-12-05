// Women-driver option tests. Server: DEMO_OTP=true KHERJA_DB=<file> node server.js; same KHERJA_DB here.
//   KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v3.db node test-gender.js
'use strict';
const { makeChecker, req, phone, login, adminLogin, makeDriver, rawDb } = require('./test-v2-util');
const { check, done } = makeChecker('GENDER / WOMEN-DRIVER TESTS');
const PICK = { address_text: 'Hay Hydra', latitude: 36.75, longitude: 3.05 };
const DROP = { address_text: 'Grande Poste', latitude: 36.77, longitude: 3.06 };
const rideBody = (extra) => ({ pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', ...(extra || {}) });
const parcelBody = (extra) => ({ pickup: PICK, dropoff: DROP, recipient_name: 'Amina', recipient_phone: '+213555111222', size: 'small', ...(extra || {}) });
const goodsBody = (extra) => ({ pickup_address: 'Hydra', dropoff_address: 'Poste', pickup: PICK, dropoff: DROP, category: 'parcel', ...(extra || {}) });
(async () => {
  const admin = await adminLogin();
  const verify = (pid, extra) => req('PATCH', '/admin/drivers/' + pid + '/gender', { verified: true, ...(extra || {}) }, admin);
  const queueIds = async (d) => { const r = await req('GET', '/drivers/requests?page_size=100', null, d.token); return r.status === 200 ? r.json.data.map((x) => x.id) : []; };

  // ---- profile gender
  const p1 = await login(phone());
  check('new user: gender null, privacy_consent null', p1.user.gender === null && p1.user.privacy_consent === null, JSON.stringify(p1.user));
  let r = await req('PATCH', '/users/me', { gender: 'robot' }, p1.token);
  check('invalid gender -> 400', r.status === 400);
  r = await req('PATCH', '/users/me', { gender: 'male' }, p1.token);
  check('PATCH gender male -> own profile shows it', r.status === 200 && r.json.gender === 'male');
  r = await req('PATCH', '/users/me', { gender: 'unspecified' }, p1.token);
  check('gender unspecified accepted', r.status === 200 && r.json.gender === 'unspecified');
  r = await req('PATCH', '/users/me', { gender: null }, p1.token);
  check('gender null clears', r.status === 200 && r.json.gender === null);

  // ---- who may set prefer_female_driver
  const male = await login(phone()); await req('PATCH', '/users/me', { gender: 'male' }, male.token);
  const unsp = await login(phone()); await req('PATCH', '/users/me', { gender: 'unspecified' }, unsp.token);
  const none = await login(phone());
  for (const [n, u] of [['male', male], ['unspecified', unsp], ['no gender', none]]) {
    r = await req('POST', '/rides', rideBody({ prefer_female_driver: true }), u.token);
    check('ride prefer_female_driver by ' + n + ' passenger -> 403 WOMEN_DRIVER_NOT_ALLOWED', r.status === 403 && r.json.code === 'WOMEN_DRIVER_NOT_ALLOWED', r.status + ' ' + (r.json && r.json.code));
  }
  r = await req('POST', '/parcels', parcelBody({ prefer_female_driver: true }), male.token);
  check('parcel flag by male -> 403', r.status === 403 && r.json.code === 'WOMEN_DRIVER_NOT_ALLOWED');
  r = await req('POST', '/goods-deliveries', goodsBody({ prefer_female_driver: true }), male.token);
  check('goods flag by male -> 403', r.status === 403);
  const fem = await login(phone());
  await req('PATCH', '/users/me', { gender: 'female' }, fem.token);
  r = await req('POST', '/rides', rideBody({ prefer_female_driver: 'yes' }), fem.token);
  check('non-boolean flag -> 400', r.status === 400);
  r = await req('POST', '/rides', rideBody({ prefer_female_driver: false }), male.token);
  check('flag=false by a male passenger is fine (nothing changes)', r.status === 201 && r.json.prefer_female_driver === false);

  // ---- drivers: D1 plain, D2 female self-declared (unverified), D3 female verified, D4 male
  const D1 = await makeDriver(admin), D2 = await makeDriver(admin), D3 = await makeDriver(admin), D4 = await makeDriver(admin);
  await req('PATCH', '/users/me', { gender: 'female' }, D2.token);
  await req('PATCH', '/users/me', { gender: 'female' }, D3.token);
  await req('PATCH', '/users/me', { gender: 'male' }, D4.token);
  r = await req('GET', '/drivers/me', null, D2.token);
  check('driver sees own gender + not verified + not eligible', r.json.gender === 'female' && r.json.gender_verified === false && r.json.women_driver_eligible === false);
  r = await verify(D4.pid);
  check('admin cannot verify a male driver -> 409', r.status === 409);
  r = await verify(D3.pid);
  check('admin verifies female driver D3 -> eligible', r.status === 200 && r.json.gender_verified === true && r.json.women_driver_eligible === true, r.status + JSON.stringify(r.json).slice(0, 120));
  // driver whose documents are not approved
  const raw = await login(phone());
  const reg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Kia', model: 'Rio', plate_number: 'G-1' } }, raw.token);
  await req('PATCH', '/users/me', { gender: 'female' }, raw.token);
  r = await verify(reg.json.id);
  check('verify without approved national_id/profile_photo -> 409 DOCUMENTS_NOT_APPROVED', r.status === 409 && r.json.code === 'DOCUMENTS_NOT_APPROVED', r.status + ' ' + (r.json && r.json.code));
  r = await req('PATCH', '/admin/drivers/' + D3.pid + '/gender', { verified: true }, D3.token);
  check('a driver cannot verify himself -> 403', r.status === 403);
  r = await req('PATCH', '/admin/drivers/' + D3.pid + '/gender', { verified: 'yes' }, admin);
  check('verified must be boolean -> 400', r.status === 400);

  // ---- women-only ride: visibility, direct accept
  const w1 = await req('POST', '/rides', rideBody({ prefer_female_driver: true }), fem.token);
  check('female passenger creates women-only ride', w1.status === 201 && w1.json.prefer_female_driver === true, w1.status);
  const plain = await req('POST', '/rides', rideBody(), fem.token);
  const q = [await queueIds(D1), await queueIds(D2), await queueIds(D3), await queueIds(D4)];
  check('verified woman D3 sees the women-only ride', q[2].includes(w1.json.id));
  check('plain D1 / unverified-female D2 / male D4 do NOT see it', !q[0].includes(w1.json.id) && !q[1].includes(w1.json.id) && !q[3].includes(w1.json.id));
  check('flag off: the normal ride is visible to everyone', q.every((l) => l.includes(plain.json.id)));
  for (const [n, d] of [['plain', D1], ['unverified female', D2], ['male', D4]]) {
    r = await req('POST', '/drivers/requests/' + w1.json.id + '/accept', {}, d.token);
    check('direct accept by ' + n + ' driver -> 403 WOMEN_ONLY_REQUEST', r.status === 403 && r.json.code === 'WOMEN_ONLY_REQUEST', r.status + ' ' + (r.json && r.json.code));
  }
  const rideRaw = await req('GET', '/rides/' + w1.json.id, null, fem.token);
  check('ride still open after rejected accepts', ['searching', 'offered', 'counter_offered'].includes(rideRaw.json.status));
  const seen = await req('GET', '/drivers/requests', null, D3.token);
  check('the driver sees the request is women-only but NOT the passenger gender field', JSON.stringify(seen.json).includes('"prefer_female_driver":true') && !JSON.stringify(seen.json.data).includes('"gender"'));

  // ---- negotiation interplay
  for (const [n, d] of [['plain', D1], ['unverified female', D2], ['male', D4]]) {
    r = await req('POST', '/rides/' + w1.json.id + '/driver-offers', { fare_dzd: 700 }, d.token);
    check('negotiation: ' + n + ' driver opens thread -> 403 WOMEN_ONLY_REQUEST', r.status === 403 && r.json.code === 'WOMEN_ONLY_REQUEST', r.status + ' ' + (r.json && r.json.code));
  }
  r = await req('POST', '/rides/' + w1.json.id + '/counter-offer', { counter_fare: 700 }, D1.token);
  check('legacy counter-offer by plain driver -> 403', r.status === 403 && r.json.code === 'WOMEN_ONLY_REQUEST', r.status + ' ' + (r.json && r.json.code));
  const off = await req('POST', '/rides/' + w1.json.id + '/driver-offers', {}, D3.token);
  check('verified woman opens negotiation thread', off.status === 201, off.status);
  const conf = await req('POST', '/driver-offers/' + off.json.id + '/accept', {}, fem.token);
  check('passenger confirms the woman driver -> ride accepted + trip', conf.status === 200 && conf.json.ride && conf.json.ride.status === 'accepted', conf.status);
  // a driver who lost verification between offer and confirmation cannot be confirmed
  const w2 = await req('POST', '/rides/' + (await req('POST', '/rides', rideBody({ prefer_female_driver: true }), fem.token)).json.id + '/driver-offers', {}, D3.token);
  await req('PATCH', '/users/me', { gender: 'male' }, D3.token); // drops verification
  r = await req('POST', '/driver-offers/' + w2.json.id + '/accept', {}, fem.token);
  check('verification dropped before confirmation -> passenger cannot confirm that driver (403)', r.status === 403 && r.json.code === 'WOMEN_ONLY_REQUEST', r.status + ' ' + (r.json && r.json.code));
  await req('PATCH', '/users/me', { gender: 'female' }, D3.token);
  r = await req('GET', '/drivers/me', null, D3.token);
  check('changing gender reset the verification (needs staff review again)', r.json.gender_verified === false);
  check('and the driver no longer sees women-only requests', !(await queueIds(D3)).includes((await req('POST', '/rides', rideBody({ prefer_female_driver: true }), fem.token)).json.id));
  await verify(D3.pid);

  // ---- parcels / goods
  const wp = await req('POST', '/parcels', parcelBody({ prefer_female_driver: true }), fem.token);
  const wg = await req('POST', '/goods-deliveries', goodsBody({ prefer_female_driver: true }), fem.token);
  check('women-only parcel + goods created', wp.status === 201 && wp.json.prefer_female_driver === true && wg.status === 201 && wg.json.prefer_female_driver === true);
  const qq = [await queueIds(D1), await queueIds(D3)];
  check('parcel/goods only in the verified woman queue', !qq[0].includes(wp.json.id) && !qq[0].includes(wg.json.id) && qq[1].includes(wp.json.id) && qq[1].includes(wg.json.id));
  r = await req('POST', '/drivers/requests/' + wp.json.id + '/accept', {}, D1.token);
  check('plain driver accepting the women-only parcel -> 403', r.status === 403 && r.json.code === 'WOMEN_ONLY_REQUEST');
  r = await req('POST', '/parcels/' + wp.json.id + '/assign', { driver_id: D1.pid }, admin);
  check('admin assign of women-only parcel to a plain driver -> 409 WOMEN_ONLY_REQUEST', r.status === 409 && r.json.code === 'WOMEN_ONLY_REQUEST', r.status + ' ' + (r.json && r.json.code));
  r = await req('POST', '/goods-deliveries/' + wg.json.id + '/assign', { driver_id: D4.pid }, admin);
  check('admin assign of women-only goods to a male driver -> 409', r.status === 409 && r.json.code === 'WOMEN_ONLY_REQUEST');
  r = await req('POST', '/parcels/' + wp.json.id + '/assign', { driver_id: D3.pid }, admin);
  check('admin assign of women-only parcel to the verified woman -> 200', r.status === 200, r.status);
  r = await req('POST', '/drivers/requests/' + wg.json.id + '/accept', {}, D3.token);
  check('verified woman accepts the women-only goods delivery', r.status === 200, r.status);

  // ---- nearby counts
  r = await req('GET', '/drivers/nearby-count?latitude=36.75&longitude=3.05&prefer_female_driver=true', null, male.token);
  check('nearby-count women_only by a male passenger -> 403', r.status === 403);
  const all = await req('GET', '/drivers/nearby-count?latitude=36.75&longitude=3.05&vehicle_type=car', null, fem.token);
  const women = await req('GET', '/drivers/nearby-count?latitude=36.75&longitude=3.05&vehicle_type=car&prefer_female_driver=true', null, fem.token);
  check('nearby-count: women-only counts exactly the verified woman online (1), all counts every online driver', women.status === 200 && women.json.count === 1 && women.json.women_only === true && all.json.count >= 4 && all.json.count > women.json.count, JSON.stringify([all.json, women.json]));
  r = await req('GET', '/drivers/nearby-count?latitude=0&longitude=0', null, fem.token);
  check('nearby-count far away -> 0', r.status === 200 && r.json.count === 0);

  // ---- privacy of gender + audit
  const adminView = await req('GET', '/admin/users/' + fem.user.id, null, admin);
  check('admin user view shows gender', adminView.status === 200 && adminView.json.gender === 'female');
  const rideForDriver = await req('GET', '/rides/' + off.json.ride_id, null, D3.token);
  check('driver reading the ride does not see the passenger gender', rideForDriver.status === 200 && !JSON.stringify(rideForDriver.json).includes('"gender"'), JSON.stringify(rideForDriver.json.rider).slice(0, 160));
  const db = rawDb();
  const aud = db.prepare("SELECT COUNT(*) AS c FROM audit_log WHERE action IN ('gender_changed','driver_gender_review')").get().c;
  db.close();
  check('gender changes and staff reviews are in the audit log', aud >= 6, 'rows=' + aud);
  const outsider = await login(phone());
  r = await req('PATCH', '/admin/drivers/' + D1.pid + '/gender', { verified: true }, outsider.token);
  check('non-staff cannot use the staff gender endpoint -> 403', r.status === 403);
  done();
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
