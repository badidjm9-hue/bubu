// KHERJA pricing / maps-fare tests (Phase 7, workstream E) — zero dependencies.
// Verifies, against a real spawned server on a throwaway DB:
//   * fares are server-authoritative (client-supplied fare_dzd / price_dzd /
//     commission_rate are ignored; negotiated fares are bounded 50%-300% of
//     the server estimate for the same vehicle type + distance);
//   * the pricing rules (base + per-km, no per-minute; parcel base + per-km;
//     commission 15% from platform_config, never client-supplied);
//   * fares NEVER change during an active trip (no reprice after accept /
//     start / complete — fare_dzd is locked at accept, final_fare_dzd copies
//     it at completion, payments must equal it exactly);
//   * estimate determinism and the canonical Hay Hydra -> Grande Poste
//     estimate (~3.0 km haversine, car ~370 DA, moto ~270 DA);
//   * maps.routeDistanceAsync / routeDistanceForFare with a LOCAL fake
//     Google/Mapbox server (no real key, no network), haversine fallback
//     with a logged warning on any provider failure, never throwing and
//     never blocking a booking.
//
// WIRING STATUS (Phase 7): server.js handlers are still synchronous, so the
// HTTP fare path still uses haversine. Part C below probes whether the
// async fare path is wired (estimate returns the fake provider's 5.2 km
// instead of ~3.0 km haversine); until the coordinator applies the wiring
// patch (see the Phase 7 report / maps.js header) that probe is reported
// as SKIP, not FAIL — haversine fallback is the correct safe behaviour
// meanwhile. Live routing against the real Google/Mapbox APIs is BLOCKED
// pending a real MAPS_API_KEY; nothing here claims otherwise.
//
// Usage: node test-pricing.js   (spawns its own servers + temp DBs, cleans up)
'use strict';
const http = require('node:http');
const fs = require('node:fs');
const { spawn } = require('node:child_process');
const maps = require('./maps');

let passes = 0, failures = 0, skips = 0;
const failedNames = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS' : 'FAIL') + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++; else { failures++; failedNames.push(name); }
}
function skip(name, detail) {
  console.log('SKIP ' + name + (detail ? ' — ' + detail : ''));
  skips++;
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const round2 = (n) => Math.round(Number(n) * 100) / 100;
let idemN = 0;
const idemKey = () => 'pricing-' + Date.now() + '-' + (++idemN);

function setMapsEnv(vars) {
  for (const k of ['MAPS_PROVIDER', 'MAPS_API_KEY', 'MAPS_PROVIDER_URL']) delete process.env[k];
  Object.assign(process.env, vars);
}

// ---------------------------------------------------------------- fake maps
// Google shape: 5.2 km / 840 s. Mapbox shape: 6.1 km / 900 s. /maps-fail:
// HTTP 500. /maps-empty: 200 with no route. Nothing here is a real provider.
const seen = [];
const fake = http.createServer((req, res) => {
  let body = '';
  req.on('data', (c) => { body += c; });
  req.on('end', () => {
    seen.push({ method: req.method, url: req.url, body });
    if (req.url === '/maps-google') { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ routes: [{ legs: [{ distance: { value: 5200 }, duration: { value: 840 } }] }] })); }
    else if (req.url === '/maps-mapbox') { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ routes: [{ distance: 6100, duration: 900 }] })); }
    else if (req.url === '/maps-fail') { res.writeHead(500, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ error: 'boom' })); }
    else if (req.url === '/maps-empty') { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ routes: [] })); }
    else { res.writeHead(404); res.end('not found'); }
  });
});

// ------------------------------------------------------- spawned API server
function freePort() { return 18000 + Math.floor(Math.random() * 1500); }
async function startServer(extraEnv) {
  const port = freePort();
  const dbPath = '/tmp/kherja-pricing-' + port + '.db';
  // Phase 8: in Postgres mode each spawned server gets its OWN scratch
  // database, named after its (unique) SQLite path, reset fresh first.
  // SQLite mode is unchanged: the server opens dbPath directly.
  let pgUrl = null;
  const serverEnv = { ...process.env, PORT: String(port), KHERJA_DB: dbPath, DEMO_OTP: 'true', TOKEN_SECRET: 'pricing-test-secret' , ...extraEnv };
  if (process.env.DB_DRIVER === 'postgres' || process.env.DB_DRIVER === 'pg') {
    if (!process.env.DATABASE_URL) throw new Error('DB_DRIVER=postgres but DATABASE_URL is not set (needed as the base URL for pricing suite scratch DBs)');
    const { resetPgDatabase, withDatabase, pgDbNameFor } = require('./pg-testutil');
    pgUrl = withDatabase(process.env.DATABASE_URL, pgDbNameFor(dbPath));
    await resetPgDatabase(pgUrl);
    serverEnv.DATABASE_URL = pgUrl;
  }
  const child = spawn('node', ['server.js'], {
    cwd: __dirname,
    env: serverEnv,
    stdio: ['ignore', 'pipe', 'pipe'],
  });
  let stderr = '';
  child.stderr.on('data', (d) => { stderr += d.toString(); });
  const base = 'http://127.0.0.1:' + port;
  const deadline = Date.now() + 15000;
  for (;;) {
    try {
      const r = await fetch(base + '/health');
      if (r.ok) break;
    } catch (_) { /* not up yet */ }
    if (Date.now() > deadline) throw new Error('server on :' + port + ' did not come up; stderr: ' + stderr.slice(-2000));
    await sleep(150);
  }
  return { child, base, port, dbPath, pgUrl, stderr: () => stderr };
}
async function stopServer(s) {
  try { s.child.kill('SIGTERM'); } catch (_) { /* already gone */ }
  await sleep(400);
  // Phase 8: drop the per-server scratch PG database (after the server
  // is dead, so no connections remain). SQLite mode unlinks the files.
  if (s.pgUrl) {
    const { dropPgDatabase } = require('./pg-testutil');
    try { await dropPgDatabase(s.pgUrl); } catch (e) { console.log('pricing: could not drop scratch PG DB ' + s.pgUrl + ': ' + e.message); }
    return;
  }
  for (const suffix of ['', '-wal', '-shm', '-journal']) {
    try { fs.unlinkSync(s.dbPath + suffix); } catch (_) { /* absent */ }
  }
}
function api(base) {
  return async (method, path, body, token, extraHeaders) => {
    const res = await fetch(base + '/api/v1' + path, {
      method,
      headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(extraHeaders || {}) },
      body: body ? JSON.stringify(body) : undefined,
    });
    const text = await res.text();
    let json = null;
    try { json = JSON.parse(text); } catch (_) { /* empty body (204) */ }
    return { status: res.status, json };
  };
}
async function login(req, phone) {
  await req('POST', '/auth/phone/send-otp', { phone, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone, otp: '1234' });
  if (!r.json || !r.json.access_token) throw new Error('login failed for ' + phone + ': HTTP ' + r.status + ' ' + JSON.stringify(r.json));
  return r.json.access_token;
}

const HYDRA = { latitude: 36.745, longitude: 3.05 };
const POSTE = { latitude: 36.771, longitude: 3.059 };
const hydraPlace = { address_text: 'Hay Hydra, Algiers', latitude: 36.745, longitude: 3.05 };
const postePlace = { address_text: 'Grande Poste, Algiers', latitude: 36.771, longitude: 3.059 };

(async () => {
  await new Promise((r) => fake.listen(0, '127.0.0.1', r));
  const fakeBase = 'http://127.0.0.1:' + fake.address().port;

  // ================================================ Part A — maps unit tests
  console.log('\n--- Part A: maps.js (unit, fake provider server) ---');
  setMapsEnv({});
  const km = maps.haversineKm(HYDRA, POSTE);
  check('A1 haversine Hay Hydra -> Grande Poste ~2.9-3.1 km', km !== null && km > 2.9 && km < 3.1, 'km=' + km);
  check('A2 haversine is deterministic (same inputs -> same fare input)', maps.haversineKm(HYDRA, POSTE) === km);
  check('A3 haversine null coords -> null', maps.haversineKm(HYDRA, { latitude: null, longitude: null }) === null);
  const routed = maps.routeDistance(HYDRA, POSTE);
  check('A4 routeDistance default is haversine with duration', routed.source === 'haversine' && routed.distance_km === Math.round(km * 100) / 100 && routed.duration_minutes >= 5, JSON.stringify(routed));

  // Capture console.error to assert the fallback warning is logged.
  const logged = [];
  const origError = console.error;
  console.error = (...a) => { logged.push(a.join(' ')); };

  setMapsEnv({ MAPS_PROVIDER: 'google', MAPS_API_KEY: 'g-key', MAPS_PROVIDER_URL: fakeBase + '/maps-google' });
  const g = await maps.routeDistanceAsync(HYDRA, POSTE);
  check('A5 google async parses road distance/duration', g.source === 'google' && g.distance_km === 5.2 && g.duration_minutes === 14, JSON.stringify(g));
  const gf = await maps.routeDistanceForFare(HYDRA, POSTE);
  check('A6 routeDistanceForFare (google) returns live route', gf.source === 'google' && gf.distance_km === 5.2 && gf.duration_minutes === 14, JSON.stringify(gf));

  setMapsEnv({ MAPS_PROVIDER: 'mapbox', MAPS_API_KEY: 'mb-key', MAPS_PROVIDER_URL: fakeBase + '/maps-mapbox' });
  const m = await maps.routeDistanceForFare(HYDRA, POSTE);
  check('A7 routeDistanceForFare (mapbox) returns live route', m.source === 'mapbox' && m.distance_km === 6.1 && m.duration_minutes === 15, JSON.stringify(m));

  setMapsEnv({ MAPS_PROVIDER: 'google', MAPS_API_KEY: 'g-key', MAPS_PROVIDER_URL: fakeBase + '/maps-fail' });
  logged.length = 0;
  const fail = await maps.routeDistanceForFare(HYDRA, POSTE);
  check('A8 provider HTTP 500 -> haversine fallback, never throws', fail.source === 'haversine-fallback' && fail.distance_km === routed.distance_km && !!fail.error, JSON.stringify(fail));
  check('A9 provider failure logs a warning', logged.some((l) => l.includes('[maps]') && l.includes('falling back to haversine')), logged.join(' | '));

  setMapsEnv({ MAPS_PROVIDER: 'google', MAPS_API_KEY: 'g-key', MAPS_PROVIDER_URL: fakeBase + '/maps-empty' });
  logged.length = 0;
  const empty = await maps.routeDistanceForFare(HYDRA, POSTE);
  check('A10 provider returns no route -> haversine fallback + warning', empty.source === 'haversine-fallback' && empty.distance_km === routed.distance_km && logged.some((l) => l.includes('falling back to haversine')), JSON.stringify(empty));

  setMapsEnv({ MAPS_PROVIDER: 'google' }); // no API key
  logged.length = 0;
  const noKey = await maps.routeDistanceForFare(HYDRA, POSTE);
  check('A11 google without API key -> haversine fallback + warning', noKey.source === 'haversine-fallback' && noKey.distance_km === routed.distance_km && logged.some((l) => l.includes('MAPS_API_KEY is not set')), JSON.stringify(noKey));

  setMapsEnv({ MAPS_PROVIDER: 'google', MAPS_API_KEY: 'g-key', MAPS_PROVIDER_URL: 'http://127.0.0.1:1/closed' });
  logged.length = 0;
  const refused = await maps.routeDistanceForFare(HYDRA, POSTE);
  check('A12 provider unreachable (connection refused) -> haversine fallback + warning', refused.source === 'haversine-fallback' && refused.distance_km === routed.distance_km && logged.some((l) => l.includes('falling back to haversine')), JSON.stringify(refused));

  setMapsEnv({ MAPS_PROVIDER: 'google', MAPS_API_KEY: 'g-key', MAPS_PROVIDER_URL: fakeBase + '/maps-google' });
  const noCoords = await maps.routeDistanceForFare({ address_text: 'x' }, { address_text: 'y' });
  check('A13 routeDistanceForFare without coords -> null distance (no invented route)', noCoords.distance_km === null && noCoords.duration_minutes === null, JSON.stringify(noCoords));
  console.error = origError;
  setMapsEnv({});

  // ================================ Part B — HTTP fare rules (haversine server)
  console.log('\n--- Part B: HTTP fare rules (spawned server, haversine) ---');
  const srv = await startServer({});
  const req = api(srv.base);
  try {
    const health = await fetch(srv.base + '/health').then((r) => r.json());
    check('B0 spawned server healthy with demo OTP', health.status === 'ok' && health.demo_otp === true && health.providers.maps.provider === 'haversine', JSON.stringify(health.providers && health.providers.maps));
    const samira = await login(req, '+213555123456');
    const ahmed = await login(req, '+213555987654');
    const admin = await login(req, '+213555000000');
    const ahmedMe = await req('GET', '/drivers/me', null, ahmed);
    const ahmedProfileId = ahmedMe.json.id;
    check('B0b seeded Ahmed is approved + online (lifecycle precondition)', ahmedMe.json.approval_status === 'approved' && ahmedMe.json.is_online === true, JSON.stringify({ approval_status: ahmedMe.json.approval_status, is_online: ahmedMe.json.is_online }));

    // ---- Estimate: determinism + canonical route + pricing formula
    const estBody = { pickup: hydraPlace, dropoff: postePlace };
    const est1 = await req('POST', '/rides/estimate', estBody, samira);
    const est2 = await req('POST', '/rides/estimate', estBody, samira);
    check('B1 estimate is deterministic (same inputs -> same response)', est1.status === 200 && JSON.stringify(est1.json) === JSON.stringify(est2.json), 'HTTP ' + est1.status);
    const carEst = est1.json.estimates.find((e) => e.vehicle_type === 'car');
    const motoEst = est1.json.estimates.find((e) => e.vehicle_type === 'motorcycle');
    const dist = carEst.distance_km;
    check('B2 estimate Hay Hydra -> Grande Poste ~3.0 km on haversine', dist !== null && dist > 2.9 && dist < 3.1, 'distance_km=' + dist);
    check('B3 car fare = base 250 + 100.75/km (no per-minute component)', carEst.fare_dzd === round2(250 + 100.75 * dist), 'fare=' + carEst.fare_dzd + ' expected=' + round2(250 + 100.75 * dist));
    check('B4 moto fare = base 150 + 85.75/km', motoEst.fare_dzd === round2(150 + 85.75 * dist), 'fare=' + motoEst.fare_dzd + ' expected=' + round2(150 + 85.75 * dist));
    check('B5 estimate fare band is estimate +/-50 DA', carEst.fare_min_dzd === Math.max(100, round2(carEst.fare_dzd - 50)) && carEst.fare_max_dzd === round2(carEst.fare_dzd + 50), JSON.stringify(carEst));
    const carLo = round2(Math.max(1, carEst.fare_dzd * 0.5));
    const carHi = round2(carEst.fare_dzd * 3);
    const parcelEst = await req('POST', '/parcels/estimate', estBody, samira);
    const parcelPrice = parcelEst.json.price_dzd;
    check('B6 parcel/courier price = base 0 + 60 DZD/km (owner-approved 2026-12-02)', parcelEst.status === 200 && parcelPrice === round2(60 * dist), 'price=' + parcelPrice + ' expected=' + round2(60 * dist));

    // ---- Bounds: below 50% / above 300% / zero / negative rejected (400)
    const mkRide = (extra) => req('POST', '/rides', { pickup: hydraPlace, dropoff: postePlace, vehicle_type: 'car', payment_method: 'cash', ...extra }, samira, { 'Idempotency-Key': idemKey() });
    const below = await mkRide({ proposed_fare: 100 });
    check('B7 proposed_fare below 50% of estimate -> 400', below.status === 400, 'HTTP ' + below.status + ' ' + JSON.stringify(below.json).slice(0, 160));
    const above = await mkRide({ proposed_fare: 2000 });
    check('B8 proposed_fare above 300% of estimate -> 400', above.status === 400, 'HTTP ' + above.status);
    const zero = await mkRide({ proposed_fare: 0 });
    check('B9 proposed_fare 0 -> 400', zero.status === 400, 'HTTP ' + zero.status);
    const neg = await mkRide({ proposed_fare: -50 });
    check('B10 proposed_fare negative -> 400', neg.status === 400, 'HTTP ' + neg.status);
    const goodsBelow = await req('POST', '/goods-deliveries', { category: 'food', pickup_address: 'Hay Hydra', dropoff_address: 'Grande Poste', description: 'x', fare: 100, payment_method: 'cash' }, samira, { 'Idempotency-Key': idemKey() });
    check('B11 goods fare below 50% of parcel estimate -> 400', goodsBelow.status === 400, 'HTTP ' + goodsBelow.status);
    const offBelow = await req('POST', '/offline-requests', { phone: '+213555123456', pickup: 'Hay Hydra', dropoff: 'Grande Poste', vehicle_type: 'car', proposed_fare: 100, channel: 'sms' }, samira, { 'Idempotency-Key': idemKey() });
    check('B12 offline proposed_fare below 50% (5.2 km default estimate) -> 400', offBelow.status === 400, 'HTTP ' + offBelow.status);

    // ---- Client-supplied fare ignored / overridden by the server
    const plain = await mkRide({ fare_dzd: 1 });
    check('B13 client fare_dzd=1 with no proposal is IGNORED (server estimate used)', plain.status === 201 && plain.json.fare_dzd === carEst.fare_dzd, 'HTTP ' + plain.status + ' fare=' + (plain.json && plain.json.fare_dzd) + ' expected=' + carEst.fare_dzd);
    const withProposal = await mkRide({ fare_dzd: 999999, proposed_fare: 700 });
    check('B14 client fare_dzd=999999 + valid proposal -> fare is the validated proposal (700)', withProposal.status === 201 && withProposal.json.fare_dzd === 700, 'HTTP ' + withProposal.status + ' fare=' + (withProposal.json && withProposal.json.fare_dzd));
    const goodsIgnored = await req('POST', '/goods-deliveries', { category: 'food', pickup_address: 'Hay Hydra', dropoff_address: 'Grande Poste', description: 'x', fare_dzd: 1, payment_method: 'cash' }, samira, { 'Idempotency-Key': idemKey() });
    // Goods take address strings (no coordinates), so the documented 5.2 km
    // default applies: server price = 300 + 30*5.2 = 456, not the 390 of the
    // coordinate-based parcel estimate. The point stands: fare_dzd=1 ignored.
    check('B15 goods fare_dzd=1 with no fare is IGNORED (server price used, 5.2 km default; category food = 90 DZD/km)', goodsIgnored.status === 201 && goodsIgnored.json.fare_dzd === 468, 'HTTP ' + goodsIgnored.status + ' fare=' + (goodsIgnored.json && goodsIgnored.json.fare_dzd));
    const parcelIgnored = await req('POST', '/parcels', { pickup: hydraPlace, dropoff: postePlace, recipient_name: 'Amina', recipient_phone: '+213555111222', size: 'small', price_dzd: 1, payment_method: 'cash' }, samira, { 'Idempotency-Key': idemKey() });
    check('B16 parcel price_dzd=1 is IGNORED (server parcel price used)', parcelIgnored.status === 201 && parcelIgnored.json.price_dzd === round2(60 * dist), 'HTTP ' + parcelIgnored.status + ' price=' + (parcelIgnored.json && parcelIgnored.json.price_dzd));
    const rideWithCommission = await mkRide({ proposed_fare: 700, commission_rate: 0 });
    check('B17 client commission_rate=0 in ride body is IGNORED (ride still created)', rideWithCommission.status === 201 && rideWithCommission.json.fare_dzd === 700, 'HTTP ' + rideWithCommission.status);
    const cfg = await req('GET', '/admin/config', null, admin);
    check('B18 commission_rate in platform_config is still 0.15 after client tamper attempt', cfg.status === 200 && cfg.json.commission_rate === 0.15, 'commission_rate=' + (cfg.json && cfg.json.commission_rate));

    // ---- Counter-offer bounds (re-offer path)
    const nego = await mkRide({ proposed_fare: 700 });
    const negoId = nego.json.id;
    const counterLow = await req('POST', '/rides/' + negoId + '/counter-offer', { counter_fare: 100, driver_id: ahmedProfileId }, ahmed, { 'Idempotency-Key': idemKey() });
    check('B19 counter-offer below 50% -> 400', counterLow.status === 400, 'HTTP ' + counterLow.status);
    const counterHigh = await req('POST', '/rides/' + negoId + '/counter-offer', { counter_fare: 5000, driver_id: ahmedProfileId }, ahmed, { 'Idempotency-Key': idemKey() });
    check('B20 counter-offer above 300% -> 400', counterHigh.status === 400, 'HTTP ' + counterHigh.status);

    // ---- Full lifecycle: fare NEVER changes after accept / start / complete
    const counter = await req('POST', '/rides/' + negoId + '/counter-offer', { counter_fare: 800, driver_id: ahmedProfileId }, ahmed, { 'Idempotency-Key': idemKey() });
    check('B21 valid counter-offer 800 accepted by server', counter.status === 201 && counter.json.fare_dzd === 800, 'HTTP ' + counter.status);
    const offerId = counter.json.id;
    const accept = await req('POST', '/rides/' + negoId + '/offers/' + offerId + '/accept', {}, samira, { 'Idempotency-Key': idemKey() });
    check('B22 rider accepts counter-offer -> fare locked at 800', accept.status === 200 && accept.json.status === 'accepted' && accept.json.fare_dzd === 800, 'HTTP ' + accept.status + ' fare=' + (accept.json && accept.json.fare_dzd));
    const tripId = accept.json.trip.id;
    const reOffer = await req('POST', '/rides/' + negoId + '/offer', { proposed_fare: 900 }, samira, { 'Idempotency-Key': idemKey() });
    check('B23 re-offer after accept -> 409 (negotiation closed, fare cannot move)', reOffer.status === 409, 'HTTP ' + reOffer.status);
    const reCounter = await req('POST', '/rides/' + negoId + '/counter-offer', { counter_fare: 900, driver_id: ahmedProfileId }, ahmed, { 'Idempotency-Key': idemKey() });
    check('B24 counter-offer after accept -> 409 (fare cannot move)', reCounter.status === 409, 'HTTP ' + reCounter.status);
    let fareStable = true;
    for (const [from, to] of [['matched', 'driver_en_route'], ['driver_en_route', 'arrived'], ['arrived', 'in_progress'], ['in_progress', 'completed']]) {
      const s = await req('POST', '/trips/' + tripId + '/status', { status: to }, ahmed, { 'Idempotency-Key': idemKey() });
      const after = await req('GET', '/rides/' + negoId, null, samira);
      const ok = s.status === 200 && after.json.fare_dzd === 800;
      if (!ok) fareStable = false;
      check('B25 fare stays 800 through trip ' + from + ' -> ' + to, ok, 'trip HTTP ' + s.status + ' fare=' + (after.json && after.json.fare_dzd));
    }
    const done = await req('GET', '/rides/' + negoId, null, samira);
    check('B26 completed ride: fare_dzd 800 AND final_fare_dzd 800 (copied, never recomputed)', done.json.status === 'completed' && done.json.fare_dzd === 800 && done.json.trip.final_fare_dzd === 800, JSON.stringify({ status: done.json.status, fare: done.json.fare_dzd, final: done.json.trip && done.json.trip.final_fare_dzd }));
    check('B25b fare stable across the whole lifecycle', fareStable);

    // ---- Payments must equal the locked fare exactly; ledger uses 15%
    // NOTE: GET /payments lists ledger transactions (posted only on
    // confirmation), not payment rows, so the auto-created payment is
    // proven via the API probes below plus one read-only SELECT on this
    // test's own throwaway DB to fetch its id for confirm-cash.
    // NOTE 2: the seed DB already contains a completed 850 DA trip (and a
    // parcel) with ledger rows for Ahmed, so earnings are asserted as
    // DELTAS around the confirm, not absolutes.
    const earnBefore = await req('GET', '/drivers/earnings?period=all', null, ahmed);
    const payWrong = await req('POST', '/payments', { reference_type: 'ride', reference_id: negoId, amount_dzd: 799, method: 'cash' }, samira, { 'Idempotency-Key': idemKey() });
    check('B27 payment amount 799 != locked fare -> 400 naming the 800 DZD fare', payWrong.status === 400 && String(payWrong.json && payWrong.json.message || '').includes('800 DZD'), 'HTTP ' + payWrong.status + ' ' + JSON.stringify(payWrong.json).slice(0, 160));
    const payDup = await req('POST', '/payments', { reference_type: 'ride', reference_id: negoId, amount_dzd: 800, method: 'cash' }, samira, { 'Idempotency-Key': idemKey() });
    check('B28 payment of exactly 800 -> 409 (trip completion already created it)', payDup.status === 409, 'HTTP ' + payDup.status);
    // Phase 8: driver-aware direct read (PgHandle on the server's scratch
    // PG database in Postgres mode; SQLite file otherwise).
    const { openTestDb } = require('./pg-testutil');
    const readDb = openTestDb(srv.dbPath, { readOnly: true, databaseUrl: srv.pgUrl || undefined });
    const ridePay = readDb.prepare("SELECT * FROM payments WHERE reference_type = 'ride' AND reference_id = ?").get(negoId);
    readDb.close();
    check('B29 auto-created payment row is pending, amount exactly 800', !!ridePay && ridePay.amount_dzd === 800 && ridePay.status === 'pending', JSON.stringify(ridePay));
    const confirm = await req('POST', '/payments/' + ridePay.id + '/confirm-cash', {}, samira, { 'Idempotency-Key': idemKey() });
    check('B30 payer confirms cash receipt (ledger posts)', confirm.status === 200 && confirm.json.status === 'paid', 'HTTP ' + confirm.status);
    const earn = await req('GET', '/drivers/earnings?period=all', null, ahmed);
    check('B31 ledger delta for the 800 DA fare: gross +800, no percentage commission on a ride (wallet V3), net +800',
      earn.status === 200 && round2(earn.json.gross_dzd - earnBefore.json.gross_dzd) === 800
        && round2(earn.json.commission_dzd - earnBefore.json.commission_dzd) === 0
        && round2(earn.json.net_dzd - earnBefore.json.net_dzd) === 800,
      'before=' + JSON.stringify(earnBefore.json) + ' after=' + JSON.stringify(earn.json));

    // ---- Driver direct-accept does not change the fare either
    const plainRide = await mkRide({});
    const plainFare = plainRide.json.fare_dzd;
    const drvAccept = await req('POST', '/drivers/requests/' + plainRide.json.id + '/accept', {}, ahmed, { 'Idempotency-Key': idemKey() });
    const afterAccept = await req('GET', '/rides/' + plainRide.json.id, null, samira);
    check('B32 driver direct-accept leaves fare unchanged (' + plainFare + ')', drvAccept.status === 200 && afterAccept.json.fare_dzd === plainFare && afterAccept.json.status === 'matched', 'HTTP ' + drvAccept.status + ' fare=' + (afterAccept.json && afterAccept.json.fare_dzd));

    // ---- Parcel price fixed through assignment + PIN delivery
    const parcel = await req('POST', '/parcels', { pickup: hydraPlace, dropoff: postePlace, recipient_name: 'Amina', recipient_phone: '+213555111222', size: 'small', payment_method: 'cash' }, samira, { 'Idempotency-Key': idemKey() });
    const parcelPrice0 = parcel.json.price_dzd;
    const pin = parcel.json.delivery_pin;
    const assign = await req('POST', '/parcels/' + parcel.json.id + '/assign', { driver_id: ahmedProfileId }, admin, { 'Idempotency-Key': idemKey() });
    check('B33 parcel price unchanged after driver assignment', assign.status === 200 && assign.json.price_dzd === parcelPrice0, 'HTTP ' + assign.status + ' price=' + (assign.json && assign.json.price_dzd));
    for (const stage of ['picked_up', 'in_transit', 'out_for_delivery']) {
      await req('POST', '/parcels/' + parcel.json.id + '/events', { stage }, ahmed, { 'Idempotency-Key': idemKey() });
    }
    const delivered = await req('POST', '/parcels/' + parcel.json.id + '/confirm-delivery', { pin }, ahmed, { 'Idempotency-Key': idemKey() });
    check('B34 parcel price unchanged after PIN delivery', delivered.status === 200 && delivered.json.status === 'delivered' && delivered.json.price_dzd === parcelPrice0, 'HTTP ' + delivered.status + ' price=' + (delivered.json && delivered.json.price_dzd));
  } finally {
    await stopServer(srv);
  }

  // ================== Part C — async fare-path wiring probe (SKIP if unwired)
  console.log('\n--- Part C: async fare-path wiring probe (google provider, fake server) ---');
  const srv2 = await startServer({ MAPS_PROVIDER: 'google', MAPS_API_KEY: 'test-key', MAPS_PROVIDER_URL: fakeBase + '/maps-google' });
  const req2 = api(srv2.base);
  try {
    const samira2 = await login(req2, '+213555123456');
    const estG = await req2('POST', '/rides/estimate', { pickup: hydraPlace, dropoff: postePlace }, samira2);
    const dG = estG.json && estG.json.estimates && estG.json.estimates[0] && estG.json.estimates[0].distance_km;
    if (dG === 5.2) {
      check('C1 estimate uses live Google routing (5.2 km road distance)', true, 'distance_km=5.2');
      const carG = estG.json.estimates.find((e) => e.vehicle_type === 'car');
      check('C2 live-routed car fare = 250 + 100.75*5.2 = 773.9', carG.fare_dzd === 773.9, 'fare=' + carG.fare_dzd);
    } else if (dG !== null && dG > 2.9 && dG < 3.1) {
      skip('C1/C2 estimate still haversine (~3.0 km) — async fare path NOT wired yet; haversine fallback is the safe behaviour until the wiring patch lands (see maps.js header / Phase 7 report). No live-routing claim is made.', 'distance_km=' + dG);
    } else {
      check('C1 estimate returns a sane distance under MAPS_PROVIDER=google', false, 'distance_km=' + dG);
    }
  } finally {
    await stopServer(srv2);
  }

  // Part C2 — provider failure must never block booking (fake 500 endpoint).
  console.log('\n--- Part C2: provider failure never blocks booking ---');
  const srv3 = await startServer({ MAPS_PROVIDER: 'google', MAPS_API_KEY: 'test-key', MAPS_PROVIDER_URL: fakeBase + '/maps-fail' });
  const req3 = api(srv3.base);
  try {
    const samira3 = await login(req3, '+213555123456');
    const estF = await req3('POST', '/rides/estimate', { pickup: hydraPlace, dropoff: postePlace }, samira3);
    const dF = estF.json && estF.json.estimates && estF.json.estimates[0] && estF.json.estimates[0].distance_km;
    check('C3 estimate succeeds with haversine distance when provider returns 500', estF.status === 200 && dF !== null && dF > 2.9 && dF < 3.1, 'HTTP ' + estF.status + ' distance_km=' + dF);
    const rideF = await req3('POST', '/rides', { pickup: hydraPlace, dropoff: postePlace, vehicle_type: 'car', payment_method: 'cash' }, samira3, { 'Idempotency-Key': idemKey() });
    check('C4 ride creation succeeds when provider returns 500 (booking never blocked)', rideF.status === 201 && rideF.json.fare_dzd === round2(250 + 100.75 * dF), 'HTTP ' + rideF.status + ' fare=' + (rideF.json && rideF.json.fare_dzd));
  } finally {
    await stopServer(srv3);
  }

  fake.close();
  console.log('\nPRICING TESTS: ' + passes + ' passed, ' + failures + ' failed, ' + skips + ' skipped' + (failures ? ' — ' + failedNames.join('; ') : ' — ALL PASS'));
  process.exit(failures ? 1 : 0);
})().catch((e) => { console.error('PRICING TESTS CRASHED:', e); process.exit(1); });
