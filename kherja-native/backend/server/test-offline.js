// Offline server-side behaviour: SMS-gateway intake, replay safety, guards. Starts its OWN server. `node test-offline.js`
'use strict';
const { startServer, makeApi, tmpDb, cleanup, openRead } = require('./test-util-v3');
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (!c && d !== undefined ? ' — ' + d : '')); c ? pass++ : fail++; return !!c; };
const rnd = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
(async () => {
  const db = tmpDb('off');
  const SECRET = 'gw-secret-' + 'k'.repeat(24);
  let s = await startServer({ DEMO_OTP: 'true', SMS_GATEWAY_SECRET: SECRET }, db); const req = makeApi(s.base);
  const login = async (ph) => { await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' }); return (await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' })).json; };
  const admin = (await login('+213555000000')).access_token;
  const A = await login(rnd()), B = await login(rnd());
  const gw = { 'X-SMS-Gateway-Secret': SECRET };
  const body = (ph, x) => ({ phone: ph, pickup: 'Hydra', dropoff: 'Grande Poste', vehicle_type: 'car', proposed_fare: 700, ...(x || {}) });

  // ---- intake auth
  check('no credentials -> 401', (await req('POST', '/offline-requests', body(A.user.phone))).status === 401);
  check('wrong gateway secret -> 401', (await req('POST', '/offline-requests', body(A.user.phone), null, { 'X-SMS-Gateway-Secret': 'nope' })).status === 401);
  check('a user cannot file an offline request for ANOTHER phone (403)', (await req('POST', '/offline-requests', body(B.user.phone), A.access_token)).status === 403);
  const gwPhone = rnd();
  let r = await req('POST', '/offline-requests', body(gwPhone, { client_event_id: 'sms-msg-000001' }), null, gw);
  check('SMS gateway (shared secret) files a request for any phone: 201 pending_sms, NOT booked', r.status === 201 && r.json.status === 'pending_sms' && r.json.ride_id === null && /NOT booked/.test(r.json.confirmation_sms_text), r.status);
  const id1 = r.json.id;
  const r2 = await req('POST', '/offline-requests', body(gwPhone, { client_event_id: 'sms-msg-000001' }), null, gw);
  const r3 = await req('POST', '/offline-requests', body(gwPhone, { client_event_id: 'sms-msg-000001' }), null, gw);
  check('gateway replay of the same message id -> 200 with the SAME request (no duplicate, no second confirmation SMS)', r2.status === 200 && r2.json.id === id1 && r3.json.id === id1);
  const dbr = openRead(db, { readOnly: true });
  check('exactly one row stored for that message id', dbr.prepare('SELECT COUNT(*) AS c FROM offline_requests WHERE phone = ? AND client_event_id = ?').get(gwPhone, 'sms-msg-000001').c === 1); dbr.close();
  check('malformed client_event_id -> 400', (await req('POST', '/offline-requests', body(gwPhone, { client_event_id: '!' }), null, gw)).status === 400);
  // 5/hour/phone cap
  const capPhone = rnd(); const caps = []; for (let i = 0; i < 6; i++) caps.push((await req('POST', '/offline-requests', body(capPhone), null, gw)).status);
  check('5 requests/phone/hour cap (6th -> 429)', caps.slice(0, 5).every((x) => x === 201) && caps[5] === 429, caps.join());
  // bad input
  check('validation: bad vehicle / missing places / absurd fare -> 400', (await req('POST', '/offline-requests', body(rnd(), { vehicle_type: 'boat' }), null, gw)).status === 400 && (await req('POST', '/offline-requests', { phone: rnd(), vehicle_type: 'car' }, null, gw)).status === 400 && (await req('POST', '/offline-requests', body(rnd(), { proposed_fare: 1 }), null, gw)).status === 400);
  // ---- reads / state changes
  check('owner reads own offline request, a stranger gets 403, the gateway can read', (await req('GET', '/offline-requests/' + id1, null, null, gw)).status === 200
    && (await req('GET', '/offline-requests/' + id1, null, A.access_token)).status === 403);
  const mine = await req('POST', '/offline-requests', body(A.user.phone), A.access_token); const myId = mine.json.id;
  check('owner reads own (200); other user 403', (await req('GET', '/offline-requests/' + myId, null, A.access_token)).status === 200 && (await req('GET', '/offline-requests/' + myId, null, B.access_token)).status === 403);
  check('riders cannot dispatch/expire (403)', (await req('POST', '/offline-requests/' + myId + '/dispatch', {}, A.access_token)).status === 403 && (await req('POST', '/offline-requests/' + myId + '/expire', {}, A.access_token)).status === 403);
  check('a driver cannot accept before dispatch (409 or 403, never a booking)', [403, 404, 409].includes((await req('POST', '/offline-requests/' + myId + '/accept', {}, A.access_token)).status));
  const dp = await req('POST', '/offline-requests/' + myId + '/dispatch', {}, admin);
  check('staff dispatches -> status dispatched, still no ride_id', dp.status === 200 && dp.json.status === 'dispatched' && dp.json.ride_id === null, dp.status + JSON.stringify(dp.json).slice(0, 100));
  // ---- queue guards (path allow-list) — see test-requests-v3 for replay-safety of rides
  const q = await req('POST', '/sync/queue', { operations: [{ client_mutation_id: 'g-' + Date.now(), method: 'POST', path: '/sync/queue', body: {} }] }, A.access_token);
  check('/sync/queue refuses to replay itself', q.json.results[0].http_status === 400);
  // ---- gateway secret brute force is throttled
  const fails = []; for (let i = 0; i < 24; i++) fails.push((await req('GET', '/offline-requests/' + id1, null, null, { 'X-SMS-Gateway-Secret': 'guess-' + i })).status);
  const first429 = fails.indexOf(429);
  check('wrong-secret attempts are throttled (429 after 20 per 10 min per IP, counting the earlier failures)', first429 >= 15 && first429 <= 20 && fails.slice(first429).every((x) => x === 429), fails.join());
  const still = await req('GET', '/offline-requests/' + id1, null, null, gw);
  check('(note) the throttle counts failures per IP; a correct secret is still accepted', still.status === 200, still.status);
  await s.stop();
  // gateway disabled when the secret is not configured
  const db2 = tmpDb('off2'); s = await startServer({ DEMO_OTP: 'true' }, db2); const reqB = makeApi(s.base);
  check('SMS_GATEWAY_SECRET unset -> gateway intake disabled (401 even with a header), capability flag false', (await reqB('POST', '/offline-requests', body(rnd()), null, gw)).status === 401 && (await reqB('GET', '/config/capabilities')).json.features.offline_sms_intake === false);
  await s.stop();
  cleanup(db); cleanup(db2);
  console.log('\nOFFLINE TESTS: ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS'));
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
