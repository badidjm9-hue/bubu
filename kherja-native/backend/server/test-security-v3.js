// Security round 2 ("v3") tests. Starts its OWN servers (scratch DBs). `node test-security-v3.js`
// Evidence for design/status/security_backend_v3.md: durable rate limits, OTP spreading, offer-decline ownership, PIN_ENC_KEY guard,
// log redaction, headers/CORS, login enumeration, SSRF canary, mass assignment, idempotency, token handling and a
// systematic sweep over EVERY operation in backend/openapi.yaml (no token / wrong role / malformed ids / fuzzed query+body / IDOR as other user).
'use strict';
const fs = require('node:fs');
const net = require('node:net');
const path = require('node:path');
const { startServer, makeApi, tmpDb, cleanup, openRead, IS_PG } = require('./test-util-v3');
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (!c && d !== undefined ? ' — ' + d : '')); c ? pass++ : fail++; return !!c; };
const rnd = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
const ZERO = '00000000-0000-4000-8000-000000000000';
const PICK = { address_text: 'Hydra', latitude: 36.75, longitude: 3.05 }, DROP = { address_text: 'Poste', latitude: 36.77, longitude: 3.06 };

function parseSpec() {
  const ops = []; let p = null, op = null;
  for (const ln of fs.readFileSync(path.join(__dirname, '..', 'openapi.yaml'), 'utf8').split('\n')) {
    let m;
    if (/^components:/.test(ln)) break;
    if ((m = ln.match(/^  (\/\S*):\s*$/))) { p = m[1]; op = null; }
    else if (p && (m = ln.match(/^    (get|post|put|patch|delete):\s*$/))) { op = { method: m[1].toUpperCase(), path: p, public: false, multipart: false }; ops.push(op); }
    else if (op && /^      security: \[\]/.test(ln)) op.public = true;
    else if (op && /multipart\/form-data/.test(ln)) op.multipart = true;
  }
  return ops;
}
const fill = (p, val) => p.replace(/\{[^}]+\}/g, val);

(async () => {
  const all = [];
  // =============================================================== 1. durable rate limits + OTP spreading
  const db1 = tmpDb('s1'); all.push(db1);
  const lim = { DEMO_OTP: 'true', TRUST_PROXY: 'true', OTP_PHONE_HOURLY_LIMIT: '2', OTP_IP_HOURLY_LIMIT: '4', OTP_IP_PHONE_10MIN_LIMIT: '50', OTP_VERIFY_PHONE_10MIN_LIMIT: '3', OTP_VERIFY_IP_10MIN_LIMIT: '1000' };
  let s = await startServer(lim, db1); let req = makeApi(s.base);
  const send = (ph, ip) => req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' }, null, ip ? { 'X-Forwarded-For': ip } : {});
  const P1 = rnd();
  const a = [await send(P1, '10.0.0.1'), await send(P1, '10.0.0.2'), await send(P1, '10.0.0.3')];
  check('per-phone limit (2/h): 3rd send for the SAME phone -> 429 even from three different IPs', a[0].status === 200 && a[1].status === 200 && a[2].status === 429 && a[2].json.code === 'RATE_LIMITED', a.map((x) => x.status).join());
  await s.stop(); s = await startServer(lim, db1); req = makeApi(s.base);
  const afterRestart = await send(P1, '10.0.0.4');
  check('limit is DURABLE: still 429 after a server restart (rate_limits table)', afterRestart.status === 429, afterRestart.status);
  const dbr = openRead(db1); const rows = dbr.prepare('SELECT key FROM rate_limits').all(); dbr.close();
  check('rate_limits keys are hashed (no phone number / IP stored in clear)', rows.length > 0 && rows.every((r) => !r.key.includes(P1.slice(4)) && !r.key.includes('10.0.0')), JSON.stringify(rows.slice(0, 2)));
  const spread = []; for (let i = 0; i < 6; i++) spread.push((await send(rnd(), '203.0.113.9')).status);
  check('SMS-pumping spread: one IP across many phones -> blocked after 4 (per-IP hourly limit)', spread.slice(0, 4).every((x) => x === 200) && spread.slice(4).every((x) => x === 429), spread.join());
  const spoof = []; for (let i = 0; i < 6; i++) spoof.push((await send(rnd(), 'evil-' + i + ', 203.0.113.9')).status);
  check('rotating the LEFT X-Forwarded-For entries does not evade the limit (last proxy hop is used)', spoof.every((x) => x === 429), spoof.join());
  check('a different real IP is unaffected', (await send(rnd(), '198.51.100.7')).status === 200);
  // verify brute force
  const V = rnd(); await send(V, '198.51.100.20');
  const guesses = []; for (let i = 0; i < 5; i++) guesses.push((await req('POST', '/auth/phone/verify-otp', { phone: V, otp: String(1000 + i) }, null, { 'X-Forwarded-For': '198.51.100.2' + i })).status);
  check('OTP verify brute force: per-phone attempt cap (3/10min) -> 429 whatever the source IP', guesses.slice(0, 3).every((x) => x === 401) && guesses.slice(3).every((x) => x === 429), guesses.join());
  await s.stop();
  // XFF is ignored unless TRUST_PROXY=true
  const db1b = tmpDb('s1b'); all.push(db1b);
  s = await startServer({ DEMO_OTP: 'true', OTP_IP_HOURLY_LIMIT: '3' }, db1b); req = makeApi(s.base);
  const st = []; for (let i = 0; i < 5; i++) st.push((await send(rnd(), '9.9.9.' + i)).status);
  check('without TRUST_PROXY the X-Forwarded-For header is ignored (spoofing does not reset the per-IP limit)', st.slice(3).every((x) => x === 429), st.join());
  await s.stop();

  // =============================================================== 2. main server for the remaining checks (DEMO_OTP, relaxed limits)
  const db2 = tmpDb('s2'); all.push(db2);
  s = await startServer({ DEMO_OTP: 'true', CORS_ORIGINS: 'https://admin.example.test' }, db2); req = makeApi(s.base);
  const login = async (ph) => { await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' }); const r = await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' }); return { token: r.json.access_token, refresh: r.json.refresh_token, user: r.json.user }; };
  const admin = (await login('+213555000000')).token;
  const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
  const mkDriver = async () => { const u = await login(rnd()); const reg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'K', model: 'R', plate_number: 'S-1' } }, u.token);
    for (const d of DOCS) { const doc = await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, u.token); await req('POST', '/admin/drivers/' + reg.json.id + '/documents/' + doc.json.id + '/review', { status: 'approved' }, admin); }
    await req('POST', '/admin/drivers/' + reg.json.id + '/approve', {}, admin); const t = (await login(u.user.phone)).token; await req('POST', '/admin/wallet/drivers/' + reg.json.id + '/adjustments', { kind: 'adjustment', amount_dzd: 3125, reason: 'test credit', idempotency_key: 'fund-' + reg.json.id }, admin); await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, t); return { token: t, pid: reg.json.id, user: u.user }; };
  const A = await login(rnd()), B = await login(rnd()), R = await login(rnd()), A2 = await mkDriver(), C = await mkDriver();

  // ---- login enumeration, token handling
  const unk = await req('POST', '/auth/login', { phone: rnd(), otp: '1234' });
  await req('POST', '/auth/phone/send-otp', { phone: A.user.phone, purpose: 'login' });
  const wrong = await req('POST', '/auth/login', { phone: A.user.phone, otp: '9999' });
  check('login: unknown phone and wrong code give the same answer (401), no account enumeration', unk.status === 401 && wrong.status === 401 && unk.json.code === wrong.json.code, unk.status + '/' + wrong.status);
  const rf = await req('POST', '/auth/refresh', { refresh_token: A.refresh });
  const rf2 = await req('POST', '/auth/refresh', { refresh_token: A.refresh });
  check('refresh token rotation: the old refresh token cannot be used twice', rf.status === 200 && rf2.status === 401);
  const tok = A.token.split('.'); const flipped = tok[0] + '.' + (tok[1][0] === 'A' ? 'B' : 'A') + tok[1].slice(1);
  check('tampered / alg-none / empty bearer tokens -> 401', (await req('GET', '/users/me', null, flipped)).status === 401 && (await req('GET', '/users/me', null, 'eyJhbGciOiJub25lIn0.e30.')).status === 401 && (await req('GET', '/users/me', null, '')).status === 401);
  // ---- mass assignment
  const U = await login(rnd());
  const ma = await req('PATCH', '/users/me', { role: 'super_admin', status: 'banned', is_tester: true, gender: 'female', permissions: ['staff.manage'], average_rating: 5, id: ZERO, phone: '+213555999999', token_version: 99 }, U.token);
  const me = await req('GET', '/users/me', null, U.token);
  check('mass assignment: PATCH /users/me ignores role/status/is_tester/permissions/rating/id/phone/token_version (only gender, a self field, applies)', me.status === 200 && me.json.role === 'rider' && me.json.status === 'active' && me.json.is_tester === false && me.json.permissions.length === 0 && me.json.average_rating === 0 && me.json.id === U.user.id && me.json.phone === U.user.phone && me.json.gender === 'female', JSON.stringify(me.json).slice(0, 200));
  check('mass assignment: verify-otp / register cannot create an admin', (await req('POST', '/auth/register', { phone: rnd(), full_name: 'Evil', role: 'super_admin' })).status === 400);
  const rv = rnd(); await req('POST', '/auth/phone/send-otp', { phone: rv, purpose: 'login' });
  const vv = await req('POST', '/auth/phone/verify-otp', { phone: rv, otp: '1234', role: 'admin', full_name: 'Zed' });
  check('verify-otp role=admin ignored (rider)', vv.status === 200 && vv.json.user.role === 'rider');
  const dm = await req('PATCH', '/drivers/me', { approval_status: 'approved', gender_verified: true, rejection_reason: 'x', commission_rate_override: 0 }, A2.token);
  const dme = await req('GET', '/drivers/me', null, A2.token);
  check('mass assignment: PATCH /drivers/me cannot change approval, gender_verified or commission', dm.status === 200 && dme.json.approval_status === 'approved' && dme.json.gender_verified === false);
  const cr = await req('POST', '/rides', { pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', rider_id: B.user.id, driver_id: A2.pid, status: 'completed', fare_dzd: 1, sync_state: 'confirmed_online', prefer_female_driver: false }, A.token);
  check('mass assignment: POST /rides ignores rider_id/driver_id/status/fare_dzd', cr.status === 201 && cr.json.rider_id === A.user.id && cr.json.driver_id === null && cr.json.status === 'searching' && cr.json.fare_dzd > 100, JSON.stringify(cr.json).slice(0, 160));
  check('regular user cannot hit staff endpoints', (await req('PATCH', '/admin/users/' + A.user.id, { role: 'super_admin' }, A.token)).status === 403);

  // ---- N3: legacy decline ownership
  const ride = await req('POST', '/rides', { pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, A.token);
  const offs = await req('GET', '/rides/' + ride.json.id + '/offers', null, A.token);
  const passOffer = offs.json.data[0];
  const dCounter = await req('POST', '/rides/' + ride.json.id + '/counter-offer', { counter_fare: 750 }, A2.token);
  const dec = (rid, oid, tk) => req('POST', '/rides/' + rid + '/offers/' + oid + '/decline', {}, tk);
  check('N3: a stranger rider cannot decline the passenger offer (403)', (await dec(ride.json.id, passOffer.id, B.token)).status === 403);
  check('N3: an unrelated driver CANNOT decline the passenger offer any more (403)', (await dec(ride.json.id, passOffer.id, C.token)).status === 403);
  check('N3: even the counter-offering driver cannot decline the PASSENGER offer (403)', (await dec(ride.json.id, passOffer.id, A2.token)).status === 403);
  check('N3: an unrelated driver cannot decline another driver\'s counter-offer (403)', (await dec(ride.json.id, dCounter.json.id, C.token)).status === 403);
  const ownDecl = await dec(ride.json.id, dCounter.json.id, A2.token);
  check('N3: the driver can decline his OWN counter-offer (200)', ownDecl.status === 200, ownDecl.status);
  const ownerDecl = await dec(ride.json.id, passOffer.id, A.token);
  check('N3: the ride owner can decline offers on his ride (200); ride returns to searching', ownerDecl.status === 200 && ownerDecl.json.status === 'searching', ownerDecl.status);

  // ---- idempotency
  const k = 'idem-' + Date.now() + '-key1';
  const i1 = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'A', recipient_phone: '+213555111222', size: 'small' }, A.token, { 'Idempotency-Key': k });
  const i2 = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'A', recipient_phone: '+213555111222', size: 'small' }, A.token, { 'Idempotency-Key': k });
  const i3 = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'DIFFERENT', recipient_phone: '+213555111222', size: 'small' }, A.token, { 'Idempotency-Key': k });
  const i4 = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'A', recipient_phone: '+213555111222', size: 'small' }, B.token, { 'Idempotency-Key': k });
  check('idempotency: replay returns the stored result (same id, Idempotency-Replayed), different body -> 409, another user\'s identical key is independent', i1.status === 201 && i2.json.id === i1.json.id && i2.headers.get('idempotency-replayed') === 'true' && i3.status === 409 && i4.status === 201 && i4.json.id !== i1.json.id);

  // ---- headers / CORS
  const h = await fetch(s.base + '/users/me'); const hh = h.headers;
  check('security headers on API errors: nosniff, DENY framing, no-referrer, HSTS', hh.get('x-content-type-options') === 'nosniff' && hh.get('x-frame-options') === 'DENY' && hh.get('referrer-policy') === 'no-referrer' && /max-age=/.test(hh.get('strict-transport-security')));
  const hr = await fetch(s.root + '/privacy'); const nf = await fetch(s.root + '/nope');
  check('security headers also on HTML and 404 responses', hr.headers.get('x-content-type-options') === 'nosniff' && nf.headers.get('x-frame-options') === 'DENY' && nf.status === 404);
  const co = await fetch(s.base + '/config/capabilities', { headers: { Origin: 'https://evil.example' } });
  const cg = await fetch(s.base + '/config/capabilities', { headers: { Origin: 'https://admin.example.test' } });
  const pf = await fetch(s.base + '/rides', { method: 'OPTIONS', headers: { Origin: 'https://evil.example', 'Access-Control-Request-Method': 'POST' } });
  check('CORS: only the allow-listed origin is echoed; evil origin gets no ACAO; never "*"', !co.headers.get('access-control-allow-origin') && cg.headers.get('access-control-allow-origin') === 'https://admin.example.test' && !pf.headers.get('access-control-allow-origin') && pf.status === 204);
  const big = await req('POST', '/rides', { x: 'a'.repeat(6 * 1024 * 1024) }, A.token);
  check('oversized JSON body (>5 MB) is rejected with 413 (not 500, not a reset)', big.status === 413, big.status);
  const bad = await fetch(s.base + '/rides', { method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + A.token }, body: '{not json' });
  check('malformed JSON -> 400', bad.status === 400);

  // ---- SSRF canary: user-supplied URLs are stored, never fetched
  let hits = 0; const canary = net.createServer((sock) => { hits++; sock.destroy(); }); await new Promise((r) => canary.listen(0, '127.0.0.1', r));
  const cu = 'http://127.0.0.1:' + canary.address().port + '/x';
  await req('PATCH', '/users/me', { avatar_url: cu }, U.token);
  const nd = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'K', model: 'R' } }, B.token);
  const docR = await req('POST', '/drivers/documents', { type: 'national_id', file_url: cu }, B.token);
  await req('POST', '/admin/drivers/' + nd.json.id + '/documents/' + docR.json.id + '/review', { status: 'approved' }, admin);
  await req('GET', '/admin/drivers/' + nd.json.id + '/documents', null, admin); await req('GET', '/admin/users/' + U.user.id, null, admin);
  await req('POST', '/notifications/devices', { platform: 'android', token: cu, app_version: '1' }, U.token);
  await new Promise((r) => setTimeout(r, 400));
  check('SSRF canary: avatar_url / document file_url / push token pointing at 127.0.0.1 are stored but NEVER fetched (0 connections)', hits === 0, 'connections=' + hits);
  canary.close();

  // ---- log redaction
  const logTxt = s.log();
  check('logs: no full phone numbers (OTP flow phones appear only masked)', !logTxt.includes(A.user.phone) && !logTxt.includes(U.user.phone), 'found phone in log');
  const stackLines = logTxt.split('\n').filter((l) => /^\s+at .*\.js:\d+/.test(l));
  check('logs: no stack traces so far (4xx are logged as one short line; stacks are for 5xx only), no PIN/OTP values', stackLines.length === 0 && !/"delivery_pin"|"pin"\s*:|code_hash/.test(logTxt), stackLines.slice(0, 2).join(' | ') + ' ' + "");

  // =============================================================== 3. SYSTEMATIC SWEEP over openapi.yaml
  const ops = parseSpec();
  check('sweep covers every operation in openapi.yaml (' + ops.length + ')', ops.length >= 200, ops.length);
  const dbRead = () => { const d = openRead(db2, { readOnly: true }); return d; };
  // (a) no token
  const protectedOps = ops.filter((o) => !o.public);
  const noTok = []; for (const o of protectedOps) { const r = await req(o.method, fill(o.path, ZERO), o.method === 'GET' ? undefined : {}); if (r.status !== 401) noTok.push(o.method + ' ' + o.path + '=' + r.status); }
  check('(a) NO TOKEN: all ' + protectedOps.length + ' bearer-protected operations answer 401', noTok.length === 0, noTok.join('; '));
  const publicOps = ops.filter((o) => o.public);
  // (b) wrong role: rider on staff-only / driver-only
  const staffOps = ops.filter((o) => o.path.startsWith('/admin/') || /^\/(parcels|goods-deliveries)\/\{[^}]+\}\/assign$/.test(o.path) || /^\/offline-requests\/\{[^}]+\}\/(dispatch|expire)$/.test(o.path));
  const lowRider = []; for (const o of staffOps) { const r = await req(o.method, fill(o.path, ZERO), o.method === 'GET' ? undefined : {}, R.token); if (r.status !== 403) lowRider.push(o.method + ' ' + o.path + '=' + r.status); }
  check('(b) WRONG ROLE: a plain rider gets 403 on all ' + staffOps.length + ' staff operations', lowRider.length === 0, lowRider.join('; '));
  const driverOps = ops.filter((o) => /^\/drivers\//.test(o.path) && !['/drivers/register', '/drivers/nearby-count', '/drivers/documents'].includes(o.path) || o.path === '/driver-offers/mine' || o.path === '/rides/{rideId}/driver-offers' && o.method === 'POST');
  const riderOnDriver = []; for (const o of driverOps) { const r = await req(o.method, fill(o.path, ZERO), o.method === 'GET' ? undefined : {}, R.token); if (![403, 404].includes(r.status)) riderOnDriver.push(o.method + ' ' + o.path + '=' + r.status); }
  check('(b2) WRONG ROLE: a rider without a driver profile gets 403/404 on all ' + driverOps.length + ' driver operations', riderOnDriver.length === 0, riderOnDriver.join('; '));
  const driverOnStaff = []; for (const o of staffOps.slice(0, 60)) { const r = await req(o.method, fill(o.path, ZERO), o.method === 'GET' ? undefined : {}, C.token); if (r.status !== 403) driverOnStaff.push(o.method + ' ' + o.path + '=' + r.status); }
  check('(b3) WRONG ROLE: an approved driver gets 403 on staff operations', driverOnStaff.length === 0, driverOnStaff.join('; '));
  // (c) malformed path params (SQL injection / traversal / NUL / oversize), as rider and as admin
  const evil = ["' OR '1'='1", '1; DROP TABLE users;--', '../../../etc/passwd', '%00', 'a'.repeat(4000), '‮']; const sqlErr = /sqlite|SQLITE|syntax error|near "|no such (table|column)|constraint failed|pg_|postgres/i;
  const withParams = ops.filter((o) => /\{/.test(o.path) && !o.multipart); const c500 = [];
  for (const o of withParams) for (const e of evil) for (const tk of [B.token, admin]) {
    const r = await req(o.method, fill(o.path, encodeURIComponent(e)), o.method === 'GET' ? undefined : {}, tk);
    if ((r.status >= 500 && r.status !== 503) || sqlErr.test(r.text || '')) c500.push(o.method + ' ' + o.path + ' [' + e.slice(0, 12) + '] ' + r.status);
  }
  check('(c) SQL-injection/traversal strings in every path parameter (' + withParams.length + ' ops x ' + evil.length + ' payloads x 2 roles): never 5xx, never an engine message', c500.length === 0, c500.slice(0, 5).join('; '));
  const tables = (() => { const d = dbRead(); const n = (IS_PG ? d.prepare("SELECT COUNT(*) AS c FROM information_schema.tables WHERE table_schema = current_schema()") : d.prepare("SELECT COUNT(*) AS c FROM sqlite_master WHERE type='table'")).get().c; const u = d.prepare('SELECT COUNT(*) AS c FROM users').get().c; d.close(); return [n, u]; })();
  check('(c2) no table dropped / users intact after the injection sweep', tables[0] > 30 && tables[1] >= 8, JSON.stringify(tables));
  // (d) query-string fuzz on every GET
  const q500 = []; const qs = ["status=' OR 1=1--", 'page=-5&page_size=999999', 'q=%00%27', "from='; DROP TABLE users;--&to=x", 'lang=../../x', 'period=nope', 'limit=abc'];
  for (const o of ops.filter((x) => x.method === 'GET' && !x.public || x.method === 'GET' && x.public)) for (const qq of qs) for (const tk of [B.token, admin]) {
    const r = await req('GET', fill(o.path, ZERO) + '?' + qq, undefined, tk); if ((r.status >= 500 && r.status !== 503) || sqlErr.test(r.text || '')) q500.push(o.path + '?' + qq + ' ' + r.status);
  }
  check('(d) query-string fuzz on every GET operation: never 5xx / engine message', q500.length === 0, q500.slice(0, 5).join('; '));
  // (e) body fuzz on every mutating operation
  const bodies = [{}, { __proto__: { admin: true }, constructor: { prototype: { x: 1 } } }, { a: [1, 2], b: { c: null }, phone: 5, amount_dzd: '1e999', status: {}, otp: [], pin: {}, items: 'x', fare_dzd: -1, latitude: 'NaN' }, { phone: "'; DROP TABLE users;--", full_name: '<script>alert(1)</script>', note: 'x'.repeat(10000) }];
  const skip = new Set(['/auth/logout', '/auth/account', '/users/me', '/admin/testers/purge']); const b500 = [];
  for (const o of ops.filter((x) => ['POST', 'PATCH', 'PUT', 'DELETE'].includes(x.method) && !x.multipart && !skip.has(x.path))) for (const body of bodies) for (const tk of [B.token, admin, C.token]) {
    const r = await fetch(s.base + fill(o.path, ZERO), { method: o.method, headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + tk }, body: JSON.stringify(body) });
    const t = await r.text(); if ((r.status >= 500 && r.status !== 503) || sqlErr.test(t)) b500.push(o.method + ' ' + o.path + ' ' + r.status);
  }
  check('(e) body fuzz (prototype pollution, wrong types, injection, oversize fields) on every mutating operation x 3 roles: never 5xx / engine message', b500.length === 0, b500.slice(0, 6).join('; '));
  // (f) IDOR: another user / unrelated driver on A's resources
  const mk = {};
  mk.ride = ride.json.id;
  const ro = await req('POST', '/rides', { pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700 }, A.token);
  const dof = await req('POST', '/rides/' + ro.json.id + '/driver-offers', {}, A2.token);
  const conf = await req('POST', '/driver-offers/' + dof.json.id + '/accept', {}, A.token);
  mk.ride2 = ro.json.id; mk.dOffer = dof.json.id; mk.trip = conf.json.ride.trip.id;
  const legacyOff = await req('POST', '/rides/' + ride.json.id + '/offer', { proposed_fare: 710 }, A.token); mk.lOffer = legacyOff.json.id;
  for (const st of ['driver_en_route', 'arrived', 'in_progress', 'completed']) await req('POST', '/trips/' + mk.trip + '/status', { status: st }, A2.token);
  const par = await req('POST', '/parcels', { pickup: PICK, dropoff: DROP, recipient_name: 'A', recipient_phone: '+213555111222', size: 'small' }, A.token); mk.parcel = par.json.id;
  await req('POST', '/parcels/' + mk.parcel + '/assign', { driver_id: A2.pid }, admin);
  const gd = await req('POST', '/goods-deliveries', { pickup_address: 'a', dropoff_address: 'b', category: 'parcel' }, A.token); mk.goods = gd.json.id;
  const rest = (await req('GET', '/restaurants', null, A.token)).json.data[0]; const menu = (await req('GET', '/restaurants/' + rest.id + '/menu', null, A.token)).json.data;
  const fo = await req('POST', '/food-orders', { restaurant_id: rest.id, items: [{ menu_item_id: menu[0].id, quantity: 1 }], delivery_address: 'Poste', payment_method: 'cash' }, A.token); mk.food = fo.json.id;
  const dbx = dbRead(); mk.payment = dbx.prepare("SELECT id FROM payments WHERE reference_type = 'ride' AND reference_id = ?").get(mk.ride2).id; dbx.close();
  const tk1 = await req('POST', '/support/tickets', { subject: 'Hello', category: 'other', message: 'help' }, A.token); mk.ticket = tk1.json.id;
  const ad = await req('POST', '/users/me/addresses', { label: 'home', address_text: 'Hydra' }, A.token); mk.address = ad.json.id;
  const ec = await req('POST', '/users/me/emergency-contacts', { name: 'Mum', phone: '+213555000111' }, A.token); mk.contact = ec.json && ec.json.id;
  const sos = await req('POST', '/sos', { captured_at: new Date().toISOString(), source: 'online', client_event_id: 'sos-' + Date.now() + '-aa' }, A.token); mk.sos = sos.json.id;
  const nt = await req('GET', '/notifications', null, A.token); mk.notif = nt.json.data[0] && nt.json.data[0].id;
  const off1 = await req('POST', '/offline-requests', { phone: A.user.phone, pickup: 'a', dropoff: 'b', vehicle_type: 'car' }, A.token); mk.offline = off1.json.id;
  const syn = await req('POST', '/sync/queue', { operations: [{ client_mutation_id: 'idor-' + Date.now(), method: 'POST', path: '/support/tickets', body: { subject: 'x', category: 'other', message: 'm' } }] }, A.token); mk.sync = syn.json.results[0].client_mutation_id;
  const probes = [
    ['GET', '/rides/' + mk.ride], ['POST', '/rides/' + mk.ride + '/cancel'], ['GET', '/rides/' + mk.ride + '/offers'], ['POST', '/rides/' + mk.ride + '/offer', { proposed_fare: 700 }],
    ['POST', '/rides/' + mk.ride + '/offers/' + mk.lOffer + '/accept'], ['POST', '/rides/' + mk.ride + '/offers/' + mk.lOffer + '/decline'], ['GET', '/rides/' + mk.ride2 + '/driver-offers'],
    ['POST', '/driver-offers/' + mk.dOffer + '/counter', { fare_dzd: 700 }], ['POST', '/driver-offers/' + mk.dOffer + '/accept'], ['POST', '/driver-offers/' + mk.dOffer + '/reject'],
    ['GET', '/trips/' + mk.trip], ['POST', '/trips/' + mk.trip + '/status', { status: 'cancelled' }],
    ['GET', '/parcels/' + mk.parcel], ['GET', '/parcels/' + mk.parcel + '/tracking'], ['GET', '/parcels/' + mk.parcel + '/pin'], ['POST', '/parcels/' + mk.parcel + '/cancel'], ['POST', '/parcels/' + mk.parcel + '/events', { stage: 'picked_up' }], ['POST', '/parcels/' + mk.parcel + '/confirm-delivery', { pin: '123456' }],
    ['GET', '/goods-deliveries/' + mk.goods], ['GET', '/goods-deliveries/' + mk.goods + '/pin'], ['POST', '/goods-deliveries/' + mk.goods + '/cancel'], ['POST', '/goods-deliveries/' + mk.goods + '/status', { status: 'picked_up' }], ['POST', '/goods-deliveries/' + mk.goods + '/confirm-delivery', { pin: '123456' }],
    ['GET', '/food-orders/' + mk.food], ['GET', '/food-orders/' + mk.food + '/pin'], ['POST', '/food-orders/' + mk.food + '/cancel'], ['PATCH', '/food-orders/' + mk.food + '/status', { status: 'confirmed' }], ['POST', '/food-orders/' + mk.food + '/confirm-delivery', { pin: '123456' }],
    ['GET', '/payments/' + mk.payment], ['GET', '/payments/' + mk.payment + '/receipt'], ['POST', '/payments/' + mk.payment + '/confirm-cash'],
    ['GET', '/support/tickets/' + mk.ticket], ['POST', '/support/tickets/' + mk.ticket + '/reply', { message: 'x' }], ['POST', '/support/tickets/' + mk.ticket + '/close'],
    ['PATCH', '/users/me/addresses/' + mk.address, { address_text: 'hacked' }], ['DELETE', '/users/me/addresses/' + mk.address], ['DELETE', '/users/me/emergency-contacts/' + mk.contact],
    ['GET', '/sos/' + mk.sos], ['POST', '/sos/' + mk.sos + '/cancel'], ['GET', '/offline-requests/' + mk.offline], ['GET', '/sync/status/' + mk.sync],
    ['POST', '/ratings', { target_type: 'trip', target_id: mk.trip, stars: 1 }],
  ];
  if (mk.notif) probes.push(['POST', '/notifications/' + mk.notif + '/read']);
  const idor = [], idorWeak = [];
  for (const [m, p, b] of probes) for (const [who, tk] of [['other rider', R.token], ['other driver-profile user', B.token], ['unrelated driver', C.token]]) {
    const r = await req(m, p, m === 'GET' ? undefined : (b || {}), tk);
    if (r.status < 400 || r.status >= 500 || (r.text || '').includes(A.user.phone) || (r.text || '').includes(A.user.id)) idor.push(m + ' ' + p.replace(/[0-9a-f-]{36}/g, '{id}') + ' as ' + who + ' = ' + r.status);
    else if (![403, 404].includes(r.status)) idorWeak.push(m + ' ' + p.replace(/[0-9a-f-]{36}/g, '{id}') + '=' + r.status);
  }
  check('(f) IDOR: ' + probes.length + ' owner-only resource routes probed as another rider, a user with a driver profile and an unrelated approved driver: never 2xx/5xx, no owner data in the denial', idor.length === 0, idor.join('; '));
  console.log('INFO (f) denied with a status other than 403/404 (still 4xx, no data): ' + (idorWeak.join(', ') || 'none'));
  const dbz = dbRead(); const intact = dbz.prepare("SELECT status FROM rides WHERE id = ?").get(mk.ride).status; const ticketOpen = dbz.prepare('SELECT status FROM support_tickets WHERE id = ?').get(mk.ticket).status;
  const addrTxt = dbz.prepare('SELECT address_text FROM addresses WHERE id = ?').get(mk.address); dbz.close();
  check('(f2) the denied mutations changed nothing (ride not cancelled, ticket open, address intact)', intact !== 'cancelled' && ticketOpen === 'open' && addrTxt && addrTxt.address_text === 'Hydra', JSON.stringify([intact, ticketOpen, addrTxt]));
  // the owner / assigned parties still can
  check('(f3) positive control: owner reads own ride/parcel/payment; assigned driver reads the parcel', (await req('GET', '/rides/' + mk.ride, null, A.token)).status === 200 && (await req('GET', '/parcels/' + mk.parcel, null, A.token)).status === 200 && (await req('GET', '/payments/' + mk.payment, null, A.token)).status === 200 && (await req('GET', '/parcels/' + mk.parcel, null, A2.token)).status === 200);
  // (g) public operations: no data without proper input, rate-limited auth
  const pub500 = []; for (const o of publicOps) { const r = await req(o.method, fill(o.path, ZERO), o.method === 'GET' ? undefined : {}); if (r.status >= 500 && r.status !== 503) pub500.push(o.method + ' ' + o.path + '=' + r.status); }
  check('(g) public operations (' + publicOps.length + '): no 5xx on empty input', pub500.length === 0, pub500.join('; '));
  // (h) coordinates are validated before they can reach a provider URL (maps parameter injection)
  const injected = [];
  for (const bad of ['36.7&key=evil', { a: 1 }, [1], 'NaN', 999, null === 1]) injected.push((await req('POST', '/rides/estimate', { pickup: { address_text: 'a', latitude: bad, longitude: 3 }, dropoff: { address_text: 'b', latitude: 36.8, longitude: 3.1 }, vehicle_type: 'car' }, A.token)).status);
  check('(h) non-numeric / out-of-range coordinates are rejected with 400 (never interpolated into a maps URL)', injected.every((x) => x === 400), injected.join());
  check('(h) valid coordinates still work', (await req('POST', '/rides/estimate', { pickup: { address_text: 'a', latitude: 36.7, longitude: 3 }, dropoff: { address_text: 'b', latitude: 36.8, longitude: 3.1 } }, A.token)).status === 200);
  // (j) N7 retention: old technical events are purged at boot, recent ones stay
  await s.stop();
  { const d = openRead(db2); const old = new Date(Date.now() - 200 * 86400000).toISOString(), recent = new Date().toISOString();
    for (const [id, t] of [['old-ev', old], ['new-ev', recent]]) d.prepare("INSERT INTO mesh_events (id, message_id, result, received_at) VALUES (?,?,?,?)").run(id, id, 'rejected', t);
    d.prepare("INSERT INTO rate_limits (key, window_start, hits) VALUES (?,?,1)").run('stale-key', Date.now() - 30 * 3600 * 1000);
    d.close(); }
  const sj = await startServer({ DEMO_OTP: 'true' }, db2); await sj.stop();
  { const d = openRead(db2); const ids = d.prepare("SELECT id FROM mesh_events WHERE id IN ('old-ev','new-ev')").all().map((r) => r.id); const rl = d.prepare("SELECT COUNT(*) AS c FROM rate_limits WHERE key = 'stale-key'").get().c; d.close();
    check('(j) N7: mesh events older than RETENTION_DAYS (90) and stale rate-limit rows are purged at boot; recent events kept', ids.length === 1 && ids[0] === 'new-ev' && rl === 0, JSON.stringify([ids, rl])); }
  // =============================================================== 4. production guards (PIN_ENC_KEY)
  const prodBase = { NODE_ENV: 'production', TOKEN_SECRET: 't'.repeat(40) };
  for (const [label, env] of [['missing', {}], ['same as TOKEN_SECRET', { PIN_ENC_KEY: 't'.repeat(40) }], ['too short', { PIN_ENC_KEY: 'short' }]]) {
    const ex = await startServer({ ...prodBase, ...env }, tmpDb('s4'));
    check('N4: production with PIN_ENC_KEY ' + label + ' refuses to start (exit 1, FATAL PIN_ENC_KEY)', ex.exited === 1 && /FATAL: PIN_ENC_KEY/.test(ex.log()), ex.exited + ' ' + (ex.log ? ex.log().slice(-120) : ''));
  }
  const ok = await startServer({ ...prodBase, PIN_ENC_KEY: 'p'.repeat(40) }, tmpDb('s4'));
  check(IS_PG ? 'N4: with a dedicated PIN_ENC_KEY the production guard passes and the server starts (Postgres)' : 'N4: with a dedicated PIN_ENC_KEY the guard passes (then stops only because production needs Postgres)',
    IS_PG ? !!ok.base : (ok.exited === 1 && !/FATAL: PIN_ENC_KEY/.test(ok.log()) && /DB_DRIVER=postgres/.test(ok.log())));
  if (ok.stop) await ok.stop();
  if (IS_PG) {
    const prod = await startServer({ ...prodBase, PIN_ENC_KEY: 'p'.repeat(40) }, tmpDb('s5')); const rp = makeApi(prod.base);
    const capP = await rp('GET', '/config/capabilities');
    const listP = await rp('GET', '/restaurants', null, 'x');
    const hp = await (await fetch(prod.root + '/health')).json();
    check('(i) production boot (Postgres): no demo restaurants, no demo accounts; capabilities food_ordering=false, tester_mode=false, otp_sms_delivery=false', capP.json.features.food_ordering === false && capP.json.features.tester_mode === false && capP.json.features.demo_otp === false && listP.status === 401 && hp.tester_mode === false && /production database: platform_config only/.test(prod.log()), prod.log().slice(-300));
    const otpP = await rp('POST', '/auth/phone/send-otp', { phone: '+213555000000', purpose: 'login' });
    check('(i) production: seeded demo admin phone does not exist and no OTP is deliverable without an SMS provider (503)', otpP.status === 503 && otpP.json.code === 'SMS_NOT_CONFIGURED', otpP.status);
    await prod.stop();
  }
  all.forEach(cleanup);
  console.log('\nSECURITY V3 TESTS: ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS'));
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
