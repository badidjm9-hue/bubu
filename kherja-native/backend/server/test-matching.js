// Driver matching: the feed's search area and its order.
//   KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v3.db node test-matching.js
//
// The feed used to read every open request in the country, measure each one, and then sort by who
// asked last — so a driver in Algiers was shown a ride in Oran, and a pickup four minutes away sat
// under one that had just been created across town. It now searches a box around the driver and
// orders by how long the pickup takes to reach.
//
// A request lives 120 s, so every group creates its rides immediately before it reads the feed.
'use strict';
const { makeChecker, req, phone, login, adminLogin, makeDriver } = require('./test-v2-util');
const { check, done } = makeChecker('DRIVER MATCHING TESTS');

// The driver from makeDriver is online at 36.75 / 3.05 (Algiers).
const NEAR = { address_text: 'Hay Hydra', latitude: 36.77, longitude: 3.06 };        // ~2.4 km
const MID = { address_text: 'Bab Ezzouar', latitude: 36.72, longitude: 3.18 };       // ~12 km
const FAR = { address_text: 'Oran', latitude: 35.70, longitude: -0.63 };             // ~360 km
const DROP = { address_text: 'Grande Poste', latitude: 36.79, longitude: 3.07 };
// No proposed_fare: the server's own estimate is used, so the same helper works for a 2 km ride and a 360 km one.
const ride = (pickup) => ({ pickup, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash' });

(async () => {
  const admin = await adminLogin();
  const drv = await makeDriver(admin);
  const feed = async (token) => (await req('GET', '/drivers/requests?page_size=100', null, token || drv.token)).json.data.filter((x) => x.kind === 'ride');
  // One rider per ride: a passenger may only have one open request at a time.
  const open = async (pickup) => {
    const p = await login(phone());
    const r = await req('POST', '/rides', ride(pickup), p.token);
    if (r.status !== 201) throw new Error('ride create failed ' + r.status + ' ' + JSON.stringify(r.json));
    return r.json.id;
  };

  // ---- 1. another city is not this driver's problem, and nearest comes first
  const farId = await open(FAR);
  const midId = await open(MID);
  const nearId = await open(NEAR);
  const rows = await feed();
  const ids = rows.map((x) => x.id);
  check('a ride 360 km away is not in the feed', !ids.includes(farId), JSON.stringify(ids.slice(0, 4)));
  const iNear = ids.indexOf(nearId), iMid = ids.indexOf(midId);
  check('the newer ride 12 km away sits under the older one 2 km away (ordered by time to the pickup)',
    iNear >= 0 && iMid >= 0 && iNear < iMid, 'near@' + iNear + ' mid@' + iMid);
  check('every measurable ride carries the distance and the minutes it is ordered by',
    rows.filter((x) => x.id === nearId || x.id === midId).every((x) => typeof x.distance_to_pickup_km === 'number' && typeof x.eta_minutes === 'number'));

  // ---- 2. a request we cannot place is kept, at the end
  const blindRider = await login(phone());
  const blind = await req('POST', '/rides', { pickup: { address_text: 'Somewhere' }, dropoff: { address_text: 'Else' }, vehicle_type: 'car', payment_method: 'cash' }, blindRider.token);
  const near2 = await open(NEAR);
  const rows2 = await feed();
  const ids2 = rows2.map((x) => x.id);
  const iBlind = ids2.indexOf(blind.json.id), iNear2 = ids2.indexOf(near2);
  check('a ride with no pickup coordinates is still offered, below the ones we can measure',
    iNear2 >= 0 && iBlind > iNear2, 'near@' + iNear2 + ' blind@' + iBlind);
  check('and its distance and minutes stay null instead of being invented',
    !!rows2[iBlind] && rows2[iBlind].eta_minutes === null && rows2[iBlind].distance_to_pickup_km === null);

  // ---- 3. the rings follow the driver, not the city
  const drv2 = await makeDriver(admin);
  await req('POST', '/drivers/online', { latitude: FAR.latitude, longitude: FAR.longitude }, drv2.token);
  const farId2 = await open(FAR);
  const nearId2 = await open(NEAR);
  const oranIds = (await feed(drv2.token)).map((x) => x.id);
  check('a driver standing in Oran is offered the Oran ride and not the Algiers one',
    oranIds.includes(farId2) && !oranIds.includes(nearId2), JSON.stringify(oranIds.slice(0, 4)));
  const algiersIds = (await feed()).map((x) => x.id);
  check('and the Algiers driver sees the mirror image of that',
    algiersIds.includes(nearId2) && !algiersIds.includes(farId2), JSON.stringify(algiersIds.slice(0, 4)));

  done();
})();
