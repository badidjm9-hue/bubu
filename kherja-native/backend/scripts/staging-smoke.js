#!/usr/bin/env node
// BUBU HTTP end-to-end smoke test for a running API (local, staging). Zero dependencies, Node >= 18 (fetch).
//   node backend/scripts/staging-smoke.js [BASE_URL] [--with-rate-limit] [--json]      (default http://localhost, or $SMOKE_BASE)
// BASE_URL may be the origin or origin + /api/v1. Exit 0 = no FAIL (SKIPPED is allowed), 1 = a FAIL, 2 = cannot run.
// Accounts: with TESTER_MODE on (staging) it uses ONLY the four fictional tester accounts (design/status/tester_accounts.md,
//   OTP = $SMOKE_TESTER_OTP, default 2468) and needs nothing else. With DEMO_OTP=true (local dev only) it creates throwaway
//   accounts + an admin (+213555000000, OTP 1234) and also runs the checks that need admin rights (pending/suspended drivers, ...).
// It NEVER enables anything, never purges data and writes only ordinary rows (rides, parcels, scheduled rides) for the tester/throwaway users.
// Optional, local scratch DB only: SMOKE_DB=<sqlite file | postgres URL> enables the commission-block check (ages an accrual, runs settlement).
// --with-rate-limit: also hammers OTP sends for one random number until 429. OFF by default on non-local hosts: it burns the caller IP's
//   hourly OTP quota (15/h by default) which would lock out the next tester login from the same IP.
'use strict';
const crypto = require('node:crypto');
const args = process.argv.slice(2);
const flag = (f) => args.includes(f);
let ORIGIN = (args.find((a) => !a.startsWith('--')) || process.env.SMOKE_BASE || 'http://localhost').replace(/\/+$/, '').replace(/\/api\/v1$/, '');
const API = ORIGIN + '/api/v1';
const LOCAL = /^https?:\/\/(localhost|127\.0\.0\.1|\[::1\])(:|\/|$)/.test(ORIGIN);
const TESTER_OTP = process.env.SMOKE_TESTER_OTP || '2468';
const T = { pax: '+213555010001', drv: '+213555010002', paxF: '+213555010003', drvF: '+213555010004' };
const results = [];
let ctx = {};

async function http(method, path, body, token, headers, raw) {
  const url = raw ? ORIGIN + path : API + path;
  const res = await fetch(url, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(headers || {}) }, body: body !== undefined && body !== null ? JSON.stringify(body) : undefined, redirect: 'manual' });
  const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) { /* not json */ }
  return { status: res.status, json, text, headers: res.headers };
}
class Skip extends Error {}
const skip = (why) => { throw new Skip(why); };
const must = (cond, detail) => { if (!cond) throw new Error(detail === undefined ? 'assertion failed' : (typeof detail === 'string' ? detail : JSON.stringify(detail)).slice(0, 220)); };
async function step(area, name, fn) {
  try { const r = await fn(); results.push({ area, name, status: 'PASS', note: typeof r === 'string' ? r : '' }); }
  catch (e) { results.push(e instanceof Skip ? { area, name, status: 'SKIPPED', note: e.message } : { area, name, status: 'FAIL', note: String(e && e.message || e).slice(0, 240) }); }
}
const rnd = () => '+2135' + String(crypto.randomInt(10000000, 99999999));
const algiersDate = (plusDays) => new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Algiers', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date(Date.now() + plusDays * 86400000));
const PICK = { address_text: 'Hydra, Alger', latitude: 36.7448, longitude: 3.0455 }, DROP = { address_text: 'Grande Poste, Alger', latitude: 36.7737, longitude: 3.06 };
const rideBody = (x) => ({ pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 700, ...(x || {}) });
const parcelBody = (x) => ({ pickup: PICK, dropoff: DROP, recipient_name: 'Smoke Recipient', recipient_phone: '+213555987600', size: 'small', payment_method: 'cash', ...(x || {}) });
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];

async function otpLogin(phone, otp, purpose) {
  const s = await http('POST', '/auth/phone/send-otp', { phone, purpose: purpose || 'login' });
  must(s.status === 200, 'send-otp HTTP ' + s.status + ' ' + (s.json && s.json.code));
  const v = await http('POST', '/auth/phone/verify-otp', { phone, otp });
  must(v.status === 200 && v.json && v.json.access_token, 'verify-otp HTTP ' + v.status + ' ' + (v.json && v.json.code));
  return { token: v.json.access_token, refresh: v.json.refresh_token, user: v.json.user, id: v.json.user.id, phone };
}

(async () => {
  let health;
  // Render free services sleep after ~15 min idle and take ~30-60 s to wake: retry /health for up to ~2 minutes (local: fails fast).
  for (let i = 0, last; ; i++) {
    try { health = await http('GET', '/health', null, null, null, true); if (health.status === 200 || LOCAL) break; last = 'HTTP ' + health.status; } catch (e) { last = e.message; if (LOCAL) { console.error('smoke: cannot reach ' + ORIGIN + ' (' + last + ')'); process.exit(2); } }
    if (i >= 12) { console.error('smoke: ' + ORIGIN + ' not healthy after ~2 min (' + last + ')'); process.exit(2); }
    console.error('waiting for ' + ORIGIN + ' to wake up (' + last + ')...'); await new Promise((r) => setTimeout(r, 10000));
  }
  const h = health.json || {};
  ctx.tester = h.tester_mode === true; ctx.demo = h.demo_otp === true;

  // ------------------------------------------------------------------ platform
  await step('platform', 'GET /health -> 200 status ok, no secrets', async () => {
    must(health.status === 200 && h.status === 'ok' && h.service === 'bubu-api', health.status);
    const bad = JSON.stringify(h).match(/(postgres(ql)?:\/\/|AIza[0-9A-Za-z_-]{20,}|sk-[A-Za-z0-9]{20,})/); must(!bad, 'health leaks a credential-looking string');
    return 'demo_otp=' + h.demo_otp + ' tester_mode=' + h.tester_mode;
  });
  await step('platform', 'DEMO_OTP is off (anyone-can-log-in switch)', async () => {
    if (ctx.demo && !LOCAL) throw new Error('CRITICAL: demo_otp=true on a non-local host: anyone can sign in as anyone with OTP 1234');
    if (ctx.demo) return 'demo_otp=true on localhost (dev only)';
    return 'demo_otp=false';
  });
  await step('platform', 'security headers + no x-powered-by', async () => {
    must(/nosniff/i.test(health.headers.get('x-content-type-options') || ''), 'x-content-type-options missing');
    must(!health.headers.get('x-powered-by'), 'x-powered-by present');
  });
  let caps;
  await step('platform', 'GET /config/capabilities (real flags)', async () => {
    const r = await http('GET', '/config/capabilities'); caps = r.json;
    must(r.status === 200 && caps && caps.features && typeof caps.features === 'object', r.status);
    must(typeof caps.privacy_policy_version === 'string', 'no privacy_policy_version');
    const f = caps.features; return ['otp_sms_delivery', 'push_notifications', 'bubu_ai', 'tester_mode'].map((k) => k + '=' + JSON.stringify(f[k])).join(' ');
  });
  await step('platform', 'unauthenticated /users/me -> 401; unknown route -> 404 JSON', async () => {
    must((await http('GET', '/users/me')).status === 401, '401 expected');
    const r = await http('GET', '/definitely-not-a-route', null, 'x'); must([401, 404].includes(r.status), r.status);
  });

  // ------------------------------------------------------------------ accounts
  if (!ctx.tester && !ctx.demo) {
    results.push({ area: 'auth', name: 'sign-in possible', status: 'FAIL', note: 'neither TESTER_MODE nor DEMO_OTP is on: no way to sign in without real SMS. Enable TESTER_MODE (staging) and seed testers.' });
    return report(2);
  }
  let pax, drv, paxF, drvF, admin = null;
  await step('auth', ctx.tester ? 'tester accounts sign in (4 phones, fixed OTP)' : 'throwaway accounts register + sign in (DEMO_OTP)', async () => {
    if (ctx.tester) {
      pax = await otpLogin(T.pax, TESTER_OTP); drv = await otpLogin(T.drv, TESTER_OTP); paxF = await otpLogin(T.paxF, TESTER_OTP); drvF = await otpLogin(T.drvF, TESTER_OTP);
      must(drv.user.role === 'driver' && pax.user.role === 'rider', 'unexpected roles ' + pax.user.role + '/' + drv.user.role);
      return 'testers: ' + [pax, drv, paxF, drvF].map((a) => a.user.role).join(',');
    }
    admin = await otpLogin('+213555000000', '1234');
    const reg = async (role, gender) => {
      const ph = rnd(); await http('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'register' });
      const v = await http('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' }); must(v.status === 200, 'verify ' + v.status);
      const r = await http('POST', '/auth/register', { phone: ph, full_name: 'Smoke ' + role, role: role === 'driver' ? 'driver' : 'rider', language: 'fr' }, v.json.access_token);
      must([200, 201].includes(r.status), 'register HTTP ' + r.status + ' ' + (r.json && r.json.code));
      const a = await otpLogin(ph, '1234');
      if (gender) await http('PATCH', '/users/me', { gender }, a.token);
      return a;
    };
    const mkDriver = async (gender) => {
      const a = await reg('rider', gender);
      const rg = await http('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Toyota', model: 'Corolla', plate_number: 'SM-' + crypto.randomInt(1000, 99999) }, city: 'Algiers', wilaya: 'Alger' }, a.token);
      must(rg.status === 201 || rg.status === 200, 'drivers/register ' + rg.status);
      for (const d of DOCS) { const up = await http('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, a.token); await http('POST', '/admin/drivers/' + rg.json.id + '/documents/' + up.json.id + '/review', { status: 'approved' }, admin.token); }
      must((await http('POST', '/admin/drivers/' + rg.json.id + '/approve', {}, admin.token)).status === 200, 'approve');
      const b = await otpLogin(a.phone, '1234'); b.pid = rg.json.id; return b;
    };
    pax = await reg('rider', 'male'); paxF = await reg('rider', 'female'); drv = await mkDriver('male'); drvF = await mkDriver('female');
    must((await http('PATCH', '/admin/drivers/' + drvF.pid + '/gender', { verified: true }, admin.token)).status === 200, 'verify female driver');
    return 'created 4 throwaway accounts + admin';
  });
  if (!pax || !drv) return report(2);
  await step('auth', 'GET /users/me for each account', async () => {
    for (const a of [pax, drv, paxF, drvF]) { const r = await http('GET', '/users/me', null, a.token); must(r.status === 200 && r.json.phone === a.phone, 'me ' + r.status); }
  });
  await step('auth', 'wrong OTP is rejected; wrong-OTP never returns tokens', async () => {
    await http('POST', '/auth/phone/send-otp', { phone: T.paxF, purpose: 'login' }).catch(() => 0);
    const v = await http('POST', '/auth/phone/verify-otp', { phone: ctx.tester ? T.paxF : paxF.phone, otp: '0000' });
    must([400, 401].includes(v.status) && !(v.json && v.json.access_token), 'HTTP ' + v.status);
  });
  await step('auth', 'refresh token -> new access token; logout revokes refresh', async () => {
    const a = await otpLogin(ctx.tester ? T.paxF : paxF.phone, ctx.tester ? TESTER_OTP : '1234');
    const r = await http('POST', '/auth/refresh', { refresh_token: a.refresh }); must(r.status === 200 && r.json.access_token, 'refresh ' + r.status);
    const lo = await http('POST', '/auth/logout', { refresh_token: r.json.refresh_token || a.refresh }, r.json.access_token); must([200, 204].includes(lo.status), 'logout ' + lo.status);
    const again = await http('POST', '/auth/refresh', { refresh_token: r.json.refresh_token || a.refresh }); must([400, 401].includes(again.status), 'revoked refresh still works: ' + again.status);
  });
  await step('auth', 'non-E.164 phone is rejected (400)', async () => { must((await http('POST', '/auth/phone/send-otp', { phone: '0555123456', purpose: 'login' })).status === 400, 'expected 400'); });

  // ------------------------------------------------------------------ ride: request -> offer -> accept -> complete
  const online = async (d) => { const r = await http('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, d.token); must(r.status === 200, 'drivers/online HTTP ' + r.status + ' ' + (r.json && r.json.code)); };
  let ride, offer;
  await step('ride', 'estimate (server-side price)', async () => {
    const r = await http('POST', '/rides/estimate', { pickup: PICK, dropoff: DROP, vehicle_type: 'car' }, pax.token);
    must(r.status === 200 && r.json.estimates && r.json.estimates[0].fare_dzd > 0, r.status); return r.json.estimates[0].fare_dzd + ' DZD';
  });
  await step('ride', 'driver goes online; passenger requests a ride', async () => {
    await online(drv);
    const r = await http('POST', '/rides', rideBody(), pax.token, { 'Idempotency-Key': crypto.randomUUID() });
    must(r.status === 201 && r.json.id, 'create ride HTTP ' + r.status + ' ' + (r.json && r.json.code)); ride = r.json;
  });
  await step('ride', 'driver sees it in the queue and opens an offer (negotiation)', async () => {
    const q = await http('GET', '/drivers/requests?page_size=100', null, drv.token); must(q.status === 200 && q.json.data.some((x) => x.id === ride.id), 'ride not in the driver queue');
    const o = await http('POST', '/rides/' + ride.id + '/driver-offers', {}, drv.token); must(o.status === 201, 'driver-offers ' + o.status + ' ' + (o.json && o.json.code)); offer = o.json;
    const rr = await http('GET', '/rides/' + ride.id, null, pax.token); must(['searching', 'offered', 'counter_offered'].includes(rr.json.status), 'driver action must NOT confirm the ride: ' + rr.json.status);
  });
  await step('ride', 'passenger accepts the offer -> ride accepted + trip created (driver cannot self-confirm)', async () => {
    const self = await http('POST', '/driver-offers/' + offer.id + '/accept', {}, drv.token); must(self.status >= 400 && self.status < 500, 'driver accepted his own thread: ' + self.status);
    const a = await http('POST', '/driver-offers/' + offer.id + '/accept', {}, pax.token); must(a.status === 200, 'passenger accept ' + a.status + ' ' + (a.json && a.json.code));
    const rr = await http('GET', '/rides/' + ride.id, null, pax.token); must(rr.json.status === 'accepted' && rr.json.driver_id, 'ride status ' + rr.json.status);
  });
  let tripId;
  await step('ride', 'trip progresses en_route -> arrived -> in_progress -> completed; cash; rating', async () => {
    const act = await http('GET', '/trips/active', null, drv.token); tripId = act.json && act.json.trip && act.json.trip.id; must(tripId, 'no active trip for the driver');
    for (const s of ['driver_en_route', 'arrived', 'in_progress', 'completed']) { const r = await http('POST', '/trips/' + tripId + '/status', { status: s, latitude: 36.76, longitude: 3.05 }, drv.token); must(r.status === 200, s + ' -> HTTP ' + r.status + ' ' + (r.json && r.json.code)); }
    const stranger = await http('GET', '/trips/' + tripId, null, paxF.token); must(stranger.status === 403 || stranger.status === 404, 'other passenger can read the trip: ' + stranger.status);
    const rt = await http('POST', '/ratings', { target_type: 'trip', target_id: tripId, stars: 5, comment: 'smoke' }, pax.token); must(rt.status === 201, 'rating HTTP ' + rt.status);
    const hist = await http('GET', '/drivers/history', null, drv.token); must(hist.status === 200, 'history ' + hist.status);
  });
  await step('ride', 'cancelling an open request closes it', async () => {
    const r = await http('POST', '/rides', rideBody(), pax.token); must(r.status === 201, 'create ' + r.status);
    const c = await http('POST', '/rides/' + r.json.id + '/cancel', { reason: 'other' }, pax.token); must(c.status === 200, 'cancel ' + c.status);
  });

  // ------------------------------------------------------------------ parcel + goods with 6-digit PIN
  async function deliveryFlow(kind) {
    const path = kind === 'parcel' ? '/parcels' : '/goods-deliveries';
    const body = kind === 'parcel' ? parcelBody() : { category: 'parcel', pickup_address: 'Hydra, Alger', dropoff_address: 'Grande Poste, Alger', pickup: PICK, dropoff: DROP, description: 'smoke', fare: 500, payment_method: 'cash' };
    const c = await http('POST', path, body, pax.token); must(c.status === 201, 'create ' + c.status + ' ' + (c.json && (c.json.code || c.json.message)));
    const pin = c.json.delivery_pin; must(/^\d{6}$/.test(pin || ''), 'PIN is not 6 digits: ' + pin); const id = c.json.id;
    must(!JSON.stringify((await http('GET', path + '/' + id, null, drv.token)).json || {}).includes(pin), 'GET by the driver leaks the PIN');
    // assignment: driver queue first (self-serve), else admin (DEMO only)
    let assigned = false;
    const acc = await http('POST', '/drivers/requests/' + id + '/accept', {}, drv.token); assigned = acc.status === 200;
    if (!assigned && admin) { const as = await http('POST', path + '/' + id + '/assign', { driver_id: drv.pid || (await http('GET', '/drivers/me', null, drv.token)).json.id }, admin.token); assigned = as.status === 200; }
    if (!assigned) return { id, pin, path, unassigned: acc.status + ' ' + (acc.json && acc.json.code) };
    const upd = await http('POST', path + '/' + id + (kind === 'parcel' ? '/events' : '/status'), kind === 'parcel' ? { stage: 'picked_up' } : { status: 'picked_up' }, drv.token); must([200, 201].includes(upd.status), 'picked_up ' + upd.status);
    return { id, pin, path };
  }
  for (const kind of ['parcel', 'goods']) {
    let d;
    await step('delivery', kind + ': create returns a 6-digit PIN once; assigned driver accepts + picks up', async () => {
      d = await deliveryFlow(kind); if (d.unassigned) skip('no way to assign a driver here (driver accept ' + d.unassigned + '; no admin in this mode)');
    });
    await step('delivery', kind + ': PIN rules (4-digit 400, wrong 401, other driver 403, correct 200, reuse 409, owner PIN view gone)', async () => {
      if (!d || d.unassigned) skip('no assigned ' + kind);
      const other = (p) => (p === '000000' ? '111111' : '000000');
      must((await http('POST', d.path + '/' + d.id + '/confirm-delivery', { pin: '1234' }, drv.token)).status === 400, '4-digit not 400');
      must((await http('POST', d.path + '/' + d.id + '/confirm-delivery', { pin: other(d.pin) }, drv.token)).status === 401, 'wrong PIN not 401');
      must((await http('POST', d.path + '/' + d.id + '/confirm-delivery', { pin: d.pin }, drvF.token)).status === 403, 'other driver not 403');
      const own = await http('GET', d.path + '/' + d.id + '/pin', null, pax.token); must(own.status === 200 && own.json.pin === d.pin, 'owner cannot re-view PIN ' + own.status);
      must((await http('GET', d.path + '/' + d.id + '/pin', null, drv.token)).status === 403, 'driver can read the PIN');
      const ok = await http('POST', d.path + '/' + d.id + '/confirm-delivery', { pin: d.pin }, drv.token); must(ok.status === 200 && ok.json.status === 'delivered', 'correct PIN ' + ok.status + ' ' + JSON.stringify(ok.json).slice(0, 80));
      must((await http('POST', d.path + '/' + d.id + '/confirm-delivery', { pin: d.pin }, drv.token)).status === 409, 'reuse not 409');
      must((await http('GET', d.path + '/' + d.id + '/pin', null, pax.token)).status === 409, 'PIN view after delivery not 409');
    });
  }

  // ------------------------------------------------------------------ women-driver rules
  await step('women', 'male passenger cannot request women-only (403 WOMEN_DRIVER_NOT_ALLOWED); female can (201)', async () => {
    const m = await http('POST', '/rides', rideBody({ prefer_female_driver: true }), pax.token); must(m.status === 403 && m.json.code === 'WOMEN_DRIVER_NOT_ALLOWED', 'male: ' + m.status + ' ' + (m.json && m.json.code));
    const f = await http('POST', '/rides', rideBody({ prefer_female_driver: true }), paxF.token); must(f.status === 201 && f.json.prefer_female_driver === true, 'female: ' + f.status + ' ' + (f.json && f.json.code)); ctx.womenRide = f.json;
  });
  await step('women', 'women-only request: male driver never sees it / cannot offer; verified female driver sees it', async () => {
    if (!ctx.womenRide) skip('no women-only ride'); await online(drv); await online(drvF);
    const qm = await http('GET', '/drivers/requests?page_size=100', null, drv.token); must(!qm.json.data.some((x) => x.id === ctx.womenRide.id), 'male driver sees the women-only ride');
    const om = await http('POST', '/rides/' + ctx.womenRide.id + '/driver-offers', {}, drv.token); must(om.status >= 400 && om.status < 500, 'male driver opened an offer: ' + om.status);
    const qf = await http('GET', '/drivers/requests?page_size=100', null, drvF.token); must(qf.json.data.some((x) => x.id === ctx.womenRide.id), 'female driver does not see it');
    await http('POST', '/rides/' + ctx.womenRide.id + '/cancel', { reason: 'other' }, paxF.token);
  });
  await step('women', 'GET /drivers/me exposes women_driver_eligible for the verified female driver only', async () => {
    const f = await http('GET', '/drivers/me', null, drvF.token), m = await http('GET', '/drivers/me', null, drv.token);
    must(f.json.women_driver_eligible === true && m.json.women_driver_eligible !== true, 'f=' + f.json.women_driver_eligible + ' m=' + m.json.women_driver_eligible);
  });

  // ------------------------------------------------------------------ driver permissions
  await step('permissions', 'a passenger cannot use driver endpoints (online/offer/requests)', async () => {
    for (const [m, p] of [['POST', '/drivers/online'], ['GET', '/drivers/requests'], ['GET', '/drivers/earnings']]) { const r = await http(m, p, m === 'POST' ? { latitude: 36.75, longitude: 3.05 } : null, pax.token); must(r.status === 403 || r.status === 404, m + ' ' + p + ' -> ' + r.status); }
    const r = await http('POST', '/rides', rideBody(), paxF.token); const o = await http('POST', '/rides/' + r.json.id + '/driver-offers', {}, pax.token); must(o.status >= 400 && o.status < 500, 'rider opened an offer: ' + o.status);
    await http('POST', '/rides/' + r.json.id + '/cancel', { reason: 'other' }, paxF.token);
  });
  await step('permissions', 'a passenger/driver cannot reach admin endpoints (403)', async () => {
    for (const a of [pax, drv]) must((await http('GET', '/admin/stats', null, a.token)).status === 403, 'admin/stats not 403');
    must((await http('GET', '/admin/testers', null, drv.token)).status === 403, 'admin/testers not 403');
  });
  await step('permissions', 'cross-user isolation: another passenger cannot read my ride, parcel or offers', async () => {
    const r = await http('POST', '/rides', rideBody(), pax.token); const id = r.json.id;
    must((await http('GET', '/rides/' + id, null, paxF.token)).status !== 200, 'ride readable'); must((await http('GET', '/rides/' + id + '/driver-offers', null, paxF.token)).status === 403, 'offers readable');
    await http('POST', '/rides/' + id + '/cancel', { reason: 'other' }, pax.token);
  });
  await step('permissions', 'PENDING driver (docs not approved) cannot go online or offer', async () => {
    if (!admin) skip('needs DEMO_OTP/admin to create a pending driver (not possible with tester accounts only)');
    const a = await otpLogin(rnd(), '1234'); const rg = await http('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Kia', model: 'Rio', plate_number: 'PD-' + crypto.randomInt(1000, 9999) }, city: 'Algiers', wilaya: 'Alger' }, a.token); must([200, 201].includes(rg.status), 'register ' + rg.status);
    const t = (await otpLogin(a.phone, '1234')).token; const on = await http('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, t); must(on.status === 403, 'pending driver online -> ' + on.status);
    const r = await http('POST', '/rides', rideBody(), pax.token); const o = await http('POST', '/rides/' + r.json.id + '/driver-offers', {}, t); must(o.status >= 400 && o.status < 500, 'pending driver offered: ' + o.status);
    await http('POST', '/rides/' + r.json.id + '/cancel', { reason: 'other' }, pax.token);
    const ap = await http('GET', '/drivers/approval-status', null, t); must(ap.status === 200, 'approval-status ' + ap.status);
  });
  await step('permissions', 'SUSPENDED driver cannot sign in / act', async () => {
    if (!admin) skip('needs DEMO_OTP/admin');
    const a = await otpLogin(rnd(), '1234'); const s = await http('PATCH', '/admin/users/' + a.id, { status: 'suspended' }, admin.token); must(s.status === 200, 'suspend ' + s.status);
    const me = await http('GET', '/users/me', null, a.token); must(me.status === 401 || me.status === 403, 'suspended user still works: ' + me.status);
  });
  await step('permissions', 'commission: driver can read own commission summary', async () => {
    const r = await http('GET', '/drivers/commission', null, drv.token); must(r.status === 200 && typeof r.json === 'object', 'HTTP ' + r.status);
    return ctx.tester ? 'tester drivers accrue no commission by design' : '';
  });
  await step('permissions', 'commission OVERDUE block (403 COMMISSION_OVERDUE on offers)', async () => {
    if (!process.env.SMOKE_DB) skip('needs direct access to a LOCAL scratch DB (SMOKE_DB); covered by test-commission 65/65 + commission-engine 46/46. Tester drivers accrue no commission by design.');
    if (!admin) skip('needs admin (DEMO_OTP)');
    const db = await openScratch(process.env.SMOKE_DB);
    try {
      const me = (await http('GET', '/drivers/me', null, drv.token)).json;
      db.prepare("INSERT INTO commission_accruals (id, driver_id, source_type, source_id, gross_dzd, rate, commission_dzd, status, created_at) VALUES (?,?,?,?,?,?,?,?,?)").run('smoke-acc-' + crypto.randomUUID(), me.id, 'ride', 'smoke-old-ride', 1000, 0.15, 150, 'accrued', new Date(Date.now() - 21 * 86400000).toISOString());
    } finally { db.close(); }
    await http('POST', '/admin/commissions/run-settlement', {}, admin.token);
    const r = await http('POST', '/rides', rideBody(), pax.token); const o = await http('POST', '/rides/' + r.json.id + '/driver-offers', {}, drv.token);
    must(o.status === 403 && o.json.code === 'COMMISSION_OVERDUE', 'blocked driver offer -> ' + o.status + ' ' + (o.json && o.json.code));
    await http('POST', '/rides/' + r.json.id + '/cancel', { reason: 'other' }, pax.token);
  });

  // ------------------------------------------------------------------ BUBU AI
  const aiOn = !!(caps && caps.features && caps.features.bubu_ai);
  await step('ai', 'GET /ai/status never exposes keys; reports configured flag', async () => {
    const r = await http('GET', '/ai/status', null, pax.token); must(r.status === 200, 'HTTP ' + r.status);
    must(!/AIza|api[_-]?key/i.test(r.text), 'status leaks a key'); must(!!r.json.configured === aiOn, 'status.configured=' + r.json.configured + ' vs capability ' + aiOn);
    return 'configured=' + !!r.json.configured;
  });
  if (!aiOn) {
    await step('ai', 'without Gemini config the AI endpoints answer 503 AI_NOT_CONFIGURED (consent first)', async () => {
      const c = await http('GET', '/ai/consent', null, pax.token); must(c.status === 200 && c.json.required_version, 'consent GET ' + c.status);
      const ok = await http('POST', '/ai/consent', { version: c.json.required_version }, pax.token); must([200, 201].includes(ok.status), 'consent POST ' + ok.status);
      const r = await http('POST', '/ai/conversations', {}, pax.token); must(r.status === 503 && r.json.code === 'AI_NOT_CONFIGURED', r.status + ' ' + (r.json && r.json.code));
      await http('DELETE', '/ai/consent', null, pax.token);
    });
    for (const n of ['AI chat message round trip', 'AI booking via pending action + confirm']) results.push({ area: 'ai', name: n, status: 'SKIPPED', note: 'SKIPPED: bubu_ai capability off (no GEMINI_API_KEY / AI_PROVIDER=double)' });
  } else {
    await step('ai', 'no consent -> 403 AI_CONSENT_REQUIRED', async () => {
      const u = ctx.tester ? paxF : pax; await http('DELETE', '/ai/consent', null, u.token);
      const r = await http('POST', '/ai/conversations', {}, u.token); must(r.status === 403 && r.json.code === 'AI_CONSENT_REQUIRED', r.status + ' ' + (r.json && r.json.code));
    });
    await step('ai', 'consent -> conversation -> message round trip (assistant reply stored)', async () => {
      const c = await http('GET', '/ai/consent', null, pax.token); const ok = await http('POST', '/ai/consent', { version: c.json.required_version }, pax.token); must([200, 201].includes(ok.status), 'consent ' + ok.status);
      const conv = await http('POST', '/ai/conversations', { lang: 'en' }, pax.token); must(conv.status === 201 || conv.status === 200, 'conv ' + conv.status + ' ' + (conv.json && conv.json.code));
      const m = await http('POST', '/ai/conversations/' + conv.json.id + '/messages', { text: 'hello' }, pax.token); must(m.status === 200 && m.json.assistant_message && m.json.assistant_message.content !== undefined, 'message ' + m.status + ' ' + JSON.stringify(m.json).slice(0, 100));
      const g = await http('GET', '/ai/conversations/' + conv.json.id, null, pax.token); must(g.status === 200, 'get ' + g.status);
      must((await http('GET', '/ai/conversations/' + conv.json.id, null, paxF.token)).status !== 200, 'another user can read my conversation');
      must((await http('DELETE', '/ai/consent', null, pax.token)).status === 200, 'withdraw');
      must((await http('POST', '/ai/conversations/' + conv.json.id + '/messages', { text: 'x' }, pax.token)).status === 403, 'message after withdrawal not 403');
    });
    results.push({ area: 'ai', name: 'AI booking via pending action + confirm', status: 'SKIPPED', note: 'needs a scripted model: covered by test-ai-booking (39) with AI_PROVIDER=double; a live Gemini reply is not deterministic' });
  }

  // ------------------------------------------------------------------ scheduled rides / routines
  let sched;
  await step('scheduling', 'schedule a ride 3 days ahead (server estimate), list, cancel', async () => {
    const day = algiersDate(3);
    const r = await http('POST', '/scheduled-rides', { pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', local: { date: day, time: '08:00' } }, pax.token); must(r.status === 201, 'create ' + r.status + ' ' + JSON.stringify(r.json).slice(0, 100)); sched = r.json;
    must(r.json.status === 'scheduled' && r.json.fare_estimate_dzd > 0 && r.json.driver === null, 'unexpected ' + JSON.stringify(r.json).slice(0, 100));
    const l = await http('GET', '/scheduled-rides', null, pax.token); must(l.status === 200 && l.json.data.some((x) => x.id === sched.id), 'not listed');
    must((await http('GET', '/scheduled-rides/' + sched.id, null, paxF.token)).status !== 200, 'another user can read it');
    must((await http('POST', '/scheduled-rides/' + sched.id + '/cancel', {}, pax.token)).status === 200, 'cancel');
    const past = await http('POST', '/scheduled-rides', { pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', local: { date: algiersDate(-1), time: '08:00' } }, pax.token); must(past.status === 400 || past.status === 409 || past.status === 422, 'past ride accepted: ' + past.status);
  });
  await step('scheduling', 'routine: create (weekly), pause, resume, delete', async () => {
    const r = await http('POST', '/routines', { name: 'Smoke', pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', frequency: 'weekly', weekdays: [1, 2, 3, 4, 7], time: '07:30', start_date: algiersDate(0) }, pax.token); must(r.status === 201 && r.json.status === 'active', 'create ' + r.status + ' ' + JSON.stringify(r.json).slice(0, 100));
    const id = r.json.id;
    must((await http('POST', '/routines/' + id + '/pause', {}, pax.token)).status === 200, 'pause'); must((await http('POST', '/routines/' + id + '/resume', {}, pax.token)).status === 200, 'resume');
    must((await http('DELETE', '/routines/' + id, null, pax.token)).status === 200, 'delete');
    // planned occurrences are removed with the routine; leave nothing behind
    const l = await http('GET', '/scheduled-rides?page_size=100', null, pax.token); for (const s of (l.json.data || []).filter((x) => x.routine_id === id && x.status === 'scheduled')) await http('POST', '/scheduled-rides/' + s.id + '/cancel', {}, pax.token);
  });
  await step('scheduling', 'driver: scheduled proposals + upcoming list answer 200 (night dispatch itself is time-driven)', async () => {
    for (const p of ['/drivers/scheduled-proposals', '/drivers/scheduled-rides']) { const r = await http('GET', p, null, drv.token); must(r.status === 200 && Array.isArray(r.json.data), p + ' ' + r.status); }
  });

  // ------------------------------------------------------------------ SOS (no SMS provider: must say so, not pretend)
  await step('safety', 'emergency contact + SOS: honest SMS status (never "sent" without a provider)', async () => {
    const c = await http('POST', '/users/me/emergency-contacts', { name: 'Smoke Contact', phone: '+213555987611', relation: 'friend' }, pax.token); must([200, 201, 409].includes(c.status), 'contact ' + c.status);
    const s = await http('POST', '/sos', { source: 'online', client_event_id: crypto.randomUUID(), captured_at: new Date().toISOString(), latitude: 36.75, longitude: 3.05 }, pax.token); must(s.status === 201 || s.status === 200, 'sos ' + s.status + ' ' + JSON.stringify(s.json).slice(0, 100));
    const smsLive = caps && caps.features && caps.features.sos_sms_to_contacts;
    if (!smsLive) must(!/"sent"\s*:\s*true|"status"\s*:\s*"sent"/.test(s.text), 'SOS claims SMS sent with no provider');
    if (s.json && s.json.id) await http('POST', '/sos/' + s.json.id + '/cancel', {}, pax.token);
    if (c.json && c.json.id) await http('DELETE', '/users/me/emergency-contacts/' + c.json.id, null, pax.token);
    return 'sos_sms_to_contacts=' + !!smsLive;
  });

  // ------------------------------------------------------------------ privacy
  await step('privacy', 'privacy page (HTML, marked DRAFT) + /legal/privacy version', async () => {
    const p = await http('GET', '/privacy?lang=fr', null, null, null, true); must(p.status === 200 && /text\/html/.test(p.headers.get('content-type')), 'page ' + p.status);
    const j = await http('GET', '/legal/privacy?lang=en'); must(j.status === 200 && j.json.version, 'json ' + j.status); return 'version ' + j.json.version + ' (' + String(j.json.status).slice(0, 30) + ')';
  });
  await step('privacy', 'consent record, export, data-request (export only; no deletion is requested)', async () => {
    const v = (await http('GET', '/legal/privacy')).json.version;
    must([200, 201].includes((await http('POST', '/users/me/consents', { doc: 'privacy', version: v }, paxF.token)).status), 'consent'); must((await http('POST', '/users/me/consents', { doc: 'privacy', version: '1999-old' }, paxF.token)).status === 409, 'stale consent version accepted');
    const ex = await http('GET', '/users/me/export', null, paxF.token); must(ex.status === 200 && ex.json && typeof ex.json === 'object', 'export ' + ex.status);
    must(!/scrypt\$|pin_hash|delivery_pin_hash|token_secret/i.test(ex.text), 'export contains hashes/secrets');
    must((await http('GET', '/users/me/data-requests', null, paxF.token)).status === 200, 'data-requests list');
    must((await http('GET', '/users/me/export')).status === 401, 'export without auth');
  });

  // ------------------------------------------------------------------ rate limit sanity
  await step('ratelimit', 'OTP sends are rate-limited per phone (429) and OTP verify attempts are bounded', async () => {
    if (!flag('--with-rate-limit') && !LOCAL) skip('off by default on remote hosts (burns the caller IP OTP quota); pass --with-rate-limit');
    const ph = rnd(); let got429 = false;
    for (let i = 0; i < 8 && !got429; i++) { const r = await http('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' }); if (r.status === 429) got429 = true; else must([200, 503].includes(r.status), 'unexpected ' + r.status); }
    if (!got429 && ctx.demo) skip('DEMO_OTP relaxes OTP limits 1000x on this server; start it with OTP_IP_PHONE_10MIN_LIMIT=3 to exercise this check');
    must(got429, 'no 429 after 8 OTP sends to the same phone');
    const v = []; for (let i = 0; i < 12; i++) v.push((await http('POST', '/auth/phone/verify-otp', { phone: ph, otp: String(1000 + i) })).status);
    must(!v.includes(200), 'a wrong OTP verified'); return 'got 429 on send; verify statuses ' + [...new Set(v)].join(',');
  });

  report();
})().catch((e) => { console.error('smoke crashed: ' + (e && e.stack || e)); process.exit(2); });

async function openScratch(target) {
  if (/^postgres(ql)?:\/\//.test(target)) {
    const { PgHandle } = require('../server/db'); const { resolvePgConfig } = require('../server/pgwire');
    return new PgHandle(resolvePgConfig({ ...process.env, DATABASE_URL: target }));
  }
  const { DatabaseSync } = require('node:sqlite'); const d = new DatabaseSync(target); d.exec('PRAGMA busy_timeout = 5000'); return d;
}

function report(forced) {
  const w = Math.max(...results.map((r) => r.name.length));
  console.log('\nBUBU smoke: ' + ORIGIN + '  [' + (ctx.tester ? 'TESTER_MODE' : '') + (ctx.demo ? ' DEMO_OTP' : '') + ']\n');
  for (const r of results) console.log(r.status.padEnd(8) + r.area.padEnd(12) + r.name.padEnd(w + 2) + (r.note || ''));
  const c = (s) => results.filter((r) => r.status === s).length;
  console.log('\nPASS ' + c('PASS') + '  FAIL ' + c('FAIL') + '  SKIPPED ' + c('SKIPPED'));
  if (flag('--json')) console.log(JSON.stringify(results));
  process.exit(forced || (c('FAIL') ? 1 : 0));
}
