// Shared helpers for the test-ai-*.js suites (each suite starts its OWN server on a free port with a scratch DB and the deterministic Gemini double).
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { startServer, makeApi, tmpDb, cleanup, openRead, IS_PG } = require('./test-util-v3');
const { tz } = require('./sched');

// ONE injected clock for the whole suite: AI_TEST_NOW (ISO, default = real now) is passed to every server it starts (honoured only with AI_TEST_CLOCK=true),
// so results do not depend on the hour the suite is run at. nowMs() advances in real time like the server's clock.
const NOW0 = process.env.AI_TEST_NOW && Number.isFinite(Date.parse(process.env.AI_TEST_NOW)) ? Date.parse(process.env.AI_TEST_NOW) : Date.now(), T0 = Date.now();
const nowMs = () => NOW0 + (Date.now() - T0);
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (!c && d !== undefined ? ' — ' + (typeof d === 'string' ? d : JSON.stringify(d)).slice(0, 300) : '')); c ? pass++ : fail++; return !!c; };
const rnd = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];

async function boot(tag, env) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'bubu-ai-' + tag + '-'));
  const scriptFile = path.join(dir, 'script.json'), logFile = path.join(dir, 'requests.jsonl');
  fs.writeFileSync(scriptFile, JSON.stringify({ rules: [], default: { text: '' } })); fs.writeFileSync(logFile, '');
  const db = tmpDb('ai-' + tag);
  const s = await startServer({ DEMO_OTP: 'true', AI_PROVIDER: 'double', AI_DOUBLE_SCRIPT: scriptFile, AI_DOUBLE_LOG: logFile, AI_TEST_CLOCK: 'true', AI_TEST_NOW: new Date(NOW0 + (Date.now() - T0)).toISOString(), AI_MSG_PER_MIN: '1000', ...(env || {}) }, db);
  if (s.exited !== undefined) throw new Error('server did not start: ' + s.log());
  const req = makeApi(s.base);
  const T = {
    s, req, db, scriptFile, logFile,
    script: (o) => fs.writeFileSync(scriptFile, JSON.stringify(o)),
    sent: () => fs.readFileSync(logFile, 'utf8').split('\n').filter(Boolean).map((l) => JSON.parse(l)),
    login: async (ph) => { const p = ph || rnd(); await req('POST', '/auth/phone/send-otp', { phone: p, purpose: 'login' }); const r = await req('POST', '/auth/phone/verify-otp', { phone: p, otp: '1234' }); if (!r.json || !r.json.access_token) throw new Error('login failed ' + JSON.stringify(r.json)); return { token: r.json.access_token, id: r.json.user.id, phone: p }; },
    done: async () => { await s.stop(); cleanup(db); fs.rmSync(dir, { recursive: true, force: true }); },
  };
  T.admin = (await T.login('+213555000000')).token;
  // the seeded demo driver would take part in matching: take him out so a test controls exactly which drivers exist
  T.open = () => openRead(db); // SQLite file or its Postgres twin: same prepare().get/all/run API
  T.isolate = async () => { const d = T.open(); d.prepare("UPDATE driver_profiles SET approval_status = 'suspended' WHERE user_id IN (SELECT id FROM users WHERE phone = '+213555987654')").run(); d.close(); };
  T.consent = async (token) => { const v = (await req('GET', '/ai/consent', null, token)).json.required_version; return req('POST', '/ai/consent', { version: v }, token); };
  // quiet hours are covered by their own test: switch them off so notification checks do not depend on the hour
  T.noQuiet = (token) => req('PUT', '/ai/prefs/quiet_hours', { value: { start: '00:00', end: '00:00' } }, token);
  T.user = async () => { const u = await T.login(); await T.consent(u.token); await T.noQuiet(u.token); return u; };
  T.driver = async (o) => {
    o = o || {}; const a = await T.login();
    const reg = await req('POST', '/drivers/register', { vehicle: { type: o.type || 'car', make: 'Toyota', model: 'Corolla', plate_number: 'N-' + Math.floor(Math.random() * 99999) }, city: 'Algiers', wilaya: o.wilaya || 'Alger' }, a.token);
    const ids = []; for (const d of DOCS) ids.push((await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, a.token)).json.id);
    for (const id of ids) await req('POST', '/admin/drivers/' + reg.json.id + '/documents/' + id + '/review', { status: 'approved' }, T.admin);
    await req('POST', '/admin/drivers/' + reg.json.id + '/approve', {}, T.admin);
    const tk = (await T.login(a.phone)).token;
    if (o.funds !== 0) await T.fund(reg.json.id, o.funds || 3125); // wallet V3: a driver needs a prepaid balance to go online
    if (o.online !== false) await req('POST', '/drivers/online', { latitude: o.lat ?? 36.75, longitude: o.lng ?? 3.05 }, tk);
    await T.noQuiet(tk);
    return { token: tk, pid: reg.json.id, uid: a.id, phone: a.phone };
  };
  // wallet V3 test helper: credit a driver's prepaid balance through the staff adjustment endpoint (idempotent per call)
  T.fund = (pid, dzd) => req('POST', '/admin/wallet/drivers/' + pid + '/adjustments', { kind: 'adjustment', amount_dzd: dzd, reason: 'test credit' }, T.admin, { 'Idempotency-Key': 'fund-' + pid + '-' + Date.now() + '-' + Math.random().toString(36).slice(2) });
  T.conv = async (token, lang) => (await req('POST', '/ai/conversations', lang ? { lang } : {}, token)).json.id;
  T.say = (token, conv, text, extra) => req('POST', '/ai/conversations/' + conv + '/messages', { text, ...(extra || {}) }, token);
  T.tick = (nowMs) => req('POST', '/admin/scheduling/tick', { now: new Date(nowMs).toISOString() }, T.admin);
  T.notes = async (token, type) => ((await req('GET', '/notifications?page_size=100', null, token)).json.data || []).filter((n) => !type || n.type === type);
  return T;
}
// Local (Algiers) wall clock -> instants
const algiers = (date, time) => tz.zonedToUtcMs(date, time, 'Africa/Algiers');
const today = (now) => tz.localParts(now || nowMs(), 'Africa/Algiers').date;
const plusDays = (n, now) => tz.addDays(today(now), n);
const PLACE_A = { address_text: 'Hydra, Alger', latitude: 36.7442, longitude: 3.0412 }, PLACE_B = { address_text: 'Grande Poste, Alger', latitude: 36.7753, longitude: 3.0601 };
const finish = (name) => { console.log('\n' + name + ': ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS')); process.exit(fail ? 1 : 0); };
module.exports = { nowMs, IS_PG, boot, check, rnd, algiers, today, plusDays, PLACE_A, PLACE_B, finish, tz, counts: () => ({ pass, fail }) };
