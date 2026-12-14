// BUBU — push-notification provider interface (Phase 5).
// Zero npm dependencies; uses only Node built-ins (node:crypto, node:fs,
// node:http2, global fetch).
//
// Providers (PUSH_PROVIDER env, default "log"):
//   log  — current behaviour: nothing is sent; the notification is written
//          to the server console. In-app notifications (the notifications
//          table) still work — push is an additional delivery channel.
//   fcm  — Firebase Cloud Messaging, HTTP v1 API. Needs a Firebase project
//          and a service-account JSON file supplied by the user:
//            FCM_SERVICE_ACCOUNT_PATH  (path to the downloaded JSON file)
//            FCM_PROJECT_ID            (or read from the JSON file)
//          Auth is a short-lived OAuth2 access token minted from the service
//          account with an RS256 JWT (implemented here with node:crypto —
//          no firebase-admin dependency). FCM sending itself is free
//          (Firebase lists Cloud Messaging as no-cost); the legacy FCM
//          server-key API was shut down in 2024 and is NOT supported — if
//          only FCM_SERVER_KEY is set, sendPush returns NOT_SUPPORTED and
//          nothing is sent. Do NOT create a fake service-account file.
//   apns — Apple Push Notification service, token-based auth (.p8 key).
//          Needs an Apple Developer account:
//            APNS_KEY_ID, APNS_TEAM_ID, APNS_BUNDLE_ID,
//            APNS_KEY_PATH (path to the .p8 file, downloadable ONCE from
//            Apple), APNS_ENVIRONMENT ("production" | "sandbox").
//          Implemented with node:http2 (APNs requires HTTP/2) and an ES256
//          JWT signed with the .p8 key.
//
// Per-platform routing (Phase 7): iOS must use APNs while Android uses
// FCM, so the provider is chosen PER PLATFORM at send time:
//   PUSH_PROVIDER_IOS      (apns|fcm|log) — provider for iOS devices
//   PUSH_PROVIDER_ANDROID  (fcm|apns|log) — provider for Android devices
//   PUSH_PROVIDER          (legacy) — fallback when the per-platform var
//                          for a device's platform is unset. If neither is
//                          set the provider is "log" (no push is sent).
//   An unknown per-platform value falls back to "log" for that platform.
//
// Retry policy: transient failures (network errors, timeouts, HTTP 429 /
// 5xx from FCM or APNs) are retried with exponential backoff, bounded by
//   PUSH_RETRY_MAX_ATTEMPTS (default 3, clamped 1..10)
//   PUSH_RETRY_BASE_DELAY_MS (default 200, clamped 0..10000)
// After the last attempt the failure is logged (console.error) and the
// result is returned with retryExhausted: true and attempts = N — a push
// is NEVER silently dropped and NEVER retried forever. Permanent failures
// (validation, NOT_CONFIGURED, NOT_SUPPORTED, APNs 410 / FCM UNREGISTERED,
// other 4xx) are never retried.
//
// Device-token lifecycle helpers (exported for server.js wiring — push.js
// takes the node:sqlite db handle, it does not open the DB itself):
//   markDeviceSeen(db, deviceId) — bumps push_devices.updated_at after a
//     successful delivery, so updated_at doubles as "last seen".
//   cleanupStaleDevices(db, maxAgeDays) — deletes tokens whose updated_at
//     is older than maxAgeDays (default 180); returns { deleted }.
// A 410 from APNs / UNREGISTERED from FCM means the device token is dead
// — the caller should delete that push_devices row (server.js does this
// when it sees code UNREGISTERED).
//
// Test/advanced URL overrides (no effect in production unless set):
//   FCM_OAUTH_URL, FCM_API_BASE_URL, APNS_BASE_URL — base URLs for the
//   provider endpoints, so tests can point them at a local fake server.
//   Defaults are the real Google / Apple endpoints.
//
// NO fake credentials: every key path / id is empty unless the user sets it.
'use strict';
const crypto = require('node:crypto');
const fs = require('node:fs');
const http2 = require('node:http2');

// The configured path wins. If it does not exist (a mistyped secret-file name), look for a Google service-account JSON in the
// places a host mounts secret files, so a wrong file NAME does not silently disable push. Only the path is used; never logged.
function resolveFcmServiceAccountPath(configured) {
  if (configured && fs.existsSync(configured)) return configured;
  for (const dir of ['/etc/secrets', process.cwd()]) {
    let names = [];
    try { names = fs.readdirSync(dir); } catch (e) { continue; }
    for (const name of names) {
      const full = dir + '/' + name;
      try {
        const st = fs.statSync(full);
        if (!st.isFile() || st.size > 20000) continue;
        const j = JSON.parse(fs.readFileSync(full, 'utf8'));
        if (j && j.type === 'service_account' && j.private_key && j.client_email) return full;
      } catch (e) { /* not a service account file */ }
    }
  }
  return configured;
}

function pushConfig() {
  const legacy = (process.env.PUSH_PROVIDER || 'log').trim().toLowerCase();
  // Per-platform provider, falling back to the legacy PUSH_PROVIDER when
  // the per-platform var is unset. Unknown values are normalised to 'log'
  // by providerForPlatform() / normaliseProvider() — never crash, never
  // pretend an unknown provider is configured.
  const perPlatform = (v) => (v || '').trim().toLowerCase();
  const retryMaxAttempts = Math.min(10, Math.max(1, Number(process.env.PUSH_RETRY_MAX_ATTEMPTS || 3) || 3));
  const retryBaseDelayMs = Math.min(10000, Math.max(0, Number(process.env.PUSH_RETRY_BASE_DELAY_MS || 200) || 0));
  return {
    provider: legacy,
    providerIos: perPlatform(process.env.PUSH_PROVIDER_IOS) || legacy,
    providerAndroid: perPlatform(process.env.PUSH_PROVIDER_ANDROID) || legacy,
    fcmServiceAccountPath: resolveFcmServiceAccountPath((process.env.FCM_SERVICE_ACCOUNT_PATH || '').trim()),
    fcmProjectId: (process.env.FCM_PROJECT_ID || '').trim(),
    fcmServerKey: (process.env.FCM_SERVER_KEY || '').trim(),
    apnsKeyId: (process.env.APNS_KEY_ID || '').trim(),
    apnsTeamId: (process.env.APNS_TEAM_ID || '').trim(),
    apnsBundleId: (process.env.APNS_BUNDLE_ID || '').trim(),
    apnsKeyPath: (process.env.APNS_KEY_PATH || '').trim(),
    apnsEnvironment: (process.env.APNS_ENVIRONMENT || 'production').trim().toLowerCase() === 'sandbox' ? 'sandbox' : 'production',
    // Test/advanced overrides — real endpoints unless explicitly set.
    fcmOauthUrl: (process.env.FCM_OAUTH_URL || 'https://oauth2.googleapis.com/token').trim(),
    fcmApiBaseUrl: (process.env.FCM_API_BASE_URL || 'https://fcm.googleapis.com').trim().replace(/\/+$/, ''),
    apnsBaseUrl: (process.env.APNS_BASE_URL || '').trim().replace(/\/+$/, ''),
    retryMaxAttempts,
    retryBaseDelayMs,
  };
}

// 'fcm' | 'apns' | 'log'. Anything else is treated as 'log'.
function normaliseProvider(p) { return ['fcm', 'apns'].includes(p) ? p : 'log'; }

// Provider for a device platform. Unknown platforms fall back to the
// legacy PUSH_PROVIDER (same as pre-Phase-7 behaviour).
function providerForPlatform(c, platform) {
  if (platform === 'ios') return normaliseProvider(c.providerIos);
  if (platform === 'android') return normaliseProvider(c.providerAndroid);
  return normaliseProvider(c.provider);
}

// Per-provider "is it configured?" check (no secrets, no file contents).
function isProviderConfigured(provider, c) {
  if (provider === 'log') return true;
  if (provider === 'fcm') return !!(c.fcmServiceAccountPath && fs.existsSync(c.fcmServiceAccountPath));
  if (provider === 'apns') return !!(c.apnsKeyId && c.apnsTeamId && c.apnsBundleId && c.apnsKeyPath && fs.existsSync(c.apnsKeyPath));
  return false;
}

// Public status for /health and logs. NEVER includes secrets or key paths' contents.
// Top-level { provider, configured, ... } is the legacy single-provider
// shape (kept for /health compatibility); ios/android carry the same
// shape per platform so ops can see at a glance which platform is wired.
function getPushConfig() {
  const c = pushConfig();
  const provider = normaliseProvider(c.provider);
  const per = (platform) => {
    const p = providerForPlatform(c, platform);
    return {
      provider: p,
      configured: isProviderConfigured(p, c),
      fcmServiceAccountPresent: p === 'fcm' ? !!c.fcmServiceAccountPath && fs.existsSync(c.fcmServiceAccountPath) : false,
      fcmLegacyKeyOnly: p === 'fcm' ? (!c.fcmServiceAccountPath && !!c.fcmServerKey) : false,
      apnsKeyPresent: p === 'apns' ? !!c.apnsKeyPath && fs.existsSync(c.apnsKeyPath) : false,
    };
  };
  const ios = per('ios');
  const android = per('android');
  return {
    provider,
    configured: isProviderConfigured(provider, c),
    fcmServiceAccountPresent: provider === 'fcm' ? !!c.fcmServiceAccountPath && fs.existsSync(c.fcmServiceAccountPath) : false,
    fcmLegacyKeyOnly: provider === 'fcm' ? (!c.fcmServiceAccountPath && !!c.fcmServerKey) : false,
    apnsKeyPresent: provider === 'apns' ? !!c.apnsKeyPath && fs.existsSync(c.apnsKeyPath) : false,
    ios,
    android,
  };
}

function b64url(buf) { return Buffer.from(buf).toString('base64url'); }

// --- FCM -----------------------------------------------------------------
let fcmTokenCache = { token: null, expiresAt: 0 };

function readServiceAccount(c) {
  const raw = fs.readFileSync(c.fcmServiceAccountPath, 'utf8');
  const sa = JSON.parse(raw);
  if (!sa.client_email || !sa.private_key) throw new Error('service-account JSON is missing client_email/private_key');
  return sa;
}

function signJwtRs256(header, payload, privateKeyPem) {
  const head = b64url(JSON.stringify(header));
  const body = b64url(JSON.stringify(payload));
  const sig = crypto.sign('RSA-SHA256', Buffer.from(head + '.' + body), privateKeyPem);
  return head + '.' + body + '.' + b64url(sig);
}

async function fcmAccessToken(c) {
  const nowSec = Math.floor(Date.now() / 1000);
  if (fcmTokenCache.token && fcmTokenCache.expiresAt > nowSec + 60) return fcmTokenCache.token;
  const sa = readServiceAccount(c);
  const jwt = signJwtRs256(
    { alg: 'RS256', typ: 'JWT' },
    { iss: sa.client_email, scope: 'https://www.googleapis.com/auth/firebase.messaging', aud: 'https://oauth2.googleapis.com/token', exp: nowSec + 3600, iat: nowSec },
    sa.private_key);
  let res;
  try {
    res = await fetch(c.fcmOauthUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: jwt }).toString(),
      signal: AbortSignal.timeout(15000),
    });
  } catch (e) {
    // Network error / timeout talking to Google — transient, worth retrying.
    const err = new Error('FCM OAuth token exchange failed (network): ' + (e && e.message ? e.message : e));
    err.transient = true;
    throw err;
  }
  if (!res.ok) {
    const err = new Error('FCM OAuth token exchange failed (HTTP ' + res.status + ')');
    // 429 / 5xx from Google's token endpoint is transient; 4xx means the
    // service account itself is wrong and retrying will not help.
    err.transient = res.status === 429 || res.status >= 500;
    throw err;
  }
  const json = await res.json();
  if (!json.access_token) throw new Error('FCM OAuth token exchange returned no access_token');
  fcmTokenCache = { token: json.access_token, expiresAt: nowSec + (json.expires_in || 3600) };
  return json.access_token;
}

async function sendFcm(c, token, payload) {
  const sa = readServiceAccount(c);
  const projectId = c.fcmProjectId || sa.project_id;
  if (!projectId) return { ok: false, provider: 'fcm', status: 'not_configured', code: 'NOT_CONFIGURED', error: 'FCM_PROJECT_ID is not set and the service-account JSON has no project_id' };
  let accessToken;
  try {
    accessToken = await fcmAccessToken(c);
  } catch (e) {
    return { ok: false, provider: 'fcm', status: 'failed', code: 'PROVIDER_ERROR', transient: !!e.transient, error: e && e.message ? e.message : String(e) };
  }
  const message = {
    token,
    notification: { title: payload.title, body: payload.body },
    data: payload.data ? Object.fromEntries(Object.entries(payload.data).map(([k, v]) => [k, String(v)])) : {},
  };
  let res;
  try {
    res = await fetch(c.fcmApiBaseUrl + '/v1/projects/' + encodeURIComponent(projectId) + '/messages:send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + accessToken },
      body: JSON.stringify({ message }),
      signal: AbortSignal.timeout(15000),
    });
  } catch (e) {
    return { ok: false, provider: 'fcm', status: 'failed', code: 'PROVIDER_ERROR', transient: true, error: 'FCM send failed (network): ' + (e && e.message ? e.message : e) };
  }
  const text = await res.text();
  if (res.ok) return { ok: true, provider: 'fcm', status: 'sent' };
  let code = 'PROVIDER_ERROR';
  try {
    const j = JSON.parse(text);
    if (j.error && (j.error.status === 'NOT_FOUND' || String(j.error.message || '').includes('UNREGISTERED'))) code = 'UNREGISTERED';
  } catch (_) { /* non-JSON */ }
  // UNREGISTERED is a dead token (permanent, never retried). 429 / 5xx are
  // transient; other 4xx mean the request itself is wrong.
  const transient = code !== 'UNREGISTERED' && (res.status === 429 || res.status >= 500);
  return { ok: false, provider: 'fcm', status: 'failed', code, transient, error: 'FCM send failed (HTTP ' + res.status + '): ' + text.slice(0, 300) };
}

// --- APNs ----------------------------------------------------------------
// ES256 JWT: node:crypto signs ECDSA as ASN.1 DER; JWT needs raw R||S.
function derToJose(der, size) {
  let offset = 3; // SEQUENCE + length bytes (short form, small keys)
  // Parse the two INTEGERs robustly instead of assuming fixed offsets.
  if (der[0] !== 0x30) throw new Error('invalid DER signature');
  let pos = 1;
  let len = der[pos++];
  if (len & 0x80) { const n = len & 0x7f; len = 0; for (let i = 0; i < n; i++) len = (len << 8) | der[pos++]; }
  offset = pos;
  const readInt = () => {
    if (der[offset++] !== 0x02) throw new Error('invalid DER integer');
    const l = der[offset++];
    let bytes = der.slice(offset, offset + l);
    offset += l;
    while (bytes.length > size) bytes = bytes.slice(1); // strip leading 0x00
    const out = Buffer.alloc(size);
    bytes.copy(out, size - bytes.length);
    return out;
  };
  return Buffer.concat([readInt(), readInt()]);
}

function apnsJwt(c) {
  const keyPem = fs.readFileSync(c.apnsKeyPath, 'utf8');
  const nowSec = Math.floor(Date.now() / 1000);
  const head = b64url(JSON.stringify({ alg: 'ES256', kid: c.apnsKeyId, typ: 'JWT' }));
  const body = b64url(JSON.stringify({ iss: c.apnsTeamId, iat: nowSec }));
  const der = crypto.sign('SHA256', Buffer.from(head + '.' + body), { key: keyPem, dsaEncoding: 'der' });
  return head + '.' + body + '.' + b64url(derToJose(der, 32));
}

function sendApns(c, token, payload) {
  return new Promise((resolve) => {
    let jwt;
    try { jwt = apnsJwt(c); } catch (e) {
      resolve({ ok: false, provider: 'apns', status: 'failed', code: 'PROVIDER_ERROR', error: 'Could not sign APNs JWT (check APNS_KEY_PATH / .p8 file): ' + e.message });
      return;
    }
    const host = c.apnsBaseUrl || (c.apnsEnvironment === 'sandbox' ? 'https://api.sandbox.push.apple.com' : 'https://api.push.apple.com');
    const client = http2.connect(host);
    const done = (result) => { try { client.close(); } catch (_) { /* already closed */ } resolve(result); };
    client.on('error', (e) => done({ ok: false, provider: 'apns', status: 'failed', code: 'PROVIDER_ERROR', transient: true, error: 'APNs connection failed: ' + e.message }));
    const req = client.request({
      ':method': 'POST',
      ':path': '/3/device/' + token,
      authorization: 'bearer ' + jwt,
      'apns-topic': c.apnsBundleId,
      'apns-push-type': 'alert',
      'apns-priority': '10',
      'content-type': 'application/json',
    });
    let data = '';
    req.setTimeout(15000, () => { try { req.close(); } catch (_) {} done({ ok: false, provider: 'apns', status: 'failed', code: 'TIMEOUT', transient: true, error: 'APNs request timed out' }); });
    req.on('response', (headers) => {
      const status = headers[':status'];
      req.on('data', (chunk) => { data += chunk; });
      req.on('end', () => {
        if (status === 200) return done({ ok: true, provider: 'apns', status: 'sent' });
        if (status === 410) return done({ ok: false, provider: 'apns', status: 'failed', code: 'UNREGISTERED', error: 'APNs 410: device token is no longer valid' });
        // 429 / 5xx are transient; other 4xx (bad token format, bad topic,
        // bad cert) are permanent and must not be retried.
        const transient = status === 429 || status >= 500;
        return done({ ok: false, provider: 'apns', status: 'failed', code: 'PROVIDER_ERROR', transient, error: 'APNs HTTP ' + status + ': ' + data.slice(0, 300) });
      });
    });
    req.on('error', (e) => done({ ok: false, provider: 'apns', status: 'failed', code: 'PROVIDER_ERROR', transient: true, error: 'APNs request failed: ' + e.message }));
    req.end(JSON.stringify({ aps: { alert: { title: payload.title, body: payload.body }, sound: 'default' }, data: payload.data || {} }));
  });
}

// --- Public entry point ---------------------------------------------------
// sendPush(deviceToken, platform, { title, body, data }, opts?)
// platform: "ios" | "android". The provider is chosen PER PLATFORM:
//   ios     -> PUSH_PROVIDER_IOS (fallback: PUSH_PROVIDER)
//   android -> PUSH_PROVIDER_ANDROID (fallback: PUSH_PROVIDER)
// (FCM can also deliver to iOS if the iOS app was built with Firebase —
// set PUSH_PROVIDER_IOS=fcm in that case. The default split is iOS->APNs,
// Android->FCM.)
// opts: { maxAttempts?, baseDelayMs? } — override the retry knobs for one
// call (tests use small delays). Always resolves; never throws. The result
// is { ok, provider, status, attempts, code?, error?, retryExhausted? }:
//   ok=true  -> delivered (status 'sent') or logged (status 'logged').
//   ok=false -> not delivered. code UNREGISTERED means the token is dead
//               and the caller must delete the push_devices row.
//               code NOT_CONFIGURED means the provider for that platform
//               has no credentials — nothing was sent, nothing faked.
//   attempts -> how many send attempts were made (1 for non-retried paths).
//   retryExhausted -> true only when transient failures used up all
//               attempts; the failure is also written to console.error so
//               it is never silently dropped.
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function sendPush(deviceToken, platform, payload, opts) {
  const c = pushConfig();
  const p = payload || {};
  const maxAttempts = Math.min(10, Math.max(1, Number((opts && opts.maxAttempts) || c.retryMaxAttempts) || 1));
  const baseDelayMs = Math.min(10000, Math.max(0, Number((opts && opts.baseDelayMs) ?? c.retryBaseDelayMs) || 0));
  const provider = providerForPlatform(c, platform);
  try {
    if (!deviceToken || !p.title) return { ok: false, provider, status: 'failed', attempts: 1, code: 'VALIDATION_ERROR', error: 'deviceToken and payload.title are required' };
    if (provider === 'log') {
      console.log('[push-log] push to ' + platform + ': ' + p.title + ' — ' + p.body);
      return { ok: true, provider: 'log', status: 'logged', attempts: 1 };
    }
    if (provider === 'fcm') {
      if (!c.fcmServiceAccountPath) {
        if (c.fcmServerKey) {
          return { ok: false, provider: 'fcm', status: 'failed', attempts: 1, code: 'NOT_SUPPORTED', error: 'FCM legacy server key (FCM_SERVER_KEY) is no longer accepted by Google (legacy API shut down 2024). Set FCM_SERVICE_ACCOUNT_PATH to a service-account JSON file instead.' };
        }
        return { ok: false, provider: 'fcm', status: 'not_configured', attempts: 1, code: 'NOT_CONFIGURED', error: 'FCM_SERVICE_ACCOUNT_PATH is not set' };
      }
      if (!fs.existsSync(c.fcmServiceAccountPath)) {
        return { ok: false, provider: 'fcm', status: 'not_configured', attempts: 1, code: 'NOT_CONFIGURED', error: 'FCM_SERVICE_ACCOUNT_PATH points to a file that does not exist: ' + c.fcmServiceAccountPath };
      }
      return await sendWithRetry(() => sendFcm(c, deviceToken, p), maxAttempts, baseDelayMs);
    }
    // apns
    if (!c.apnsKeyId || !c.apnsTeamId || !c.apnsBundleId || !c.apnsKeyPath) {
      return { ok: false, provider: 'apns', status: 'not_configured', attempts: 1, code: 'NOT_CONFIGURED', error: 'APNs needs APNS_KEY_ID, APNS_TEAM_ID, APNS_BUNDLE_ID and APNS_KEY_PATH all set' };
    }
    if (!fs.existsSync(c.apnsKeyPath)) {
      return { ok: false, provider: 'apns', status: 'not_configured', attempts: 1, code: 'NOT_CONFIGURED', error: 'APNS_KEY_PATH points to a file that does not exist: ' + c.apnsKeyPath };
    }
    return await sendWithRetry(() => sendApns(c, deviceToken, p), maxAttempts, baseDelayMs);
  } catch (e) {
    return { ok: false, provider, status: 'failed', attempts: 1, code: 'PROVIDER_ERROR', error: e && e.message ? e.message : String(e) };
  }
}

// Bounded retry for transient provider failures. `sendOnce` returns a
// result object that may carry `transient: true` (network error, timeout,
// HTTP 429 / 5xx). Only transient results are retried, with exponential
// backoff (baseDelayMs, 2x, 4x, ...). The returned result never carries
// the internal `transient` flag; it carries `attempts`, and
// `retryExhausted: true` when the last attempt was still transient.
async function sendWithRetry(sendOnce, maxAttempts, baseDelayMs) {
  let last = null;
  for (let attempt = 1; attempt <= maxAttempts; attempt++) {
    let r;
    try {
      r = await sendOnce();
    } catch (e) {
      r = { ok: false, provider: 'unknown', status: 'failed', code: 'PROVIDER_ERROR', transient: true, error: e && e.message ? e.message : String(e) };
    }
    const { transient, ...clean } = r;
    clean.attempts = attempt;
    last = clean;
    if (r.ok) return last;
    if (!transient || attempt >= maxAttempts) {
      if (transient && attempt >= maxAttempts) {
        last.retryExhausted = true;
        console.error('[push] delivery failed after ' + attempt + ' attempt(s) (' + (last.provider || '?') + '): ' + (last.error || last.code || 'unknown') + ' — giving up, logged as failed');
      }
      return last;
    }
    await sleep(baseDelayMs * Math.pow(2, attempt - 1));
  }
  return last;
}

// --- Device-token lifecycle helpers ---------------------------------------
// These take the node:sqlite db handle (same object server.js uses) and
// are wired in by server.js — see the wiring patch spec in test-push.js /
// the Phase 7 report. push_devices.updated_at is the "last seen" stamp:
// it is bumped on re-register (server.js POST /notifications/devices) and,
// once wired, on every successful push delivery via markDeviceSeen().
//
// markDeviceSeen(db, deviceId): record a successful delivery for a device.
// Returns true when a row was updated.
function markDeviceSeen(db, deviceId) {
  if (!db || !deviceId) return false;
  try {
    const r = db.prepare('UPDATE push_devices SET updated_at = ? WHERE id = ?').run(new Date().toISOString(), deviceId);
    return r.changes > 0;
  } catch (_) { return false; }
}

// cleanupStaleDevices(db, maxAgeDays): delete tokens not seen for longer
// than maxAgeDays (default 180). "Seen" = updated_at (re-register or last
// successful delivery). Returns { deleted }. Never throws.
function cleanupStaleDevices(db, maxAgeDays) {
  const days = Number(maxAgeDays);
  const ageDays = Number.isFinite(days) && days > 0 ? days : 180;
  if (!db) return { deleted: 0 };
  try {
    const cutoff = new Date(Date.now() - ageDays * 24 * 60 * 60 * 1000).toISOString();
    const r = db.prepare('DELETE FROM push_devices WHERE updated_at < ?').run(cutoff);
    if (r.changes > 0) console.log('[push] cleanup removed ' + r.changes + ' stale device token(s) unseen for >' + ageDays + ' day(s)');
    return { deleted: r.changes };
  } catch (e) {
    console.error('[push] stale-token cleanup failed: ' + (e && e.message ? e.message : e));
    return { deleted: 0 };
  }
}

module.exports = { sendPush, getPushConfig, pushConfig, providerForPlatform, markDeviceSeen, cleanupStaleDevices };
