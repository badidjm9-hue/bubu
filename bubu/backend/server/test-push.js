// KHERJA push tests (Phase 7) — per-platform APNs/FCM routing, retry,
// dead-token handling, device lifecycle. Zero dependencies, no real
// Firebase/Apple credentials: FCM is stubbed or pointed at a local fake
// HTTP server, APNs at a local cleartext HTTP/2 server (APNS_BASE_URL).
// Usage: node test-push.js
//
// ---------------------------------------------------------------------------
// WIRING PATCH SPEC (for the coordinator — server.js / db.js were NOT edited
// by this workstream; apply this patch to wire the new push.js behaviour):
//
// 1. server.js notify() — replace the per-device loop body:
//      for (const d of devices) {
//        push.sendPush(d.token, d.platform, { title, body, data: data || {} })
//          .then((r) => {
//            if (r && r.code === 'UNREGISTERED') {
//              try { db.prepare('DELETE FROM push_devices WHERE id = ?').run(d.id);
//                    console.log('[push] removed dead device token for user ' + userId); } catch (_) { /* ignore */ }
//            } else if (r && r.ok) {
//              // NEW: last-seen tracking — a successful delivery marks the
//              // device seen (drives stale-token cleanup, below).
//              push.markDeviceSeen(db, d.id);
//            } else if (r && !r.ok) {
//              console.error('[push] delivery failed (' + (r.provider || '?') + '): ' + (r.error || r.code || 'unknown'));
//            }
//          })
//          .catch((e) => console.error('[push] delivery failed: ' + (e && e.message ? e.message : e)));
//      }
//    No other notify() change is needed: sendPush() already routes by
//    d.platform (PUSH_PROVIDER_IOS / PUSH_PROVIDER_ANDROID, falling back
//    to PUSH_PROVIDER) and already retries transient failures internally.
//
// 2. server.js — stale-token cleanup (new admin route, needs perm
//    'config.manage' or similar; or a periodic job):
//      route('POST', '/admin/push-devices/cleanup', 'perm:config.manage', (ctx) => {
//        const days = ctx.body && ctx.body.max_age_days !== undefined ? Number(ctx.body.max_age_days) : 180;
//        return { status: 200, body: push.cleanupStaleDevices(db, days) };
//      });
//    push.cleanupStaleDevices() deletes push_devices rows whose updated_at
//    (bumped on re-register AND — once step 1 is applied — on successful
//    delivery) is older than maxAgeDays. Default 180 days.
//
// 3. server.js startup log (logProviders, ~line 56): extend the push part
//    to show per-platform providers, e.g.
//      ' push=ios:' + pu.ios.provider + (pu.ios.configured ? '' : ' (NOT CONFIGURED)')
//      + '/android:' + pu.android.provider + (pu.android.configured ? '' : ' (NOT CONFIGURED)')
//    getPushConfig() already returns { ios, android } per-platform objects.
//
// 4. backend/server/README.md env table: add PUSH_PROVIDER_IOS,
//    PUSH_PROVIDER_ANDROID, PUSH_RETRY_MAX_ATTEMPTS, PUSH_RETRY_BASE_DELAY_MS
//    and the FCM_OAUTH_URL / FCM_API_BASE_URL / APNS_BASE_URL test overrides.
//
// 5. No db.js change is needed: push_devices.updated_at already exists and
//    is bumped on re-register; markDeviceSeen() reuses it as last-seen.
//    (A dedicated last_seen column would be nicer but is out of scope for
//    Phase 7 and would need a migration.)
//
// LIVE VERIFICATION STILL BLOCKED: no real Firebase service-account JSON
// and no Apple .p8 / Key ID / Team ID exist. The tests below prove routing,
// retry, UNREGISTERED/410 handling and cleanup against fakes only.
// ---------------------------------------------------------------------------
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const http = require('node:http');
const http2 = require('node:http2');
const net = require('node:net');
const crypto = require('node:crypto');
const { spawn } = require('node:child_process');

let passes = 0, failures = 0;
const failedNames = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS' : 'FAIL') + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++; else { failures++; failedNames.push(name); }
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const PUSH_ENV_KEYS = ['PUSH_PROVIDER', 'PUSH_PROVIDER_IOS', 'PUSH_PROVIDER_ANDROID',
  'FCM_SERVICE_ACCOUNT_PATH', 'FCM_PROJECT_ID', 'FCM_SERVER_KEY',
  'APNS_KEY_ID', 'APNS_TEAM_ID', 'APNS_BUNDLE_ID', 'APNS_KEY_PATH', 'APNS_ENVIRONMENT',
  'FCM_OAUTH_URL', 'FCM_API_BASE_URL', 'APNS_BASE_URL',
  'PUSH_RETRY_MAX_ATTEMPTS', 'PUSH_RETRY_BASE_DELAY_MS'];
function setEnv(vars) {
  for (const k of PUSH_ENV_KEYS) delete process.env[k];
  Object.assign(process.env, vars);
}

const push = require('./push');
const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'kherja-push-test-'));

// --- Fake credentials (generated here, never real) --------------------------
// RSA key for the fake Firebase service account (FCM signs an RS256 JWT).
const rsaKeys = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
const rsaPrivatePem = rsaKeys.privateKey.export({ type: 'pkcs8', format: 'pem' });
const saPath = path.join(tmpDir, 'fake-sa.json');
fs.writeFileSync(saPath, JSON.stringify({
  type: 'service_account', project_id: 'test-project',
  client_email: 'fake@test-project.iam.gserviceaccount.com', private_key: rsaPrivatePem,
}));
// EC P-256 key for APNs (.p8 format: PKCS8 PEM).
const ecKeys = crypto.generateKeyPairSync('ec', { namedCurve: 'P-256' });
const ecPrivatePem = ecKeys.privateKey.export({ type: 'pkcs8', format: 'pem' });
const p8Path = path.join(tmpDir, 'fake-apns.p8');
fs.writeFileSync(p8Path, ecPrivatePem);

const FAST = { maxAttempts: 3, baseDelayMs: 5 }; // fast retries for unit tests
const APNS_IDS = { keyId: 'TESTKEY1234', teamId: 'TESTTEAM12', bundleId: 'dz.kherja.app' };

// --- Fake APNs (cleartext HTTP/2) ------------------------------------------
// Behaviour is scripted per token: apnsScript[token] = array of statuses
// consumed in order; default 200. Requests are recorded in apnsSeen.
const apnsSeen = [];
let apnsScript = {};
const apnsServer = http2.createServer();
apnsServer.on('stream', (stream, headers) => {
  const token = String(headers[':path'] || '').replace('/3/device/', '');
  let body = '';
  stream.on('data', (c) => { body += c; });
  stream.on('end', () => {
    apnsSeen.push({ token, headers, body });
    const script = apnsScript[token];
    const status = script && script.length ? script.shift() : 200;
    const payload = status === 410 ? JSON.stringify({ reason: 'Unregistered' })
      : status >= 400 ? JSON.stringify({ reason: 'InternalError' }) : '{}';
    stream.respond({ ':status': status, 'content-type': 'application/json' });
    stream.end(payload);
  });
});

// --- Fake FCM (plain HTTP) --------------------------------------------------
// POST /oauth/token -> { access_token }. POST /v1/projects/.../messages:send
// behaviour scripted per token via fcmScript[token] (array of {status,body}
// or {throw:msg}); default 200. Requests recorded in fcmSeen.
const fcmSeen = [];
let fcmScript = {};
const fcmServer = http.createServer((req, res) => {
  let body = '';
  req.on('data', (c) => { body += c; });
  req.on('end', () => {
    if (req.url === '/oauth/token') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ access_token: 'fake-access-token', expires_in: 3600 }));
      return;
    }
    fcmSeen.push({ method: req.method, url: req.url, headers: req.headers, body });
    let msg = {};
    try { msg = JSON.parse(body).message || {}; } catch (_) { /* ignore */ }
    const token = msg.token || '';
    const script = fcmScript[token];
    const next = script && script.length ? script.shift() : { status: 200, body: { name: 'projects/test-project/messages/1' } };
    if (next.throw) { res.destroy(); return; }
    res.writeHead(next.status, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify(next.body || {}));
  });
});

function freePort() {
  return new Promise((resolve) => {
    const s = net.createServer();
    s.listen(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => resolve(p)); });
  });
}

async function main() {
  await new Promise((r) => apnsServer.listen(0, '127.0.0.1', r));
  await new Promise((r) => fcmServer.listen(0, '127.0.0.1', r));
  const apnsPort = apnsServer.address().port;
  const fcmPort = fcmServer.address().port;
  const apnsBase = 'http://127.0.0.1:' + apnsPort;
  const fcmBase = 'http://127.0.0.1:' + fcmPort;

  // =====================================================================
  // Part A — unit tests against push.js (FCM via stubbed fetch)
  // =====================================================================
  const realFetch = global.fetch;
  let fetchScript = []; // consumed in order for FCM *send* calls: {status,body} | {throw}
  let fetchCalls = [];
  function installFetchStub() {
    fetchCalls = [];
    global.fetch = async (url, opts) => {
      fetchCalls.push({ url: String(url), opts });
      // The real OAuth endpoint is https://oauth2.googleapis.com/token
      // (no '/oauth/token' path segment) — match on the host+path.
      if (String(url).includes('googleapis.com/token')) {
        return new Response(JSON.stringify({ access_token: 'fake-access-token', expires_in: 3600 }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      const next = fetchScript.length ? fetchScript.shift() : { status: 200, body: { name: 'projects/test-project/messages/1' } };
      if (next.throw) throw new Error(next.throw);
      return new Response(JSON.stringify(next.body || {}), { status: next.status, headers: { 'Content-Type': 'application/json' } });
    };
  }

  // ---- A1. Per-platform routing -------------------------------------------
  setEnv({ PUSH_PROVIDER_IOS: 'apns', PUSH_PROVIDER_ANDROID: 'fcm' });
  const iosNc = await push.sendPush('tok1', 'ios', { title: 'Hi', body: 'x' });
  check('routing: ios -> APNs config (NOT_CONFIGURED, no fake success)', iosNc.ok === false && iosNc.provider === 'apns' && iosNc.code === 'NOT_CONFIGURED', JSON.stringify(iosNc));
  const andNc = await push.sendPush('tok1', 'android', { title: 'Hi', body: 'x' });
  check('routing: android -> FCM config (NOT_CONFIGURED, no fake success)', andNc.ok === false && andNc.provider === 'fcm' && andNc.code === 'NOT_CONFIGURED', JSON.stringify(andNc));

  // ---- A2. Legacy fallback --------------------------------------------------
  setEnv({ PUSH_PROVIDER: 'fcm' });
  const fbIos = await push.sendPush('tok1', 'ios', { title: 'Hi', body: 'x' });
  const fbAnd = await push.sendPush('tok1', 'android', { title: 'Hi', body: 'x' });
  check('fallback: legacy PUSH_PROVIDER=fcm serves both platforms', fbIos.provider === 'fcm' && fbAnd.provider === 'fcm' && fbIos.code === 'NOT_CONFIGURED' && fbAnd.code === 'NOT_CONFIGURED');
  setEnv({ PUSH_PROVIDER: 'fcm', PUSH_PROVIDER_IOS: 'apns' });
  const mixIos = await push.sendPush('tok1', 'ios', { title: 'Hi', body: 'x' });
  const mixAnd = await push.sendPush('tok1', 'android', { title: 'Hi', body: 'x' });
  check('fallback: per-platform ios=apns overrides legacy, android keeps legacy fcm', mixIos.provider === 'apns' && mixAnd.provider === 'fcm');

  // ---- A3. Unknown values / platforms ---------------------------------------
  setEnv({ PUSH_PROVIDER_IOS: 'bogus', PUSH_PROVIDER_ANDROID: 'alsobogus' });
  const bogus = await push.sendPush('tok1', 'ios', { title: 'Hi', body: 'x' });
  check('unknown per-platform provider falls back to log (never fakes a send)', bogus.ok === true && bogus.provider === 'log' && bogus.status === 'logged');
  setEnv({ PUSH_PROVIDER: 'fcm' });
  const unkPlat = await push.sendPush('tok1', 'watch', { title: 'Hi', body: 'x' });
  check('unknown platform falls back to legacy provider', unkPlat.provider === 'fcm' && unkPlat.code === 'NOT_CONFIGURED');
  setEnv({});
  const defLog = await push.sendPush('tok1', 'android', { title: 'Hi', body: 'x' });
  check('no env at all -> log provider (default)', defLog.ok === true && defLog.provider === 'log');

  // ---- A4. getPushConfig per-platform shape ---------------------------------
  setEnv({ PUSH_PROVIDER_IOS: 'apns', PUSH_PROVIDER_ANDROID: 'fcm', APNS_KEY_ID: APNS_IDS.keyId, APNS_TEAM_ID: APNS_IDS.teamId, APNS_BUNDLE_ID: APNS_IDS.bundleId, APNS_KEY_PATH: p8Path, FCM_SERVICE_ACCOUNT_PATH: saPath });
  const cfg = push.getPushConfig();
  check('getPushConfig: ios=apns configured, android=fcm configured', cfg.ios.provider === 'apns' && cfg.ios.configured === true && cfg.android.provider === 'fcm' && cfg.android.configured === true, JSON.stringify(cfg));
  check('getPushConfig: legacy top-level shape kept (provider/configured)', cfg.provider === 'log' && cfg.configured === true);
  setEnv({ PUSH_PROVIDER_IOS: 'apns' });
  const cfg2 = push.getPushConfig();
  check('getPushConfig: ios=apns without keys -> NOT configured (clear)', cfg2.ios.provider === 'apns' && cfg2.ios.configured === false && cfg2.ios.apnsKeyPresent === false);

  // ---- A5. FCM success / UNREGISTERED / retry (stubbed fetch) ---------------
  installFetchStub();
  setEnv({ PUSH_PROVIDER_ANDROID: 'fcm', FCM_SERVICE_ACCOUNT_PATH: saPath, FCM_PROJECT_ID: 'test-project' });
  fetchScript = [];
  const fcmOk = await push.sendPush('good-token', 'android', { title: 'Hello', body: 'World', data: { ride_id: 'r1' } }, FAST);
  const sentReq = fetchCalls.find((c) => c.url.includes('/messages:send'));
  check('fcm success: sent, attempts=1', fcmOk.ok === true && fcmOk.provider === 'fcm' && fcmOk.status === 'sent' && fcmOk.attempts === 1, JSON.stringify(fcmOk));
  check('fcm success: Bearer token + message token + title sent', !!sentReq && sentReq.opts.headers.Authorization === 'Bearer fake-access-token'
    && JSON.parse(sentReq.opts.body).message.token === 'good-token'
    && JSON.parse(sentReq.opts.body).message.notification.title === 'Hello');

  fetchScript = [{ status: 404, body: { error: { status: 'NOT_FOUND', message: 'Requested entity was not found. UNREGISTERED' } } }];
  const fcmDead = await push.sendPush('dead-token', 'android', { title: 'Hi', body: 'x' }, FAST);
  check('fcm UNREGISTERED: code UNREGISTERED, attempts=1 (dead token never retried)', fcmDead.ok === false && fcmDead.code === 'UNREGISTERED' && fcmDead.attempts === 1 && !fcmDead.retryExhausted, JSON.stringify(fcmDead));

  fetchScript = [{ status: 500, body: { error: { status: 'INTERNAL', message: 'boom' } } }, { status: 503, body: {} }, { status: 200, body: { name: 'projects/test-project/messages/2' } }];
  const fcmRetryOk = await push.sendPush('flaky-token', 'android', { title: 'Hi', body: 'x' }, FAST);
  check('fcm transient 500/503 then success: ok, attempts=3', fcmRetryOk.ok === true && fcmRetryOk.attempts === 3, JSON.stringify(fcmRetryOk));

  fetchScript = [{ status: 500, body: {} }, { status: 500, body: {} }, { status: 500, body: {} }];
  const fcmExhaust = await push.sendPush('down-token', 'android', { title: 'Hi', body: 'x' }, FAST);
  check('fcm retry exhaustion: failed after exactly 3 attempts, retryExhausted', fcmExhaust.ok === false && fcmExhaust.attempts === 3 && fcmExhaust.retryExhausted === true, JSON.stringify(fcmExhaust));

  fetchScript = [{ throw: 'fetch failed' }, { throw: 'fetch failed' }, { status: 200, body: { name: 'projects/test-project/messages/3' } }];
  const fcmNetOk = await push.sendPush('net-token', 'android', { title: 'Hi', body: 'x' }, FAST);
  check('fcm network error retried then success: ok, attempts=3', fcmNetOk.ok === true && fcmNetOk.attempts === 3, JSON.stringify(fcmNetOk));

  fetchScript = [{ status: 400, body: { error: { status: 'INVALID_ARGUMENT', message: 'bad token' } } }];
  const fcmBad = await push.sendPush('bad-token', 'android', { title: 'Hi', body: 'x' }, FAST);
  check('fcm permanent 400: not retried (attempts=1, no retryExhausted)', fcmBad.ok === false && fcmBad.attempts === 1 && !fcmBad.retryExhausted, JSON.stringify(fcmBad));
  global.fetch = realFetch;

  // ---- A6. APNs via local cleartext HTTP/2 fake -----------------------------
  setEnv({ PUSH_PROVIDER_IOS: 'apns', APNS_KEY_ID: APNS_IDS.keyId, APNS_TEAM_ID: APNS_IDS.teamId, APNS_BUNDLE_ID: APNS_IDS.bundleId, APNS_KEY_PATH: p8Path, APNS_BASE_URL: apnsBase });
  apnsSeen.length = 0; apnsScript = {};
  const apnsOk = await push.sendPush('good-ios-token', 'ios', { title: 'Hello', body: 'World' }, FAST);
  const apnsReq = apnsSeen.find((s) => s.token === 'good-ios-token');
  check('apns success: sent, attempts=1', apnsOk.ok === true && apnsOk.provider === 'apns' && apnsOk.status === 'sent' && apnsOk.attempts === 1, JSON.stringify(apnsOk));
  check('apns success: correct :path, apns-topic, bearer JWT, alert payload', !!apnsReq
    && apnsReq.headers[':path'] === '/3/device/good-ios-token'
    && apnsReq.headers['apns-topic'] === APNS_IDS.bundleId
    && String(apnsReq.headers.authorization || '').startsWith('bearer ')
    && JSON.parse(apnsReq.body).aps.alert.title === 'Hello');

  apnsScript = { 'dead-ios-token': [410] };
  const apnsDead = await push.sendPush('dead-ios-token', 'ios', { title: 'Hi', body: 'x' }, FAST);
  check('apns 410: code UNREGISTERED, attempts=1 (dead token never retried)', apnsDead.ok === false && apnsDead.code === 'UNREGISTERED' && apnsDead.attempts === 1 && !apnsDead.retryExhausted, JSON.stringify(apnsDead));

  apnsScript = { 'flaky-ios-token': [500, 200] };
  const apnsRetryOk = await push.sendPush('flaky-ios-token', 'ios', { title: 'Hi', body: 'x' }, FAST);
  check('apns transient 500 then success: ok, attempts=2', apnsRetryOk.ok === true && apnsRetryOk.attempts === 2, JSON.stringify(apnsRetryOk));

  apnsScript = { 'down-ios-token': [500, 500, 500] };
  const apnsExhaust = await push.sendPush('down-ios-token', 'ios', { title: 'Hi', body: 'x' }, FAST);
  check('apns retry exhaustion: failed after exactly 3 attempts, retryExhausted', apnsExhaust.ok === false && apnsExhaust.attempts === 3 && apnsExhaust.retryExhausted === true, JSON.stringify(apnsExhaust));

  apnsScript = { 'bad-ios-token': [400] };
  const apnsBad = await push.sendPush('bad-ios-token', 'ios', { title: 'Hi', body: 'x' }, FAST);
  check('apns permanent 400: not retried (attempts=1)', apnsBad.ok === false && apnsBad.attempts === 1 && !apnsBad.retryExhausted, JSON.stringify(apnsBad));

  // =====================================================================
  // Part B — device lifecycle helpers against a temp SQLite DB
  // =====================================================================
  const dbPathB = path.join(tmpDir, 'push-lifecycle.db');
  process.env.KHERJA_DB = dbPathB;
  // Phase 8: in Postgres mode Part B needs a FRESH scratch database
  // (DATABASE_URL) before openDb() creates the schema + seed on it.
  // Part C uses its own database below. SQLite mode is unchanged.
  if (process.env.DB_DRIVER === 'postgres' || process.env.DB_DRIVER === 'pg') {
    if (!process.env.DATABASE_URL) throw new Error('DB_DRIVER=postgres but DATABASE_URL is not set (needed for the push suite scratch DBs)');
    const { resetPgDatabase } = require('./pg-testutil');
    await resetPgDatabase(process.env.DATABASE_URL);
  }
  const { openDb, seed } = require('./db');
  const dbB = openDb();
  seed(dbB);
  const userB = dbB.prepare('SELECT id FROM users LIMIT 1').get();
  const now = Date.now();
  const isoDaysAgo = (d) => new Date(now - d * 24 * 60 * 60 * 1000).toISOString();
  const mkDevice = (platform, token, updatedAt) => {
    const id = crypto.randomUUID();
    dbB.prepare('INSERT INTO push_devices (id, user_id, platform, token, app_version, created_at, updated_at) VALUES (?,?,?,?,?,?,?)')
      .run(id, userB.id, platform, token, '1.0.0', isoDaysAgo(200), updatedAt);
    return id;
  };
  const oldId = mkDevice('ios', 'old-token', isoDaysAgo(200));
  const midId = mkDevice('android', 'mid-token', isoDaysAgo(10));
  const freshId = mkDevice('android', 'fresh-token', new Date(now).toISOString());

  const touched = push.markDeviceSeen(dbB, oldId);
  const oldRow = dbB.prepare('SELECT updated_at FROM push_devices WHERE id = ?').get(oldId);
  check('markDeviceSeen: bumps updated_at to now, returns true', touched === true && new Date(oldRow.updated_at).getTime() > now - 60 * 1000);
  check('markDeviceSeen: unknown device id returns false', push.markDeviceSeen(dbB, 'no-such-id') === false);
  check('markDeviceSeen: null db / id returns false, never throws', push.markDeviceSeen(null, oldId) === false && push.markDeviceSeen(dbB, null) === false);

  // Re-age the touched row so cleanup can be tested deterministically.
  dbB.prepare('UPDATE push_devices SET updated_at = ? WHERE id = ?').run(isoDaysAgo(200), oldId);
  const clean1 = push.cleanupStaleDevices(dbB, 180);
  const remaining1 = dbB.prepare('SELECT token FROM push_devices ORDER BY token').all().map((r) => r.token);
  check('cleanupStaleDevices(180): deletes only the 200-day-old token', clean1.deleted === 1 && JSON.stringify(remaining1) === JSON.stringify(['fresh-token', 'mid-token']), JSON.stringify(clean1) + ' remaining=' + remaining1.join(','));
  const clean2 = push.cleanupStaleDevices(dbB, 5);
  const remaining2 = dbB.prepare('SELECT token FROM push_devices ORDER BY token').all().map((r) => r.token);
  check('cleanupStaleDevices(5): then deletes the 10-day-old token', clean2.deleted === 1 && JSON.stringify(remaining2) === JSON.stringify(['fresh-token']));
  check('cleanupStaleDevices: null db returns {deleted:0}, never throws', JSON.stringify(push.cleanupStaleDevices(null, 180)) === JSON.stringify({ deleted: 0 }));
  check('cleanupStaleDevices: invalid maxAgeDays falls back to 180 (no mass delete)', push.cleanupStaleDevices(dbB, -3).deleted === 0);
  dbB.close();
  delete process.env.KHERJA_DB;

  // =====================================================================
  // Part C — end-to-end: real server process, fake providers
  //   Registers devices via POST /notifications/devices, checks dedup,
  //   triggers notify() via an admin support-ticket reply, and verifies
  //   the server's existing dead-token deletion (APNs 410 + FCM
  //   UNREGISTERED) actually removes the rows from push_devices.
  // =====================================================================
  const dbPathC = path.join(tmpDir, 'push-e2e.db');
  const portC = await freePort();
  // Phase 8: Part C must NOT share Part B's database (Part B leaves a
  // push_devices row behind, and Part C asserts exactly 3 rows remain).
  // In Postgres mode it gets its own scratch database, named after
  // dbPathC. SQLite mode is unchanged (separate files already).
  let pgUrlC = null;
  if (process.env.DB_DRIVER === 'postgres' || process.env.DB_DRIVER === 'pg') {
    const { resetPgDatabase, withDatabase, pgDbNameFor } = require('./pg-testutil');
    pgUrlC = withDatabase(process.env.DATABASE_URL, pgDbNameFor(dbPathC));
    await resetPgDatabase(pgUrlC);
  }
  const serverEnv = {
    ...process.env,
    PORT: String(portC), KHERJA_DB: dbPathC, DEMO_OTP: 'true',
    TOKEN_SECRET: 'test-secret-push-e2e',
    PUSH_PROVIDER_IOS: 'apns', PUSH_PROVIDER_ANDROID: 'fcm',
    APNS_KEY_ID: APNS_IDS.keyId, APNS_TEAM_ID: APNS_IDS.teamId, APNS_BUNDLE_ID: APNS_IDS.bundleId,
    APNS_KEY_PATH: p8Path, APNS_BASE_URL: apnsBase,
    FCM_SERVICE_ACCOUNT_PATH: saPath, FCM_PROJECT_ID: 'test-project',
    FCM_OAUTH_URL: fcmBase + '/oauth/token', FCM_API_BASE_URL: fcmBase,
    PUSH_RETRY_MAX_ATTEMPTS: '3', PUSH_RETRY_BASE_DELAY_MS: '10',
  };
  for (const k of PUSH_ENV_KEYS) if (!(k in serverEnv)) delete serverEnv[k];
  // Re-apply the per-platform vars after the delete sweep above.
  Object.assign(serverEnv, {
    PUSH_PROVIDER_IOS: 'apns', PUSH_PROVIDER_ANDROID: 'fcm',
    APNS_KEY_ID: APNS_IDS.keyId, APNS_TEAM_ID: APNS_IDS.teamId, APNS_BUNDLE_ID: APNS_IDS.bundleId,
    APNS_KEY_PATH: p8Path, APNS_BASE_URL: apnsBase,
    FCM_SERVICE_ACCOUNT_PATH: saPath, FCM_PROJECT_ID: 'test-project',
    FCM_OAUTH_URL: fcmBase + '/oauth/token', FCM_API_BASE_URL: fcmBase,
    PUSH_RETRY_MAX_ATTEMPTS: '3', PUSH_RETRY_BASE_DELAY_MS: '10',
  });
  // Phase 8: point the Part C server at its own scratch PG database.
  if (pgUrlC) serverEnv.DATABASE_URL = pgUrlC;

  // Script the fakes for the E2E run.
  apnsScript = { 'dead-ios-token': [410] };
  fcmScript = {
    'dead-android-token': [{ status: 404, body: { error: { status: 'NOT_FOUND', message: 'Requested entity was not found. UNREGISTERED' } } }],
    'flaky-android-token': [{ status: 500, body: { error: { status: 'INTERNAL', message: 'boom' } } }, { status: 200, body: { name: 'projects/test-project/messages/9' } }],
  };
  apnsSeen.length = 0; fcmSeen.length = 0;

  const child = spawn('node', ['server.js'], { cwd: __dirname, env: serverEnv, stdio: ['ignore', 'pipe', 'pipe'] });
  let childOut = '';
  child.stdout.on('data', (d) => { childOut += d; });
  child.stderr.on('data', (d) => { childOut += d; });
  // waitChildExit: resolves when the child is gone. NOTE: child.exitCode
  // stays null when the child dies by signal (only signalCode is set), so
  // checking exitCode alone hangs forever — check both, and always time out.
  const waitChildExit = (timeoutMs) => new Promise((resolve) => {
    if (child.exitCode !== null || child.signalCode !== null) return resolve();
    const done = () => { clearTimeout(t); resolve(); };
    const t = setTimeout(() => { try { child.kill('SIGKILL'); } catch (_) { /* ignore */ } done(); }, timeoutMs);
    child.once('exit', done);
  });
  const step = (msg) => console.log('[e2e ' + new Date().toISOString().slice(11, 19) + '] ' + msg);
  const base = 'http://127.0.0.1:' + portC;
  const api = async (method, p, body, token) => {
    const res = await fetch(base + p, {
      method,
      headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
      body: body ? JSON.stringify(body) : undefined,
      signal: AbortSignal.timeout(10000),
    });
    const text = await res.text();
    let json = null;
    try { json = JSON.parse(text); } catch (_) { /* empty */ }
    return { status: res.status, json };
  };
  const login = async (phone) => {
    await api('POST', '/api/v1/auth/phone/send-otp', { phone, purpose: 'login' });
    const r = await api('POST', '/api/v1/auth/phone/verify-otp', { phone, otp: '123456' });
    if (!r.json || !r.json.access_token) throw new Error('login failed for ' + phone + ': ' + JSON.stringify(r.json));
    return r.json.access_token;
  };
  try {
    step('spawned server on port ' + portC + ', waiting for /health');
    // Wait for /health (server + seed).
    let health = null;
    for (let i = 0; i < 50; i++) {
      try { health = await (await fetch(base + '/health', { signal: AbortSignal.timeout(2000) })).json(); if (health && health.status === 'ok') break; } catch (_) { /* not up yet */ }
      await sleep(200);
    }
    check('e2e: server starts with DEMO_OTP and per-platform push config in /health',
      health && health.status === 'ok' && health.demo_otp === true
      && health.providers.push.ios.provider === 'apns' && health.providers.push.ios.configured === true
      && health.providers.push.android.provider === 'fcm' && health.providers.push.android.configured === true,
      JSON.stringify(health && health.providers && health.providers.push));

    const riderPhone = '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
    const riderToken = await login(riderPhone);
    const adminToken = await login('+213555000000');
    step('logged in rider + admin');

    const ticket = await api('POST', '/api/v1/support/tickets', { subject: 'Push test', category: 'other', message: 'please reply' }, riderToken);
    check('e2e: rider creates support ticket', ticket.status === 201 && !!ticket.json.id, 'HTTP ' + ticket.status);
    const ticketId = ticket.json.id;

    const reg = async (platform, token) => api('POST', '/api/v1/notifications/devices', { platform, token, app_version: '1.0.0' }, riderToken);
    const dIosDead = await reg('ios', 'dead-ios-token');
    const dAndDead = await reg('android', 'dead-android-token');
    const dAndFlaky = await reg('android', 'flaky-android-token');
    const dAndGood = await reg('android', 'good-android-token');
    const dIosGood = await reg('ios', 'good-ios-token');
    step('registered 5 devices');
    check('e2e: device registration returns 201 + device_id for all 5 devices',
      [dIosDead, dAndDead, dAndFlaky, dAndGood, dIosGood].every((r) => r.status === 201 && r.json.device_id),
      [dIosDead.status, dAndDead.status, dAndFlaky.status, dAndGood.status, dIosGood.status].join(','));

    // Dedup: re-registering the same iOS token returns 200 + same id, no new row.
    const dup = await reg('ios', 'dead-ios-token');
    check('e2e: re-register same token -> 200, same device_id (dedup, no duplicate row)',
      dup.status === 200 && dup.json.device_id === dIosDead.json.device_id, 'HTTP ' + dup.status + ' id=' + (dup.json && dup.json.device_id));

    const badPlatform = await api('POST', '/api/v1/notifications/devices', { platform: 'watch', token: 'x' }, riderToken);
    check('e2e: register with invalid platform rejected (400)', badPlatform.status === 400);
    const noToken = await api('POST', '/api/v1/notifications/devices', { platform: 'ios' }, riderToken);
    check('e2e: register without token rejected (400)', noToken.status === 400);

    // Trigger notify(): admin replies to the ticket -> 'support_reply' push
    // to all 5 devices (setImmediate, then FCM/APNs round trips).
    const reply = await api('POST', '/api/v1/admin/support-tickets/' + ticketId + '/reply', { message: 'We are on it.' }, adminToken);
    check('e2e: admin reply triggers notify (200)', reply.status === 200, 'HTTP ' + reply.status);
    step('admin replied, waiting 3s for notify() push round trips');
    await sleep(3000); // let notify() run: FCM 500->200 retry + APNs 410 + deletions
    step('checking push_devices rows in temp DB');

    // Read the temp DB directly (server holds it open; retry briefly).
    // Phase 8: driver-aware read — in Postgres mode this is a PgHandle
    // on the Part C scratch database (pgUrlC); SQLite mode is unchanged.
    const { openTestDb } = require('./pg-testutil');
    let rows = null;
    for (let i = 0; i < 10 && !rows; i++) {
      try {
        const dbC = openTestDb(dbPathC, { readOnly: true, databaseUrl: pgUrlC || undefined });
        rows = dbC.prepare('SELECT platform, token FROM push_devices ORDER BY token').all();
        dbC.close();
      } catch (_) { await sleep(200); }
    }
    const tokens = (rows || []).map((r) => r.platform + ':' + r.token);
    check('e2e: APNs 410 dead iOS token was deleted by the server', !tokens.includes('ios:dead-ios-token'), 'remaining=' + tokens.join(','));
    check('e2e: FCM UNREGISTERED dead Android token was deleted by the server', !tokens.includes('android:dead-android-token'), 'remaining=' + tokens.join(','));
    check('e2e: flaky Android token survived (500 retried, then 200)', tokens.includes('android:flaky-android-token'), 'remaining=' + tokens.join(','));
    check('e2e: good tokens survived delivery', tokens.includes('android:good-android-token') && tokens.includes('ios:good-ios-token'), 'remaining=' + tokens.join(','));
    check('e2e: push actually attempted via both providers', apnsSeen.length >= 2 && fcmSeen.length >= 3,
      'apns requests=' + apnsSeen.length + ' fcm requests=' + fcmSeen.length);
    check('e2e: exactly 3 device rows remain (5 registered - 2 dead)', (rows || []).length === 3, 'rows=' + (rows || []).length);
  } finally {
    step('tearing down spawned server');
    try { child.kill('SIGTERM'); } catch (_) { /* already gone */ }
    await waitChildExit(5000);
    step('spawned server reaped (exitCode=' + child.exitCode + ' signalCode=' + child.signalCode + ')');
    if (failures > 0) console.log('\n--- spawned server output (for failing E2E) ---\n' + childOut.slice(-3000));
  }

  apnsServer.close();
  fcmServer.close();
  try { fs.rmSync(tmpDir, { recursive: true, force: true }); } catch (_) { /* best effort */ }

  console.log('\nPUSH TESTS: ' + passes + ' passed, ' + failures + ' failed' + (failures ? ' — ' + failedNames.join('; ') : ' — ALL PASS'));
  process.exit(failures ? 1 : 0);
}

main().catch((e) => { console.error('PUSH TESTS CRASHED:', e); process.exit(1); });
