// BUBU backend server — Node.js 24, ZERO npm dependencies.
// Only node:http, node:sqlite, node:crypto and other built-ins.
// Run: node server.js   (listens on PORT, default 8080, base path /api/v1)
// Env: PORT, KHERJA_DB, TOKEN_SECRET, DEMO_OTP (default FALSE since Phase 2:
// demo OTP is opt-in local-dev only — set DEMO_OTP=true explicitly to enable
// it. Never enable it in production.), SMS_GATEWAY_SECRET (shared secret the
// SMS gateway uses to submit offline requests; unset = gateway intake disabled).
'use strict';
const http = require('node:http');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const { openDb, seed, uuid, nowIso, sha256, withTransaction, pinHash, pinVerify, pinNeedsRehash, otpHash, otpVerify,
  pinHashAsync, pinVerifyAsync, otpHashAsync, otpVerifyAsync } = require('./db');
const { LEGAL, pickLang } = require('./legal');
const legal = require('./legal');
const { answerBubu, BUBU_RATE_LIMIT_PER_MINUTE } = require('./bubu');
// Phase 5 — external-service provider interfaces (zero new dependencies).
// Each module reads its env on every call and returns a NOT_CONFIGURED
// result instead of sending when unconfigured; defaults preserve the
// pre-Phase-5 behaviour (log SMS, manual payments, log push, haversine).
const sms = require('./sms');
const payments = require('./payments');
const push = require('./push');
const maps = require('./maps');
const storage = require('./storage');
// Phase 7 — object storage (local dev or S3, see storage.js). The client is
// created once at boot: if the provider is not configured, document uploads
// fail with 503 STORAGE_NOT_CONFIGURED instead of a fake success.
let storageClient = null;
try { storageClient = storage.createStorageClient(); }
catch (e) { console.error('[kherja] WARNING: object storage not configured (' + (e && e.message ? e.message : e) + ') — document uploads will return 503 STORAGE_NOT_CONFIGURED'); }
function getStorageClient() { return storageClient; }
function requireStorage() {
  if (!storageClient) throw new ApiError(503, 'STORAGE_NOT_CONFIGURED', 'Object storage is not configured (see backend/server/.env.example)');
  return storageClient;
}

const commissionEngine = require('./commission');
const cp = require('./commission-payments'); // manual payment flow V2 (design/COMMISSION_PAYMENTS_V2.md)
const wallet = require('./wallet'); // driver prepaid wallet V3: flat per-ride commission deducted from a prepaid balance (design/WALLET_V3.md)
const { clock: schedClock } = require('./sched');
const PORT = Number(process.env.PORT || 8080);
// B6: DEMO_OTP defaults to FALSE. Only an explicit DEMO_OTP=true enables the
// demo path (fixed code 1234 returned in the response) for local dev.
const DEMO_OTP = process.env.DEMO_OTP === 'true';
const NODE_ENV = process.env.NODE_ENV || 'development';
// B7: in production a TOKEN_SECRET must be configured; a forgeable default
// is never used there. Local dev keeps a default so `node server.js` works.
if (!process.env.TOKEN_SECRET && NODE_ENV === 'production') {
  console.error('[kherja] FATAL: TOKEN_SECRET is unset and NODE_ENV=production — refusing to start. Set a long random TOKEN_SECRET.');
  process.exit(1);
}
// P-H1 (Phase 7): DEMO_OTP=true in production refuses to start — the demo
// code (1234) would let anyone log in as anyone. deploy.sh also checks
// this, but a manual start / PM2 / any other host must not bypass it.
if (DEMO_OTP && NODE_ENV === 'production') {
  console.error('[kherja] FATAL: DEMO_OTP=true and NODE_ENV=production — refusing to start. Demo OTP is local-dev only; production must use a real SMS provider and DEMO_OTP unset/false.');
  process.exit(1);
}
// P-H4 (Phase 7): in production a short TOKEN_SECRET makes the HMAC access
// tokens forgeable — refuse to start unless it is at least 32 characters.
if (NODE_ENV === 'production' && process.env.TOKEN_SECRET && process.env.TOKEN_SECRET.length < 32) {
  console.error('[kherja] FATAL: TOKEN_SECRET is too short (minimum 32 characters) in production — refusing to start. Generate with: openssl rand -hex 32');
  process.exit(1);
}
// Security v3 (N4): in production a dedicated PIN_ENC_KEY is REQUIRED (>= 32 chars, different from TOKEN_SECRET) — no silent fallback.
if (NODE_ENV === 'production' && (!process.env.PIN_ENC_KEY || process.env.PIN_ENC_KEY.length < 32 || process.env.PIN_ENC_KEY === process.env.TOKEN_SECRET)) {
  console.error('[kherja] FATAL: PIN_ENC_KEY must be set (>= 32 chars, different from TOKEN_SECRET) when NODE_ENV=production — refusing to start. Generate with: openssl rand -hex 32');
  process.exit(1);
}
const TOKEN_SECRET = process.env.TOKEN_SECRET || 'dev-secret-change-me-do-not-use-in-production';
if (!process.env.TOKEN_SECRET) console.error('[kherja] WARNING: TOKEN_SECRET is unset — using the INSECURE dev default. Set TOKEN_SECRET before any non-local use.');
const SMS_GATEWAY_SECRET = process.env.SMS_GATEWAY_SECRET || null;
// Tester accounts (tester.js): OFF unless TESTER_MODE=true. In production a dedicated TESTER_OTP is mandatory (no documented default).
const tester = require('./tester');
if (tester.TESTER_MODE && NODE_ENV === 'production' && !tester.hasExplicitOtp()) {
  console.error('[kherja] FATAL: TESTER_MODE=true with NODE_ENV=production requires an explicit 4-digit TESTER_OTP — refusing to start.');
  process.exit(1);
}
if (tester.TESTER_MODE) console.error('[kherja] WARNING: TESTER_MODE=true — fixed-OTP sign-in is enabled for the listed fictional tester phones ONLY. Never leave this on in public production.');
// Behind nginx set TRUST_PROXY=true: the client IP is then the LAST X-Forwarded-For hop (appended by our own proxy; earlier hops are client-controlled).
const TRUST_PROXY = process.env.TRUST_PROXY === 'true';
function clientIp(req) {
  if (TRUST_PROXY) {
    const xf = String(req.headers['x-forwarded-for'] || '').split(',').map((x) => x.trim()).filter(Boolean);
    if (xf.length) return xf[xf.length - 1];
  }
  return (req.socket && req.socket.remoteAddress) || 'unknown';
}
// Phase 4 — CORS allow-list. Default: NO cross-origin access to the API.
// Only origins listed in CORS_ORIGINS (comma-separated, e.g.
// "https://app.kherja.dz,https://admin.kherja.dz") receive
// Access-Control-Allow-Origin. The web admin console is same-origin, so it
// needs no CORS entry. Empty/unset = same-origin only.
const CORS_ORIGINS = (process.env.CORS_ORIGINS || '').split(',').map((s) => s.trim()).filter(Boolean);
function isAllowedOrigin(origin) { return !!origin && CORS_ORIGINS.includes(origin); }
// Phase 4 — OTP cleanup job interval (ms). Default 10 min; override with
// OTP_PURGE_INTERVAL_MS (tests use a short interval to observe the purge).
const OTP_PURGE_INTERVAL_MS = Number(process.env.OTP_PURGE_INTERVAL_MS || 10 * 60 * 1000);
// Migration hardening (2026-12-03): a failed schema migration makes openDb()
// throw (the failing step is rolled back). Refuse to start with a clear FATAL
// line instead of serving requests on a partially migrated schema.
let db;
try { db = openDb(); } catch (e) {
  console.error('[kherja] FATAL: database open/migration failed — refusing to start. ' + (e && e.message ? e.message : e));
  process.exit(1);
}
const seeded = seed(db);
if (seeded) console.log('[kherja] seeded fresh database');
console.log('[kherja] DEMO_OTP=' + DEMO_OTP + ' (demo OTP is local-dev only; production must use a real SMS provider and DEMO_OTP unset/false)');
console.log('[kherja] CORS allow-list: ' + (CORS_ORIGINS.length ? CORS_ORIGINS.join(', ') : '(same-origin only)'));
// Phase 5 — provider summary at startup (names + configured?, never secrets).
(function logProviders() {
  const s = sms.getSmsConfig(), pay = payments.getPaymentsConfig(), pu = push.getPushConfig(), m = maps.getMapsConfig();
  console.log('[kherja] providers: sms=' + s.provider + (s.provider === 'http' ? (s.configured ? ' (configured, kind=' + s.kind + ')' : ' (NOT CONFIGURED — set SMS_PROVIDER_URL/SMS_API_KEY)') : '')
    + ' payments=' + pay.provider + (pay.provider === 'http' ? (pay.configured ? ' (configured)' : ' (NOT CONFIGURED — set PAYMENTS_PROVIDER_URL/PAYMENTS_API_KEY)') : ' (manual admin-confirm)')
    + ' push=ios:' + pu.ios.provider + (pu.ios.configured ? '' : ' (NOT CONFIGURED)') + '/android:' + pu.android.provider + (pu.android.configured ? '' : ' (NOT CONFIGURED)')
    + ' maps=' + m.provider + (m.provider !== 'haversine' ? (m.configured ? ' (configured)' : ' (NOT CONFIGURED — set MAPS_API_KEY)') : ''));
})();

// Phase 4 — OTP cleanup job: periodically purge expired OTP codes (and
// spent codes older than 1 h) so otp_codes does not grow unboundedly and
// the privacy policy's retention claim stays true. Runs at startup and
// every OTP_PURGE_INTERVAL_MS (default 10 min). The timer is unref'd so it
// never keeps the process alive on its own. sendOtpCode() also purges
// expired codes opportunistically on every send.
function purgeExpiredOtps() {
  try {
    // NOTE: thresholds are computed in JS as ISO strings — SQLite's
    // datetime('now') uses a space separator and does NOT compare correctly
    // against the ISO 'T' timestamps stored in this DB.
    const spentBefore = new Date(Date.now() - 60 * 60 * 1000).toISOString();
    const r = db.prepare('DELETE FROM otp_codes WHERE expires_at <= ? OR (verified_at IS NOT NULL AND verified_at <= ?)').run(nowIso(), spentBefore);
    if (r.changes > 0) console.log('[kherja] OTP cleanup: purged ' + r.changes + ' expired/spent OTP code(s)');
    // Phase 8 (P6): also purge expired access-token denylist rows — a
    // revoked token is dead at its exp anyway, so the table stays tiny.
    try { db.prepare('DELETE FROM revoked_access_tokens WHERE expires_at <= ?').run(nowIso()); } catch (_) { /* table missing on very old DBs until migrate runs */ }
    return r.changes;
  } catch (e) { console.error('[kherja] OTP cleanup failed (non-fatal):', e.message); return 0; }
}
purgeExpiredOtps();
setInterval(purgeExpiredOtps, OTP_PURGE_INTERVAL_MS).unref();

// ---------------------------------------------------------------- helpers
function b64url(buf) { return Buffer.from(buf).toString('base64url'); }
function hmac(data) { return crypto.createHmac('sha256', TOKEN_SECRET).update(data).digest(); }
function round2(n) { return Math.round(Number(n) * 100) / 100; }
function isPhone(p) { return typeof p === 'string' && /^\+213[567]\d{8}$/.test(p); }
function isUuid(s) { return typeof s === 'string' && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(s); }
function haversineKm(a, b) {
  // Phase 5: straight-line distance lives in maps.js (the haversine
  // provider). Kept as a thin wrapper for the call sites that only need a
  // plain km value (driver distance-to-pickup); fare/estimate paths use
  // maps.routeDistance() instead so a live-routing provider can plug in.
  return maps.haversineKm(a, b);
}
function coord(x, max, name) {
  if (x === undefined || x === null) return null;
  if (typeof x !== 'number' || !Number.isFinite(x) || Math.abs(x) > max) throw badRequest(name + ' must be a number between -' + max + ' and ' + max, { field: name });
  return x;
}
function placeIn(v) {
  if (typeof v === 'string') return { address_text: v, latitude: null, longitude: null, place_name: null, wilaya: null };
  if (v && typeof v === 'object') return {
    // Security v3: coordinates must be real numbers in range (they were interpolated into the maps-provider URL: parameter injection).
    address_text: typeof (v.address_text || v.place_name || '') === 'string' ? (v.address_text || v.place_name || '') : '', latitude: coord(v.latitude, 90, 'latitude'),
    longitude: coord(v.longitude, 180, 'longitude'), place_name: typeof v.place_name === 'string' ? v.place_name : null,
    // Contracts v2 §4: the pickup wilaya (when the client knows it) selects regional pricing.
    wilaya: typeof v.wilaya === 'string' && v.wilaya.trim() ? v.wilaya.trim().slice(0, 64) : null };
  return { address_text: '', latitude: null, longitude: null, place_name: null, wilaya: null };
}
// Pickup wilaya for pricing: pickup.wilaya, else a top-level pickup_wilaya / wilaya field.
function pickupWilaya(place, body) {
  if (place && place.wilaya) return place.wilaya;
  const w = body && (body.pickup_wilaya ?? body.wilaya);
  return typeof w === 'string' && w.trim() ? w.trim().slice(0, 64) : null;
}

// ------------------------------------------------------------ delivery PINs (contracts v2 §1)
// New PINs: 6 digits from crypto.randomInt, scrypt-hashed (async, off the event loop) for
// verification, plus an AES-256-GCM copy so the OWNER can re-show it (GET …/pin). The
// encryption key is derived (HKDF-SHA256) from PIN_ENC_KEY, or TOKEN_SECRET when unset;
// rotating that secret makes existing copies unreadable (GET …/pin then answers 409
// PIN_NOT_RECOVERABLE) but never affects verification, which only uses the hash.
// Legacy rows (pin_length 4, no expiry, no encrypted copy) keep verifying unchanged.
const PIN_ENC_KEY = Buffer.from(crypto.hkdfSync('sha256', process.env.PIN_ENC_KEY || TOKEN_SECRET, 'bubu-delivery-pin', 'aes-256-gcm-v1', 32));
const PIN_TABLE = { parcel: 'parcels', goods: 'goods_deliveries', food: 'food_orders' };
const PIN_OWNER_COL = { parcel: 'sender_id', goods: 'sender_id', food: 'user_id' };
function pinEncrypt(pin) {
  const iv = crypto.randomBytes(12);
  const c = crypto.createCipheriv('aes-256-gcm', PIN_ENC_KEY, iv);
  const ct = Buffer.concat([c.update(String(pin), 'utf8'), c.final()]);
  return 'v1.' + iv.toString('base64') + '.' + c.getAuthTag().toString('base64') + '.' + ct.toString('base64');
}
function pinDecrypt(enc) {
  try {
    const [v, iv, tag, ct] = String(enc).split('.');
    if (v !== 'v1') return null;
    const d = crypto.createDecipheriv('aes-256-gcm', PIN_ENC_KEY, Buffer.from(iv, 'base64'));
    d.setAuthTag(Buffer.from(tag, 'base64'));
    return Buffer.concat([d.update(Buffer.from(ct, 'base64')), d.final()]).toString('utf8');
  } catch (_) { return null; }
}
// Everything a new order row needs for its PIN (hash computed asynchronously BEFORE any transaction).
async function newDeliveryPin() {
  const pin = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
  const ttlH = Number(getConfig().delivery_pin_ttl_hours) || 72;
  return { pin, hash: await pinHashAsync(pin), enc: pinEncrypt(pin), length: 6,
    expiresAt: new Date(Date.now() + ttlH * 3600 * 1000).toISOString() };
}
function pinMaxAttempts() { return Number(getConfig().delivery_pin_max_attempts) || 5; }
function pinIsDelivered(row) { return row.status === 'delivered' || !!row.pin_used_at; }
function pinIsExpired(row) { return !!row.pin_expires_at && row.pin_expires_at <= nowIso(); }
function pinStatusOut(row) {
  const max = pinMaxAttempts();
  const attempts = row.delivery_pin_attempts || 0;
  return { attempts, max_attempts: max, locked: attempts >= max, expired: pinIsExpired(row) && !pinIsDelivered(row),
    expires_at: row.pin_expires_at || null, used_at: row.pin_used_at || null, pin_length: row.pin_length || 4,
    confirmed: row.status === 'delivered' };
}
function pinEventsOut(orderType, orderId) {
  return db.prepare('SELECT actor_id, result, source, created_at FROM delivery_pin_events WHERE order_type = ? AND order_id = ? ORDER BY created_at DESC LIMIT 50').all(orderType, orderId);
}
function recordPinEvent(orderType, orderId, actorId, result, source) {
  try {
    db.prepare('INSERT INTO delivery_pin_events (id, order_type, order_id, actor_id, result, source, created_at) VALUES (?,?,?,?,?,?,?)')
      .run(uuid(), orderType, orderId, actorId || null, result, source || 'online', nowIso());
  } catch (e) { console.error('[pin] event write failed (non-fatal): ' + e.message); }
}
// Shared PIN check for POST …/confirm-delivery and offline sync. Returns one of:
// verified | already_delivered | locked | expired | bad_format | wrong_pin. On wrong_pin the
// attempt counter is incremented atomically BEFORE the (async) scrypt verify returns, so
// concurrent guesses are all counted. Every call writes a delivery_pin_events row.
async function checkDeliveryPin(orderType, row, pin, actorId, source) {
  const table = PIN_TABLE[orderType];
  const len = row.pin_length || 4;
  let result;
  if (pinIsDelivered(row)) result = 'already_delivered';
  else if ((row.delivery_pin_attempts || 0) >= pinMaxAttempts()) result = 'locked';
  else if (pinIsExpired(row)) result = 'expired';
  else if (!new RegExp('^\\d{' + len + '}$').test(String(pin ?? ''))) result = 'bad_format';
  if (result) { recordPinEvent(orderType, row.id, actorId, result, source); return result; }
  // Reserve the attempt first (conditional on the lock threshold), then verify.
  const reserved = db.prepare('UPDATE ' + table + ' SET delivery_pin_attempts = delivery_pin_attempts + 1 WHERE id = ? AND delivery_pin_attempts < ?').run(row.id, pinMaxAttempts());
  if (reserved.changes !== 1) { recordPinEvent(orderType, row.id, actorId, 'locked', source); return 'locked'; }
  const ok = await pinVerifyAsync(String(pin), row.delivery_pin_hash);
  if (!ok) { recordPinEvent(orderType, row.id, actorId, 'wrong_pin', source); return 'wrong_pin'; }
  // Correct PIN: give the reserved attempt back (successful confirmations never count as failures).
  db.prepare('UPDATE ' + table + ' SET delivery_pin_attempts = CASE WHEN delivery_pin_attempts > 0 THEN delivery_pin_attempts - 1 ELSE 0 END WHERE id = ?').run(row.id);
  return 'verified';
}
function throwForPinResult(result, row) {
  if (result === 'already_delivered') throw conflict('Already delivered — a delivery PIN can be used only once');
  if (result === 'locked') throw new ApiError(409, 'PIN_LOCKED', 'PIN locked after ' + pinMaxAttempts() + ' failed attempts; contact support');
  if (result === 'expired') throw new ApiError(410, 'PIN_EXPIRED', 'Delivery PIN has expired; contact support');
  if (result === 'bad_format') throw badRequest('pin must be ' + ((row && row.pin_length) || 4) + ' digits', { field: 'pin' });
  if (result === 'wrong_pin') throw unauthorized('Wrong PIN');
}
// Marks the order delivered (inside the caller's transaction): pin_used_at prevents reuse,
// the conditional WHERE makes a double confirm impossible even under a race.
function markPinUsed(orderType, row, pin, t) {
  const table = PIN_TABLE[orderType];
  const extra = orderType === 'parcel' ? ", current_stage = 'delivered', delivered_at = ?" : '';
  const args = orderType === 'parcel' ? [t, t, t, row.id] : [t, t, row.id];
  const r = db.prepare('UPDATE ' + table + " SET status = 'delivered', pin_used_at = ?" + extra + ', updated_at = ? WHERE id = ? AND pin_used_at IS NULL AND status != \'delivered\'').run(...args);
  if (r.changes !== 1) throw conflict('Already delivered — a delivery PIN can be used only once');
}
function placeOut(text, lat, lng) { return { address_text: text, latitude: lat, longitude: lng, place_name: text ? text.split(',')[0] : null }; }
function parsePagination(q) {
  const page = Math.max(1, parseInt(q.page || '1', 10) || 1);
  const pageSize = Math.min(100, Math.max(1, parseInt(q.page_size || '20', 10) || 20));
  return { page, page_size: pageSize, offset: (page - 1) * pageSize };
}
function pageWrap(rows, total, p) { return { data: rows, page: p.page, page_size: p.page_size, total }; }
function audit(actorId, actorRole, action, targetType, targetId, details) {
  // Phase 3: EVERY admin/staff action is written to BOTH audit_log (existing)
  // and admin_actions (existed since V1 but was never written — now it is).
  // Non-admin audit events (e.g. account_deleted by the user) go only to
  // audit_log, since admin_actions.admin_id references an admin actor.
  const detailsJson = details ? JSON.stringify(details) : null;
  const t = nowIso();
  try { db.prepare('INSERT INTO audit_log (id, actor_id, actor_role, action, target_type, target_id, details, created_at) VALUES (?,?,?,?,?,?,?,?)')
    .run(uuid(), actorId || null, actorRole || null, action, targetType || null, targetId || null, detailsJson, t); } catch (_) { /* audit must never break a request */ }
  if (actorRole === 'admin' || actorRole === 'super_admin') {
    try { db.prepare('INSERT INTO admin_actions (id, admin_id, action, target_type, target_id, details, created_at) VALUES (?,?,?,?,?,?,?)')
      .run(uuid(), actorId || null, action, targetType || null, targetId || null, detailsJson, t); } catch (_) { /* audit must never break a request */ }
  }
}
// Phase 3 — roles & staff permissions.
// Roles: rider | driver | admin | super_admin.
// Permissions (staff_permissions table, one row per staff user + permission):
const PERMISSIONS = ['stats.view', 'users.view', 'users.manage', 'drivers.view', 'drivers.approve', 'drivers.manage',
  'rides.view', 'rides.manage', 'rides.cancel', 'parcels.view', 'parcels.manage', 'parcels.cancel',
  'goods.view', 'goods.manage', 'goods.cancel',
  'finance.view', 'finance.manage', 'config.view', 'config.edit', 'pricing.edit', 'tickets.view', 'tickets.manage',
  'staff.manage', 'audit.view', 'offline.view', 'offline.manage', 'payments.confirm',
  'commissions.view', 'commissions.manage', 'commissions.review',
  // Contracts v2 (2026-12-03): SOS queue + BUBU Mesh observability.
  'safety.view', 'safety.manage', 'mesh.view'];
// Legacy admins (role='admin' with NO staff_permissions rows) keep their historical power:
// everything except the money-setting permission, which stays super_admin (or explicitly granted).
const LEGACY_ADMIN_EXCLUDED = ['pricing.edit'];
// Pricing/commission config fields: super_admin ONLY (never via config.edit).
const PRICING_CONFIG_FIELDS = ['base_fare_car_dzd', 'per_km_car_dzd', 'base_fare_motorcycle_dzd',
  'per_km_motorcycle_dzd', 'parcel_base_dzd', 'parcel_per_km_dzd', 'food_delivery_fee_dzd', 'food_delivery_per_km_dzd', 'commission_rate',
  // Contracts v2 §4 (2026-12-03): min fares, service fee, grocery/shopping rates, delivery-PIN policy.
  'min_fare_car_dzd', 'min_fare_motorcycle_dzd', 'service_fee_dzd', 'grocery_per_km_dzd', 'shopping_per_km_dzd',
  'delivery_pin_ttl_hours', 'delivery_pin_max_attempts',
  // Wallet V3 (2026-12-15): flat commission per completed ride, deducted from the driver's prepaid balance. Never sent to a passenger or driver token.
  'commission_flat_dzd'];
// Integer-valued pricing fields with their allowed range (validated in PATCH /admin/config).
const PRICING_INT_FIELDS = { delivery_pin_ttl_hours: [1, 720], delivery_pin_max_attempts: [1, 20] };
// Fields a regional (wilaya) override may set: every per-km / base / min field.
const REGIONAL_PRICING_FIELDS = ['base_fare_car_dzd', 'per_km_car_dzd', 'base_fare_motorcycle_dzd', 'per_km_motorcycle_dzd',
  'min_fare_car_dzd', 'min_fare_motorcycle_dzd', 'parcel_base_dzd', 'parcel_per_km_dzd', 'food_delivery_fee_dzd',
  'food_delivery_per_km_dzd', 'grocery_per_km_dzd', 'shopping_per_km_dzd'];
function isSuperAdmin(u) { return !!u && u.role === 'super_admin'; }
function isAdminUser(u) { return !!u && (u.role === 'admin' || u.role === 'super_admin'); }
function staffPermissions(userId) {
  return db.prepare('SELECT permission FROM staff_permissions WHERE user_id = ? ORDER BY permission').all(userId).map((r) => r.permission);
}
function effectivePermissions(user) {
  // super_admin: everything. Legacy admin (role='admin', no staff rows):
  // everything except super-admin-only powers (enforced separately).
  // Restricted staff (role='admin' WITH rows): exactly the listed rows.
  if (isSuperAdmin(user)) return [...PERMISSIONS];
  if (!user || user.role !== 'admin') return [];
  const rows = staffPermissions(user.id);
  return rows.length ? rows : PERMISSIONS.filter((p) => !LEGACY_ADMIN_EXCLUDED.includes(p));
}
function hasPermission(user, perm) { return effectivePermissions(user).includes(perm); }
function countActiveSuperAdmins() {
  return db.prepare("SELECT COUNT(*) AS c FROM users WHERE role = 'super_admin' AND status = 'active' AND deleted_at IS NULL").get().c;
}
function guardLastSuperAdmin(target) {
  // 409 when the target is the last active super_admin (demote/suspend/ban).
  if (target && target.role === 'super_admin' && countActiveSuperAdmins() <= 1)
    throw conflict('Cannot demote, suspend or ban the last super_admin');
}
function validatePermissionsList(perms) {
  if (!Array.isArray(perms)) throw badRequest('permissions must be an array', { field: 'permissions' });
  const bad = perms.filter((p) => !PERMISSIONS.includes(p));
  if (bad.length) throw badRequest('unknown permission(s): ' + bad.join(', '), { field: 'permissions' });
  return [...new Set(perms)];
}
function notify(userId, type, title, body, data) {
  db.prepare('INSERT INTO notifications (id, user_id, type, title, body, data, created_at) VALUES (?,?,?,?,?,?,?)')
    .run(uuid(), userId, type, title, body, data ? JSON.stringify(data) : null, nowIso());
  // Phase 5 — push delivery (fire-and-forget, never breaks the request).
  // Deferred with setImmediate so a push is only attempted after the
  // surrounding synchronous flow (including any DB transaction) has
  // finished: a rolled-back trip must not push "trip completed".
  // The in-app notification above is the reliable channel; push is
  // best-effort. A dead token (APNs 410 / FCM UNREGISTERED) is deleted.
  setImmediate(() => {
    try {
      const user = getUser(userId);
      if (!user || !user.notifications_enabled) return;
      const devices = db.prepare('SELECT * FROM push_devices WHERE user_id = ?').all(userId);
      for (const d of devices) {
        push.sendPush(d.token, d.platform, { title, body, data: data || {} })
          .then((r) => {
            if (r && r.code === 'UNREGISTERED') {
              try { db.prepare('DELETE FROM push_devices WHERE id = ?').run(d.id); console.log('[push] removed dead device token for user ' + userId); } catch (_) { /* ignore */ }
            } else if (r && r.ok) {
              // Phase 7: a successful delivery marks the device seen (drives
              // stale-token cleanup via POST /admin/push-devices/cleanup).
              push.markDeviceSeen(db, d.id);
            } else if (r && !r.ok) {
              console.error('[push] delivery failed (' + (r.provider || '?') + '): ' + (r.error || r.code || 'unknown'));
            }
          })
          .catch((e) => console.error('[push] delivery failed: ' + (e && e.message ? e.message : e)));
      }
    } catch (e) { console.error('[push] dispatch failed (non-fatal): ' + (e && e.message ? e.message : e)); }
  });
}
// Load test 2026-12-03: getConfig() ran 'SELECT * FROM platform_config' several
// times per request (restaurantOut alone calls it 3x per restaurant). The row
// only changes through PATCH /admin/config and the regional-pricing endpoints
// in THIS process, which call invalidateConfig(); the cache also expires after
// CONFIG_CACHE_MS so an out-of-band edit (e.g. psql) is picked up quickly.
const CONFIG_CACHE_MS = 5000;
let configCache = null, configCacheAt = 0, regionCache = null;
function invalidateConfig() { configCache = null; regionCache = null; }
function getConfig(wilaya) {
  if (!configCache || Date.now() - configCacheAt > CONFIG_CACHE_MS) { configCache = loadConfig(); configCacheAt = Date.now(); regionCache = null; }
  if (wilaya) {
    const ov = regionOverrides(wilaya);
    if (ov) return { ...configCache, ...ov, pricing_wilaya: normWilaya(wilaya) };
  }
  return configCache;
}
function normWilaya(w) { return typeof w === 'string' ? w.trim().toLowerCase().slice(0, 64) : null; }
function regionOverrides(wilaya) {
  const key = normWilaya(wilaya);
  if (!key) return null;
  if (!regionCache) {
    regionCache = new Map();
    for (const r of db.prepare('SELECT wilaya, field, value FROM pricing_regions').all()) {
      if (!regionCache.has(r.wilaya)) regionCache.set(r.wilaya, {});
      regionCache.get(r.wilaya)[r.field] = r.value;
    }
  }
  return regionCache.get(key) || null;
}
function loadConfig() {
  const row = db.prepare('SELECT * FROM platform_config WHERE id = 1').get();
  // Phase 8 (P6): a database without the config row (e.g. a production DB
  // created before the seed, or a hand-built one) must not 500 every
  // fare/estimate call — fall back to the documented defaults.
  if (!row) {
    return { base_fare_car_dzd: 250, per_km_car_dzd: 100.75, base_fare_motorcycle_dzd: 150, per_km_motorcycle_dzd: 85.75, commission_flat_dzd: 31.25, wallet_packages: wallet.defaultPackages(),
      parcel_base_dzd: 0, parcel_per_km_dzd: 60, food_delivery_fee_dzd: 0, food_delivery_per_km_dzd: 90, commission_grace_days: 3, commission_rate: 0.15,
      min_fare_car_dzd: 250, min_fare_motorcycle_dzd: 150, service_fee_dzd: 0, grocery_per_km_dzd: 90, shopping_per_km_dzd: 60,
      delivery_pin_ttl_hours: 72, delivery_pin_max_attempts: 5,
      service_cities: ['Algiers', 'Oran', 'Constantine'], support_phone: '+21323000000', updated_at: null };
  }
  const d = (v, def) => (v != null ? v : def);
  return {
    base_fare_car_dzd: row.base_fare_car_dzd, per_km_car_dzd: row.per_km_car_dzd,
    base_fare_motorcycle_dzd: row.base_fare_motorcycle_dzd, per_km_motorcycle_dzd: row.per_km_motorcycle_dzd,
    parcel_base_dzd: row.parcel_base_dzd, parcel_per_km_dzd: row.parcel_per_km_dzd,
    food_delivery_fee_dzd: d(row.food_delivery_fee_dzd, 0),
    food_delivery_per_km_dzd: d(row.food_delivery_per_km_dzd, 90),
    commission_grace_days: d(row.commission_grace_days, 3),
    commission_rate: row.commission_rate,
    min_fare_car_dzd: d(row.min_fare_car_dzd, 250), min_fare_motorcycle_dzd: d(row.min_fare_motorcycle_dzd, 150),
    service_fee_dzd: d(row.service_fee_dzd, 0), grocery_per_km_dzd: d(row.grocery_per_km_dzd, 90), shopping_per_km_dzd: d(row.shopping_per_km_dzd, 60),
    delivery_pin_ttl_hours: d(row.delivery_pin_ttl_hours, 72), delivery_pin_max_attempts: d(row.delivery_pin_max_attempts, 5),
    commission_flat_dzd: d(row.commission_flat_dzd, 31.25), wallet_packages: wallet.packages(db),
    service_cities: JSON.parse(row.service_cities), support_phone: row.support_phone, updated_at: row.updated_at,
  };
}
// Contracts v2 §4: ride fare = max(min_fare, base + per_km·km) + service_fee, using the
// pickup wilaya's overrides when known. With the defaults (min = base, fee 0) this is
// identical to the previous base + per_km·km for every km >= 0.
function estimateFare(vehicleType, distanceKm, wilaya) {
  const c = getConfig(wilaya);
  const moto = vehicleType === 'motorcycle';
  const base = moto ? c.base_fare_motorcycle_dzd : c.base_fare_car_dzd;
  const perKm = moto ? c.per_km_motorcycle_dzd : c.per_km_car_dzd;
  const minFare = moto ? c.min_fare_motorcycle_dzd : c.min_fare_car_dzd;
  return round2(Math.max(minFare, base + perKm * distanceKm) + (c.service_fee_dzd || 0));
}
function estimateParcelPrice(distanceKm, wilaya) {
  const c = getConfig(wilaya);
  return round2(c.parcel_base_dzd + c.parcel_per_km_dzd * distanceKm);
}
// Food delivery by motorcycle: base (food_delivery_fee_dzd, default 0) + 90 DZD/km (admin-configurable).
function estimateFoodDeliveryFee(distanceKm, wilaya) {
  const c = getConfig(wilaya);
  return round2(c.food_delivery_fee_dzd + c.food_delivery_per_km_dzd * distanceKm);
}
// Goods deliveries (contracts v2 §4): food → food rate, grocery → grocery rate,
// shopping → shopping rate, every other category (parcel, documents, clothes) →
// courier/parcel rate (60 DZD/km by default). grocery/shopping use the courier
// base (parcel_base_dzd, default 0) plus their own per-km. Always server-side.
const GOODS_CATEGORIES = ['food', 'grocery', 'shopping', 'parcel', 'documents', 'clothes'];
function estimateGoodsPrice(category, distanceKm, wilaya) {
  if (category === 'food') return estimateFoodDeliveryFee(distanceKm, wilaya);
  const c = getConfig(wilaya);
  if (category === 'grocery') return round2(c.parcel_base_dzd + c.grocery_per_km_dzd * distanceKm);
  if (category === 'shopping') return round2(c.parcel_base_dzd + c.shopping_per_km_dzd * distanceKm);
  return estimateParcelPrice(distanceKm, wilaya);
}
const DEFAULT_DELIVERY_KM = 5.2; // used only when no route distance can be computed

// ------------------------------------------------------------- serialisers
function userOut(u) {
  if (!u) return null;
  return { id: u.id, phone: u.phone, email: u.email || null, full_name: u.full_name, role: u.role, status: u.status,
    language: u.language, avatar_url: u.avatar_url || null, average_rating: u.average_rating,
    ratings_count: u.ratings_count, notifications_enabled: !!u.notifications_enabled,
    mesh_relay_enabled: !!u.mesh_relay_enabled, // contracts v2 §3: BLE relay consent, default false
    // Phase 3: effective permissions for admin/super_admin staff (empty for
    // riders/drivers). Legacy full admins report the full list.
    permissions: isAdminUser(u) ? effectivePermissions(u) : [],
    created_at: u.created_at, updated_at: u.updated_at };
}
// Phase 3: staff serialiser — userOut plus the explicit (stored) permission
// rows, so the console can tell restricted staff from legacy full admins.
function staffOut(u) {
  const o = userOut(u);
  const rows = staffPermissions(u.id);
  o.explicit_permissions = rows;
  o.legacy_full_admin = u.role === 'admin' && rows.length === 0;
  return o;
}
// The caller's OWN profile: adds the sensitive/self-only fields (gender, tester flag, privacy consent). Other people's gender is never serialised.
function userSelfOut(u) {
  const o = userOut(u);
  if (!o) return o;
  o.gender = u.gender || null;
  o.is_tester = !!u.is_tester;
  const c = db.prepare("SELECT version, accepted_at FROM user_consents WHERE user_id = ? AND doc = 'privacy' ORDER BY accepted_at DESC LIMIT 1").get(u.id);
  o.privacy_consent = c ? { version: c.version, accepted_at: c.accepted_at, current: c.version === legal.PRIVACY_VERSION } : null;
  return o;
}
function getUser(id) { return db.prepare('SELECT * FROM users WHERE id = ?').get(id) || null; }
function getDriverProfileByUser(userId) { return db.prepare('SELECT * FROM driver_profiles WHERE user_id = ?').get(userId) || null; }
function getDriverProfile(id) { return db.prepare('SELECT * FROM driver_profiles WHERE id = ?').get(id) || null; }
function vehicleOut(driverId) {
  const v = db.prepare('SELECT * FROM vehicles WHERE driver_id = ? AND is_active = 1 ORDER BY created_at DESC LIMIT 1').get(driverId);
  if (!v) return null;
  return { id: v.id, driver_id: v.driver_id, type: v.type, make: v.make, model: v.model, year: v.year,
    color: v.color, plate_number: v.plate_number, created_at: v.created_at };
}
function driverOut(p) {
  if (!p) return null;
  const user = getUser(p.user_id);
  return { id: p.id, user_id: p.user_id, user: userOut(user), vehicle: vehicleOut(p.id),
    approval_status: p.approval_status, rejection_reason: p.rejection_reason || null,
    is_online: !!p.is_online, current_latitude: p.current_latitude, current_longitude: p.current_longitude,
    average_rating: p.average_rating, ratings_count: p.ratings_count, total_trips: p.total_trips,
    city: p.city, wilaya: p.wilaya, created_at: p.created_at, updated_at: p.updated_at };
}
// Driver profile for the driver himself and for staff: adds the (sensitive) gender + staff verification state.
function driverSelfOut(p) {
  const o = driverOut(p);
  if (!o) return o;
  const u = getUser(p.user_id);
  o.gender = (u && u.gender) || null;
  o.gender_verified = !!p.gender_verified;
  o.women_driver_eligible = isWomenDriver(p);
  return o;
}
function tripOut(t) {
  if (!t) return null;
  return { id: t.id, ride_id: t.ride_id, rider_id: t.rider_id, driver_id: t.driver_id, status: t.status,
    started_at: t.started_at || null, arrived_at: t.arrived_at || null, completed_at: t.completed_at || null,
    final_fare_dzd: t.final_fare_dzd, driver_latitude: t.driver_lat || null, driver_longitude: t.driver_lng || null,
    created_at: t.created_at, updated_at: t.updated_at };
}
function rideOut(r) {
  if (!r) return null;
  const trip = db.prepare('SELECT * FROM trips WHERE ride_id = ?').get(r.id);
  return { id: r.id, rider_id: r.rider_id, rider: userOut(getUser(r.rider_id)),
    driver_id: r.driver_id || null, driver: r.driver_id ? driverOut(getDriverProfile(r.driver_id)) : null,
    pickup: placeOut(r.pickup_text, r.pickup_lat, r.pickup_lng),
    dropoff: placeOut(r.dropoff_text, r.dropoff_lat, r.dropoff_lng),
    vehicle_type: r.vehicle_type, status: r.status, fare_dzd: r.fare_dzd,
    proposed_fare: r.proposed_fare ?? null, distance_km: r.distance_km, duration_minutes: r.duration_minutes,
    eta_minutes: r.eta_minutes, payment_method: r.payment_method, scheduled_for: r.scheduled_for || null,
    cancel_reason: r.cancel_reason || null, sync_state: r.sync_state, trip: tripOut(trip), prefer_female_driver: !!r.prefer_female_driver,
    created_at: r.created_at, updated_at: r.updated_at };
}
function parcelOut(p, includePin) {
  if (!p) return null;
  const out = { id: p.id, sender_id: p.sender_id, sender: userOut(getUser(p.sender_id)),
    driver_id: p.driver_id || null, pickup: placeOut(p.pickup_text, p.pickup_lat, p.pickup_lng),
    dropoff: placeOut(p.dropoff_text, p.dropoff_lat, p.dropoff_lng),
    recipient_name: p.recipient_name, recipient_phone: p.recipient_phone, size: p.size,
    weight_kg: p.weight_kg, description: p.description || null, price_dzd: p.price_dzd,
    status: p.status, current_stage: p.current_stage, payment_method: p.payment_method,
    sync_state: p.sync_state, created_at: p.created_at, updated_at: p.updated_at,
    delivered_at: p.delivered_at || null, pin_length: p.pin_length || 4, prefer_female_driver: !!p.prefer_female_driver };
  if (includePin) out.delivery_pin = includePin;
  return out;
}
function goodsOut(g, includePin) {
  if (!g) return null;
  const out = { id: g.id, sender_id: g.sender_id, sender: userOut(getUser(g.sender_id)),
    driver_id: g.driver_id || null, category: goodsCategory(g),
    pickup: placeOut(g.pickup_text, g.pickup_lat, g.pickup_lng),
    dropoff: placeOut(g.dropoff_text, g.dropoff_lat, g.dropoff_lng),
    pickup_address: g.pickup_text, dropoff_address: g.dropoff_text,
    description: g.description || null, weight_kg: g.weight_kg, fare: g.fare_dzd, fare_dzd: g.fare_dzd,
    status: g.status, payment_method: g.payment_method, created_at: g.created_at, updated_at: g.updated_at,
    pin_length: g.pin_length || 4, prefer_female_driver: !!g.prefer_female_driver };
  if (includePin) out.delivery_pin = includePin;
  return out;
}
function paymentOut(p) {
  if (!p) return null;
  return { id: p.id, reference_type: p.reference_type, reference_id: p.reference_id, payer_id: p.payer_id,
    amount_dzd: p.amount_dzd, currency: p.currency, method: p.method, status: p.status,
    provider_reference: p.provider_reference || null, checkout_url: p.checkout_url || null,
    cash_confirmed_at: p.cash_confirmed_at || null,
    created_at: p.created_at, updated_at: p.updated_at };
}
function ticketOut(t) {
  const msgs = db.prepare('SELECT author, message, created_at FROM support_messages WHERE ticket_id = ? ORDER BY created_at ASC').all(t.id);
  return { id: t.id, user_id: t.user_id, subject: t.subject, category: t.category, status: t.status,
    reference_id: t.reference_id || null, messages: msgs, created_at: t.created_at, updated_at: t.updated_at };
}

// ------------------------------------------------------------------- errors
class ApiError extends Error { constructor(status, code, message, details) { super(message); this.status = status; this.code = code; this.details = details; } }
function badRequest(msg, details) { return new ApiError(400, 'VALIDATION_ERROR', msg, details); }
function unauthorized(msg) { return new ApiError(401, 'UNAUTHORIZED', msg || 'Missing, expired, or invalid token'); }
function forbidden(msg) { return new ApiError(403, 'FORBIDDEN', msg || 'Not allowed'); }
function notFound(what) { return new ApiError(404, 'NOT_FOUND', (what || 'Resource') + ' not found'); }
function conflict(msg) { return new ApiError(409, 'CONFLICT', msg); }
// Phase 4 — suspended/banned/deleted accounts must never receive tokens.
// Distinct codes (not generic FORBIDDEN) so clients can explain the block.
function accountStatusError(user) {
  if (!user) return null;
  if (user.deleted_at) return new ApiError(403, 'ACCOUNT_DELETED', 'Account deleted');
  if (user.is_tester && !tester.TESTER_MODE) return new ApiError(403, 'TESTER_MODE_OFF', 'Tester accounts are disabled (TESTER_MODE is off)');
  if (user.status === 'suspended') return new ApiError(403, 'ACCOUNT_SUSPENDED', 'Account suspended — contact BUBU support');
  if (user.status === 'banned') return new ApiError(403, 'ACCOUNT_BANNED', 'Account banned — contact BUBU support');
  return null;
}
function throwIfAccountBlocked(user) {
  const err = accountStatusError(user);
  if (err) throw err;
}
// Phase 4 — fare sanity bounds (price/commission tampering). A client may
// propose a fare, but it must stay within 50%–300% of the server estimate
// for the same vehicle type and distance: a 1 DA fare, a negative/zero fare
// and a 1,000,000 DA fare are all rejected with 400. The same bounds apply
// to counter-offers, re-offers, goods fares and offline proposed fares.
// Commission is NEVER client-supplied: no endpoint reads a commission field
// from the request body (it always comes from platform_config).
function assertFareInRange(fare, estimateDzd, what) {
  const f = Number(fare);
  if (!Number.isFinite(f) || !(f > 0)) throw badRequest(what + ' must be > 0', { field: what });
  const lo = round2(Math.max(1, estimateDzd * 0.5));
  const hi = round2(estimateDzd * 3);
  if (f < lo || f > hi) throw badRequest(what + ' must be between ' + lo + ' and ' + hi + ' DZD (server estimate ' + estimateDzd + ' DZD)', { field: what });
  return round2(f);
}
// Phase 4 — length caps for free-text fields. Oversized strings are a 400,
// never silently truncated (truncation would corrupt names/addresses).
function checkTextLen(value, max, field) {
  if (value !== undefined && value !== null && typeof value === 'string' && value.length > max)
    throw badRequest(field + ' must be at most ' + max + ' characters', { field });
}

// -------------------------------------------------------------------- auth
// Phase 8 (P6) — access tokens carry what logout needs to revoke them:
//   jti — unique token id, denylisted on single-device logout;
//   v   — the user's token_version generation; all-devices logout bumps it;
//   rid — the refresh-token row id this access token was issued with, so
//         logout can revoke the paired refresh token even when the client
//         sends no refresh_token (iOS previously sent none, so logout was
//         a server-side no-op and the 30-day refresh token stayed valid).
// Tokens minted before this change have no jti/v/rid: v defaults to 0
// (matching the pre-existing token_version default), jti/rid are absent
// and simply skip the denylist/paired-revoke steps.
function signAccessToken(user, refreshId) {
  const payload = { sub: user.id, role: user.role, typ: 'access', jti: crypto.randomUUID(),
    v: user.token_version || 0, rid: refreshId || null,
    iat: Math.floor(Date.now() / 1000), exp: Math.floor(Date.now() / 1000) + 900 };
  const head = b64url(JSON.stringify(payload));
  return head + '.' + b64url(hmac(head));
}
// Decode an access-token payload WITHOUT verifying it — only for reading
// jti/rid/exp out of a token requireAuth already verified. Never use this
// to accept a token.
function decodeTokenPayload(token) {
  try {
    if (!token || typeof token !== 'string') return null;
    const head = token.split('.')[0];
    if (!head) return null;
    return JSON.parse(Buffer.from(head, 'base64url').toString('utf8'));
  } catch (_) { return null; }
}
function verifyAccessToken(token) {
  // B8: a malformed bearer token must be a 401, never a 500. Length-check
  // BEFORE timingSafeEqual (it throws on unequal lengths) and base64url-decode
  // both sides inside try/catch.
  if (!token || typeof token !== 'string') return null;
  const parts = token.split('.');
  if (parts.length !== 2) return null;
  const [head, sig] = parts;
  let headBuf, sigBuf, expectedBuf;
  try {
    headBuf = Buffer.from(head, 'base64url');
    sigBuf = Buffer.from(sig, 'base64url');
    expectedBuf = Buffer.from(b64url(hmac(head)), 'base64url');
    // Reject non-canonical / empty encodings instead of comparing garbage.
    if (headBuf.length === 0 || sigBuf.length === 0) return null;
    if (b64url(headBuf) !== head || b64url(sigBuf) !== sig) return null;
  } catch (_) { return null; }
  if (sigBuf.length !== expectedBuf.length) return null;
  if (!crypto.timingSafeEqual(sigBuf, expectedBuf)) return null;
  let payload;
  try { payload = JSON.parse(headBuf.toString('utf8')); } catch (_) { return null; }
  if (!payload || payload.typ !== 'access' || payload.exp * 1000 < Date.now()) return null;
  const user = getUser(payload.sub);
  if (!user || user.deleted_at || user.status !== 'active') return null;
  if (user.is_tester && !tester.TESTER_MODE) return null; // tester sessions die the moment TESTER_MODE is switched off
  // Phase 8 (P6): all-devices logout bumps token_version — tokens from an
  // older generation are dead even though their 15 minutes have not run out.
  if ((payload.v ?? 0) !== (user.token_version || 0)) return null;
  // Phase 8 (P6): single-device logout denylists this token's jti.
  if (payload.jti) {
    try {
      const denied = db.prepare('SELECT 1 FROM revoked_access_tokens WHERE jti = ?').get(payload.jti);
      if (denied) return null;
    } catch (_) { /* denylist table missing on a pre-migration DB — ignore */ }
  }
  return user;
}
function issueTokens(user) {
  const refreshPlain = crypto.randomBytes(48).toString('hex');
  const refreshId = uuid();
  const expires = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString();
  db.prepare('INSERT INTO refresh_tokens (id, user_id, token_hash, expires_at, created_at) VALUES (?,?,?,?,?)')
    .run(refreshId, user.id, sha256(refreshPlain), expires, nowIso());
  return { access_token: signAccessToken(user, refreshId), refresh_token: refreshPlain, token_type: 'Bearer', expires_in: 900, user: userSelfOut(user) };
}
function revokeRefreshTokens(userId, onlyTokenHash) {
  if (onlyTokenHash) db.prepare('UPDATE refresh_tokens SET revoked_at = ? WHERE user_id = ? AND token_hash = ?').run(nowIso(), userId, onlyTokenHash);
  else db.prepare('UPDATE refresh_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL').run(nowIso(), userId);
}
// Phase 8 (P6): revoke one refresh token by its row id (from the access
// token's `rid` claim) — the paired token for a logout that carries no
// refresh_token in its body.
function revokeRefreshTokenById(userId, refreshId) {
  if (!refreshId) return;
  db.prepare('UPDATE refresh_tokens SET revoked_at = ? WHERE id = ? AND user_id = ? AND revoked_at IS NULL').run(nowIso(), refreshId, userId);
}
// Phase 8 (P6): denylist one access token until its exp (single logout).
function revokeAccessToken(jti, userId, expEpochSec) {
  if (!jti) return;
  const exp = new Date((expEpochSec || Math.floor(Date.now() / 1000) + 900) * 1000).toISOString();
  db.prepare('INSERT INTO revoked_access_tokens (jti, user_id, expires_at, created_at) VALUES (?,?,?,?) ON CONFLICT(jti) DO NOTHING')
    .run(jti, userId, exp, nowIso());
}
// Phase 8 (P6): bump the token generation — every access token the user
// holds dies at once (all-devices logout). New tokens mint with the new v.
function bumpTokenVersion(userId) {
  db.prepare('UPDATE users SET token_version = COALESCE(token_version, 0) + 1, updated_at = ? WHERE id = ?').run(nowIso(), userId);
}

// --------------------------------------------------------------------- OTP
// Durable OTP abuse limits (security v3). Defaults are strict; DEMO_OTP=true (local dev / test suites) relaxes them 1000x.
// Overridable per deployment: OTP_PHONE_HOURLY_LIMIT, OTP_IP_HOURLY_LIMIT, OTP_IP_PHONE_10MIN_LIMIT, OTP_VERIFY_*.
const lim = (name, def) => { const v = Number(process.env[name]); return Number.isFinite(v) && v > 0 ? v : (DEMO_OTP ? def * 1000 : def); };
function otpSendLimits(phone, ip) {
  rateLimit('otp-phone:' + phone, lim('OTP_PHONE_HOURLY_LIMIT', 5), 3600 * 1000, 'OTP sends for this phone');
  rateLimit('otp-ip:' + ip, lim('OTP_IP_HOURLY_LIMIT', 15), 3600 * 1000, 'OTP sends from this network');
  rateLimit('otp-ip-phone:' + ip + '|' + phone, lim('OTP_IP_PHONE_10MIN_LIMIT', 3), 600 * 1000, 'OTP sends for this phone');
}
function otpVerifyLimits(phone, ip) {
  rateLimit('otpv-phone:' + phone, lim('OTP_VERIFY_PHONE_10MIN_LIMIT', 10), 600 * 1000, 'OTP attempts for this phone');
  rateLimit('otpv-ip:' + ip, lim('OTP_VERIFY_IP_10MIN_LIMIT', 30), 600 * 1000, 'OTP attempts from this network');
}
async function sendOtpCode(phone, purpose, ip) {
  if (!isPhone(phone)) throw badRequest('phone must match +213XXXXXXXXX', { field: 'phone' });
  // Tester accounts (TESTER_MODE only, seeded users only): fixed OTP, no SMS, no SMS-pumping surface -> exempt from the send limits.
  const testerRow = tester.isTesterPhone(phone) ? db.prepare('SELECT is_tester FROM users WHERE phone = ?').get(phone) : null;
  if (testerRow && testerRow.is_tester) {
    db.prepare('DELETE FROM otp_codes WHERE phone = ? AND verified_at IS NULL').run(phone);
    db.prepare('INSERT INTO otp_codes (id, phone, purpose, code_hash, expires_at, created_at) VALUES (?,?,?,?,?,?)')
      .run(uuid(), phone, purpose, await otpHashAsync(tester.TESTER_OTP), new Date(Date.now() + 5 * 60 * 1000).toISOString(), nowIso());
    return { expires_in_seconds: 300 };
  }
  otpSendLimits(phone, ip || 'unknown');
  // Purge expired OTP codes so the table does not grow unboundedly.
  db.prepare('DELETE FROM otp_codes WHERE expires_at <= ?').run(nowIso());
  const hourAgo = new Date(Date.now() - 60 * 60 * 1000).toISOString();
  const sent = db.prepare('SELECT COUNT(*) AS c FROM otp_codes WHERE phone = ? AND created_at > ?').get(phone, hourAgo).c;
  if (sent >= 5) throw new ApiError(429, 'RATE_LIMITED', 'Too many OTP sends for this phone; try again later');
  // Security review 2026-12-03: crypto.randomInt instead of Math.random (not a CSPRNG).
  const code = DEMO_OTP ? '1234' : String(crypto.randomInt(1000, 10000));
  const expiresAt = new Date(Date.now() + 5 * 60 * 1000).toISOString();
  // Load test 2026-12-03: hash on the libuv pool (async scrypt), then re-check the
  // hourly cap synchronously right before the insert so concurrent sends cannot exceed it.
  const codeHash = await otpHashAsync(code);
  if (db.prepare('SELECT COUNT(*) AS c FROM otp_codes WHERE phone = ? AND created_at > ?').get(phone, hourAgo).c >= 5)
    throw new ApiError(429, 'RATE_LIMITED', 'Too many OTP sends for this phone; try again later');
  // Phase 8 (P6): OTP codes are scrypt-hashed (otpHash), not fast SHA-256 —
  // a leaked otp_codes table no longer gives up live codes to an offline
  // brute-force. Legacy rows still verify (otpVerify dual-format).
  db.prepare('INSERT INTO otp_codes (id, phone, purpose, code_hash, expires_at, created_at) VALUES (?,?,?,?,?,?)')
    .run(uuid(), phone, purpose, codeHash, expiresAt, nowIso());
  // Phase 5 — OTP delivery goes through the SMS provider interface
  // (sms.js). Default provider "log" keeps the old dev behaviour; with
  // SMS_PROVIDER=http the code is sent via the configured provider.
  // The code is NEVER logged and NEVER returned unless DEMO_OTP=true
  // (explicit local-dev opt-in) — the log provider redacts sensitive text.
  // When the provider is http but unconfigured, fail loudly (503) instead
  // of silently storing an undeliverable code.
  const smsResult = sms.sendSms(phone, 'BUBU: Your verification code is ' + code + '. It is valid for 5 minutes.', { sensitive: !DEMO_OTP, purpose });
  // Honesty fence: with SMS_PROVIDER=log nothing is ever delivered, so outside DEMO_OTP the send must fail instead of pretending.
  if (smsResult.provider === 'log' && !DEMO_OTP) {
    db.prepare('DELETE FROM otp_codes WHERE phone = ? AND verified_at IS NULL').run(phone);
    throw new ApiError(503, 'SMS_NOT_CONFIGURED', 'SMS provider is not configured: OTP codes cannot be delivered (set SMS_PROVIDER=http, see backend/server/.env.example)');
  }
  if (smsResult.code === 'NOT_CONFIGURED') {
    throw new ApiError(503, 'SMS_NOT_CONFIGURED', 'SMS provider is not configured: ' + (smsResult.error || 'set SMS_PROVIDER_URL/SMS_API_KEY (see backend/server/.env.example)'));
  }
  if (DEMO_OTP) console.log('[sms-log] DEMO OTP for ' + sms.maskPhone(phone) + ' (' + purpose + '): ' + code);
  const out = { expires_in_seconds: 300 };
  if (DEMO_OTP) out.demo_otp = code;
  return out;
}
async function verifyOtpCode(phone, otp, expectedPurpose) {
  // Returns { ok, expired } and marks the code verified on success.
  // When expectedPurpose is given, the code must have been sent for that
  // purpose (a login code cannot verify a registration, etc.).
  const row = db.prepare("SELECT * FROM otp_codes WHERE phone = ? AND verified_at IS NULL AND expires_at > ? ORDER BY created_at DESC LIMIT 1")
    .get(phone, nowIso());
  if (!row) {
    const anyExpired = db.prepare('SELECT 1 FROM otp_codes WHERE phone = ? AND verified_at IS NULL ORDER BY created_at DESC LIMIT 1').get(phone);
    if (anyExpired) return { ok: false, expired: true };
    return { ok: false, expired: false };
  }
  if (expectedPurpose && row.purpose !== expectedPurpose) return { ok: false, expired: false, wrong_purpose: true };
  if (row.attempts >= 5) return { ok: false, expired: false };
  db.prepare('UPDATE otp_codes SET attempts = attempts + 1 WHERE id = ?').run(row.id);
  // Phase 8 (P6): constant-time scrypt verify (otpVerify); the old direct
  // `sha256(...) !== row.code_hash` string comparison is gone.
  // The attempt was counted synchronously above, before this await, so parallel guesses are all counted.
  if (!(await otpVerifyAsync(String(otp), row.code_hash))) return { ok: false, expired: false };
  // Single use even under a race: only the first successful verify marks the row.
  const marked = db.prepare('UPDATE otp_codes SET verified_at = ? WHERE id = ? AND verified_at IS NULL').run(nowIso(), row.id);
  if (marked.changes !== 1) return { ok: false, expired: false };
  return { ok: true, expired: false };
}
function requireVerifiedOtp(phone, withinMinutes, purpose) {
  const since = new Date(Date.now() - withinMinutes * 60 * 1000).toISOString();
  const where = ['phone = ?', 'verified_at IS NOT NULL', 'verified_at > ?'];
  const vals = [phone, since];
  if (purpose) { where.push('purpose = ?'); vals.push(purpose); }
  return db.prepare('SELECT * FROM otp_codes WHERE ' + where.join(' AND ') + ' ORDER BY verified_at DESC LIMIT 1')
    .get(...vals) || null;
}

// ------------------------------------------------------- account deletion
async function deleteAccountCore(user, otp) {
  const check = await verifyOtpCode(user.phone, otp);
  if (!check.ok) {
    if (check.expired) throw new ApiError(410, 'OTP_EXPIRED', 'OTP expired');
    throw unauthorized('Invalid OTP');
  }
  return anonymiseAccount(user, 'self_otp');
}
// B10: account deletion is atomic — anonymisation + cleanup + revocation all commit or none do.
// Shared by DELETE /users/me (OTP) and staff completing a deletion data-request.
function anonymiseAccount(user, via) {
  return withTransaction(db, () => {
    const t = nowIso();
    db.prepare("UPDATE users SET full_name = ?, phone = ?, email = NULL, gender = NULL, avatar_url = NULL, mesh_relay_enabled = 0, deleted_at = ?, updated_at = ? WHERE id = ?")
      .run('Deleted User', 'deleted:' + user.id, t, t, user.id);
    db.prepare('DELETE FROM addresses WHERE user_id = ?').run(user.id);
    db.prepare('DELETE FROM push_devices WHERE user_id = ?').run(user.id);
    db.prepare('DELETE FROM emergency_contacts WHERE user_id = ?').run(user.id);
    schedApi.purgeUser(user.id); // AI conversations/memory/consent removed, future scheduled rides cancelled
    db.prepare("UPDATE device_keys SET status = 'revoked', revoked_at = ? WHERE user_id = ? AND status = 'active'").run(t, user.id);
    db.prepare('DELETE FROM otp_codes WHERE phone = ?').run(user.phone);
    revokeRefreshTokens(user.id);
    bumpTokenVersion(user.id);
    audit(user.id, user.role, 'account_deleted', 'user', user.id, { anonymised: true, via });
    // Financial records (transactions, payments, rides, parcels) are kept with
    // user_id intact but personal fields nulled on the user row (anonymised).
    return { deleted: true };
  });
}

// -------------------------------------------------------------- idempotency
// Idempotency keys are scoped to (user_id, method, path, key): the same key
// value reused by another user, method or path is a different key.
function idempotencyCheck(user, method, path, body, key) {
  if (!key) return null;
  const hash = sha256(JSON.stringify(body || {}));
  const row = db.prepare('SELECT * FROM idempotency_keys WHERE key = ? AND user_id = ? AND method = ? AND path = ?').get(key, user.id, method, path);
  if (!row) return { hash, existing: null };
  if (row.request_hash !== hash) throw conflict('Idempotency-Key was already used with a different body');
  return { hash, existing: row };
}
function idempotencyStore(user, method, path, body, key, hash, status, responseBody, resourceId) {
  if (!key) return;
  db.prepare(`INSERT INTO idempotency_keys (key, user_id, method, path, request_hash, response_status, response_body, resource_id, created_at)
    VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT(user_id, method, path, key) DO NOTHING`)
    .run(key, user.id, method, path, hash, status, JSON.stringify(responseBody), resourceId || null, nowIso());
}

// ------------------------------------------------------------------- router
const routes = [];
function route(method, pattern, auth, handler, opts) {
  const paramNames = [];
  const regex = new RegExp('^' + pattern.replace(/:[^/]+/g, (m) => { paramNames.push(m.slice(1)); return '([^/]+)'; }) + '$');
  routes.push({ method, pattern, regex, paramNames, auth: auth || 'required', handler, idem: !!(opts && opts.idem) });
}
function matchRoute(method, pathname) {
  for (const r of routes) {
    if (r.method !== method) continue;
    const m = pathname.match(r.regex);
    if (m) {
      const params = {};
      r.paramNames.forEach((n, i) => { params[n] = decodeURIComponent(m[i + 1]); });
      return { route: r, params };
    }
  }
  return null;
}

function requireAuth(ctx) {
  const header = ctx.req.headers.authorization || '';
  const token = header.startsWith('Bearer ') ? header.slice(7) : null;
  const user = verifyAccessToken(token);
  if (!user) throw unauthorized();
  return user;
}
function requireRole(ctx, role) {
  const user = requireAuth(ctx);
  if (user.role !== role) throw forbidden('Requires role ' + role);
  return user;
}
// Phase 3: any admin role (admin or super_admin).
function requireAdminUser(ctx) {
  const user = requireAuth(ctx);
  if (!isAdminUser(user)) throw forbidden('Requires an admin role');
  return user;
}
function requireSuperAdmin(ctx) {
  const user = requireAuth(ctx);
  if (!isSuperAdmin(user)) throw forbidden('Requires super_admin');
  return user;
}
function requirePermission(ctx, perm) {
  const user = requireAdminUser(ctx);
  if (isSuperAdmin(user)) return user;
  if (hasPermission(user, perm)) return user;
  throw forbidden('Requires permission ' + perm);
}
function requireDriverProfile(ctx) {
  const user = requireAuth(ctx);
  const profile = getDriverProfileByUser(user.id);
  if (!profile) throw notFound('Driver profile');
  return { user, profile };
}
// --- Ownership guards (B3): a resource is visible/mutable only to its
// rider/sender, its assigned driver, or an admin. Returns the caller's
// driver profile (or null) for convenience.
function driverProfileOf(user) { return isAdminUser(user) ? null : getDriverProfileByUser(user.id); }
function isAdmin(user) { return isAdminUser(user); }
function canAccessRide(user, ride, opts) {
  if (isAdmin(user)) return driverProfileOf(user);
  if (ride.rider_id === user.id) return driverProfileOf(user);
  const prof = driverProfileOf(user);
  if (prof && ride.driver_id === prof.id) return prof;
  // Read-only: a driver with a pending counter-offer may see the ride and its offers, but is not its driver
  // (cannot cancel or act on it) until the rider accepts.
  if (opts && opts.offerer && prof && db.prepare("SELECT 1 FROM ride_offers WHERE ride_id = ? AND driver_id = ? AND status = 'pending'").get(ride.id, prof.id)) return prof;
  throw forbidden('Not your ride');
}
function canAccessParcel(user, parcel) {
  if (isAdmin(user)) return driverProfileOf(user);
  if (parcel.sender_id === user.id) return driverProfileOf(user);
  const prof = driverProfileOf(user);
  if (prof && parcel.driver_id === prof.id) return prof;
  throw forbidden('Not your parcel');
}
function canAccessGoods(user, goods) {
  if (isAdmin(user)) return driverProfileOf(user);
  if (goods.sender_id === user.id) return driverProfileOf(user);
  const prof = driverProfileOf(user);
  if (prof && goods.driver_id === prof.id) return prof;
  throw forbidden('Not your delivery');
}
function canAccessTrip(user, trip) {
  if (isAdmin(user)) return driverProfileOf(user);
  if (trip.rider_id === user.id) return driverProfileOf(user);
  const prof = driverProfileOf(user);
  if (prof && trip.driver_id === prof.id) return prof;
  throw forbidden('Not your trip');
}
function driverUserIdOfRide(ride) {
  if (!ride || !ride.driver_id) return null;
  const p = getDriverProfile(ride.driver_id);
  return p ? p.user_id : null;
}
function driverUserIdOfParcel(parcel) {
  if (!parcel || !parcel.driver_id) return null;
  const p = getDriverProfile(parcel.driver_id);
  return p ? p.user_id : null;
}
function driverUserIdOfGoods(goods) {
  if (!goods || !goods.driver_id) return null;
  const p = getDriverProfile(goods.driver_id);
  return p ? p.user_id : null;
}
function canAccessPayment(user, payment) {
  if (isAdmin(user)) return;
  if (payment.payer_id === user.id) return;
  let driverUserId = null;
  if (payment.reference_type === 'ride') driverUserId = driverUserIdOfRide(db.prepare('SELECT driver_id FROM rides WHERE id = ?').get(payment.reference_id));
  else if (payment.reference_type === 'parcel') driverUserId = driverUserIdOfParcel(db.prepare('SELECT driver_id FROM parcels WHERE id = ?').get(payment.reference_id));
  else if (payment.reference_type === 'goods_delivery') driverUserId = driverUserIdOfGoods(db.prepare('SELECT driver_id FROM goods_deliveries WHERE id = ?').get(payment.reference_id));
  if (driverUserId && driverUserId === user.id) return;
  throw forbidden('Not your payment');
}
// B9/B11: a driver may only take work when approved AND online, and (when a
// vehicle type is required) their active vehicle matches it.
// Weekly commission enforcement (2026-12-02): rolls finished weeks into settlements
// (throttled) and refuses driver work while an overdue balance exists.
let lastSettlementRoll = 0;
function maybeRollSettlements(force) {
  const now = Date.now();
  if (!force && now - lastSettlementRoll < 30000) return;
  lastSettlementRoll = now;
  try { commissionEngine.rollSettlements(db); } catch (e) { console.error('[commission] settlement roll failed: ' + e.message); }
}
// LEGACY weekly-settlement block. Since the wallet V3 (2026-12-15) it applies to NO ride path any more (see assertDriverFunded); it only still guards the
// switched-off parcel / goods / food code paths. Old settlements and accruals stay in the database untouched.
function assertNotCommissionBlocked(profile) {
  maybeRollSettlements();
  const b = commissionEngine.blockState(db, profile.id);
  if (b.blocked) {
    throw new ApiError(403, 'COMMISSION_OVERDUE',
      'Weekly commission is overdue (' + b.overdue_dzd + ' DZD). Settle it to receive requests again.',
      { overdue_dzd: b.overdue_dzd, oldest_due_date: b.oldest_due_date });
  }
}
// Wallet V3: a driver whose prepaid balance is below the flat commission cannot go online or take ride work. Computed on every call, never a stored
// flag. SAME error code and shape the apps already handle for the weekly block (403 COMMISSION_OVERDUE, details.overdue_dzd / oldest_due_date, both
// neutral here); details.reason = 'wallet_low' tells the new wallet-aware client why. { bind: true } = accepting / confirming a ride (reserves the fee of
// rides the driver is already carrying). The flat amount itself is never in the response.
function walletBlockedError(b) {
  return new ApiError(403, 'COMMISSION_OVERDUE', 'Your balance is too low to receive requests. Top up your wallet to go online again.',
    { reason: 'wallet_low', overdue_dzd: 0, oldest_due_date: null, balance_dzd: wallet.fromCents(b.balance_cents), rides_left: Math.max(0, Math.floor(b.balance_cents / b.flat_cents)) });
}
function assertDriverFunded(profile, opts) {
  const b = wallet.blockState(db, profile.id, opts);
  if (b.blocked) throw walletBlockedError(b);
}
function driverWalletBlocked(profile) { return wallet.blockState(db, profile.id).blocked; }
// A driver whose balance can no longer cover a ride stops receiving requests: taken offline (the BLOCK itself stays computed on read, this only clears is_online).
function forceOfflineIfWalletBlocked(profileId) {
  if (wallet.blockState(db, profileId).blocked) db.prepare('UPDATE driver_profiles SET is_online = 0, updated_at = ? WHERE id = ? AND is_online = 1').run(nowIso(), profileId);
}
// Women-driver option: a request flagged prefer_female_driver is for APPROVED drivers whose gender is female AND was verified by staff
// (driver_profiles.gender_verified, set after document review) — a self-declaration alone never unlocks it.
function isWomenDriver(profile) {
  if (!profile || profile.approval_status !== 'approved' || !profile.gender_verified) return false;
  const u = getUser(profile.user_id);
  return !!(u && u.gender === 'female');
}
function assertWomenEligible(profile, row, status) {
  if (row && row.prefer_female_driver && !isWomenDriver(profile))
    throw new ApiError(status || 403, 'WOMEN_ONLY_REQUEST', 'This request is reserved for verified women drivers');
}
// Tester accounts and real accounts never meet: a tester driver cannot take a real customer's request and vice versa.
function assertSameRealm(profile, row) {
  const owner = row && (row.rider_id || row.sender_id || row.user_id);
  if (!owner) return;
  const a = getUser(profile.user_id), b = getUser(owner);
  if (a && b && !!a.is_tester !== !!b.is_tester) throw new ApiError(409, 'TESTER_ISOLATION', 'Tester and real accounts cannot be matched');
}
function requireApprovedOnlineDriver(profile, vehicleType, row, opts) {
  if (profile.approval_status !== 'approved') throw forbidden('Driver is not approved (status: ' + profile.approval_status + ')');
  assertWomenEligible(profile, row);
  assertSameRealm(profile, row);
  if (opts && opts.ride) assertDriverFunded(profile, opts); else assertNotCommissionBlocked(profile);
  if (!profile.is_online) throw conflict('Driver must be online to accept work');
  if (vehicleType) {
    const v = vehicleOut(profile.id);
    if (!v) throw conflict('Driver has no active vehicle');
    if (v.type !== vehicleType) throw conflict('Driver vehicle type (' + v.type + ') does not match the requested ' + vehicleType);
  }
  return profile;
}
// Rides only (Phase 9, 2026-12-01): a Courier delivers parcels/food — they
// never take passenger rides. Food/parcel accept paths use
// requireApprovedOnlineDriver directly, so couriers keep working there.
function requireRideDriver(profile, vehicleType, row, opts) {
  const u = getUser(profile.user_id);
  // One app, two sides of the same account: a driver may also ride as a passenger, but never serve their own request.
  if (row && row.rider_id && row.rider_id === profile.user_id) throw forbidden('You cannot accept your own ride');
  if (u && u.role === 'courier') throw forbidden('Couriers deliver orders and parcels — they cannot accept passenger rides');
  return requireApprovedOnlineDriver(profile, vehicleType, row, { ...(opts || {}), ride: true });
}

// Core dispatcher used by HTTP and by POST /sync/queue replay.
// Async (Phase 7): fare handlers and document uploads await provider calls.
async function dispatch(method, pathname, body, ctx) {
  const found = matchRoute(method, pathname);
  if (!found) throw notFound('Route ' + method + ' ' + pathname);
  const { route: r, params } = found;
  let user = null;
  if (r.auth === 'required') user = requireAuth(ctx);
  else if (r.auth === 'admin') user = requireAdminUser(ctx);
  else if (r.auth === 'super_admin') user = requireSuperAdmin(ctx);
  else if (typeof r.auth === 'string' && r.auth.startsWith('perm:')) user = requirePermission(ctx, r.auth.slice(5));
  else if (r.auth === 'optional') {
    try { user = requireAuth(ctx); } catch (_) { user = null; }
  }
  const fullCtx = { ...ctx, params, user, body: body || {} };
  let idem = null;
  if (r.idem && user) {
    const key = ctx.req.headers['idempotency-key'];
    idem = idempotencyCheck(user, method, pathname, body, key);
    if (idem && idem.existing) {
      const stored = JSON.parse(idem.existing.response_body);
      // Phase 7 (storage): only the storage key is stored in the
      // idempotency record for document uploads — re-issue a FRESH
      // presigned download URL at replay time (the stored one expires).
      if (stored && typeof stored.storage_key === 'string' && stored.storage_key.startsWith('documents/') && storageClient) {
        try { stored.download_url = storageClient.presignedGetUrl(stored.storage_key, 900); stored.download_expires_in = 900; } catch (_) { /* keep the stored URL */ }
      }
      return { status: idem.existing.response_status, body: stored, replayed: true, resourceId: idem.existing.resource_id };
    }
  }
  const result = await r.handler(fullCtx);
  if (idem && user) {
    const key = ctx.req.headers['idempotency-key'];
    idempotencyStore(user, method, pathname, body, key, idem.hash, result.status, result.body, result.resourceId || null);
  }
  return result;
}

// --------------------------------------------------------------------- Auth
route('POST', '/auth/phone/send-otp', 'none', async (ctx) => {
  const { phone, purpose } = ctx.body;
  if (!purpose || !['login', 'register', 'reset'].includes(purpose)) throw badRequest('purpose must be login, register or reset');
  // Phase 4 — suspended/banned/deleted accounts never receive an OTP.
  // (A deleted account's phone is anonymised to 'deleted:<id>', so it is
  // not found here and the phone is free to re-register.)
  if (isPhone(phone)) {
    const existing = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
    if (existing) throwIfAccountBlocked(existing);
  }
  return { status: 200, body: await sendOtpCode(phone, purpose, clientIp(ctx.req)) };
});
route('POST', '/auth/phone/verify-otp', 'none', async (ctx) => {
  const { phone, otp, role, full_name, language, purpose } = ctx.body;
  if (!isPhone(phone)) throw badRequest('phone must match +213XXXXXXXXX', { field: 'phone' });
  if (!/^\d{4}$/.test(String(otp || ''))) throw badRequest('otp must be 4 digits', { field: 'otp' });
  if (purpose !== undefined && !['login', 'register', 'reset'].includes(purpose)) throw badRequest('purpose must be login, register or reset');
  otpVerifyLimits(phone, clientIp(ctx.req)); // tester phones too: a fixed code must not be brute-forceable
  // When the client states the purpose, the code must match it.
  const check = await verifyOtpCode(phone, otp, purpose || undefined);
  if (!check.ok) {
    if (check.expired) throw new ApiError(410, 'OTP_EXPIRED', 'OTP expired');
    throw unauthorized('Invalid OTP');
  }
  let user = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  if (!user) {
    const id = uuid(), t = nowIso();
    const r = role && ['rider', 'driver'].includes(role) ? role : 'rider';
    // Phase 4 — free-text caps on auto-created accounts.
    if (full_name !== undefined) {
      checkTextLen(String(full_name), 100, 'full_name');
      if (String(full_name).trim().length < 2) throw badRequest('full_name must be at least 2 characters', { field: 'full_name' });
    }
    db.prepare('INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(id, phone, (full_name || 'BUBU User').trim(), r, 'active', language || 'ar', t, t);
    user = getUser(id);
  }
  // Phase 4 — a suspended/banned/deleted account never gets tokens, even
  // with a correct OTP (the OTP is verified first so a wrong code still
  // returns 401 and does not leak the account's status).
  throwIfAccountBlocked(user);
  return { status: 200, body: issueTokens(user) };
});
route('POST', '/auth/register', 'none', (ctx) => {
  const { phone, full_name, role, language, email } = ctx.body;
  if (!isPhone(phone)) throw badRequest('phone must match +213XXXXXXXXX', { field: 'phone' });
  if (!full_name || String(full_name).trim().length < 2) throw badRequest('full_name is required', { field: 'full_name' });
  checkTextLen(String(full_name), 100, 'full_name');
  if (!role || !['rider', 'driver'].includes(role)) throw badRequest('role must be rider or driver', { field: 'role' });
  if (language !== undefined && !['ar', 'fr', 'en'].includes(language)) throw badRequest('language must be ar, fr or en', { field: 'language' });
  // Email is optional and stored only (no verification flow). Empty = null.
  let emailNorm = null;
  if (email !== undefined && email !== null && String(email).trim() !== '') {
    emailNorm = String(email).trim();
    if (emailNorm.length > 100) throw badRequest('email must be at most 100 characters', { field: 'email' });
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(emailNorm)) throw badRequest('email must be a valid email address', { field: 'email' });
  }
  // Fix round (2026-12-01) — register 409 bug: the documented signup flow
  // is send-otp (purpose=register) -> verify-otp -> register, but verify-otp
  // auto-creates the account (placeholder name 'BUBU User') the first time
  // it sees a phone, so by the time register ran the phone ALWAYS existed
  // and the old conflict-first check 409'd every legitimate signup. The
  // register-purpose OTP is therefore checked FIRST: a verified code is the
  // proof this call is completing a signup, not taking over an account.
  if (!requireVerifiedOtp(phone, 10, 'register')) throw badRequest('Phone must be OTP-verified for registration first (POST /auth/phone/send-otp with purpose=register, then verify-otp)');
  const existing = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  if (existing) {
    // A blocked account never gets tokens via register either (same guard
    // as send-otp / verify-otp / login).
    throwIfAccountBlocked(existing);
    // SEMANTICS (2026-12-01): register only COMPLETES a placeholder
    // account created by verify-otp (full_name still 'BUBU User') — it
    // fills in the real profile and returns 200 with tokens. A genuinely
    // completed account (a real full_name) still gets 409, even with a
    // fresh register OTP: re-registering must never silently overwrite a
    // real profile or flip its role. An existing user signs in instead
    // (POST /auth/login, or verify-otp with purpose=login).
    if (existing.full_name !== 'BUBU User') throw conflict('An account already exists for this phone');
    const t = nowIso();
    db.prepare('UPDATE users SET full_name = ?, role = ?, email = ?, language = ?, updated_at = ? WHERE id = ?')
      .run(String(full_name).trim(), role, emailNorm, language || existing.language || 'ar', t, existing.id);
    return { status: 200, body: issueTokens(getUser(existing.id)), resourceId: existing.id };
  }
  const id = uuid(), t = nowIso();
  db.prepare('INSERT INTO users (id, phone, email, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
    .run(id, phone, emailNorm, String(full_name).trim(), role, 'active', language || 'ar', t, t);
  return { status: 201, body: issueTokens(getUser(id)), resourceId: id };
});
route('POST', '/auth/login', 'none', async (ctx) => {
  const { phone, otp } = ctx.body;
  if (!isPhone(phone)) throw badRequest('phone must match +213XXXXXXXXX', { field: 'phone' });
  const user = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  otpVerifyLimits(phone, clientIp(ctx.req)); // tester phones too: a fixed code must not be brute-forceable
  const check = await verifyOtpCode(phone, otp, 'login');
  if (!check.ok) {
    if (check.expired) throw new ApiError(410, 'OTP_EXPIRED', 'OTP expired');
    throw unauthorized('Invalid OTP');
  }
  // Phase 4 — suspended/banned/deleted accounts never get tokens (see
  // verify-otp: the OTP is verified first so a wrong code still returns
  // 401 and does not leak the account's status).
  if (!user) throw unauthorized('Invalid OTP'); // same answer as a wrong code: login must not reveal which phones have accounts
  throwIfAccountBlocked(user);
  return { status: 200, body: issueTokens(user) };
});
route('POST', '/auth/refresh', 'none', (ctx) => {
  const { refresh_token } = ctx.body;
  if (!refresh_token) throw badRequest('refresh_token is required');
  const row = db.prepare('SELECT * FROM refresh_tokens WHERE token_hash = ? AND revoked_at IS NULL AND expires_at > ?')
    .get(sha256(refresh_token), nowIso());
  if (!row) throw unauthorized('Invalid or expired refresh token');
  const user = getUser(row.user_id);
  if (!user || user.deleted_at || user.status !== 'active' || (user.is_tester && !tester.TESTER_MODE)) throw unauthorized('Invalid or expired refresh token');
  // B10: revoke the old refresh token and issue the new pair atomically.
  return withTransaction(db, () => {
    revokeRefreshTokens(user.id, row.token_hash);
    return { status: 200, body: issueTokens(user) };
  });
});
route('POST', '/auth/logout', 'required', (ctx) => {
  // Phase 8 (P6): logout now actually invalidates the session. Before this
  // fix it only revoked a refresh token when the client sent one in the
  // body (or all_devices=true) — a plain logout, as iOS sent it, revoked
  // nothing and both tokens stayed valid. Now:
  //   - the current access token is denylisted by jti until its exp;
  //   - the refresh token paired with it (access token `rid` claim) is
  //     revoked even when the body carries no refresh_token (the body
  //     path is kept for older clients/tokens without `rid`);
  //   - all_devices=true revokes ALL refresh tokens AND bumps
  //     token_version, killing every access token on every device at once.
  const header = ctx.req.headers.authorization || '';
  const payload = decodeTokenPayload(header.startsWith('Bearer ') ? header.slice(7) : null);
  if (ctx.body.all_devices) {
    revokeRefreshTokens(ctx.user.id);
    bumpTokenVersion(ctx.user.id);
  } else {
    if (payload && payload.rid) revokeRefreshTokenById(ctx.user.id, payload.rid);
    else if (ctx.body.refresh_token) revokeRefreshTokens(ctx.user.id, sha256(ctx.body.refresh_token));
    if (payload) revokeAccessToken(payload.jti, ctx.user.id, payload.exp);
  }
  return { status: 204, body: null };
});
route('DELETE', '/auth/account', 'required', async (ctx) => {
  if (!ctx.body.otp) throw badRequest('otp is required to confirm account deletion', { field: 'otp' });
  return { status: 200, body: await deleteAccountCore(ctx.user, ctx.body.otp) };
});

// -------------------------------------------------------------------- Users
// ---- gender (self-declared, optional, sensitive). Never serialised for anyone but the owner and staff.
const GENDERS = ['female', 'male', 'unspecified'];
function assertGenderValue(g) { if (g !== null && !GENDERS.includes(g)) throw badRequest('gender must be female, male, unspecified or null', { field: 'gender' }); }
// Changing gender (by the user or the driver app) drops any staff verification: women-driver eligibility must be re-verified from documents.
function applyGender(user, gender, via) {
  const before = getUser(user.id).gender || null;
  const next = gender === null ? null : gender;
  if (before === next) return;
  db.prepare('UPDATE users SET gender = ?, updated_at = ? WHERE id = ?').run(next, nowIso(), user.id);
  db.prepare('UPDATE driver_profiles SET gender_verified = 0, gender_verified_by = NULL, gender_verified_at = NULL, updated_at = ? WHERE user_id = ?').run(nowIso(), user.id);
  audit(user.id, user.role, 'gender_changed', 'user', user.id, { from: before, to: next, via, verification_reset: true });
}
route('GET', '/users/me', 'required', (ctx) => ({ status: 200, body: userSelfOut(ctx.user) }));
route('PATCH', '/users/me', 'required', (ctx) => {
  const b = ctx.body;
  // Validate ALL fields first — nothing is mutated when any field is invalid.
  if (b.full_name !== undefined && (typeof b.full_name !== 'string' || b.full_name.trim().length < 2)) throw badRequest('full_name must be at least 2 characters', { field: 'full_name' });
  checkTextLen(b.full_name, 100, 'full_name');
  if (b.language !== undefined && !['ar', 'fr', 'en'].includes(b.language)) throw badRequest('language must be ar, fr or en', { field: 'language' });
  if (b.avatar_url !== undefined && b.avatar_url !== null && (typeof b.avatar_url !== 'string' || !/^https?:\/\//.test(b.avatar_url))) throw badRequest('avatar_url must be an http(s) URL or null', { field: 'avatar_url' });
  if (b.notifications_enabled !== undefined && typeof b.notifications_enabled !== 'boolean') throw badRequest('notifications_enabled must be a boolean', { field: 'notifications_enabled' });
  if (b.mesh_relay_enabled !== undefined && typeof b.mesh_relay_enabled !== 'boolean') throw badRequest('mesh_relay_enabled must be a boolean', { field: 'mesh_relay_enabled' });
  if (b.gender !== undefined) assertGenderValue(b.gender);
  const sets = [], vals = [];
  for (const f of ['full_name', 'language', 'avatar_url']) if (b[f] !== undefined) { sets.push(f + ' = ?'); vals.push(f === 'full_name' ? String(b[f]).trim() : b[f]); }
  if (b.notifications_enabled !== undefined) { sets.push('notifications_enabled = ?'); vals.push(b.notifications_enabled ? 1 : 0); }
  if (b.mesh_relay_enabled !== undefined) { sets.push('mesh_relay_enabled = ?'); vals.push(b.mesh_relay_enabled ? 1 : 0); }
  if (sets.length) {
    sets.push('updated_at = ?'); vals.push(nowIso());
    db.prepare('UPDATE users SET ' + sets.join(', ') + ' WHERE id = ?').run(...vals, ctx.user.id);
  }
  if (b.gender !== undefined) applyGender(ctx.user, b.gender, 'user');
  return { status: 200, body: userSelfOut(getUser(ctx.user.id)) };
});
route('DELETE', '/users/me', 'required', async (ctx) => {
  if (!ctx.body.otp) throw badRequest('otp is required to confirm account deletion', { field: 'otp' });
  return { status: 200, body: await deleteAccountCore(ctx.user, ctx.body.otp) };
});
route('GET', '/users/me/addresses', 'required', (ctx) => {
  const rows = db.prepare('SELECT * FROM addresses WHERE user_id = ? ORDER BY created_at DESC').all(ctx.user.id);
  return { status: 200, body: { data: rows.map((a) => ({ id: a.id, user_id: a.user_id, label: a.label, name: a.name || null, address_text: a.address_text, latitude: a.latitude, longitude: a.longitude, created_at: a.created_at })) } };
});
function createAddressCore(user, b) {
  if (!b.label || !['home', 'work', 'other'].includes(b.label)) throw badRequest('label must be home, work or other');
  if (!b.address_text) throw badRequest('address_text is required');
  checkTextLen(b.name, 100, 'name');
  checkTextLen(b.address_text, 500, 'address_text');
  const count = db.prepare('SELECT COUNT(*) AS c FROM addresses WHERE user_id = ?').get(user.id).c;
  if (count >= 20) throw conflict('Maximum 20 saved addresses');
  const id = uuid(), t = nowIso();
  db.prepare('INSERT INTO addresses (id, user_id, label, name, address_text, latitude, longitude, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
    .run(id, user.id, b.label, b.name || null, b.address_text, b.latitude ?? null, b.longitude ?? null, t, t);
  const a = db.prepare('SELECT * FROM addresses WHERE id = ?').get(id);
  return { id: a.id, user_id: a.user_id, label: a.label, name: a.name || null, address_text: a.address_text, latitude: a.latitude, longitude: a.longitude, created_at: a.created_at };
}
route('POST', '/users/me/addresses', 'required', (ctx) => {
  const out = createAddressCore(ctx.user, ctx.body);
  return { status: 201, body: out, resourceId: out.id };
}, { idem: true });
route('PATCH', '/users/me/addresses/:addressId', 'required', (ctx) => {
  const a = db.prepare('SELECT * FROM addresses WHERE id = ? AND user_id = ?').get(ctx.params.addressId, ctx.user.id);
  if (!a) throw notFound('Address');
  const b = ctx.body, sets = [], vals = [];
  for (const f of ['name', 'address_text', 'latitude', 'longitude']) if (b[f] !== undefined) { sets.push(f + ' = ?'); vals.push(b[f]); }
  if (sets.length) { sets.push('updated_at = ?'); vals.push(nowIso()); db.prepare('UPDATE addresses SET ' + sets.join(', ') + ' WHERE id = ?').run(...vals, a.id); }
  const row = db.prepare('SELECT * FROM addresses WHERE id = ?').get(a.id);
  return { status: 200, body: { id: row.id, user_id: row.user_id, label: row.label, name: row.name || null, address_text: row.address_text, latitude: row.latitude, longitude: row.longitude, created_at: row.created_at } };
});
route('DELETE', '/users/me/addresses/:addressId', 'required', (ctx) => {
  const a = db.prepare('SELECT * FROM addresses WHERE id = ? AND user_id = ?').get(ctx.params.addressId, ctx.user.id);
  if (!a) throw notFound('Address');
  db.prepare('DELETE FROM addresses WHERE id = ?').run(a.id);
  return { status: 204, body: null };
});

// ------------------------------------------------------- Rides + negotiation
route('POST', '/rides/estimate', 'required', async (ctx) => {
  const { pickup, dropoff, vehicle_type } = ctx.body;
  if (vehicle_type !== undefined && !['car', 'motorcycle'].includes(vehicle_type)) throw badRequest('vehicle_type must be car or motorcycle', { field: 'vehicle_type' });
  const p = placeIn(pickup), d = placeIn(dropoff);
  if (!p.address_text || !d.address_text) throw badRequest('pickup and dropoff with address_text are required');
  // Coordinates are required for a real distance. Without them the distance
  // is explicitly unknown instead of a silent invented 5.2 km.
  // Phase 7: distance comes from the maps provider interface via the async
  // fare path (live Google/Mapbox routing when configured, haversine
  // fallback — never throws, never blocks the estimate).
  const routed = (p.latitude != null && p.longitude != null && d.latitude != null && d.longitude != null)
    ? await maps.routeDistanceForFare(p, d) : { distance_km: null, duration_minutes: null };
  const distanceKm = routed.distance_km;
  const durationMinutes = routed.duration_minutes;
  const types = vehicle_type ? [vehicle_type] : ['car', 'motorcycle'];
  const w = pickupWilaya(p, ctx.body);
  const pw = getConfig(w).pricing_wilaya || null;
  const estimates = types.map((vt) => ({
    vehicle_type: vt, fare_min_dzd: distanceKm == null ? estimateFare(vt, 0, w) : Math.max(100, estimateFare(vt, distanceKm, w) - 50),
    fare_max_dzd: distanceKm == null ? estimateFare(vt, 0, w) : estimateFare(vt, distanceKm, w) + 50,
    fare_dzd: distanceKm == null ? estimateFare(vt, 0, w) : estimateFare(vt, distanceKm, w),
    eta_minutes: vt === 'car' ? 4 : 3, distance_km: distanceKm, distance_unknown: distanceKm == null,
    duration_minutes: durationMinutes, currency: 'DZD', pricing_wilaya: pw,
  }));
  return { status: 200, body: { estimates } };
});
// Women-driver option: only a passenger whose own profile gender is 'female' may set prefer_female_driver (403 otherwise).
function readFemalePreference(user, b) {
  if (b.prefer_female_driver === undefined || b.prefer_female_driver === null) return 0;
  if (typeof b.prefer_female_driver !== 'boolean') throw badRequest('prefer_female_driver must be a boolean', { field: 'prefer_female_driver' });
  if (!b.prefer_female_driver) return 0;
  if (getUser(user.id).gender !== 'female') throw new ApiError(403, 'WOMEN_DRIVER_NOT_ALLOWED', 'The women-driver option requires gender "female" in your profile');
  return 1;
}
// Offline queues: a client-generated client_event_id makes creation replay-safe (the same event never creates a second request).
function readClientEventId(b) {
  if (b.client_event_id === undefined || b.client_event_id === null) return null;
  if (typeof b.client_event_id !== 'string' || !/^[A-Za-z0-9_.:-]{8,64}$/.test(b.client_event_id)) throw badRequest('client_event_id must be 8-64 chars [A-Za-z0-9_.:-]', { field: 'client_event_id' });
  return b.client_event_id;
}
function findByClientEvent(table, ownerCol, userId, ceid) {
  return ceid ? db.prepare('SELECT * FROM ' + table + ' WHERE ' + ownerCol + ' = ? AND client_event_id = ?').get(userId, ceid) : null;
}
async function createRideCore(user, b, opts) {
  const preferFemale = readFemalePreference(user, b);
  const ceid = readClientEventId(b);
  const p = placeIn(b.pickup), d = placeIn(b.dropoff);
  if (!p.address_text || !d.address_text) throw badRequest('pickup and dropoff with address_text are required');
  checkTextLen(p.address_text, 500, 'pickup.address_text');
  checkTextLen(d.address_text, 500, 'dropoff.address_text');
  if (!b.vehicle_type || !['car', 'motorcycle'].includes(b.vehicle_type)) throw badRequest('vehicle_type must be car or motorcycle');
  if (!b.payment_method || !['cash', 'digital'].includes(b.payment_method)) throw badRequest('payment_method must be cash or digital');
  // Phase 7: distance/ETA from the maps provider interface via the async
  // fare path (live routing when configured; without coordinates the 5.2 km
  // default from V1 is kept).
  const routed = await maps.routeDistanceForFare(p, d);
  const distanceKm = round2(routed.distance_km ?? 5.2);
  const durationMinutes = routed.duration_minutes ?? Math.max(5, Math.round(distanceKm / 22 * 60));
  // Phase 4 — client fares are bounded against the server estimate (see
  // assertFareInRange). `fare_dzd` in the body is ignored: the fare is
  // always the validated proposed fare or the server estimate.
  const w = pickupWilaya(p, b);
  const proposed = b.proposed_fare != null ? assertFareInRange(b.proposed_fare, estimateFare(b.vehicle_type, distanceKm, w), 'proposed_fare') : null;
  const fare = proposed != null ? proposed : estimateFare(b.vehicle_type, distanceKm, w);
  const dup = findByClientEvent('rides', 'rider_id', user.id, ceid);
  if (dup) return { ride: dup, replayed: true };
  const id = uuid(), t = nowIso();
  const status = proposed != null ? 'offered' : 'searching';
  // Driver-request expiry: a ride request expires 120 s after creation
  // (drivers see expires_at in GET /drivers/requests).
  const expiresAt = new Date(Date.now() + 120 * 1000).toISOString();
  // B10: ride row + initial offer row commit together.
  withTransaction(db, () => {
    db.prepare(`INSERT INTO rides (id, rider_id, pickup_text, pickup_lat, pickup_lng, dropoff_text, dropoff_lat, dropoff_lng,
      vehicle_type, status, fare_dzd, proposed_fare, distance_km, duration_minutes, eta_minutes, payment_method, scheduled_for, sync_state, expires_at, created_at, updated_at, pickup_wilaya, prefer_female_driver, client_event_id)
      VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(
      id, user.id, p.address_text, p.latitude, p.longitude, d.address_text, d.latitude, d.longitude,
      b.vehicle_type, status, fare, proposed, distanceKm, durationMinutes, 4, b.payment_method,
      b.scheduled_for || null, (opts && opts.syncState) || 'confirmed_online', expiresAt, t, t, w ? normWilaya(w) : null, preferFemale, ceid);
    if (proposed != null) {
      db.prepare('INSERT INTO ride_offers (id, ride_id, offered_by_user_id, driver_id, kind, fare_dzd, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
        .run(uuid(), id, user.id, null, 'offer', fare, 'pending', t, t);
    }
  });
  return { ride: db.prepare('SELECT * FROM rides WHERE id = ?').get(id) };
}
route('POST', '/rides', 'required', async (ctx) => {
  const { ride, replayed } = await createRideCore(ctx.user, ctx.body);
  return { status: replayed ? 200 : 201, body: rideOut(ride), resourceId: ride.id };
}, { idem: true });
route('GET', '/rides', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = ['rider_id = ?']; const vals = [ctx.user.id];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  const total = db.prepare('SELECT COUNT(*) AS c FROM rides WHERE ' + where.join(' AND ')).get(...vals).c;
  const rows = db.prepare('SELECT * FROM rides WHERE ' + where.join(' AND ') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(rideOut), total, p) };
});
route('GET', '/rides/:rideId', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.rideId);
  if (!r) throw notFound('Ride');
  canAccessRide(ctx.user, r, { offerer: true });
  return { status: 200, body: rideOut(r) };
});
const CANCEL_REASONS = ['changed_plans', 'driver_too_far', 'wrong_pickup', 'other'];
route('POST', '/rides/:rideId/cancel', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.rideId);
  if (!r) throw notFound('Ride');
  // B4: only the rider, the assigned driver, or an admin may cancel a ride.
  canAccessRide(ctx.user, r);
  if (['completed', 'cancelled'].includes(r.status)) throw conflict('Ride is already ' + r.status);
  const reason = ctx.body.reason || 'other';
  if (!CANCEL_REASONS.includes(reason)) throw badRequest('reason must be one of ' + CANCEL_REASONS.join(', '), { field: 'reason' });
  db.prepare("UPDATE rides SET status = 'cancelled', cancel_reason = ?, cancel_note = ?, updated_at = ? WHERE id = ?")
    .run(reason, ctx.body.note || null, nowIso(), r.id);
  closeOffersForRide(r.id, 'closed_ride_cancelled');
  const trip = db.prepare('SELECT * FROM trips WHERE ride_id = ?').get(r.id);
  if (trip && trip.status !== 'completed') {
    db.prepare("UPDATE trips SET status = 'cancelled', updated_at = ? WHERE id = ?").run(nowIso(), trip.id);
  }
  return { status: 200, body: rideOut(db.prepare('SELECT * FROM rides WHERE id = ?').get(r.id)) };
}, { idem: true });
function offerOut(o) {
  return { id: o.id, ride_id: o.ride_id, offered_by_user_id: o.offered_by_user_id, driver_id: o.driver_id || null,
    kind: o.kind, fare_dzd: o.fare_dzd, counter_fare: o.kind === 'counter_offer' ? o.fare_dzd : null,
    proposed_fare: o.kind === 'offer' ? o.fare_dzd : null, status: o.status, created_at: o.created_at, updated_at: o.updated_at };
}
route('POST', '/rides/:rideId/offer', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.rideId);
  if (!r) throw notFound('Ride');
  if (r.rider_id !== ctx.user.id) throw forbidden('Only the ride owner can propose a price');
  if (!['searching', 'offered', 'counter_offered'].includes(r.status)) throw conflict('Ride is no longer negotiating (status: ' + r.status + ')');
  // Phase 4 — re-offers are bounded like the initial proposal.
  const fare = assertFareInRange(ctx.body.proposed_fare, estimateFare(r.vehicle_type, r.distance_km ?? 5.2, r.pickup_wilaya), 'proposed_fare');
  const id = uuid(), t = nowIso();
  db.prepare('INSERT INTO ride_offers (id, ride_id, offered_by_user_id, driver_id, kind, fare_dzd, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
    .run(id, r.id, ctx.user.id, null, 'offer', round2(fare), 'pending', t, t);
  db.prepare("UPDATE rides SET status = 'offered', proposed_fare = ?, fare_dzd = ?, updated_at = ? WHERE id = ?").run(round2(fare), round2(fare), t, r.id);
  return { status: 201, body: offerOut(db.prepare('SELECT * FROM ride_offers WHERE id = ?').get(id)), resourceId: id };
}, { idem: true });
route('POST', '/rides/:rideId/counter-offer', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.rideId);
  if (!r) throw notFound('Ride');
  if (!['searching', 'offered', 'counter_offered'].includes(r.status)) throw conflict('Ride is no longer negotiating (status: ' + r.status + ')');
  // B2: driver_id is NEVER trusted from the request body. It is derived only
  // from the caller's own driver profile; callers without one are rejected.
  const prof = getDriverProfileByUser(ctx.user.id);
  if (!prof) throw forbidden('Only an authenticated driver can counter-offer (no driver profile for this account)');
  const driverId = prof.id;
  const driver = getDriverProfile(driverId);
  if (r.rider_id === ctx.user.id) throw forbidden('You cannot make an offer on your own ride'); // one app, two sides: a driver may ride, never serve their own request
  if (driver.approval_status !== 'approved') throw forbidden('Driver is not approved');
  assertWomenEligible(driver, r);
  assertSameRealm(driver, r);
  assertDriverFunded(driver); // a wallet below the flat commission blocks new negotiations too (wallet V3; the weekly block no longer applies to rides)
  // Phase 4 — counter-offers are bounded like the initial proposal.
  const fare = assertFareInRange(ctx.body.counter_fare, estimateFare(r.vehicle_type, r.distance_km ?? 5.2, r.pickup_wilaya), 'counter_fare');
  const id = uuid(), t = nowIso();
  db.prepare('INSERT INTO ride_offers (id, ride_id, offered_by_user_id, driver_id, kind, fare_dzd, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
    .run(id, r.id, ctx.user.id, driverId, 'counter_offer', round2(fare), 'pending', t, t);
  // Security: never write driver_id here. A counter-offer must not claim the ride (it would hide it from every
  // other driver and grant cancel rights). driver_id is set only when the rider accepts the offer.
  db.prepare("UPDATE rides SET status = 'counter_offered', updated_at = ? WHERE id = ?").run(t, r.id);
  return { status: 201, body: offerOut(db.prepare('SELECT * FROM ride_offers WHERE id = ?').get(id)), resourceId: id };
}, { idem: true });
route('GET', '/rides/:rideId/offers', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.rideId);
  if (!r) throw notFound('Ride');
  canAccessRide(ctx.user, r, { offerer: true });
  const rows = db.prepare('SELECT * FROM ride_offers WHERE ride_id = ? ORDER BY created_at ASC').all(r.id);
  return { status: 200, body: { data: rows.map(offerOut) } };
});
route('POST', '/rides/:rideId/offers/:offerId/accept', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.rideId);
  if (!r) throw notFound('Ride');
  const o = db.prepare('SELECT * FROM ride_offers WHERE id = ? AND ride_id = ?').get(ctx.params.offerId, r.id);
  if (!o) throw notFound('Offer');
  if (r.rider_id !== ctx.user.id && !getDriverProfileByUser(ctx.user.id)) throw forbidden('Not allowed'); // authorise before revealing offer state (v3)
  if (o.status !== 'pending') throw conflict('Offer is already ' + o.status);
  if (o.kind === 'counter_offer' && r.rider_id !== ctx.user.id) throw forbidden('Only the rider can accept a driver counter-offer');
  // B11: accepting an offer creates the trip and requires a real, approved,
  // online driver. An admin has no driver profile and can never accept.
  let driverId = o.driver_id;
  let driverProfile = null;
  if (o.kind === 'offer') {
    driverProfile = getDriverProfileByUser(ctx.user.id);
    if (!driverProfile) throw forbidden('Only a driver can accept a passenger offer');
    driverId = driverProfile.id;
  } else {
    driverProfile = getDriverProfile(driverId);
    if (!driverProfile) throw conflict('Counter-offer has no driver');
  }
  requireRideDriver(driverProfile, r.vehicle_type, r, { bind: true }); // binding: the fee of rides already in progress is reserved (wallet V3)
  const t = nowIso();
  // B10/B11: atomic — conditional offer claim (loses a race safely), decline
  // the rest, update the ride, and create the trip in one transaction.
  const ride = withTransaction(db, () => {
    const claimed = db.prepare("UPDATE ride_offers SET status = 'accepted', updated_at = ? WHERE id = ? AND status = 'pending'").run(t, o.id);
    if (claimed.changes !== 1) throw conflict('Offer is already ' + o.status);
    db.prepare("UPDATE ride_offers SET status = 'declined', updated_at = ? WHERE ride_id = ? AND id != ? AND status = 'pending'").run(t, r.id, o.id);
    db.prepare("UPDATE rides SET status = 'accepted', fare_dzd = ?, driver_id = ?, updated_at = ? WHERE id = ?")
      .run(o.fare_dzd, driverId, t, r.id);
    const tripId = uuid();
    db.prepare('INSERT INTO trips (id, ride_id, rider_id, driver_id, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?)')
      .run(tripId, r.id, r.rider_id, driverId, 'matched', t, t);
    db.prepare('INSERT INTO trip_status_events (id, trip_id, from_status, to_status, actor, created_at) VALUES (?,?,?,?,?,?)')
      .run(uuid(), tripId, null, 'matched', 'driver', t);
    return db.prepare('SELECT * FROM rides WHERE id = ?').get(r.id);
  });
  closeOffersForRide(ride.id, 'closed_other_selected');
  notify(ride.rider_id, 'ride_matched', 'Offer accepted', 'Fare agreed at ' + o.fare_dzd + ' DA.', { ride_id: ride.id });
  return { status: 200, body: rideOut(ride) };
}, { idem: true });
route('POST', '/rides/:rideId/offers/:offerId/decline', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.rideId);
  if (!r) throw notFound('Ride');
  const o = db.prepare('SELECT * FROM ride_offers WHERE id = ? AND ride_id = ?').get(ctx.params.offerId, r.id);
  if (!o) throw notFound('Offer');
  if (o.status !== 'pending') throw conflict('Offer is already ' + o.status);
  // Security v3 (N3): ownership is enforced. The ride's rider (owner of the ride and of its passenger offers) or an admin may decline any
  // offer on it; a driver may decline ONLY the counter-offer he made himself — never a passenger offer and never another driver's counter.
  const prof = getDriverProfileByUser(ctx.user.id);
  const allowed = r.rider_id === ctx.user.id || isAdminUser(ctx.user) ||
    (prof && o.kind === 'counter_offer' && o.driver_id === prof.id);
  if (!allowed) throw forbidden('Not your offer to decline');
  db.prepare("UPDATE ride_offers SET status = 'declined', updated_at = ? WHERE id = ?").run(nowIso(), o.id);
  const remaining = db.prepare("SELECT COUNT(*) AS c FROM ride_offers WHERE ride_id = ? AND status = 'pending'").get(r.id).c;
  if (remaining === 0) db.prepare("UPDATE rides SET status = 'searching', updated_at = ? WHERE id = ?").run(nowIso(), r.id);
  return { status: 200, body: rideOut(db.prepare('SELECT * FROM rides WHERE id = ?').get(r.id)) };
});

// -------------------------------------------------------------------- Trips
route('GET', '/trips/active', 'required', (ctx) => {
  const prof = getDriverProfileByUser(ctx.user.id);
  let t = null;
  if (prof) t = db.prepare("SELECT * FROM trips WHERE driver_id = ? AND status NOT IN ('completed','cancelled') ORDER BY created_at DESC LIMIT 1").get(prof.id);
  if (!t) t = db.prepare("SELECT * FROM trips WHERE rider_id = ? AND status NOT IN ('completed','cancelled') ORDER BY created_at DESC LIMIT 1").get(ctx.user.id);
  return { status: 200, body: { trip: tripOut(t) } };
});
route('GET', '/trips/:tripId', 'required', (ctx) => {
  const t = db.prepare('SELECT * FROM trips WHERE id = ?').get(ctx.params.tripId);
  if (!t) throw notFound('Trip');
  canAccessTrip(ctx.user, t);
  return { status: 200, body: tripOut(t) };
});
// Trip and ride statuses are distinct rows: the trip moves through its own
// lifecycle and the ride mirrors the trip's progress (never the reverse).
// 'cancelled' is an explicit trip transition from any pre-completion state.
const TRIP_NEXT = { matched: ['driver_en_route', 'cancelled'], driver_en_route: ['arrived', 'cancelled'], arrived: ['in_progress', 'cancelled'], in_progress: ['completed'] };
route('POST', '/trips/:tripId/status', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const t = db.prepare('SELECT * FROM trips WHERE id = ?').get(ctx.params.tripId);
  if (!t) throw notFound('Trip');
  if (t.driver_id !== profile.id) throw forbidden('Only the assigned driver can update this trip');
  const next = ctx.body.status;
  if (!TRIP_NEXT[t.status] || !TRIP_NEXT[t.status].includes(next)) throw conflict('Illegal trip transition ' + t.status + ' -> ' + next);
  const now = nowIso();
  // B10: trip update + ride update + event + (on completion) payment row +
  // driver trip counter commit atomically.
  let walletCharge = null;
  withTransaction(db, () => {
    const sets = ['status = ?', 'updated_at = ?']; const vals = [next, now];
    if (next === 'in_progress') { sets.push('started_at = ?'); vals.push(now); }
    if (next === 'arrived') { sets.push('arrived_at = ?'); vals.push(now); }
    if (next === 'completed') { sets.push('completed_at = ?'); vals.push(now); sets.push('final_fare_dzd = ?'); vals.push(db.prepare('SELECT fare_dzd FROM rides WHERE id = ?').get(t.ride_id).fare_dzd); }
    if (ctx.body.latitude != null) { sets.push('driver_lat = ?'); vals.push(ctx.body.latitude); }
    if (ctx.body.longitude != null) { sets.push('driver_lng = ?'); vals.push(ctx.body.longitude); }
    db.prepare('UPDATE trips SET ' + sets.join(', ') + ' WHERE id = ?').run(...vals, t.id);
    db.prepare('UPDATE rides SET status = ?, updated_at = ? WHERE id = ?').run(next, now, t.ride_id);
    db.prepare('INSERT INTO trip_status_events (id, trip_id, from_status, to_status, actor, latitude, longitude, created_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(uuid(), t.id, t.status, next, 'driver', ctx.body.latitude ?? null, ctx.body.longitude ?? null, now);
    if (next === 'completed') {
      const ride = db.prepare('SELECT * FROM rides WHERE id = ?').get(t.ride_id);
      const existing = db.prepare('SELECT 1 FROM payments WHERE reference_type = ? AND reference_id = ?').get('ride', t.ride_id);
      if (!existing) {
        const pid = uuid();
        db.prepare('INSERT INTO payments (id, reference_type, reference_id, payer_id, amount_dzd, currency, method, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)')
          .run(pid, 'ride', t.ride_id, ride.rider_id, ride.fare_dzd, 'DZD', ride.payment_method, 'pending', now, now);
      }
      notify(ride.rider_id, 'trip_completed', 'Trip completed', 'Your ride is complete. Fare ' + ride.fare_dzd + ' DA.', { ride_id: t.ride_id });
      db.prepare('UPDATE driver_profiles SET total_trips = total_trips + 1 WHERE id = ?').run(profile.id);
      // Wallet V3: the FLAT commission is deducted from the prepaid balance in THIS transaction, once per ride id (UNIQUE ledger key). The old percentage
      // accrual (commission_accruals) is no longer written for rides; existing accruals / settlements stay untouched.
      walletCharge = wallet.chargeRide(db, { driverProfileId: profile.id, rideId: t.ride_id, at: now });
      if (walletCharge.charged) forceOfflineIfWalletBlocked(profile.id);
    }
    if (next === 'cancelled') {
      const ride = db.prepare('SELECT * FROM rides WHERE id = ?').get(t.ride_id);
      db.prepare("UPDATE rides SET cancel_reason = 'other', updated_at = ? WHERE id = ?").run(now, t.ride_id);
      notify(ride.rider_id, 'trip_cancelled', 'Trip cancelled', 'Your driver cancelled the trip.', { ride_id: t.ride_id });
    }
  });
  walletNotifyAfterRide(profile.id, t.ride_id, walletCharge); // after the commit: balance-running-low / empty push (never inside the money transaction)
  return { status: 200, body: tripOut(db.prepare('SELECT * FROM trips WHERE id = ?').get(t.id)) };
}, { idem: true });

// ------------------------------------------------------------------ Drivers
const REQUIRED_DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
route('POST', '/drivers/register', 'required', (ctx) => {
  if (getDriverProfileByUser(ctx.user.id)) throw conflict('Driver profile already exists');
  const v = ctx.body.vehicle || {};
  if (!v.type || !v.make || !v.model) throw badRequest('vehicle.type, make and model are required');
  // Phase 9: reject an invalid vehicle type with a 400 instead of letting
  // the DB CHECK constraint fail with a 500. Board: Car OR Moto.
  if (!['car', 'motorcycle'].includes(v.type)) throw badRequest('vehicle.type must be car or motorcycle', { field: 'vehicle.type' });
  // Phase 9: role choice from the board — Driver (Ride & Delivery) or
  // Courier (Deliver Packages). Defaults to driver; a courier account can
  // never accept passenger rides (requireRideDriver + queue filter).
  const requestedRole = ctx.body.role === undefined ? 'driver' : ctx.body.role;
  if (!['driver', 'courier'].includes(requestedRole)) throw badRequest('role must be driver or courier', { field: 'role' });
  checkTextLen(ctx.body.city, 100, 'city');
  checkTextLen(ctx.body.wilaya, 100, 'wilaya');
  if (ctx.user.role === 'rider') db.prepare('UPDATE users SET role = ? WHERE id = ?').run(requestedRole, ctx.user.id);
  const id = uuid(), t = nowIso();
  withTransaction(db, () => {
    db.prepare('INSERT INTO driver_profiles (id, user_id, approval_status, city, wilaya, created_at, updated_at) VALUES (?,?,?,?,?,?,?)')
      .run(id, ctx.user.id, 'pending_documents', ctx.body.city || null, ctx.body.wilaya || null, t, t);
    db.prepare('INSERT INTO vehicles (id, driver_id, type, make, model, year, color, plate_number, is_active, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)')
      .run(uuid(), id, v.type, v.make, v.model, v.year || null, v.color || null, v.plate_number || '', 1, t, t);
  });
  audit(ctx.user.id, 'driver', 'driver_registered', 'driver_profile', id, {});
  return { status: 201, body: driverSelfOut(db.prepare('SELECT * FROM driver_profiles WHERE id = ?').get(id)), resourceId: id };
}, { idem: true });
route('GET', '/drivers/me', 'required', (ctx) => {
  const p = getDriverProfileByUser(ctx.user.id);
  if (!p) throw notFound('Driver profile');
  return { status: 200, body: driverSelfOut(p) };
});
route('PATCH', '/drivers/me', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const b = ctx.body;
  // Validate EVERYTHING before mutating anything (profile or vehicle).
  if (b.city !== undefined && typeof b.city !== 'string') throw badRequest('city must be a string', { field: 'city' });
  if (b.wilaya !== undefined && typeof b.wilaya !== 'string') throw badRequest('wilaya must be a string', { field: 'wilaya' });
  if (b.gender !== undefined) assertGenderValue(b.gender);
  if (b.vehicle !== undefined) {
    const v = b.vehicle;
    if (!v || typeof v !== 'object') throw badRequest('vehicle must be an object', { field: 'vehicle' });
    if (!v.type || !['car', 'motorcycle'].includes(v.type)) throw badRequest('vehicle.type must be car or motorcycle', { field: 'vehicle.type' });
    if (!v.make || !String(v.make).trim()) throw badRequest('vehicle.make is required', { field: 'vehicle.make' });
    if (!v.model || !String(v.model).trim()) throw badRequest('vehicle.model is required', { field: 'vehicle.model' });
    if (v.plate_number !== undefined && !String(v.plate_number).trim()) throw badRequest('vehicle.plate_number must not be empty', { field: 'vehicle.plate_number' });
    if (v.year !== undefined && v.year !== null && (!Number.isInteger(v.year) || v.year < 1980 || v.year > new Date().getFullYear() + 1)) throw badRequest('vehicle.year is out of range', { field: 'vehicle.year' });
  }
  withTransaction(db, () => {
    const sets = [], vals = [];
    for (const f of ['city', 'wilaya']) if (b[f] !== undefined) { sets.push(f + ' = ?'); vals.push(b[f]); }
    if (sets.length) { sets.push('updated_at = ?'); vals.push(nowIso()); db.prepare('UPDATE driver_profiles SET ' + sets.join(', ') + ' WHERE id = ?').run(...vals, profile.id); }
    if (b.vehicle) {
      const v = b.vehicle;
      db.prepare('UPDATE vehicles SET is_active = 0 WHERE driver_id = ?').run(profile.id);
      db.prepare('INSERT INTO vehicles (id, driver_id, type, make, model, year, color, plate_number, is_active, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)')
        .run(uuid(), profile.id, v.type, v.make, v.model, v.year || null, v.color || null, v.plate_number || '', 1, nowIso(), nowIso());
    }
    if (b.gender !== undefined) applyGender(ctx.user, b.gender, 'driver');
  });
  return { status: 200, body: driverSelfOut(getDriverProfile(profile.id)) };
});
function parseMultipart(req, raw) {
  // Minimal multipart/form-data parser (documents upload). Returns { fields, file }.
  const ct = req.headers['content-type'] || '';
  const m = ct.match(/boundary=(?:"([^"]+)"|([^;]+))/);
  if (!m) return null;
  const boundary = '--' + (m[1] || m[2]);
  const parts = raw.toString('latin1').split(boundary);
  const fields = {}; let file = null;
  for (const part of parts) {
    const headEnd = part.indexOf('\r\n\r\n');
    if (headEnd < 0) continue;
    const head = part.slice(0, headEnd);
    const nameMatch = head.match(/name="([^"]+)"/);
    const fileMatch = head.match(/filename="([^"]*)"/);
    if (!nameMatch) continue;
    const value = part.slice(headEnd + 4).replace(/\r\n$/, '');
    if (fileMatch && fileMatch[1]) file = { filename: fileMatch[1], size: Buffer.byteLength(value, 'latin1'), content_type: (head.match(/Content-Type:\s*([^\r\n]+)/i) || [])[1] || null, data: Buffer.from(value, 'latin1') };
    else fields[nameMatch[1]] = value;
  }
  return { fields, file };
}
// Phase 7 (storage): serialiser for document rows. Objects stored via the
// storage module (storage_key starting with documents/) get a FRESH
// short-lived presigned download_url on every read (900 s); legacy
// local:// / seed:// rows and external https file_url rows return
// download_url null — their file_url is the URL (or the legacy placeholder).
function documentOut(d) {
  let downloadUrl = null;
  if (d.storage_key && String(d.storage_key).startsWith('documents/') && storageClient) {
    try { downloadUrl = storageClient.presignedGetUrl(d.storage_key, 900); } catch (_) { downloadUrl = null; }
  }
  return { id: d.id, driver_id: d.driver_id, type: d.type, file_url: d.file_url, status: d.status,
    rejection_reason: d.rejection_reason || null, uploaded_at: d.uploaded_at, reviewed_at: d.reviewed_at || null,
    storage_key: d.storage_key || null, content_type: d.content_type || null, size_bytes: d.size_bytes ?? null,
    storage_provider: d.storage_provider || null, download_url: downloadUrl, download_expires_in: downloadUrl ? 900 : null };
}
route('POST', '/drivers/documents', 'required', async (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  let type = ctx.body.type;
  let fileUrl = ctx.body.file_url || null;
  // Phase 7 (storage): a real multipart file is stored in object storage
  // (local dev or S3) — validated (MIME + magic bytes + size), namespaced
  // per driver/document, extension from sniffed content, never the raw
  // filename. The JSON-body file_url (https?://) path is KEPT: test-smoke.js
  // and both mobile clients (iOS Models/User.swift, Android Models.kt)
  // depend on it.
  let uploaded = null;
  if (ctx.multipart) {
    type = ctx.multipart.fields.type || type;
    // Validate the type BEFORE any bytes are stored: an invalid type must
    // not leave an orphan object in storage.
    if (!type || !REQUIRED_DOCS.includes(type)) throw badRequest('type must be one of ' + REQUIRED_DOCS.join(', '));
    // A real file is required: a filename with non-empty content.
    if (ctx.multipart.file && ctx.multipart.file.size > 0) {
      const client = requireStorage();
      const validated = storage.validateUpload(ctx.multipart.file.data, ctx.multipart.file.content_type);
      const key = storage.buildObjectKey(profile.id, type, validated.ext);
      await client.put(key, ctx.multipart.file.data, validated.mime);
      uploaded = { key, mime: validated.mime, size: ctx.multipart.file.data.length, provider: client.provider };
      fileUrl = client.presignedGetUrl(key, 900);
    }
    else if (ctx.multipart.file) throw badRequest('uploaded file is empty', { field: 'file' });
  }
  if (!type || !REQUIRED_DOCS.includes(type)) throw badRequest('type must be one of ' + REQUIRED_DOCS.join(', '));
  // Either a real multipart file or a validated http(s) URL is required.
  // Bare strings, local paths and placeholder values are rejected.
  if (fileUrl && !fileUrl.startsWith('local://documents/') && !uploaded) {
    if (!/^https?:\/\/\S+$/.test(fileUrl)) throw badRequest('file_url must be a valid http(s) URL', { field: 'file_url' });
    // Security v3 (N10): in production documents must be real uploads (staff open these links); a pasted URL is accepted only in dev/test.
    if (NODE_ENV === 'production') throw new ApiError(400, 'UPLOAD_REQUIRED', 'Upload the document file (multipart); external file_url links are not accepted in production', { field: 'file_url' });
  }
  if (!fileUrl) throw badRequest('file is required: upload a multipart file or provide a valid file_url');
  const t = nowIso();
  // Re-upload supersedes the previous row for the same type: the old row is
  // updated in place (back to pending) instead of piling up duplicates.
  // A re-uploaded storage object best-effort deletes the previous object.
  const existing = db.prepare('SELECT * FROM documents WHERE driver_id = ? AND type = ? ORDER BY uploaded_at DESC LIMIT 1').get(profile.id, type);
  let d;
  if (existing) {
    if (uploaded && existing.storage_key && String(existing.storage_key).startsWith('documents/')) {
      try { await getStorageClient().delete(existing.storage_key); } catch (_) { /* best-effort: old object may already be gone */ }
    }
    db.prepare("UPDATE documents SET file_url = ?, storage_key = ?, content_type = ?, size_bytes = ?, storage_provider = ?, status = 'pending', rejection_reason = NULL, uploaded_at = ?, reviewed_at = NULL, reviewed_by = NULL WHERE id = ?")
      .run(fileUrl, uploaded ? uploaded.key : null, uploaded ? uploaded.mime : null, uploaded ? uploaded.size : null, uploaded ? uploaded.provider : null, t, existing.id);
    d = db.prepare('SELECT * FROM documents WHERE id = ?').get(existing.id);
  } else {
    const id = uuid();
    db.prepare('INSERT INTO documents (id, driver_id, type, file_url, storage_key, content_type, size_bytes, storage_provider, status, uploaded_at) VALUES (?,?,?,?,?,?,?,?,?,?)')
      .run(id, profile.id, type, fileUrl, uploaded ? uploaded.key : null, uploaded ? uploaded.mime : null, uploaded ? uploaded.size : null, uploaded ? uploaded.provider : null, 'pending', t);
    d = db.prepare('SELECT * FROM documents WHERE id = ?').get(id);
  }
  const have = db.prepare("SELECT COUNT(DISTINCT type) AS c FROM documents WHERE driver_id = ?").get(profile.id).c;
  if (have >= REQUIRED_DOCS.length && profile.approval_status === 'pending_documents') {
    db.prepare("UPDATE driver_profiles SET approval_status = 'under_review', updated_at = ? WHERE id = ?").run(t, profile.id);
  }
  return { status: 201, body: documentOut(d), resourceId: d.id };
}, { idem: true });
// HMAC-signed document download (Phase 7, storage). The object key has four
// segments (documents/<userId>/<docType>/<uuid>.<ext>) — the router only
// matches single-segment params, so the key is carried as four named params.
// Auth is the HMAC signature itself (exp + sig query params, verified by
// storage.verifyLocalPresignedUrl); no bearer token is required. Local
// provider serves the raw bytes; S3 redirects (302) to a presigned URL.
route('GET', '/documents/file/:namespace/:userId/:docType/:file', 'none', async (ctx) => {
  const key = [ctx.params.namespace, ctx.params.userId, ctx.params.docType, ctx.params.file].join('/');
  const verified = storage.verifyLocalPresignedUrl('/api/v1/documents/file/' + key, ctx.query);
  const client = requireStorage();
  if (client.provider === 's3') {
    return { status: 302, body: null, headers: { Location: client.presignedGetUrl(verified.key, 900) } };
  }
  const bytes = await client.get(verified.key);
  const mime = storage.sniffMime(bytes) || 'application/octet-stream';
  return { status: 200, body: bytes, contentType: mime,
    headers: { 'Content-Disposition': 'inline; filename="' + verified.key.split('/').pop() + '"' } };
});
route('GET', '/drivers/documents', 'required', async (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const rows = db.prepare('SELECT * FROM documents WHERE driver_id = ? ORDER BY uploaded_at DESC').all(profile.id);
  return { status: 200, body: { data: rows.map((d) => documentOut(d)) } };
});
route('GET', '/drivers/approval-status', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const approved = db.prepare("SELECT type FROM documents WHERE driver_id = ? AND status = 'approved'").all(profile.id).map((r) => r.type);
  const missing = REQUIRED_DOCS.filter((t) => !approved.includes(t));
  return { status: 200, body: { status: profile.approval_status, missing_documents: missing, rejection_reason: profile.rejection_reason || null, reviewed_at: profile.reviewed_at || null } };
});
route('POST', '/drivers/online', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  if (profile.approval_status !== 'approved') throw forbidden('Driver profile is not approved (status: ' + profile.approval_status + ')');
  if ((getUser(profile.user_id) || {}).role === 'courier') assertNotCommissionBlocked(profile); // legacy weekly block: couriers only (parcels / food, switched off)
  else assertDriverFunded(profile);
  db.prepare('UPDATE driver_profiles SET is_online = 1, current_latitude = ?, current_longitude = ?, last_location_at = ?, updated_at = ? WHERE id = ?')
    .run(ctx.body.latitude ?? profile.current_latitude, ctx.body.longitude ?? profile.current_longitude, nowIso(), nowIso(), profile.id);
  return { status: 200, body: driverSelfOut(getDriverProfile(profile.id)) };
});
route('POST', '/drivers/offline', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  db.prepare('UPDATE driver_profiles SET is_online = 0, current_latitude = NULL, current_longitude = NULL, updated_at = ? WHERE id = ?').run(nowIso(), profile.id);
  return { status: 200, body: driverSelfOut(getDriverProfile(profile.id)) };
});
route('POST', '/drivers/location', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  if (ctx.body.latitude == null || ctx.body.longitude == null) throw badRequest('latitude and longitude are required');
  db.prepare('UPDATE driver_profiles SET current_latitude = ?, current_longitude = ?, last_location_at = ?, updated_at = ? WHERE id = ?')
    .run(ctx.body.latitude, ctx.body.longitude, nowIso(), nowIso(), profile.id);
  return { status: 204, body: null };
});
// ---------------------------------------------------------------- the driver feed's search area
// Scanning every open request in the country and measuring each one is the naive matching loop:
// it grows with the city, and it put a ride in Oran in front of a driver in Algiers. Uber's answer
// is H3 — index each point into a hex cell, look at your cell, then the ring of neighbours, then
// the next ring. This backend has no dependencies, so the same idea is done with a latitude /
// longitude box the SQLite index can use, widened in steps until the feed has something in it.
const FEED_RINGS_KM = [20, 60];
// A box that certainly contains every point within `km`; the exact haversine still runs after it.
function boundingBox(lat, lng, km) {
  const dLat = km / 111.32;
  const cos = Math.cos(lat * Math.PI / 180);
  const dLng = Math.abs(cos) < 0.01 ? 180 : km / (111.32 * cos);
  return { minLat: lat - dLat, maxLat: lat + dLat, minLng: lng - dLng, maxLng: lng + dLng };
}
/**
 * Rows of `table` whose pickup the driver could actually drive to.
 *
 * 20 km first; if the town is quiet, once more at 60 km. Beyond that the queue stays empty rather
 * than offering a ride in another wilaya — nobody accepts a pickup 300 km away, and showing it was
 * the old behaviour, not a safety net. A request with no coordinates cannot be placed on any ring,
 * so it is always kept and lands at the end of the feed.
 * No driver position (never reported one): everything, because there is nothing to measure from.
 */
function nearPickup(table, where, params, driverLoc) {
  const order = ' ORDER BY created_at DESC';
  if (!driverLoc) return db.prepare('SELECT * FROM ' + table + ' WHERE ' + where + order).all(...params);
  const blind = db.prepare('SELECT * FROM ' + table + ' WHERE ' + where + ' AND (pickup_lat IS NULL OR pickup_lng IS NULL)' + order).all(...params);
  const boxed = db.prepare('SELECT * FROM ' + table + ' WHERE ' + where
    + ' AND pickup_lat IS NOT NULL AND pickup_lng IS NOT NULL AND pickup_lat BETWEEN ? AND ? AND pickup_lng BETWEEN ? AND ?' + order);
  for (const km of FEED_RINGS_KM) {
    const b = boundingBox(driverLoc.latitude, driverLoc.longitude, km);
    const rows = boxed.all(...params, b.minLat, b.maxLat, b.minLng, b.maxLng)
      .filter((r) => (haversineKm(driverLoc, { latitude: r.pickup_lat, longitude: r.pickup_lng }) ?? Infinity) <= km);
    if (rows.length) return rows.concat(blind);
  }
  return blind;
}
// The feed is ordered by how long it takes to reach the pickup, not by who asked last: a request
// 4 minutes away belongs above one that arrived a second ago on the far side of town. A row we
// cannot place (no coordinates) keeps its place at the end rather than being dropped.
function byPickupTime(a, b) {
  const ea = a.eta_minutes ?? null, eb = b.eta_minutes ?? null;
  if (ea !== eb) { if (ea == null) return 1; if (eb == null) return -1; return ea - eb; }
  const da = a.distance_to_pickup_km ?? null, dbk = b.distance_to_pickup_km ?? null;
  if (da !== dbk) { if (da == null) return 1; if (dbk == null) return -1; return da - dbk; }
  return a.offered_at < b.offered_at ? 1 : -1;
}

route('GET', '/drivers/requests', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const p = parsePagination(ctx.query);
  const now = nowIso();
  // Expire stale requests first (a request lives 120 s from creation).
  db.prepare("UPDATE rides SET status = 'no_driver_found', updated_at = ? WHERE status IN ('searching','offered','counter_offered') AND expires_at IS NOT NULL AND expires_at <= ? AND driver_id IS NULL").run(now, now);
  const driverLoc = (profile.current_latitude != null && profile.current_longitude != null)
    ? { latitude: profile.current_latitude, longitude: profile.current_longitude } : null;
  const distTo = (lat, lng) => {
    if (!driverLoc || lat == null || lng == null) return null;
    const km = haversineKm(driverLoc, { latitude: lat, longitude: lng });
    return km == null ? null : round2(km);
  };
  // Phase 9: couriers deliver parcels/food, never passenger rides — their
  // queue shows parcels only (food orders have their own queue: GET /food-orders).
  // Women-only requests (prefer_female_driver) are invisible to everyone but verified women drivers.
  const womenOnly = isWomenDriver(profile) ? '' : ' AND prefer_female_driver = 0';
  const rideRows = ctx.user.role === 'courier' ? []
    : nearPickup('rides', "status IN ('searching','offered','counter_offered') AND (driver_id IS NULL OR driver_id = ?)" + womenOnly, [profile.id], driverLoc);
  const parcelRows = nearPickup('parcels', "status IN ('created','searching') AND driver_id IS NULL" + womenOnly, [], driverLoc);
  const myTester = !!getUser(profile.user_id).is_tester;
  const realmOk = (ownerId) => { const o = getUser(ownerId); return !!(o && o.is_tester) === myTester; };
  const items = [
    ...rideRows.filter((r) => realmOk(r.rider_id) && r.rider_id !== profile.user_id).map((r) => ({ id: r.id, kind: 'ride', ride: rideOut(r), parcel: null, offered_at: r.created_at,
      expires_at: r.expires_at || new Date(new Date(r.created_at).getTime() + 120 * 1000).toISOString(),
      distance_to_pickup_km: distTo(r.pickup_lat, r.pickup_lng), eta_minutes: pickupEta(profile, r).eta_minutes })),
    ...parcelRows.filter((x) => realmOk(x.sender_id)).map((x) => ({ id: x.id, kind: 'parcel', ride: null, parcel: parcelOut(x), offered_at: x.created_at,
      expires_at: new Date(new Date(x.created_at).getTime() + 120 * 1000).toISOString(),
      ...pickupEta(profile, { pickup_lat: x.pickup_lat, pickup_lng: x.pickup_lng }) })),
  ].sort(byPickupTime);
  if ((getUser(profile.user_id) || {}).role === 'courier') { // legacy weekly block: couriers only (parcels / food, switched off)
    maybeRollSettlements();
    const cb = commissionEngine.blockState(db, profile.id);
    if (cb.blocked) return { status: 200, body: { data: [], page: p.page, page_size: p.page_size, total: 0, commission_blocked: true, overdue_dzd: cb.overdue_dzd, oldest_due_date: cb.oldest_due_date } };
  } else if (driverWalletBlocked(profile)) {
    // Wallet below the flat commission (wallet V3): the queue is empty and the client is told why (same flags the weekly block used).
    return { status: 200, body: { data: [], page: p.page, page_size: p.page_size, total: 0, commission_blocked: true, blocked_reason: 'wallet_low', overdue_dzd: 0, oldest_due_date: null } };
  }
  const goodsRows = nearPickup('goods_deliveries', "status IN ('created','searching') AND driver_id IS NULL" + womenOnly, [], driverLoc);
  for (const gd of goodsRows) {
    if (!realmOk(gd.sender_id)) continue;
    items.push({ id: gd.id, kind: 'goods', ride: null, parcel: null, goods: goodsOut(gd), offered_at: gd.created_at,
      expires_at: new Date(new Date(gd.created_at).getTime() + 120 * 1000).toISOString(),
      ...pickupEta(profile, { pickup_lat: gd.pickup_lat, pickup_lng: gd.pickup_lng }) });
  }
  items.sort(byPickupTime);
  const total = items.length;
  return { status: 200, body: { data: items.slice(p.offset, p.offset + p.page_size), page: p.page, page_size: p.page_size, total, commission_blocked: false } };
});
// A driver/courier claims a queued parcel or goods delivery atomically (same race-safe claim as rides).
function acceptQueuedDelivery(profile, kind, row) {
  requireApprovedOnlineDriver(profile, undefined, row);
  const t = nowIso();
  if (kind === 'parcel') {
    const claimed = withTransaction(db, () => {
      const c = db.prepare("UPDATE parcels SET driver_id = ?, status = 'matched', current_stage = 'driver_assigned', updated_at = ? WHERE id = ? AND status IN ('created','searching') AND driver_id IS NULL").run(profile.id, t, row.id);
      if (c.changes !== 1) throw conflict('Parcel was just taken by another driver');
      db.prepare('INSERT INTO parcel_events (id, parcel_id, stage, note, recorded_by, created_at) VALUES (?,?,?,?,?,?)').run(uuid(), row.id, 'driver_assigned', 'Driver accepted', 'driver', t);
      return true;
    });
    if (claimed) notify(row.sender_id, 'parcel_matched', 'Courier found', 'A courier accepted your parcel.', { parcel_id: row.id });
    return { status: 200, body: parcelOut(db.prepare('SELECT * FROM parcels WHERE id = ?').get(row.id)) };
  }
  const c = db.prepare("UPDATE goods_deliveries SET driver_id = ?, status = 'matched', updated_at = ? WHERE id = ? AND status IN ('created','searching') AND driver_id IS NULL").run(profile.id, t, row.id);
  if (c.changes !== 1) throw conflict('Goods delivery was just taken by another driver');
  notify(row.sender_id, 'goods_matched', 'Courier found', 'A courier accepted your delivery.', { goods_delivery_id: row.id });
  return { status: 200, body: goodsOut(db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(row.id)) };
}
route('POST', '/drivers/requests/:requestId/accept', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  if (!db.prepare('SELECT 1 FROM rides WHERE id = ?').get(ctx.params.requestId)) {
    const pr = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.requestId);
    if (pr) return acceptQueuedDelivery(profile, 'parcel', pr);
    const gd = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(ctx.params.requestId);
    if (gd) return acceptQueuedDelivery(profile, 'goods', gd);
  }
  // B9: approved + online + matching vehicle type, claimed atomically so two
  // drivers cannot both win the same request. Couriers never see rides here
  // (see GET /drivers/requests) and requireRideDriver refuses them anyway.
  requireRideDriver(profile);
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.requestId);
  if (!r) throw notFound('Request');
  if (r.expires_at && r.expires_at <= nowIso() && ['searching', 'offered', 'counter_offered'].includes(r.status)) throw conflict('Request has expired');
  if (!['searching', 'offered', 'counter_offered', 'accepted'].includes(r.status)) throw conflict('Request is no longer available (status: ' + r.status + ')');
  requireRideDriver(profile, r.vehicle_type, r, { bind: true });
  const t = nowIso();
  const trip = withTransaction(db, () => {
    // Conditional claim: only one driver can flip the ride out of a
    // negotiable state (or take an accepted ride assigned to them).
    const claimed = db.prepare("UPDATE rides SET status = 'matched', driver_id = ?, updated_at = ? WHERE id = ? AND status IN ('searching','offered','counter_offered','accepted') AND (driver_id IS NULL OR driver_id = ?)").run(profile.id, t, r.id, profile.id);
    if (claimed.changes !== 1) throw conflict('Request was just taken by another driver');
    const existingTrip = db.prepare('SELECT * FROM trips WHERE ride_id = ?').get(r.id);
    if (existingTrip) return existingTrip;
    const tripId = uuid();
    db.prepare('INSERT INTO trips (id, ride_id, rider_id, driver_id, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?)')
      .run(tripId, r.id, r.rider_id, profile.id, 'matched', t, t);
    db.prepare('INSERT INTO trip_status_events (id, trip_id, from_status, to_status, actor, created_at) VALUES (?,?,?,?,?,?)')
      .run(uuid(), tripId, null, 'matched', 'driver', t);
    return db.prepare('SELECT * FROM trips WHERE id = ?').get(tripId);
  });
  closeOffersForRide(r.id, 'closed_other_selected');
  notify(r.rider_id, 'ride_matched', 'Driver found', 'Your driver is on the way. ETA 4 min.', { ride_id: r.id });
  return { status: 200, body: tripOut(trip) };
}, { idem: true });
route('POST', '/drivers/requests/:requestId/decline', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.requestId);
  if (!r) throw notFound('Request');
  // The decline is recorded (ride_declines) so dispatch can avoid
  // re-offering the same request to the same driver.
  db.prepare('INSERT INTO ride_declines (id, ride_id, driver_id, reason, created_at) VALUES (?,?,?,?,?)')
    .run(uuid(), r.id, profile.id, ctx.body.reason || null, nowIso());
  return { status: 204, body: null };
});
route('GET', '/drivers/earnings', 'required', (ctx) => {
  const { user, profile } = requireDriverProfile(ctx);
  const period = ctx.query.period || 'week';
  const days = period === 'today' ? 1 : period === 'month' ? 30 : period === 'all' ? 3650 : 7;
  const since = new Date(Date.now() - days * 24 * 60 * 60 * 1000).toISOString().slice(0, 10);
  const sums = db.prepare("SELECT COALESCE(SUM(CASE WHEN kind IN ('ride_fare','parcel_fee') AND amount_dzd > 0 THEN amount_dzd ELSE 0 END),0) AS gross, COALESCE(SUM(CASE WHEN kind='commission' THEN -amount_dzd ELSE 0 END),0) AS commission FROM transactions WHERE user_id = ? AND date(created_at) >= ?")
    .get(user.id, since);
  const trips = db.prepare("SELECT id, final_fare_dzd, date(created_at) AS date FROM trips WHERE driver_id = ? AND status = 'completed' AND date(created_at) >= ? ORDER BY created_at DESC")
    .all(profile.id, since);
  const gross = round2(sums.gross), commission = round2(sums.commission);
  // Cash jobs the driver collected that are NOT yet in the in-app ledger (the ledger only posts when a payment is confirmed, so a cash ride
  // that was never confirmed would otherwise show as 0). Once a payment is confirmed it moves to the ledger and leaves this bucket.
  const noPaid = (type, idCol) => "NOT EXISTS (SELECT 1 FROM payments pp WHERE pp.reference_type = '" + type + "' AND pp.reference_id = " + idCol + " AND pp.status = 'paid')";
  const cashRides = db.prepare("SELECT r.id, r.fare_dzd FROM trips t JOIN rides r ON r.id = t.ride_id WHERE t.driver_id = ? AND t.status = 'completed' AND r.payment_method = 'cash' AND date(t.completed_at) >= ? AND " + noPaid('ride', 'r.id')).all(profile.id, since);
  const cashParcels = db.prepare("SELECT id, price_dzd AS fare FROM parcels WHERE driver_id = ? AND status = 'delivered' AND payment_method = 'cash' AND date(delivered_at) >= ? AND " + noPaid('parcel', 'parcels.id')).all(profile.id, since);
  const cashGoods = db.prepare("SELECT id, fare_dzd AS fare FROM goods_deliveries WHERE driver_id = ? AND status = 'delivered' AND payment_method = 'cash' AND date(updated_at) >= ? AND " + noPaid('goods_delivery', 'goods_deliveries.id')).all(profile.id, since);
  const cashGross = round2(cashRides.reduce((a, x) => a + x.fare_dzd, 0) + cashParcels.reduce((a, x) => a + x.fare, 0) + cashGoods.reduce((a, x) => a + x.fare, 0));
  const ids = [...cashRides.map((x) => x.id), ...cashParcels.map((x) => x.id), ...cashGoods.map((x) => x.id)];
  let cashCommission = 0;
  for (const id of ids) { const a = db.prepare("SELECT commission_dzd FROM commission_accruals WHERE source_id = ? AND status != 'reversed'").get(id); if (a) cashCommission += a.commission_dzd; }
  cashCommission = round2(cashCommission);
  return { status: 200, body: { period, gross_dzd: gross, commission_dzd: commission, net_dzd: round2(gross - commission),
    trips_count: trips.length, online_hours: 0, currency: 'DZD',
    // Clearly labelled split: ledger_* = in-app ledger (confirmed payments); cash_* = cash collected by the driver, commission owed via weekly settlement.
    ledger_gross_dzd: gross, ledger_commission_dzd: commission, ledger_net_dzd: round2(gross - commission),
    cash_gross_dzd: cashGross, cash_commission_dzd: cashCommission, cash_net_dzd: round2(cashGross - cashCommission), cash_jobs_count: ids.length,
    total_gross_dzd: round2(gross + cashGross), total_commission_dzd: round2(commission + cashCommission), total_net_dzd: round2(gross - commission + cashGross - cashCommission),
    trips: trips.map((x) => ({ trip_id: x.id, fare_dzd: x.final_fare_dzd, date: x.date })) } };
});
route('POST', '/drivers/withdrawals', 'required', (ctx) => {
  const { user, profile } = requireDriverProfile(ctx);
  if (getUser(user.id).is_tester) throw new ApiError(403, 'TESTER_NO_PAYOUTS', 'Tester accounts cannot request payouts');
  const amount = Number(ctx.body.amount_dzd);
  if (!(amount > 0)) throw badRequest('amount_dzd must be > 0');
  if (!ctx.body.method || !['bank_transfer', 'ccp', 'cash_pickup'].includes(ctx.body.method)) throw badRequest('method must be bank_transfer, ccp or cash_pickup');
  const balance = db.prepare('SELECT COALESCE(SUM(amount_dzd),0) AS b FROM transactions WHERE user_id = ?').get(user.id).b;
  if (amount > balance) throw badRequest('amount_dzd exceeds available balance (' + round2(balance) + ' DZD)');
  const id = uuid(), t = nowIso();
  // B10: withdrawal row + ledger row commit together.
  withTransaction(db, () => {
    db.prepare('INSERT INTO withdrawals (id, driver_id, amount_dzd, method, account_reference, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(id, profile.id, amount, ctx.body.method, ctx.body.account_reference || null, 'requested', t, t);
    db.prepare('INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, description, created_at) VALUES (?,?,?,?,?,?,?)')
      .run(uuid(), user.id, 'withdrawal', -amount, 'DZD', 'Withdrawal requested (' + ctx.body.method + ')', t);
  });
  const w = db.prepare('SELECT * FROM withdrawals WHERE id = ?').get(id);
  return { status: 201, body: { id: w.id, driver_id: w.driver_id, amount_dzd: w.amount_dzd, method: w.method, status: w.status, created_at: w.created_at }, resourceId: id };
}, { idem: true });
route('GET', '/drivers/withdrawals', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const rows = db.prepare('SELECT * FROM withdrawals WHERE driver_id = ? ORDER BY created_at DESC').all(profile.id);
  return { status: 200, body: { data: rows.map((w) => ({ id: w.id, driver_id: w.driver_id, amount_dzd: w.amount_dzd, method: w.method, status: w.status, created_at: w.created_at })) } };
});

// ------------------------------------------------------------------ Parcels
const PARCEL_STAGES = ['created', 'driver_assigned', 'picked_up', 'in_transit', 'at_hub', 'out_for_delivery', 'delivered'];
const PARCEL_STATUS_FOR_STAGE = { created: 'created', driver_assigned: 'matched', picked_up: 'picked_up', in_transit: 'in_transit', at_hub: 'in_transit', out_for_delivery: 'out_for_delivery', delivered: 'delivered' };
async function createParcelCore(user, b, opts) {
  const preferFemale = readFemalePreference(user, b);
  const ceid = readClientEventId(b);
  const dup = findByClientEvent('parcels', 'sender_id', user.id, ceid);
  if (dup) return { parcel: dup, pin: null, replayed: true };
  const p = placeIn(b.pickup), d = placeIn(b.dropoff);
  if (!p.address_text || !d.address_text) throw badRequest('pickup and dropoff with address_text are required');
  checkTextLen(p.address_text, 500, 'pickup.address_text');
  checkTextLen(d.address_text, 500, 'dropoff.address_text');
  checkTextLen(b.recipient_name, 100, 'recipient_name');
  checkTextLen(b.description, 1000, 'description');
  if (!b.recipient_name || !isPhone(b.recipient_phone)) throw badRequest('recipient_name and a valid Algerian recipient_phone are required');
  if (!b.size || !['small', 'medium', 'large'].includes(b.size)) throw badRequest('size must be small, medium or large');
  const routed = await maps.routeDistanceForFare(p, d);
  const distanceKm = round2(routed.distance_km ?? 5.2);
  const price = round2(estimateParcelPrice(distanceKm, pickupWilaya(p, b)));
  const P = await newDeliveryPin(); // contracts v2 §1: 6-digit PIN, async scrypt hash
  const pin = P.pin;
  const id = uuid(), t = nowIso();
  // B10: parcel row + initial 'created' event commit together.
  withTransaction(db, () => {
    db.prepare(`INSERT INTO parcels (id, sender_id, pickup_text, pickup_lat, pickup_lng, dropoff_text, dropoff_lat, dropoff_lng,
      recipient_name, recipient_phone, size, weight_kg, description, price_dzd, status, current_stage, delivery_pin_hash, payment_method, sync_state, created_at, updated_at,
      pin_length, pin_expires_at, delivery_pin_enc, prefer_female_driver, client_event_id)
      VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(
      id, user.id, p.address_text, p.latitude, p.longitude, d.address_text, d.latitude, d.longitude,
      b.recipient_name, b.recipient_phone, b.size, b.weight_kg ?? null, b.description || null, price,
      'created', 'created', P.hash, b.payment_method || 'cash', (opts && opts.syncState) || 'confirmed_online', t, t,
      P.length, P.expiresAt, P.enc, preferFemale, ceid);
    db.prepare('INSERT INTO parcel_events (id, parcel_id, stage, note, recorded_by, created_at) VALUES (?,?,?,?,?,?)')
      .run(uuid(), id, 'created', 'Parcel created', 'system', t);
  });
  return { parcel: db.prepare('SELECT * FROM parcels WHERE id = ?').get(id), pin };
}
route('POST', '/parcels/estimate', 'required', async (ctx) => {
  const p = placeIn(ctx.body.pickup), d = placeIn(ctx.body.dropoff);
  if (!p.address_text || !d.address_text) throw badRequest('pickup and dropoff with address_text are required');
  const distanceKm = round2((await maps.routeDistanceForFare(p, d)).distance_km ?? 5.2);
  const w = pickupWilaya(p, ctx.body);
  return { status: 200, body: { price_dzd: estimateParcelPrice(distanceKm, w), eta_minutes: 25, distance_km: distanceKm, currency: 'DZD',
    pricing_wilaya: getConfig(w).pricing_wilaya || null } };
});
route('POST', '/parcels', 'required', async (ctx) => {
  const { parcel, pin, replayed } = await createParcelCore(ctx.user, ctx.body);
  return { status: replayed ? 200 : 201, body: parcelOut(parcel, pin), resourceId: parcel.id };
}, { idem: true });
route('GET', '/parcels', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = ['sender_id = ?']; const vals = [ctx.user.id];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  const total = db.prepare('SELECT COUNT(*) AS c FROM parcels WHERE ' + where.join(' AND ')).get(...vals).c;
  const rows = db.prepare('SELECT * FROM parcels WHERE ' + where.join(' AND ') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((x) => parcelOut(x)), total, p) };
});
route('GET', '/parcels/:parcelId', 'required', (ctx) => {
  const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.parcelId);
  if (!p) throw notFound('Parcel');
  canAccessParcel(ctx.user, p);
  return { status: 200, body: parcelOut(p) };
});
route('POST', '/parcels/:parcelId/cancel', 'required', (ctx) => {
  const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.parcelId);
  if (!p) throw notFound('Parcel');
  // Only the sender, the assigned driver, or an admin may cancel a parcel.
  canAccessParcel(ctx.user, p);
  if (['delivered', 'cancelled'].includes(p.status)) throw conflict('Parcel is already ' + p.status);
  db.prepare("UPDATE parcels SET status = 'cancelled', updated_at = ? WHERE id = ?").run(nowIso(), p.id);
  return { status: 200, body: parcelOut(db.prepare('SELECT * FROM parcels WHERE id = ?').get(p.id)) };
}, { idem: true });
route('POST', '/parcels/:parcelId/assign', 'required', (ctx) => {
  // B5: parcel assignment is an admin/dispatcher action only (Phase 3:
  // requires parcels.manage; super_admin bypasses), state-checked,
  // driver-checked.
  const user = requirePermission(ctx, 'parcels.manage');
  const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.parcelId);
  if (!p) throw notFound('Parcel');
  if (!['created', 'searching'].includes(p.status)) throw conflict('Parcel cannot be assigned in status ' + p.status);
  const driver = getDriverProfile(ctx.body.driver_id);
  if (!driver) throw notFound('Driver');
  if (driver.approval_status !== 'approved') throw forbidden('Driver is not approved');
  assertWomenEligible(driver, p, 409);
  assertNotCommissionBlocked(driver);
  const already = db.prepare("SELECT 1 FROM parcel_events WHERE parcel_id = ? AND stage = 'driver_assigned'").get(p.id);
  if (already) throw conflict('Parcel already has a driver assigned');
  const t = nowIso();
  withTransaction(db, () => {
    db.prepare("UPDATE parcels SET driver_id = ?, status = 'matched', current_stage = 'driver_assigned', updated_at = ? WHERE id = ?").run(driver.id, t, p.id);
    db.prepare('INSERT INTO parcel_events (id, parcel_id, stage, note, recorded_by, created_at) VALUES (?,?,?,?,?,?)')
      .run(uuid(), p.id, 'driver_assigned', 'Driver assigned', 'system', t);
  });
  audit(user.id, user.role, 'parcel_assigned', 'parcel', p.id, { driver_id: driver.id });
  return { status: 200, body: parcelOut(db.prepare('SELECT * FROM parcels WHERE id = ?').get(p.id)) };
});
route('GET', '/parcels/:parcelId/tracking', 'required', (ctx) => {
  const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.parcelId);
  if (!p) throw notFound('Parcel');
  canAccessParcel(ctx.user, p);
  const events = db.prepare('SELECT * FROM parcel_events WHERE parcel_id = ? ORDER BY created_at ASC').all(p.id);
  return { status: 200, body: { parcel_id: p.id, current_stage: p.current_stage,
    events: events.map((e) => ({ id: e.id, parcel_id: e.parcel_id, stage: e.stage, note: e.note || null, latitude: e.latitude, longitude: e.longitude, recorded_by: e.recorded_by, created_at: e.created_at })) } };
});
route('POST', '/parcels/:parcelId/events', 'required', (ctx) => {
  const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.parcelId);
  if (!p) throw notFound('Parcel');
  // B1: only the ASSIGNED driver (or an admin) may record parcel events.
  // Any other authenticated user — including the sender — gets 403.
  const prof = canAccessParcel(ctx.user, p);
  if (!isAdminUser(ctx.user) && !(prof && p.driver_id === prof.id)) throw forbidden('Only the assigned driver can record parcel events');
  const stage = ctx.body.stage;
  if (!PARCEL_STAGES.includes(stage)) throw badRequest('stage must be one of ' + PARCEL_STAGES.join(', '));
  // B1: 'delivered' can NEVER be set via events — delivery is PIN-only via
  // POST /parcels/:id/confirm-delivery. This closes the PIN bypass.
  if (stage === 'delivered') throw badRequest("stage 'delivered' is forbidden here — delivery is confirmed only with the PIN via POST /parcels/:id/confirm-delivery", { field: 'stage' });
  const curIdx = PARCEL_STAGES.indexOf(p.current_stage);
  const newIdx = PARCEL_STAGES.indexOf(stage);
  if (newIdx <= curIdx) throw conflict('Parcel stage must advance in order (current: ' + p.current_stage + ')');
  const id = uuid(), t = nowIso();
  db.prepare('INSERT INTO parcel_events (id, parcel_id, stage, note, latitude, longitude, recorded_by, created_at) VALUES (?,?,?,?,?,?,?,?)')
    .run(id, p.id, stage, ctx.body.note || null, ctx.body.latitude ?? null, ctx.body.longitude ?? null, isAdminUser(ctx.user) ? 'admin' : 'driver', t);
  db.prepare('UPDATE parcels SET current_stage = ?, status = ?, updated_at = ? WHERE id = ?')
    .run(stage, PARCEL_STATUS_FOR_STAGE[stage], t, p.id);
  const e = db.prepare('SELECT * FROM parcel_events WHERE id = ?').get(id);
  return { status: 201, body: { id: e.id, parcel_id: e.parcel_id, stage: e.stage, note: e.note || null, latitude: e.latitude, longitude: e.longitude, recorded_by: e.recorded_by, created_at: e.created_at }, resourceId: id };
}, { idem: true });
route('POST', '/parcels/:parcelId/confirm-delivery', 'required', async (ctx) => {
  const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.parcelId);
  if (!p) throw notFound('Parcel');
  const prof = canAccessParcel(ctx.user, p);
  if (!isAdminUser(ctx.user) && !(prof && p.driver_id === prof.id)) throw forbidden('Only the assigned driver can confirm delivery');
  // Contracts v2 §1: 400 format · 401 wrong · 409 locked · 410 PIN_EXPIRED · 409 already delivered; every attempt logged.
  throwForPinResult(await checkDeliveryPin('parcel', p, ctx.body.pin, ctx.user.id, 'online'), p);
  const t = nowIso();
  withTransaction(db, () => {
    markPinUsed('parcel', p, ctx.body.pin, t);
    db.prepare('INSERT INTO parcel_events (id, parcel_id, stage, note, recorded_by, created_at) VALUES (?,?,?,?,?,?)')
      .run(uuid(), p.id, 'delivered', 'Delivery confirmed with PIN', 'driver', t);
    if (p.driver_id) commissionEngine.accrueCommission(db, { driverProfileId: p.driver_id, sourceType: 'parcel', sourceId: p.id, grossDzd: p.price_dzd, at: t });
    // Phase 7 (BUBU): lazy PIN-hash upgrade — a PIN verified against an
    // old (salted-SHA-256 / legacy) hash is re-hashed with scrypt and
    // stored, atomically with the delivery. Wrong PINs never reach here.
    if (pinNeedsRehash(p.delivery_pin_hash)) {
      db.prepare('UPDATE parcels SET delivery_pin_hash = ? WHERE id = ?').run(pinHash(String(ctx.body.pin)), p.id);
    }
  });
  recordPinEvent('parcel', p.id, ctx.user.id, 'verified', 'online');
  // Audit: delivery confirmation is a money-relevant state change
  // (it releases the parcel / triggers payment) and previously left no
  // audit trail. audit() never throws, so it cannot break the response.
  audit(ctx.user.id, ctx.user.role, 'parcel_delivered_pin', 'parcel', p.id, {});
  return { status: 200, body: parcelOut(db.prepare('SELECT * FROM parcels WHERE id = ?').get(p.id)) };
}, { idem: true });

// ----------------------------------------------------------- Goods delivery
// Effective goods category: category_ext (grocery/shopping and every v2 row) else the legacy column.
function goodsCategory(g) { return g.category_ext || g.category; }
// Legacy CHECK-compatible value for the old `category` column (see db.js V2_COLUMNS note).
function legacyGoodsCategory(cat) { return ['food', 'parcel', 'clothes', 'documents'].includes(cat) ? cat : 'parcel'; }
async function createGoodsCore(user, b) {
  const preferFemale = readFemalePreference(user, b);
  const ceid = readClientEventId(b);
  const dup = findByClientEvent('goods_deliveries', 'sender_id', user.id, ceid);
  if (dup) return { goods: dup, pin: null, replayed: true };
  const p = placeIn(b.pickup || b.pickup_address), d = placeIn(b.dropoff || b.dropoff_address);
  if (!p.address_text || !d.address_text) throw badRequest('pickup_address and dropoff_address are required');
  checkTextLen(p.address_text, 500, 'pickup_address');
  checkTextLen(d.address_text, 500, 'dropoff_address');
  checkTextLen(b.description, 1000, 'description');
  if (!b.category || !GOODS_CATEGORIES.includes(b.category)) throw badRequest('category must be one of ' + GOODS_CATEGORIES.join(', '), { field: 'category' });
  const distanceKm = round2((await maps.routeDistanceForFare(p, d)).distance_km ?? 5.2);
  const w = pickupWilaya(p, b);
  // Phase 4 — a client-supplied goods fare is bounded against the server
  // estimate (same 50%–300% rule as rides); without a fare the
  // server prices the delivery. `fare_dzd` in the body is ignored.
  const est = estimateGoodsPrice(b.category, distanceKm, w);
  const fare = b.fare != null ? assertFareInRange(b.fare, est, 'fare') : est;
  const P = await newDeliveryPin();
  const id = uuid(), t = nowIso();
  db.prepare(`INSERT INTO goods_deliveries (id, sender_id, category, pickup_text, pickup_lat, pickup_lng, dropoff_text, dropoff_lat, dropoff_lng,
    description, weight_kg, fare_dzd, status, delivery_pin_hash, payment_method, created_at, updated_at,
    category_ext, pin_length, pin_expires_at, delivery_pin_enc, prefer_female_driver, client_event_id)
    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(
    id, user.id, legacyGoodsCategory(b.category), p.address_text, p.latitude, p.longitude, d.address_text, d.latitude, d.longitude,
    b.description || null, b.weight_kg ?? null, fare, 'created', P.hash, b.payment_method || 'cash', t, t,
    b.category, P.length, P.expiresAt, P.enc, preferFemale, ceid);
  return { goods: db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(id), pin: P.pin };
}
route('POST', '/goods-deliveries', 'required', async (ctx) => {
  const { goods, pin, replayed } = await createGoodsCore(ctx.user, ctx.body);
  return { status: replayed ? 200 : 201, body: goodsOut(goods, pin), resourceId: goods.id };
}, { idem: true });
route('GET', '/goods-deliveries', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = ['sender_id = ?']; const vals = [ctx.user.id];
  if (ctx.query.category) { where.push('COALESCE(category_ext, category) = ?'); vals.push(ctx.query.category); }
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  const total = db.prepare('SELECT COUNT(*) AS c FROM goods_deliveries WHERE ' + where.join(' AND ')).get(...vals).c;
  const rows = db.prepare('SELECT * FROM goods_deliveries WHERE ' + where.join(' AND ') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((g) => goodsOut(g)), total, p) };
});
route('GET', '/goods-deliveries/:id', 'required', (ctx) => {
  const g = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(ctx.params.id);
  if (!g) throw notFound('Goods delivery');
  canAccessGoods(ctx.user, g);
  return { status: 200, body: goodsOut(g) };
});
// H1 — goods lifecycle. Transitions: created -> searching -> matched
// (assign) -> picked_up -> in_transit -> delivered (PIN-only). 'delivered'
// can never be set via the status endpoint.
const GOODS_NEXT = { created: ['searching', 'cancelled'], searching: ['matched', 'cancelled'], matched: ['picked_up', 'cancelled'], picked_up: ['in_transit', 'cancelled'], in_transit: ['cancelled'] };
route('POST', '/goods-deliveries/:id/assign', 'required', (ctx) => {
  const assignUser = requirePermission(ctx, 'goods.manage');
  const g = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(ctx.params.id);
  if (!g) throw notFound('Goods delivery');
  if (!['created', 'searching'].includes(g.status)) throw conflict('Goods delivery cannot be assigned in status ' + g.status);
  const driver = getDriverProfile(ctx.body.driver_id);
  if (!driver) throw notFound('Driver');
  if (driver.approval_status !== 'approved') throw forbidden('Driver is not approved');
  assertWomenEligible(driver, g, 409);
  assertNotCommissionBlocked(driver);
  const t = nowIso();
  db.prepare("UPDATE goods_deliveries SET driver_id = ?, status = 'matched', updated_at = ? WHERE id = ?").run(driver.id, t, g.id);
  audit(assignUser.id, assignUser.role, 'goods_assigned', 'goods_delivery', g.id, { driver_id: driver.id });
  return { status: 200, body: goodsOut(db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(g.id)) };
});
route('POST', '/goods-deliveries/:id/status', 'required', (ctx) => {
  const g = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(ctx.params.id);
  if (!g) throw notFound('Goods delivery');
  const prof = canAccessGoods(ctx.user, g);
  if (!isAdminUser(ctx.user) && !(prof && g.driver_id === prof.id)) throw forbidden('Only the assigned driver can update this delivery');
  const next = ctx.body.status;
  if (next === 'delivered') throw badRequest("status 'delivered' is forbidden here — delivery is confirmed only with the PIN via POST /goods-deliveries/:id/confirm-delivery", { field: 'status' });
  if (!GOODS_NEXT[g.status] || !GOODS_NEXT[g.status].includes(next)) throw conflict('Illegal goods transition ' + g.status + ' -> ' + next);
  db.prepare('UPDATE goods_deliveries SET status = ?, updated_at = ? WHERE id = ?').run(next, nowIso(), g.id);
  return { status: 200, body: goodsOut(db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(g.id)) };
}, { idem: true });
route('POST', '/goods-deliveries/:id/confirm-delivery', 'required', async (ctx) => {
  const g = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(ctx.params.id);
  if (!g) throw notFound('Goods delivery');
  const prof = canAccessGoods(ctx.user, g);
  if (!isAdminUser(ctx.user) && !(prof && g.driver_id === prof.id)) throw forbidden('Only the assigned driver can confirm delivery');
  throwForPinResult(await checkDeliveryPin('goods', g, ctx.body.pin, ctx.user.id, 'online'), g);
  const t = nowIso();
  withTransaction(db, () => {
    markPinUsed('goods', g, ctx.body.pin, t);
    if (g.driver_id) commissionEngine.accrueCommission(db, { driverProfileId: g.driver_id, sourceType: 'goods_delivery', sourceId: g.id, grossDzd: g.fare_dzd, at: t });
    // Phase 7 (BUBU): lazy PIN-hash upgrade — see parcel confirm above.
    if (pinNeedsRehash(g.delivery_pin_hash)) {
      db.prepare('UPDATE goods_deliveries SET delivery_pin_hash = ? WHERE id = ?').run(pinHash(String(ctx.body.pin)), g.id);
    }
  });
  recordPinEvent('goods', g.id, ctx.user.id, 'verified', 'online');
  audit(ctx.user.id, ctx.user.role, 'goods_delivered_pin', 'goods_delivery', g.id, {});
  return { status: 200, body: goodsOut(db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(g.id)) };
}, { idem: true });
route('POST', '/goods-deliveries/:id/cancel', 'required', (ctx) => {
  const g = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(ctx.params.id);
  if (!g) throw notFound('Goods delivery');
  canAccessGoods(ctx.user, g);
  if (['delivered', 'cancelled'].includes(g.status)) throw conflict('Goods delivery is already ' + g.status);
  db.prepare("UPDATE goods_deliveries SET status = 'cancelled', updated_at = ? WHERE id = ?").run(nowIso(), g.id);
  return { status: 200, body: goodsOut(db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(g.id)) };
}, { idem: true });

// ---------------------------------------------------------------------- Food
// Phase 9 (2026-12-01): restaurant / menu / food-order feature. Food used
// to exist ONLY as a goods-delivery category — restaurants and menus are new.
// Lifecycle: placed -> confirmed (courier accepts) -> preparing -> ready ->
// picked_up -> delivered (PIN ONLY, never via the status endpoint, never a
// QR/barcode scan). Payment is cash on delivery for V1 (no digital food
// payments yet — POST /payments does not accept reference_type food_order).
// Totals: items sum + flat food_delivery_fee_dzd from platform_config.
function restaurantOut(r) {
  if (!r) return null;
  // Fix round (2026-12-01): address + delivery_fee_dzd are shown BEFORE
  // checkout (restaurant list/detail and the nested restaurant in a food
  // order). The fee is the flat platform-config value (150 DZD), read live
  // here — never a client-supplied or hardcoded number.
  return { id: r.id, name: r.name, category: r.category, rating: r.rating,
    reviews_count: r.reviews_count, eta_minutes: r.eta_minutes,
    address: r.address || null, delivery_fee_dzd: estimateFoodDeliveryFee(DEFAULT_DELIVERY_KM),
    delivery_per_km_dzd: getConfig().food_delivery_per_km_dzd, delivery_fee_is_estimate: true,
    latitude: r.latitude ?? null, longitude: r.longitude ?? null,
    image_url: r.image_url || null, is_active: !!r.is_active,
    created_at: r.created_at, updated_at: r.updated_at };
}
function menuItemOut(m) {
  if (!m) return null;
  return { id: m.id, restaurant_id: m.restaurant_id, name: m.name,
    description: m.description || null, price_dzd: m.price_dzd, category: m.category,
    is_available: !!m.is_available, created_at: m.created_at, updated_at: m.updated_at };
}
function foodOrderItems(orderId) {
  return db.prepare('SELECT * FROM food_order_items WHERE order_id = ? ORDER BY created_at ASC').all(orderId)
    .map((i) => ({ id: i.id, menu_item_id: i.menu_item_id, name: i.name_snapshot,
      unit_price_dzd: i.unit_price_dzd, quantity: i.quantity, line_total_dzd: round2(i.unit_price_dzd * i.quantity) }));
}
function foodOrderOut(o, includePin) {
  if (!o) return null;
  const out = { id: o.id, user_id: o.user_id, user: userOut(getUser(o.user_id)),
    restaurant_id: o.restaurant_id, restaurant: restaurantOut(db.prepare('SELECT * FROM restaurants WHERE id = ?').get(o.restaurant_id)),
    driver_id: o.driver_id || null,
    status: o.status, items: foodOrderItems(o.id),
    items_total_dzd: o.items_total_dzd, delivery_fee_dzd: o.delivery_fee_dzd, total_dzd: o.total_dzd,
    delivery_address: o.delivery_address_text,
    delivery_location: o.delivery_lat != null ? { latitude: o.delivery_lat, longitude: o.delivery_lng } : null,
    note: o.note || null, payment_method: o.payment_method, pin_length: o.pin_length || 4,
    created_at: o.created_at, updated_at: o.updated_at };
  if (includePin) out.delivery_pin = includePin;
  return out;
}
function getRestaurant(id) { return db.prepare('SELECT * FROM restaurants WHERE id = ?').get(id) || null; }
function getFoodOrder(id) { return db.prepare('SELECT * FROM food_orders WHERE id = ?').get(id) || null; }
function canAccessFoodOrder(user, o) {
  if (isAdmin(user)) return null;
  if (o.user_id === user.id) return null;
  const prof = getDriverProfileByUser(user.id);
  if (prof && o.driver_id === prof.id) return prof;
  throw forbidden('Not your food order');
}
const FOOD_NEXT = { placed: ['confirmed', 'cancelled'], confirmed: ['preparing', 'cancelled'],
  preparing: ['ready', 'cancelled'], ready: ['picked_up', 'cancelled'], picked_up: [] };
route('GET', '/restaurants', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = ['is_active = 1']; const vals = [];
  if (ctx.query.category) { where.push('category = ?'); vals.push(ctx.query.category); }
  if (ctx.query.q) { where.push('name LIKE ?'); vals.push('%' + ctx.query.q + '%'); }
  const total = db.prepare('SELECT COUNT(*) AS c FROM restaurants WHERE ' + where.join(' AND ')).get(...vals).c;
  const rows = db.prepare('SELECT * FROM restaurants WHERE ' + where.join(' AND ') + ' ORDER BY rating DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(restaurantOut), total, p) };
});
route('GET', '/restaurants/:id', 'required', (ctx) => {
  const r = getRestaurant(ctx.params.id);
  if (!r) throw notFound('Restaurant');
  const out = restaurantOut(r);
  out.menu = db.prepare('SELECT * FROM menu_items WHERE restaurant_id = ? AND is_available = 1 ORDER BY category, name').all(r.id).map(menuItemOut);
  return { status: 200, body: out };
});
route('GET', '/restaurants/:id/menu', 'required', (ctx) => {
  const r = getRestaurant(ctx.params.id);
  if (!r) throw notFound('Restaurant');
  const rows = db.prepare('SELECT * FROM menu_items WHERE restaurant_id = ? AND is_available = 1 ORDER BY category, name').all(r.id);
  return { status: 200, body: { data: rows.map(menuItemOut) } };
});
// Server-authoritative food delivery pricing: restaurant -> delivery address distance
// (maps interface, haversine fallback) x food_delivery_per_km_dzd. Never client-supplied.
async function foodDeliveryQuote(restaurant, dLat, dLng, addr, wilaya) {
  const hasR = restaurant.latitude != null && restaurant.longitude != null;
  const hasD = dLat != null && dLng != null;
  let km = null, source = 'default';
  if (hasR && hasD) {
    const d = await maps.routeDistanceForFare(
      { latitude: restaurant.latitude, longitude: restaurant.longitude, address_text: restaurant.address || restaurant.name },
      { latitude: Number(dLat), longitude: Number(dLng), address_text: addr || 'delivery' });
    if (d && d.distance_km != null) { km = round2(d.distance_km); source = d.source || 'maps'; }
  }
  const distanceKm = km != null ? km : DEFAULT_DELIVERY_KM;
  const c = getConfig(wilaya);
  return { distance_km: distanceKm, distance_unknown: km == null, source, per_km_dzd: c.food_delivery_per_km_dzd,
    base_dzd: c.food_delivery_fee_dzd, delivery_fee_dzd: estimateFoodDeliveryFee(distanceKm, wilaya), pricing_wilaya: c.pricing_wilaya || null };
}
route('POST', '/food-orders/estimate', 'required', async (ctx) => {
  const r = getRestaurant(ctx.body.restaurant_id);
  if (!r) throw notFound('Restaurant');
  const q = await foodDeliveryQuote(r, ctx.body.delivery_latitude ?? ctx.body.delivery_lat, ctx.body.delivery_longitude ?? ctx.body.delivery_lng, ctx.body.delivery_address, pickupWilaya(null, ctx.body));
  return { status: 200, body: { restaurant_id: r.id, currency: 'DZD', ...q } };
});
route('POST', '/food-orders', 'required', async (ctx) => {
  const b = ctx.body;
  if (typeof b.restaurant_id !== 'string' || !b.restaurant_id) throw badRequest('restaurant_id is required', { field: 'restaurant_id' });
  const r = getRestaurant(b.restaurant_id);
  if (!r) throw notFound('Restaurant');
  if (!r.is_active) throw conflict('Restaurant is not active');
  if (!Array.isArray(b.items) || b.items.length === 0) throw badRequest('items must be a non-empty array', { field: 'items' });
  if (b.items.length > 20) throw badRequest('items must contain at most 20 lines', { field: 'items' });
  const addr = (b.delivery_address || b.delivery_address_text || '').trim();
  if (!addr) throw badRequest('delivery_address is required', { field: 'delivery_address' });
  checkTextLen(addr, 500, 'delivery_address');
  checkTextLen(b.note, 500, 'note');
  if (b.payment_method !== undefined && b.payment_method !== 'cash') throw badRequest('Food orders are cash on delivery for now (payment_method must be cash)', { field: 'payment_method' });
  // Validate every line BEFORE writing anything: item exists, belongs to
  // this restaurant, is available, quantity 1-99. Prices always come from
  // the server menu — a client-supplied price is ignored.
  const lines = [];
  let itemsTotal = 0;
  for (const line of b.items) {
    if (!line || !line.menu_item_id) throw badRequest('each item needs menu_item_id', { field: 'items' });
    const q = Number(line.quantity);
    if (!Number.isInteger(q) || q < 1 || q > 99) throw badRequest('quantity must be an integer 1-99', { field: 'items' });
    const m = db.prepare('SELECT * FROM menu_items WHERE id = ?').get(line.menu_item_id);
    if (!m) throw notFound('Menu item ' + line.menu_item_id);
    if (m.restaurant_id !== r.id) throw badRequest('Menu item ' + m.name + ' does not belong to ' + r.name, { field: 'items' });
    if (!m.is_available) throw conflict('Menu item ' + m.name + ' is not available');
    lines.push({ menu: m, quantity: q });
    itemsTotal = round2(itemsTotal + round2(m.price_dzd * q));
  }
  const quote = await foodDeliveryQuote(r, b.delivery_latitude ?? b.delivery_lat, b.delivery_longitude ?? b.delivery_lng, addr, pickupWilaya(null, b));
  const deliveryFee = quote.delivery_fee_dzd; // server-priced: base + per-km; a client fee is ignored
  const total = round2(itemsTotal + deliveryFee);
  const P = await newDeliveryPin();
  const pin = P.pin;
  const id = uuid(), t = nowIso();
  withTransaction(db, () => {
    db.prepare(`INSERT INTO food_orders (id, user_id, restaurant_id, status, items_total_dzd, delivery_fee_dzd, total_dzd,
      delivery_address_text, delivery_lat, delivery_lng, note, delivery_pin_hash, payment_method, created_at, updated_at,
      pin_length, pin_expires_at, delivery_pin_enc)
      VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(
      id, ctx.user.id, r.id, 'placed', itemsTotal, deliveryFee, total, addr,
      b.delivery_latitude ?? b.delivery_lat ?? null, b.delivery_longitude ?? b.delivery_lng ?? null,
      b.note || null, P.hash, 'cash', t, t, P.length, P.expiresAt, P.enc);
    for (const line of lines) {
      db.prepare('INSERT INTO food_order_items (id, order_id, menu_item_id, name_snapshot, unit_price_dzd, quantity, created_at) VALUES (?,?,?,?,?,?,?)')
        .run(uuid(), id, line.menu.id, line.menu.name, line.menu.price_dzd, line.quantity, t);
    }
  });
  const o = getFoodOrder(id);
  notify(ctx.user.id, 'food_order_placed', 'Food order placed', 'Your order from ' + r.name + ' is placed. Total ' + total + ' DA.', { food_order_id: id });
  return { status: 201, body: foodOrderOut(o, pin), resourceId: id };
}, { idem: true });
route('GET', '/food-orders', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const prof = getDriverProfileByUser(ctx.user.id);
  // scope=queue (drivers/couriers only): unassigned orders awaiting a
  // courier, plus the caller's own assigned orders. Riders always see only
  // their own orders, whatever scope they ask for.
  const scope = ctx.query.scope || 'mine';
  let where = [], vals = [];
  if (prof && scope === 'queue') {
    where = ['(driver_id IS NULL AND status IN (\'placed\',\'confirmed\',\'preparing\',\'ready\')) OR driver_id = ?'];
    vals = [prof.id];
  } else {
    where = ['user_id = ?']; vals = [ctx.user.id];
    if (prof) { where = ['(user_id = ? OR driver_id = ?)']; vals = [ctx.user.id, prof.id]; }
  }
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  if (ctx.query.restaurant_id) { where.push('restaurant_id = ?'); vals.push(ctx.query.restaurant_id); }
  const w = ' WHERE ' + where.join(' AND ');
  const total = db.prepare('SELECT COUNT(*) AS c FROM food_orders' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM food_orders' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((o) => foodOrderOut(o)), total, p) };
});
route('GET', '/food-orders/:id', 'required', (ctx) => {
  const o = getFoodOrder(ctx.params.id);
  if (!o) throw notFound('Food order');
  canAccessFoodOrder(ctx.user, o);
  return { status: 200, body: foodOrderOut(o) };
});
route('POST', '/food-orders/:id/accept', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  // Approved + online courier/driver claims the order atomically; the claim
  // moves it placed -> confirmed. Riders cannot accept (no driver profile).
  requireApprovedOnlineDriver(profile);
  const o = getFoodOrder(ctx.params.id);
  if (!o) throw notFound('Food order');
  if (o.status !== 'placed') throw conflict('Food order cannot be accepted in status ' + o.status);
  const t = nowIso();
  const claimed = db.prepare("UPDATE food_orders SET driver_id = ?, status = 'confirmed', updated_at = ? WHERE id = ? AND status = 'placed' AND driver_id IS NULL").run(profile.id, t, o.id);
  if (claimed.changes !== 1) throw conflict('Food order was just taken by another courier');
  notify(o.user_id, 'food_order_accepted', 'Courier on the way', 'Your food order from ' + (getRestaurant(o.restaurant_id) || {}).name + ' was accepted.', { food_order_id: o.id });
  return { status: 200, body: foodOrderOut(getFoodOrder(o.id)) };
}, { idem: true });
route('PATCH', '/food-orders/:id/status', 'required', (ctx) => {
  const o = getFoodOrder(ctx.params.id);
  if (!o) throw notFound('Food order');
  const prof = canAccessFoodOrder(ctx.user, o);
  if (!isAdmin(ctx.user) && !(prof && o.driver_id === prof.id)) throw forbidden('Only the assigned courier can update this order');
  const next = ctx.body.status;
  if (next === 'delivered') throw badRequest("status 'delivered' is forbidden here — delivery is confirmed only with the PIN via POST /food-orders/:id/confirm-delivery", { field: 'status' });
  if (!FOOD_NEXT[o.status] || !FOOD_NEXT[o.status].includes(next)) throw conflict('Illegal food-order transition ' + o.status + ' -> ' + next);
  db.prepare('UPDATE food_orders SET status = ?, updated_at = ? WHERE id = ?').run(next, nowIso(), o.id);
  return { status: 200, body: foodOrderOut(getFoodOrder(o.id)) };
}, { idem: true });
route('POST', '/food-orders/:id/confirm-delivery', 'required', async (ctx) => {
  const o = getFoodOrder(ctx.params.id);
  if (!o) throw notFound('Food order');
  const prof = canAccessFoodOrder(ctx.user, o);
  if (!isAdmin(ctx.user) && !(prof && o.driver_id === prof.id)) throw forbidden('Only the assigned courier can confirm delivery');
  throwForPinResult(await checkDeliveryPin('food', o, ctx.body.pin, ctx.user.id, 'online'), o);
  const t = nowIso();
  withTransaction(db, () => {
    markPinUsed('food', o, ctx.body.pin, t);
    // The courier's income is the delivery fee only (food itself is paid to the restaurant).
    if (o.driver_id) commissionEngine.accrueCommission(db, { driverProfileId: o.driver_id, sourceType: 'food_order', sourceId: o.id, grossDzd: o.delivery_fee_dzd, at: t });
    if (pinNeedsRehash(o.delivery_pin_hash)) {
      db.prepare('UPDATE food_orders SET delivery_pin_hash = ? WHERE id = ?').run(pinHash(String(ctx.body.pin)), o.id);
    }
  });
  recordPinEvent('food', o.id, ctx.user.id, 'verified', 'online');
  audit(ctx.user.id, ctx.user.role, 'food_delivered_pin', 'food_order', o.id, {});
  notify(o.user_id, 'food_order_delivered', 'Order delivered', 'Your food order was delivered. Enjoy!', { food_order_id: o.id });
  return { status: 200, body: foodOrderOut(getFoodOrder(o.id)) };
}, { idem: true });
route('POST', '/food-orders/:id/cancel', 'required', (ctx) => {
  const o = getFoodOrder(ctx.params.id);
  if (!o) throw notFound('Food order');
  canAccessFoodOrder(ctx.user, o);
  if (['delivered', 'cancelled'].includes(o.status)) throw conflict('Food order is already ' + o.status);
  db.prepare("UPDATE food_orders SET status = 'cancelled', updated_at = ? WHERE id = ?").run(nowIso(), o.id);
  return { status: 200, body: foodOrderOut(getFoodOrder(o.id)) };
}, { idem: true });

// ----------------------------------------------------------------- Payments
// Resolve the driver user id behind a payment's reference (ride/parcel/
// goods delivery), or null when no driver is assigned yet. Shared by the
// ledger posting and the webhook refund reversal.
function driverUserIdForPayment(payment) {
  let driverUserId = null;
  if (payment.reference_type === 'ride') {
    const ride = db.prepare('SELECT driver_id FROM rides WHERE id = ?').get(payment.reference_id);
    if (ride && ride.driver_id) driverUserId = getDriverProfile(ride.driver_id).user_id;
  } else if (payment.reference_type === 'parcel') {
    const parcel = db.prepare('SELECT driver_id FROM parcels WHERE id = ?').get(payment.reference_id);
    if (parcel && parcel.driver_id) driverUserId = getDriverProfile(parcel.driver_id).user_id;
  } else if (payment.reference_type === 'goods_delivery') {
    const goods = db.prepare('SELECT driver_id FROM goods_deliveries WHERE id = ?').get(payment.reference_id);
    if (goods && goods.driver_id) driverUserId = getDriverProfile(goods.driver_id).user_id;
  }
  return driverUserId;
}
function postPaymentLedger(payment) {
  // B10: the whole ledger posting (payer debit + driver net + commission) is
  // one transaction — a partial ledger must never be left behind.
  withTransaction(db, () => postPaymentLedgerTx(payment));
}
// Transaction-body form of postPaymentLedger (no BEGIN of its own), so a
// caller that also flips the payment status can do both atomically —
// Phase 8 (P6): the webhook and admin-confirm paths used to UPDATE the
// status first and post the ledger after, so a ledger failure left a
// payment marked paid with no ledger rows.
function postPaymentLedgerTx(payment) {
  const t = nowIso();
  const cfg = getConfig();
  // Wallet V3: a RIDE carries no percentage commission any more (the flat fee is taken from the driver's prepaid wallet at completion).
  // Parcels / goods keep the old percentage path (switched-off features, code kept compiling).
  const commission = payment.reference_type === 'ride' ? 0 : round2(payment.amount_dzd * cfg.commission_rate);
  const kind = payment.reference_type === 'ride' ? 'ride_fare' : 'parcel_fee';
  db.prepare('INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at) VALUES (?,?,?,?,?,?,?,?)')
    .run(uuid(), payment.payer_id, kind, -payment.amount_dzd, 'DZD', payment.id, 'Payment ' + payment.amount_dzd + ' DA', t);
  const driverUserId = driverUserIdForPayment(payment);
  if (driverUserId) {
    db.prepare('INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(uuid(), driverUserId, kind, round2(payment.amount_dzd - commission), 'DZD', payment.id, commission ? 'Net earning (after commission)' : 'Earning', t);
    if (commission) db.prepare('INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(uuid(), driverUserId, 'commission', -commission, 'DZD', payment.id, 'Commission ' + Math.round(cfg.commission_rate * 100) + '%', t);
  }
}
// Refund reversal (Phase 7, webhook): mirrors postPaymentLedger with
// opposite signs so the payment's ledger nets to zero — payer +amount
// kind=refund, driver -(amount-commission) kind=ride_fare/parcel_fee,
// driver +commission kind=commission. Status flip + reversal post in ONE
// transaction. Only call when the payment is currently paid (there is a
// ledger to reverse); a refunded-while-pending payment posts nothing.
function postRefundLedger(payment) {
  withTransaction(db, () => {
    const t = nowIso();
    const cfg = getConfig();
    const commission = payment.reference_type === 'ride' ? 0 : round2(payment.amount_dzd * cfg.commission_rate); // wallet V3: no percentage on rides
    const kind = payment.reference_type === 'ride' ? 'ride_fare' : 'parcel_fee';
    db.prepare('INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(uuid(), payment.payer_id, 'refund', payment.amount_dzd, 'DZD', payment.id, 'Refund ' + payment.amount_dzd + ' DA (via payment webhook)', t);
    const driverUserId = driverUserIdForPayment(payment);
    if (driverUserId) {
      db.prepare('INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at) VALUES (?,?,?,?,?,?,?,?)')
        .run(uuid(), driverUserId, kind, -round2(payment.amount_dzd - commission), 'DZD', payment.id, 'Refund reversal (net earning)', t);
      if (commission) db.prepare('INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at) VALUES (?,?,?,?,?,?,?,?)')
        .run(uuid(), driverUserId, 'commission', commission, 'DZD', payment.id, 'Refund reversal (commission)', t);
    }
    db.prepare("UPDATE payments SET status = 'refunded', updated_at = ? WHERE id = ?").run(t, payment.id);
  });
}
route('POST', '/payments', 'required', (ctx) => {
  const b = ctx.body;
  if (!b.reference_type || !['ride', 'parcel', 'goods_delivery'].includes(b.reference_type)) throw badRequest('reference_type must be ride, parcel or goods_delivery');
  if (!b.reference_id) throw badRequest('reference_id is required');
  const amount = Number(b.amount_dzd);
  if (!(amount > 0)) throw badRequest('amount_dzd must be > 0');
  if (!b.method || !['cash', 'digital'].includes(b.method)) throw badRequest('method must be cash or digital');
  if (b.method === 'digital') {
    if (getUser(ctx.user.id).is_tester) throw new ApiError(403, 'TESTER_NO_REAL_PAYMENTS', 'Tester accounts cannot make digital payments');
    const pc = payments.getPaymentsConfig();
    if (pc.provider === 'http' && !pc.configured) throw new ApiError(501, 'PAYMENTS_NOT_CONFIGURED', 'Digital payments are not configured on this server (see /config/capabilities)');
  }
  // Validate the reference: it must exist, belong to the payer, and the
  // amount must equal its fare/price. No duplicate payment per reference.
  let expected = null, ownerId = null;
  if (b.reference_type === 'ride') {
    const ref = db.prepare('SELECT * FROM rides WHERE id = ?').get(b.reference_id);
    if (!ref) throw notFound('Ride');
    expected = ref.fare_dzd; ownerId = ref.rider_id;
  } else if (b.reference_type === 'parcel') {
    const ref = db.prepare('SELECT * FROM parcels WHERE id = ?').get(b.reference_id);
    if (!ref) throw notFound('Parcel');
    expected = ref.price_dzd; ownerId = ref.sender_id;
  } else {
    const ref = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(b.reference_id);
    if (!ref) throw notFound('Goods delivery');
    expected = ref.fare_dzd; ownerId = ref.sender_id;
  }
  if (ownerId !== ctx.user.id) throw forbidden('Only the owner of this ride/parcel/delivery can pay for it');
  if (round2(amount) !== round2(expected)) throw badRequest('amount_dzd must equal the ' + b.reference_type + ' amount (' + expected + ' DZD)', { field: 'amount_dzd' });
  const dup = db.prepare('SELECT 1 FROM payments WHERE reference_type = ? AND reference_id = ? AND status IN (?, ?)').get(b.reference_type, b.reference_id, 'pending', 'paid');
  if (dup) throw conflict('A payment already exists for this ' + b.reference_type);
  // DIGITAL PAYMENTS (Phase 5): with PAYMENTS_PROVIDER=manual (default) no
  // provider is integrated, so no real charge happens. A digital payment is
  // recorded as pending and can only complete via POST
  // /admin/payments/:id/confirm, where an admin confirms after verifying
  // the transfer off-system. With PAYMENTS_PROVIDER=http, a checkout is
  // created with the provider (fire-and-forget — the response cannot await
  // it); the checkout_url / provider_reference land on the row when the
  // provider answers, and the client polls GET /payments/:id for them.
  // The webhook (POST /payments/webhook) is the authoritative completion
  // signal; a redirect to a success URL is never proof of payment.
  const id = uuid(), t = nowIso();
  db.prepare('INSERT INTO payments (id, reference_type, reference_id, payer_id, amount_dzd, currency, method, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)')
    .run(id, b.reference_type, b.reference_id, ctx.user.id, round2(amount), 'DZD', b.method, 'pending', t, t);
  if (b.method === 'digital') {
    payments.createPaymentIntent({ paymentId: id, amountDzd: round2(amount), referenceType: b.reference_type })
      .then((r) => {
        if (r.status === 'created') {
          db.prepare('UPDATE payments SET provider_reference = ?, checkout_url = ?, updated_at = ? WHERE id = ?')
            .run(r.provider_reference || null, r.checkout_url || null, nowIso(), id);
        } else if (r.status === 'failed' || r.status === 'not_configured') {
          console.error('[payments] checkout creation failed for payment ' + id + ' (' + r.status + '): ' + (r.error || ''));
        }
      })
      .catch((e) => console.error('[payments] checkout creation failed for payment ' + id + ': ' + (e && e.message ? e.message : e)));
  }
  return { status: 201, body: paymentOut(db.prepare('SELECT * FROM payments WHERE id = ?').get(id)), resourceId: id };
}, { idem: true });
route('GET', '/payments', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const total = db.prepare('SELECT COUNT(*) AS c FROM transactions WHERE user_id = ?').get(ctx.user.id).c;
  const rows = db.prepare('SELECT * FROM transactions WHERE user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?').all(ctx.user.id, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((x) => ({ id: x.id, user_id: ctx.user.id, kind: x.kind, amount_dzd: x.amount_dzd, currency: x.currency, payment_id: x.payment_id || null, description: x.description || null, created_at: x.created_at })), total, p) };
});
route('GET', '/payments/:paymentId', 'required', (ctx) => {
  const p = db.prepare('SELECT * FROM payments WHERE id = ?').get(ctx.params.paymentId);
  if (!p) throw notFound('Payment');
  canAccessPayment(ctx.user, p);
  return { status: 200, body: paymentOut(p) };
});
route('GET', '/payments/:paymentId/receipt', 'required', (ctx) => {
  const p = db.prepare('SELECT * FROM payments WHERE id = ?').get(ctx.params.paymentId);
  if (!p) throw notFound('Payment');
  canAccessPayment(ctx.user, p);
  // Receipt number is derived from the payment id (unique per payment),
  // not from a global row count that collides across payments.
  return { status: 200, body: { receipt_number: 'KHJ-' + p.id.replace(/-/g, '').slice(0, 12).toUpperCase(), payment: paymentOut(p), issued_at: nowIso() } };
});
// The payment row of a ride (auto-created when the trip completes), so a client resumes/verifies it instead of POST /payments (always 409 once
// completed). Same access rule as GET /payments/:id: the payer, the ride's assigned driver, or staff; anyone else 403.
route('GET', '/rides/:rideId/payment', 'required', (ctx) => {
  const p = db.prepare("SELECT * FROM payments WHERE reference_type = 'ride' AND reference_id = ? ORDER BY created_at DESC LIMIT 1").get(ctx.params.rideId);
  if (!p) throw notFound('Payment');
  canAccessPayment(ctx.user, p);
  return { status: 200, body: paymentOut(p) };
});
route('POST', '/payments/:paymentId/confirm-cash', 'required', (ctx) => {
  const p = db.prepare('SELECT * FROM payments WHERE id = ?').get(ctx.params.paymentId);
  if (!p) throw notFound('Payment');
  // Only a party to the underlying trip/parcel/delivery (payer or assigned
  // driver) may confirm cash receipt — not any authenticated user.
  canAccessPayment(ctx.user, p);
  if (p.status === 'paid') throw conflict('Payment is already paid');
  if (p.method !== 'cash') throw conflict('Only cash payments can be confirmed with confirm-cash');
  db.prepare("UPDATE payments SET status = 'paid', cash_confirmed_at = ?, updated_at = ? WHERE id = ?").run(nowIso(), nowIso(), p.id);
  postPaymentLedger(db.prepare('SELECT * FROM payments WHERE id = ?').get(p.id));
  return { status: 200, body: paymentOut(db.prepare('SELECT * FROM payments WHERE id = ?').get(p.id)) };
}, { idem: true });

// Phase 5 — payment-provider webhook (server-to-server). This is the ONLY
// provider-driven way a digital payment becomes `paid` without a super_admin.
// Trust rules, in order:
//   1. PAYMENTS_WEBHOOK_SECRET must be set; without it the endpoint refuses
//      everything with 503 (unsigned webhooks are never trusted).
//   2. The signature header (X-Payment-Signature) must verify against the
//      RAW request body with HMAC-SHA256 (see payments.js). A bad signature
//      is 401. Redirects to a success URL are never proof of payment.
//   3. The status is classified into paid / failed / pending / refunded.
//      paid completes a pending digital payment and posts the ledger
//      (exactly once — replays return already_paid). failed marks a pending
//      payment failed (no ledger). pending changes nothing (still_pending).
//      refunded after paid posts a ledger reversal in one transaction so
//      the payment nets to zero; refunded while pending just marks it
//      refunded with no ledger. Refunded/failed payments are terminal: a
//      late paid event never flips them back. Unknown references are
//      acknowledged (200, received:false) so the provider stops retrying
//      a meaningless event; unrecognised statuses likewise.
// The endpoint is unauthenticated by design (providers cannot log in as a
// KHERJA user) — the signature IS the authentication.
route('POST', '/payments/webhook', 'none', (ctx) => {
  const cfg = payments.getPaymentsConfig();
  if (!cfg.webhookConfigured) {
    throw new ApiError(503, 'WEBHOOK_NOT_CONFIGURED', 'Payment webhooks are not configured: set PAYMENTS_WEBHOOK_SECRET (see backend/server/.env.example)');
  }
  const signature = ctx.req.headers['x-payment-signature'] || ctx.req.headers['signature'] || '';
  const rawBody = ctx.rawBody || '';
  const secret = (process.env.PAYMENTS_WEBHOOK_SECRET || '').trim();
  if (!payments.verifyWebhookSignature(rawBody, signature, secret)) {
    throw new ApiError(401, 'INVALID_WEBHOOK_SIGNATURE', 'Webhook signature verification failed');
  }
  const b = ctx.body || {};
  const providerRef = b.provider_reference || b.providerReference || b.order_id || b.checkout_id || b.id || null;
  const statusRaw = String(b.status || b.state || b.payment_status || '').toLowerCase();
  const isPaid = ['paid', 'success', 'succeeded', 'completed'].includes(statusRaw);
  const isFailed = ['failed', 'cancelled', 'canceled'].includes(statusRaw);
  const isRefunded = ['refunded', 'chargeback'].includes(statusRaw);
  const isPending = ['pending', 'processing'].includes(statusRaw);
  if (!providerRef) return { status: 200, body: { received: false, reason: 'no provider_reference in webhook body' } };
  if (!isPaid && !isFailed && !isRefunded && !isPending) return { status: 200, body: { received: false, reason: 'status is not a recognised payment status: ' + (statusRaw || '(missing)') } };
  const p = db.prepare("SELECT * FROM payments WHERE provider_reference = ? AND method = 'digital'").get(String(providerRef));
  if (!p) return { status: 200, body: { received: false, reason: 'no digital payment with that provider_reference' } };
  // Terminal states never flip back: a refunded or failed payment stays
  // refunded/failed even if a late paid event arrives (out-of-order
  // delivery), and no ledger is ever posted for it again.
  if (p.status === 'refunded') return { status: 200, body: { received: true, already_refunded: true, payment_id: p.id } };
  if (p.status === 'failed') return { status: 200, body: { received: true, already_failed: true, payment_id: p.id } };
  if (p.status === 'paid') {
    if (isPaid) return { status: 200, body: { received: true, already_paid: true, payment_id: p.id } };
    if (isRefunded) {
      postRefundLedger(p);
      audit(null, 'system', 'payment_refunded_via_webhook', 'payment', p.id, { provider_reference: String(providerRef) });
      return { status: 200, body: { received: true, payment_id: p.id } };
    }
    // failed / pending events for an already-paid payment change nothing
    // and never post ledger.
    return { status: 200, body: { received: true, already_paid: true, payment_id: p.id } };
  }
  // p.status === 'pending' from here on.
  if (isPaid) {
    const now = nowIso();
    // Phase 8 (P6): status flip + ledger post in ONE transaction — a
    // ledger failure must not leave a payment marked paid with no ledger.
    withTransaction(db, () => {
      db.prepare("UPDATE payments SET status = 'paid', updated_at = ? WHERE id = ?").run(now, p.id);
      postPaymentLedgerTx(db.prepare('SELECT * FROM payments WHERE id = ?').get(p.id));
    });
    audit(null, 'system', 'payment_confirmed_via_webhook', 'payment', p.id, { provider_reference: String(providerRef) });
    return { status: 200, body: { received: true, payment_id: p.id } };
  }
  if (isFailed) {
    db.prepare("UPDATE payments SET status = 'failed', updated_at = ? WHERE id = ?").run(nowIso(), p.id);
    audit(null, 'system', 'payment_failed_via_webhook', 'payment', p.id, { provider_reference: String(providerRef) });
    return { status: 200, body: { received: true, payment_id: p.id } };
  }
  if (isRefunded) {
    // Out-of-order refund (before any paid event): mark refunded, post NO
    // ledger — there is nothing to reverse. A later paid event hits the
    // already_refunded guard above and cannot resurrect it.
    db.prepare("UPDATE payments SET status = 'refunded', updated_at = ? WHERE id = ?").run(nowIso(), p.id);
    audit(null, 'system', 'payment_refunded_via_webhook', 'payment', p.id, { provider_reference: String(providerRef), out_of_order: true });
    return { status: 200, body: { received: true, payment_id: p.id } };
  }
  // Pending event: no state change, no ledger.
  return { status: 200, body: { received: true, still_pending: true, payment_id: p.id } };
});

// ------------------------------------------------------------------ Ratings
route('POST', '/ratings', 'required', (ctx) => {
  const b = ctx.body;
  if (!b.target_type || !['trip', 'parcel', 'driver', 'rider'].includes(b.target_type)) throw badRequest('target_type must be trip, parcel, driver or rider');
  if (!b.target_id) throw badRequest('target_id is required');
  const stars = Number(b.stars);
  if (!Number.isInteger(stars) || stars < 1 || stars > 5) throw badRequest('stars must be an integer 1-5');
  if (b.comment && String(b.comment).length > 500) throw badRequest('comment must be at most 500 characters');
  // Validate the target exists AND the rater actually participated in it.
  // target_id for 'driver' may be a driver_profile id or a driver user id;
  // it is resolved to the driver user id for the aggregates.
  let targetUserId = null;
  if (b.target_type === 'trip') {
    const trip = db.prepare('SELECT * FROM trips WHERE id = ?').get(b.target_id);
    if (!trip) throw notFound('Trip');
    if (trip.status !== 'completed') throw conflict('Only completed trips can be rated');
    if (trip.rider_id !== ctx.user.id && driverUserIdOfRide(db.prepare('SELECT * FROM rides WHERE id = ?').get(trip.ride_id)) !== ctx.user.id) throw forbidden('You did not participate in this trip');
    targetUserId = ctx.user.id === trip.rider_id ? driverUserIdOfRide(db.prepare('SELECT * FROM rides WHERE id = ?').get(trip.ride_id)) : trip.rider_id;
  } else if (b.target_type === 'parcel') {
    const parcel = db.prepare('SELECT * FROM parcels WHERE id = ?').get(b.target_id);
    if (!parcel) throw notFound('Parcel');
    if (parcel.status !== 'delivered') throw conflict('Only delivered parcels can be rated');
    if (parcel.sender_id !== ctx.user.id && driverUserIdOfParcel(parcel) !== ctx.user.id) throw forbidden('You did not participate in this parcel delivery');
    targetUserId = ctx.user.id === parcel.sender_id ? driverUserIdOfParcel(parcel) : parcel.sender_id;
  } else if (b.target_type === 'driver') {
    const byProfile = getDriverProfile(b.target_id);
    const byUser = byProfile ? getUser(byProfile.user_id) : getUser(b.target_id);
    if (!byUser) throw notFound('Driver');
    const prof = byProfile || getDriverProfileByUser(byUser.id);
    if (!prof) throw notFound('Driver');
    targetUserId = byUser.id;
    const shared = db.prepare('SELECT 1 FROM trips WHERE rider_id = ? AND driver_id = ? AND status = ? UNION SELECT 1 FROM parcels WHERE sender_id = ? AND driver_id = ? AND status = ?')
      .get(ctx.user.id, prof.id, 'completed', ctx.user.id, prof.id, 'delivered');
    if (!shared) throw forbidden('You can only rate a driver you rode with or received a parcel from');
  } else { // rider
    const target = getUser(b.target_id);
    if (!target) throw notFound('Rider');
    targetUserId = target.id;
    const shared = db.prepare('SELECT 1 FROM trips t JOIN driver_profiles dp ON dp.id = t.driver_id WHERE t.rider_id = ? AND dp.user_id = ? AND t.status = ? UNION SELECT 1 FROM parcels WHERE sender_id = ? AND driver_id IN (SELECT id FROM driver_profiles WHERE user_id = ?) AND status = ?')
      .get(target.id, ctx.user.id, 'completed', target.id, ctx.user.id, 'delivered');
    if (!shared) throw forbidden('You can only rate a rider you drove for or delivered to');
  }
  if (!targetUserId) throw badRequest('Could not resolve the rating target');
  if (targetUserId === ctx.user.id) throw badRequest('You cannot rate yourself');
  const id = uuid(), t = nowIso();
  try {
    db.prepare('INSERT INTO ratings (id, rater_id, target_type, target_id, stars, comment, created_at) VALUES (?,?,?,?,?,?,?)')
      .run(id, ctx.user.id, b.target_type, b.target_id, stars, b.comment || null, t);
  } catch (e) { if (String(e.message).includes('UNIQUE')) throw conflict('You already rated this target'); console.error('[kherja] ratings insert failed (non-UNIQUE):', e.message, e.stack || ''); throw new ApiError(500, 'INTERNAL_ERROR', 'Internal error'); }
  // Update BOTH aggregates: the user's row and, for drivers, the profile row.
  // Ratings are stored under the target as given, but the aggregate counts
  // every rating whose target resolves to that user (driver profile id or
  // user id, trip, or parcel involving them).
  const userRatings = db.prepare(`SELECT stars FROM ratings WHERE
    (target_type = 'driver' AND (target_id = ? OR target_id IN (SELECT id FROM driver_profiles WHERE user_id = ?)))
    OR (target_type = 'rider' AND target_id = ?)
    OR (target_type = 'trip' AND target_id IN (SELECT id FROM trips WHERE rider_id = ? OR driver_id IN (SELECT id FROM driver_profiles WHERE user_id = ?)))
    OR (target_type = 'parcel' AND target_id IN (SELECT id FROM parcels WHERE sender_id = ? OR driver_id IN (SELECT id FROM driver_profiles WHERE user_id = ?)))`)
    .all(targetUserId, targetUserId, targetUserId, targetUserId, targetUserId, targetUserId, targetUserId);
  const avg = userRatings.length ? round2(userRatings.reduce((a, r) => a + r.stars, 0) / userRatings.length) : 0;
  db.prepare('UPDATE users SET average_rating = ?, ratings_count = ? WHERE id = ?').run(avg, userRatings.length, targetUserId);
  const prof = getDriverProfileByUser(targetUserId);
  if (prof) db.prepare('UPDATE driver_profiles SET average_rating = ?, ratings_count = ? WHERE id = ?').run(avg, userRatings.length, prof.id);
  const r = db.prepare('SELECT * FROM ratings WHERE id = ?').get(id);
  return { status: 201, body: { id: r.id, rater_id: r.rater_id, target_type: r.target_type, target_id: r.target_id, stars: r.stars, comment: r.comment || null, created_at: r.created_at }, resourceId: id };
}, { idem: true });
route('GET', '/ratings', 'required', (ctx) => {
  if (!ctx.query.target_type || !ctx.query.target_id) throw badRequest('target_type and target_id query params are required');
  const p = parsePagination(ctx.query);
  // mine=true: only the caller's own ratings ("did I already rate this trip?" without reading other people's ratings).
  const mine = ctx.query.mine === 'true';
  const extra = mine ? ' AND rater_id = ?' : '';
  const qv = mine ? [ctx.query.target_type, ctx.query.target_id, ctx.user.id] : [ctx.query.target_type, ctx.query.target_id];
  const total = db.prepare('SELECT COUNT(*) AS c FROM ratings WHERE target_type = ? AND target_id = ?' + extra).get(...qv).c;
  const avg = db.prepare('SELECT AVG(stars) AS a FROM ratings WHERE target_type = ? AND target_id = ?' + extra).get(...qv).a;
  const rows = db.prepare('SELECT * FROM ratings WHERE target_type = ? AND target_id = ?' + extra + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...qv, p.page_size, p.offset);
  return { status: 200, body: { data: rows.map((r) => ({ id: r.id, rater_id: r.rater_id, target_type: r.target_type, target_id: r.target_id, stars: r.stars, comment: r.comment || null, created_at: r.created_at })), average_stars: avg == null ? null : round2(avg), page: p.page, page_size: p.page_size, total } };
});

// ------------------------------------------------------------ Notifications
route('GET', '/notifications', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const unreadOnly = ctx.query.unread_only === 'true';
  const where = ['user_id = ?']; const vals = [ctx.user.id];
  if (unreadOnly) where.push('read_at IS NULL');
  const total = db.prepare('SELECT COUNT(*) AS c FROM notifications WHERE ' + where.join(' AND ')).get(...vals).c;
  const unread = db.prepare('SELECT COUNT(*) AS c FROM notifications WHERE user_id = ? AND read_at IS NULL').get(ctx.user.id).c;
  const rows = db.prepare('SELECT * FROM notifications WHERE ' + where.join(' AND ') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: { data: rows.map((n) => ({ id: n.id, user_id: n.user_id, type: n.type, title: n.title, body: n.body, data: n.data ? JSON.parse(n.data) : null, read_at: n.read_at || null, created_at: n.created_at })), unread_count: unread, page: p.page, page_size: p.page_size, total } };
});
route('POST', '/notifications/devices', 'required', (ctx) => {
  const b = ctx.body;
  if (!b.platform || !['ios', 'android'].includes(b.platform)) throw badRequest('platform must be ios or android');
  if (!b.token) throw badRequest('token is required');
  const t = nowIso();
  const existing = db.prepare('SELECT * FROM push_devices WHERE user_id = ? AND platform = ? AND token = ?').get(ctx.user.id, b.platform, b.token);
  if (existing) {
    // Upsert: re-registering the same device returns 200, not a new 201.
    db.prepare('UPDATE push_devices SET app_version = ?, updated_at = ? WHERE id = ?').run(b.app_version || existing.app_version, t, existing.id);
    return { status: 200, body: { device_id: existing.id }, resourceId: existing.id };
  }
  const id = uuid();
  db.prepare('INSERT INTO push_devices (id, user_id, platform, token, app_version, created_at, updated_at) VALUES (?,?,?,?,?,?,?)')
    .run(id, ctx.user.id, b.platform, b.token, b.app_version || null, t, t);
  const row = db.prepare('SELECT * FROM push_devices WHERE id = ?').get(id);
  return { status: 201, body: { device_id: row.id }, resourceId: row.id };
});
route('DELETE', '/notifications/devices', 'required', (ctx) => {
  // Phase 7: clients deregister a device token on logout so it stops
  // receiving pushes (server-side only — client calls are a follow-up).
  if (!ctx.body.token) throw badRequest('token is required', { field: 'token' });
  const r = db.prepare('DELETE FROM push_devices WHERE user_id = ? AND token = ?').run(ctx.user.id, ctx.body.token);
  return { status: 200, body: { deleted: r.changes } };
});
route('POST', '/notifications/:notificationId/read', 'required', (ctx) => {
  const n = db.prepare('SELECT * FROM notifications WHERE id = ? AND user_id = ?').get(ctx.params.notificationId, ctx.user.id);
  if (!n) throw notFound('Notification');
  db.prepare('UPDATE notifications SET read_at = ? WHERE id = ?').run(nowIso(), n.id);
  return { status: 204, body: null };
});

// ------------------------------------------------------------------ Support
route('POST', '/support/tickets', 'required', (ctx) => {
  const b = ctx.body;
  if (!b.subject || !b.category || !['ride', 'parcel', 'payment', 'account', 'driver', 'other'].includes(b.category)) throw badRequest('subject and a valid category are required');
  if (!b.message) throw badRequest('message is required');
  checkTextLen(b.subject, 200, 'subject');
  checkTextLen(b.message, 5000, 'message');
  const id = uuid(), t = nowIso();
  withTransaction(db, () => {
    db.prepare('INSERT INTO support_tickets (id, user_id, subject, category, status, reference_id, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(id, ctx.user.id, b.subject, b.category, 'open', b.reference_id || null, t, t);
    db.prepare('INSERT INTO support_messages (id, ticket_id, author, message, created_at) VALUES (?,?,?,?,?)')
      .run(uuid(), id, 'user', b.message, t);
  });
  return { status: 201, body: ticketOut(db.prepare('SELECT * FROM support_tickets WHERE id = ?').get(id)), resourceId: id };
}, { idem: true });
route('GET', '/support/tickets', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = ['user_id = ?']; const vals = [ctx.user.id];
  if (ctx.query.status) {
    if (!['open', 'in_progress', 'resolved', 'closed'].includes(ctx.query.status)) throw badRequest('status must be open, in_progress, resolved or closed');
    where.push('status = ?'); vals.push(ctx.query.status);
  }
  const total = db.prepare('SELECT COUNT(*) AS c FROM support_tickets WHERE ' + where.join(' AND ')).get(...vals).c;
  const rows = db.prepare('SELECT * FROM support_tickets WHERE ' + where.join(' AND ') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(ticketOut), total, p) };
});
route('GET', '/support/tickets/:ticketId', 'required', (ctx) => {
  const t = db.prepare('SELECT * FROM support_tickets WHERE id = ?').get(ctx.params.ticketId);
  if (!t) throw notFound('Ticket');
  if (t.user_id !== ctx.user.id && !isAdminUser(ctx.user)) throw forbidden('Not your ticket');
  return { status: 200, body: ticketOut(t) };
});
route('POST', '/support/tickets/:ticketId/reply', 'required', (ctx) => {
  const t = db.prepare('SELECT * FROM support_tickets WHERE id = ?').get(ctx.params.ticketId);
  if (!t) throw notFound('Ticket');
  if (t.user_id !== ctx.user.id) throw forbidden('Not your ticket');
  if (t.status === 'closed') throw conflict('Ticket is closed');
  if (!ctx.body.message) throw badRequest('message is required');
  checkTextLen(ctx.body.message, 5000, 'message');
  const now = nowIso();
  db.prepare('INSERT INTO support_messages (id, ticket_id, author, message, created_at) VALUES (?,?,?,?,?)').run(uuid(), t.id, 'user', ctx.body.message, now);
  db.prepare('UPDATE support_tickets SET updated_at = ? WHERE id = ?').run(now, t.id);
  return { status: 200, body: ticketOut(db.prepare('SELECT * FROM support_tickets WHERE id = ?').get(t.id)) };
});
route('POST', '/support/tickets/:ticketId/close', 'required', (ctx) => {
  const t = db.prepare('SELECT * FROM support_tickets WHERE id = ?').get(ctx.params.ticketId);
  if (!t) throw notFound('Ticket');
  if (t.user_id !== ctx.user.id) throw forbidden('Not your ticket');
  if (t.status === 'closed') throw conflict('Ticket is already closed');
  const now = nowIso();
  db.prepare("UPDATE support_tickets SET status = 'closed', updated_at = ? WHERE id = ?").run(now, t.id);
  return { status: 200, body: ticketOut(db.prepare('SELECT * FROM support_tickets WHERE id = ?').get(t.id)) };
});

// ---------------------------------------------------------------- BUBU agent
// Rule-based, offline agent (see bubu.js). No external LLM call: the reply
// is computed from the message plus real DB reads. Both the user message and
// BUBU's reply are stored in bubu_chats. History is returned oldest-first
// (chat display order): the most recent `limit` messages, then reversed.
route('POST', '/bubu/chat', 'required', (ctx) => {
  const b = ctx.body;
  if (typeof b.message !== 'string' || !b.message.trim() || b.message.length > 1000) {
    throw badRequest('message must be a non-empty string of at most 1000 characters', { field: 'message' });
  }
  if (b.language !== undefined && !['ar', 'dz', 'fr', 'en'].includes(b.language)) {
    throw badRequest('language must be ar, dz, fr or en', { field: 'language' });
  }
  if (b.ride_id !== undefined && b.ride_id !== null && !isUuid(b.ride_id)) throw badRequest('ride_id must be a UUID', { field: 'ride_id' });
  if (b.parcel_id !== undefined && b.parcel_id !== null && !isUuid(b.parcel_id)) throw badRequest('parcel_id must be a UUID', { field: 'parcel_id' });
  // Phase 4 — BUBU rate limit is enforced HERE at the HTTP layer as a real
  // 429 (code RATE_LIMITED, retry_after_seconds in details), not as a
  // 200-with-a-flag. This is the single gate: answerBubu no longer checks
  // the limit itself, so one message consumes exactly one allowance.
  const bh = rlTake('bubu:' + ctx.user.id, 60 * 1000); // durable (DB-backed) per-user per-minute limit
  const rl = bh.hits > BUBU_RATE_LIMIT_PER_MINUTE ? { limited: true, retryAfterSeconds: bh.retry } : { limited: false, retryAfterSeconds: 0 };
  if (rl.limited) throw new ApiError(429, 'RATE_LIMITED', 'Too many BUBU messages; try again in ' + rl.retryAfterSeconds + 's', { retry_after_seconds: rl.retryAfterSeconds });
  // B10: the support-ticket rows answerBubu may create plus the two chat
  // rows commit atomically — a failed chat write never leaves a stray ticket.
  const result = withTransaction(db, () => {
    const res = answerBubu(db, ctx.user, { message: b.message.trim(), language: b.language, ride_id: b.ride_id || null, parcel_id: b.parcel_id || null });
    const t = nowIso();
    const intent = res.intents[0] || null;
    db.prepare('INSERT INTO bubu_chats (id, user_id, role, message, language, intent, ticket_id, created_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(uuid(), ctx.user.id, 'user', b.message.trim(), res.language, intent, res.ticket_id || null, t);
    db.prepare('INSERT INTO bubu_chats (id, user_id, role, message, language, intent, ticket_id, created_at) VALUES (?,?,?,?,?,?,?,?)')
      .run(uuid(), ctx.user.id, 'bubu', res.reply, res.language, intent, res.ticket_id || null, t);
    return res;
  });
  return { status: 200, body: result };
}, { idem: true });
route('GET', '/bubu/chat/history', 'required', (ctx) => {
  let limit = parseInt(ctx.query.limit || '50', 10);
  if (!Number.isFinite(limit) || limit < 1) limit = 50;
  if (limit > 200) limit = 200;
  const rows = db.prepare('SELECT * FROM bubu_chats WHERE user_id = ? ORDER BY created_at DESC, rowid DESC LIMIT ?').all(ctx.user.id, limit);
  rows.reverse(); // oldest-first for chat display
  return { status: 200, body: { data: rows.map((m) => ({ id: m.id, role: m.role, message: m.message, language: m.language, intent: m.intent || null, ticket_id: m.ticket_id || null, created_at: m.created_at })) } };
});

// -------------------------------------------------------------------- Admin
// Tester accounts never count in admin reports / finance (is_tester = 1 rows are excluded here).
const NT_USER = (col) => col + ' NOT IN (SELECT id FROM users WHERE is_tester = 1)';
const NT_DRIVER = (col) => col + ' NOT IN (SELECT dp.id FROM driver_profiles dp JOIN users tu ON tu.id = dp.user_id WHERE tu.is_tester = 1)';
route('GET', '/admin/stats', 'perm:stats.view', (ctx) => {
  const today = new Date().toISOString().slice(0, 10);
  const ridesToday = db.prepare('SELECT COUNT(*) AS c FROM rides WHERE date(created_at) = ? AND ' + NT_USER('rider_id')).get(today).c;
  const revenueToday = db.prepare("SELECT COALESCE(SUM(amount_dzd),0) AS s FROM payments WHERE status = 'paid' AND date(created_at) = ? AND " + NT_USER('payer_id')).get(today).s;
  return { status: 200, body: {
    rides_today: ridesToday,
    active_drivers_now: db.prepare('SELECT COUNT(*) AS c FROM driver_profiles WHERE is_online = 1 AND ' + NT_USER('user_id')).get().c,
    total_users: db.prepare('SELECT COUNT(*) AS c FROM users WHERE deleted_at IS NULL AND is_tester = 0').get().c,
    total_drivers: db.prepare('SELECT COUNT(*) AS c FROM driver_profiles WHERE ' + NT_USER('user_id')).get().c,
    pending_driver_approvals: db.prepare("SELECT COUNT(*) AS c FROM driver_profiles WHERE approval_status IN ('pending_documents','under_review') AND " + NT_USER('user_id')).get().c,
    revenue_today_dzd: round2(revenueToday),
    open_support_tickets: db.prepare("SELECT COUNT(*) AS c FROM support_tickets WHERE status = 'open'").get().c,
    parcels_in_transit: db.prepare("SELECT COUNT(*) AS c FROM parcels WHERE status IN ('picked_up','in_transit','out_for_delivery') AND " + NT_USER('sender_id')).get().c,
    // Phase 9 (food): additive fields only — older consoles ignore them.
    food_orders_today: db.prepare('SELECT COUNT(*) AS c FROM food_orders WHERE date(created_at) = ? AND ' + NT_USER('user_id')).get(today).c,
    total_food_orders: db.prepare('SELECT COUNT(*) AS c FROM food_orders WHERE ' + NT_USER('user_id')).get().c,
    total_orders: db.prepare('SELECT COUNT(*) AS c FROM rides WHERE ' + NT_USER('rider_id')).get().c
      + db.prepare('SELECT COUNT(*) AS c FROM parcels WHERE ' + NT_USER('sender_id')).get().c
      + db.prepare('SELECT COUNT(*) AS c FROM goods_deliveries WHERE ' + NT_USER('sender_id')).get().c
      + db.prepare('SELECT COUNT(*) AS c FROM food_orders WHERE ' + NT_USER('user_id')).get().c,
  } };
});
// Admin view of a user: userOut + the sensitive fields staff may need (gender is NEVER shown to other end users).
function adminUserOut(u) { const o = userOut(u); o.gender = u.gender || null; o.is_tester = !!u.is_tester; return o; }
route('GET', '/admin/users', 'perm:users.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = ['deleted_at IS NULL']; const vals = [];
  if (ctx.query.is_tester === 'true' || ctx.query.is_tester === 'false') { where.push('is_tester = ?'); vals.push(ctx.query.is_tester === 'true' ? 1 : 0); }
  if (ctx.query.role) { where.push('role = ?'); vals.push(ctx.query.role); }
  if (ctx.query.q) { where.push('(phone LIKE ? OR full_name LIKE ?)'); vals.push('%' + ctx.query.q + '%', '%' + ctx.query.q + '%'); }
  const total = db.prepare('SELECT COUNT(*) AS c FROM users WHERE ' + where.join(' AND ')).get(...vals).c;
  const rows = db.prepare('SELECT * FROM users WHERE ' + where.join(' AND ') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(adminUserOut), total, p) };
});
route('GET', '/admin/users/:userId', 'perm:users.view', (ctx) => {
  const u = getUser(ctx.params.userId);
  if (!u) throw notFound('User');
  return { status: 200, body: adminUserOut(u) };
});
route('PATCH', '/admin/users/:userId', 'perm:users.manage', (ctx) => {
  const u = getUser(ctx.params.userId);
  if (!u) throw notFound('User');
  // Invalid enum values are a 400 — never silently ignored.
  if (ctx.body.status !== undefined && !['active', 'suspended', 'banned'].includes(ctx.body.status)) throw badRequest('status must be active, suspended or banned', { field: 'status' });
  if (ctx.body.role !== undefined && !['rider', 'driver', 'courier', 'admin', 'super_admin'].includes(ctx.body.role)) throw badRequest('role must be rider, driver, courier, admin or super_admin', { field: 'role' });
  // Phase 3 — super-admin-only powers, enforced here (not just in the
  // staff endpoints): changing ANY user's role, and suspending/banning a
  // staff member (role admin/super_admin). A staff user can therefore never
  // escalate themself or anyone else — not even via this endpoint.
  const roleChanging = ctx.body.role !== undefined && ctx.body.role !== u.role;
  const suspendingStaff = ctx.body.status !== undefined && ['suspended', 'banned'].includes(ctx.body.status) &&
    (u.role === 'admin' || u.role === 'super_admin');
  if ((roleChanging || suspendingStaff) && !isSuperAdmin(ctx.user))
    throw forbidden('Changing roles and suspending staff require super_admin');
  // Last-super-admin guard: demoting / suspending / banning the last active
  // super_admin is a 409, never a lockout.
  if ((roleChanging && u.role === 'super_admin') || (ctx.body.status !== undefined && ['suspended', 'banned'].includes(ctx.body.status) && u.role === 'super_admin'))
    guardLastSuperAdmin(u);
  const sets = [], vals = [];
  if (ctx.body.status) { sets.push('status = ?'); vals.push(ctx.body.status); }
  if (ctx.body.role) { sets.push('role = ?'); vals.push(ctx.body.role); }
  if (sets.length) { sets.push('updated_at = ?'); vals.push(nowIso()); db.prepare('UPDATE users SET ' + sets.join(', ') + ' WHERE id = ?').run(...vals, u.id); }
  // Phase 4 — suspending/banning revokes ALL refresh tokens at once, so a
  // suspended user cannot keep refreshing (their access token already dies
  // within 15 min via verifyAccessToken's status check).
  if (ctx.body.status && ['suspended', 'banned'].includes(ctx.body.status)) revokeRefreshTokens(u.id);
  audit(ctx.user.id, ctx.user.role, 'user_updated', 'user', u.id, ctx.body);
  return { status: 200, body: adminUserOut(getUser(u.id)) };
});
route('GET', '/admin/drivers', 'perm:drivers.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = []; const vals = [];
  if (ctx.query.approval_status) { where.push('approval_status = ?'); vals.push(ctx.query.approval_status); }
  const sql = 'SELECT * FROM driver_profiles' + (where.length ? ' WHERE ' + where.join(' AND ') : '') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?';
  const total = db.prepare('SELECT COUNT(*) AS c FROM driver_profiles' + (where.length ? ' WHERE ' + where.join(' AND ') : '')).get(...vals).c;
  const rows = db.prepare(sql).all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(driverOut), total, p) };
});
function reviewDriver(ctx, driverId, approve, reason) {
  const profile = getDriverProfile(driverId);
  if (!profile) throw notFound('Driver');
  const t = nowIso();
  // State guard: only a driver under review can be approved, and only a
  // driver under review / awaiting documents can be rejected. Re-approving
  // an approved driver (or re-rejecting a rejected one) is a 409.
  if (approve) {
    if (profile.approval_status === 'approved') throw conflict('Driver is already approved');
    if (profile.approval_status !== 'under_review') throw conflict('Driver must be under_review to approve (status: ' + profile.approval_status + ' — all 5 documents must be uploaded first)');
    const approved = db.prepare("SELECT type FROM documents WHERE driver_id = ? AND status = 'approved'").all(profile.id).map((r) => r.type);
    const missing = REQUIRED_DOCS.filter((x) => !approved.includes(x));
    if (missing.length) throw conflict('Cannot approve: missing approved documents: ' + missing.join(', '));
    // No bulk auto-approve: only documents an admin explicitly approved
    // count. Pending documents stay pending.
    db.prepare("UPDATE driver_profiles SET approval_status = 'approved', rejection_reason = NULL, reviewed_at = ?, reviewed_by = ?, updated_at = ? WHERE id = ?").run(t, ctx.user.id, t, profile.id);
    notify(profile.user_id, 'driver_approved', 'Driver application approved', 'You are approved to drive with BUBU.', { driver_id: profile.id });
  } else {
    if (profile.approval_status === 'rejected') throw conflict('Driver is already rejected');
    if (!['under_review', 'pending_documents'].includes(profile.approval_status)) throw conflict('Driver cannot be rejected in status ' + profile.approval_status);
    if (!reason) throw badRequest('reason is required to reject a driver');
    db.prepare("UPDATE driver_profiles SET approval_status = 'rejected', rejection_reason = ?, reviewed_at = ?, reviewed_by = ?, updated_at = ? WHERE id = ?").run(reason, t, ctx.user.id, t, profile.id);
  }
  audit(ctx.user.id, ctx.user.role, approve ? 'driver_approved' : 'driver_rejected', 'driver_profile', profile.id, { reason: reason || null });
  return { status: 200, body: driverOut(getDriverProfile(profile.id)) };
}
route('POST', '/admin/drivers/:driverId/approve', 'perm:drivers.approve', (ctx) => reviewDriver(ctx, ctx.params.driverId, true));
route('POST', '/admin/drivers/:driverId/reject', 'perm:drivers.approve', (ctx) => reviewDriver(ctx, ctx.params.driverId, false, ctx.body.reason));
// Per-document review: an admin explicitly approves or rejects ONE document.
// This is the only way a document becomes 'approved' (no bulk auto-approve).
route('POST', '/admin/drivers/:driverId/documents/:documentId/review', 'perm:drivers.approve', (ctx) => {
  const profile = getDriverProfile(ctx.params.driverId);
  if (!profile) throw notFound('Driver');
  const doc = db.prepare('SELECT * FROM documents WHERE id = ? AND driver_id = ?').get(ctx.params.documentId, profile.id);
  if (!doc) throw notFound('Document');
  const status = ctx.body.status;
  if (!['approved', 'rejected'].includes(status)) throw badRequest('status must be approved or rejected', { field: 'status' });
  if (status === 'rejected' && !ctx.body.reason) throw badRequest('reason is required to reject a document', { field: 'reason' });
  const t = nowIso();
  db.prepare('UPDATE documents SET status = ?, rejection_reason = ?, reviewed_at = ?, reviewed_by = ? WHERE id = ?')
    .run(status, status === 'rejected' ? ctx.body.reason : null, t, ctx.user.id, doc.id);
  audit(ctx.user.id, ctx.user.role, 'document_' + status, 'document', doc.id, { driver_id: profile.id, type: doc.type });
  const d = db.prepare('SELECT * FROM documents WHERE id = ?').get(doc.id);
  return { status: 200, body: { id: d.id, driver_id: d.driver_id, type: d.type, file_url: d.file_url, status: d.status, rejection_reason: d.rejection_reason || null, uploaded_at: d.uploaded_at, reviewed_at: d.reviewed_at || null } };
});
route('GET', '/admin/rides', 'perm:rides.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = []; const vals = [];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  if (ctx.query.from) { where.push('date(created_at) >= ?'); vals.push(ctx.query.from); }
  if (ctx.query.to) { where.push('date(created_at) <= ?'); vals.push(ctx.query.to); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM rides' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM rides' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(rideOut), total, p) };
});
route('GET', '/admin/parcels', 'perm:parcels.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = []; const vals = [];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM parcels' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM parcels' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((x) => parcelOut(x)), total, p) };
});
route('GET', '/admin/finance', 'perm:finance.view', (ctx) => {
  // Date filters are AND-ed onto each query (never a second WHERE).
  const clauses = [], vals = [];
  if (ctx.query.from) { clauses.push('date(created_at) >= ?'); vals.push(ctx.query.from); }
  if (ctx.query.to) { clauses.push('date(created_at) <= ?'); vals.push(ctx.query.to); }
  const sumWhere = (base) => {
    const all = [base, ...clauses];
    return { sql: ' WHERE ' + all.join(' AND '), vals: [...vals] };
  };
  const grossQ = sumWhere("status = 'paid' AND " + NT_USER('payer_id'));
  const gross = db.prepare('SELECT COALESCE(SUM(amount_dzd),0) AS s FROM payments' + grossQ.sql).get(...grossQ.vals).s;
  const commissionQ = sumWhere("kind = 'commission' AND " + NT_USER('user_id'));
  const commission = db.prepare('SELECT COALESCE(SUM(-amount_dzd),0) AS s FROM transactions' + commissionQ.sql).get(...commissionQ.vals).s;
  const cashQ = sumWhere("status = 'paid' AND method = 'cash' AND " + NT_USER('payer_id'));
  const cash = db.prepare('SELECT COALESCE(SUM(amount_dzd),0) AS s FROM payments' + cashQ.sql).get(...cashQ.vals).s;
  const digitalQ = sumWhere("status = 'paid' AND method = 'digital' AND " + NT_USER('payer_id'));
  const digital = db.prepare('SELECT COALESCE(SUM(amount_dzd),0) AS s FROM payments' + digitalQ.sql).get(...digitalQ.vals).s;
  const payoutsQ = sumWhere("status = 'paid' AND " + NT_DRIVER('driver_id'));
  const payouts = db.prepare('SELECT COALESCE(SUM(amount_dzd),0) AS s FROM withdrawals' + payoutsQ.sql).get(...payoutsQ.vals).s;
  const grossR = round2(gross), commissionR = round2(commission);
  return { status: 200, body: { gross_dzd: grossR, commission_dzd: commissionR, net_dzd: round2(grossR - commissionR), driver_payouts_dzd: round2(payouts), cash_dzd: round2(cash), digital_dzd: round2(digital), currency: 'DZD' } };
});
route('GET', '/admin/finance/transactions', 'perm:finance.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const total = db.prepare('SELECT COUNT(*) AS c FROM transactions WHERE ' + NT_USER('user_id')).get().c;
  const rows = db.prepare('SELECT * FROM transactions WHERE ' + NT_USER('user_id') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((x) => ({ id: x.id, user_id: x.user_id, kind: x.kind, amount_dzd: x.amount_dzd, currency: x.currency, payment_id: x.payment_id || null, description: x.description || null, created_at: x.created_at })), total, p) };
});
route('GET', '/admin/config', 'perm:config.view', (ctx) => ({ status: 200, body: getConfig() }));
// Phase 7 (push): delete device tokens not seen for longer than max_age_days
// (default 180). "Seen" = push_devices.updated_at — bumped on re-register
// and on every successful push delivery (see notify()). Permission is
// config.edit: 'config.manage' does not exist in PERMISSIONS, so it would
// deny even super_admin; config.edit is the existing convention.
route('POST', '/admin/push-devices/cleanup', 'perm:config.edit', (ctx) => {
  const days = ctx.body && ctx.body.max_age_days !== undefined ? Number(ctx.body.max_age_days) : 180;
  return { status: 200, body: push.cleanupStaleDevices(db, days) };
});
route('PATCH', '/admin/config', 'admin', (ctx) => {
  // Pricing / fees / commission need permission pricing.edit (super_admin always has it; a staff
  // member only when the super_admin granted it; legacy admins never — unchanged from Phase 3).
  // Everything else (service_cities, support_phone, grace days) needs config.edit. A mixed request is
  // refused as a whole so no partial pricing change can slip through.
  const b = ctx.body || {};
  const pricingTouched = PRICING_CONFIG_FIELDS.some((f) => b[f] !== undefined);
  if (pricingTouched && !hasPermission(ctx.user, 'pricing.edit')) throw forbidden('Pricing, fees and commission changes require permission pricing.edit (super_admin)');
  const otherTouched = ['service_cities', 'support_phone', 'commission_grace_days'].some((f) => b[f] !== undefined);
  if ((otherTouched || !pricingTouched) && !hasPermission(ctx.user, 'config.edit')) throw forbidden('Requires permission config.edit');
  const before = getConfig();
  const sets = [], vals = [];
  let newRate;
  for (const f of PRICING_CONFIG_FIELDS) if (b[f] !== undefined) {
    const v = Number(b[f]);
    if (!(v >= 0)) throw badRequest(f + ' must be >= 0');
    if (!Number.isFinite(v) || v > 1e6) throw badRequest(f + ' is out of range', { field: f });
    if (PRICING_INT_FIELDS[f] && (!Number.isInteger(v) || v < PRICING_INT_FIELDS[f][0] || v > PRICING_INT_FIELDS[f][1]))
      throw badRequest(f + ' must be an integer ' + PRICING_INT_FIELDS[f][0] + '-' + PRICING_INT_FIELDS[f][1], { field: f });
    if (f === 'commission_rate') { if (v > 0.5) throw badRequest('commission_rate must be 0-0.5'); newRate = v; continue; }
    if (f === 'commission_flat_dzd' && !(v >= 0.01 && v <= 1000 && Math.abs(Math.round(v * 100) - v * 100) < 1e-6)) throw badRequest('commission_flat_dzd must be between 0.01 and 1000 with at most 2 decimals', { field: f });
    sets.push(f + ' = ?'); vals.push(v);
  }
  if (b.commission_grace_days !== undefined) {
    const g = Number(b.commission_grace_days);
    if (!Number.isInteger(g) || g < 0 || g > 30) throw badRequest('commission_grace_days must be an integer 0-30');
    sets.push('commission_grace_days = ?'); vals.push(g);
  }
  if (b.service_cities !== undefined) { sets.push('service_cities = ?'); vals.push(JSON.stringify(b.service_cities)); }
  if (b.support_phone !== undefined) { sets.push('support_phone = ?'); vals.push(b.support_phone); }
  const t = nowIso();
  withTransaction(db, () => {
    if (sets.length) {
      sets.push('updated_at = ?'); vals.push(t);
      sets.push('updated_by = ?'); vals.push(ctx.user.id);
      db.prepare('UPDATE platform_config SET ' + sets.join(', ') + ' WHERE id = 1').run(...vals);
    }
    if (newRate !== undefined && newRate !== before.commission_rate) commissionEngine.setGlobalRate(db, { rate: newRate, by: ctx.user.id, note: b.note || null });
    for (const f of PRICING_CONFIG_FIELDS) {
      if (f === 'commission_rate' || b[f] === undefined || Number(b[f]) === before[f]) continue;
      db.prepare('INSERT INTO pricing_history (id, field, old_value, new_value, changed_by, changed_at) VALUES (?,?,?,?,?,?)')
        .run(uuid(), f, String(before[f]), String(Number(b[f])), ctx.user.id, t);
    }
  });
  invalidateConfig();
  audit(ctx.user.id, ctx.user.role, 'config_updated', 'platform_config', '1', b);
  return { status: 200, body: getConfig() };
});
route('GET', '/admin/support-tickets', 'perm:tickets.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = []; const vals = [];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM support_tickets' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM support_tickets' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(ticketOut), total, p) };
});
route('POST', '/admin/support-tickets/:ticketId/reply', 'perm:tickets.manage', (ctx) => {
  const t = db.prepare('SELECT * FROM support_tickets WHERE id = ?').get(ctx.params.ticketId);
  if (!t) throw notFound('Ticket');
  if (!ctx.body.message) throw badRequest('message is required');
  checkTextLen(ctx.body.message, 5000, 'message');
  if (ctx.body.new_status !== undefined && !['open', 'in_progress', 'resolved', 'closed'].includes(ctx.body.new_status)) throw badRequest('new_status must be open, in_progress, resolved or closed', { field: 'new_status' });
  const now = nowIso();
  db.prepare('INSERT INTO support_messages (id, ticket_id, author, message, created_at) VALUES (?,?,?,?,?)').run(uuid(), t.id, 'admin', ctx.body.message, now);
  const status = ctx.body.new_status || 'in_progress';
  db.prepare('UPDATE support_tickets SET status = ?, updated_at = ? WHERE id = ?').run(status, now, t.id);
  audit(ctx.user.id, ctx.user.role, 'support_ticket_replied', 'support_ticket', t.id, { new_status: status });
  notify(t.user_id, 'support_reply', 'Support replied', 'Support replied to your ticket: ' + t.subject, { ticket_id: t.id });
  return { status: 200, body: ticketOut(db.prepare('SELECT * FROM support_tickets WHERE id = ?').get(t.id)) };
});
// --- New admin endpoints (Phase 2, for the admin console) ---
route('GET', '/admin/goods-deliveries', 'perm:goods.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = []; const vals = [];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  if (ctx.query.category) { where.push('category = ?'); vals.push(ctx.query.category); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM goods_deliveries' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM goods_deliveries' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((g) => goodsOut(g)), total, p) };
});
// Phase 9 (food): admin food-order list. Permission goods.view (food is the
// goods family) — no new permission is invented, so existing staff keep access.
route('GET', '/admin/food-orders', 'perm:goods.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = []; const vals = [];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  if (ctx.query.restaurant_id) { where.push('restaurant_id = ?'); vals.push(ctx.query.restaurant_id); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM food_orders' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM food_orders' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((o) => foodOrderOut(o)), total, p) };
});
route('GET', '/admin/offline-requests', 'perm:offline.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = []; const vals = [];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  if (ctx.query.phone) { where.push('phone = ?'); vals.push(ctx.query.phone); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM offline_requests' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM offline_requests' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(offlineOut), total, p) };
});
route('GET', '/admin/drivers/:driverId/documents', 'perm:drivers.view', async (ctx) => {
  const profile = getDriverProfile(ctx.params.driverId);
  if (!profile) throw notFound('Driver');
  const rows = db.prepare('SELECT * FROM documents WHERE driver_id = ? ORDER BY uploaded_at DESC').all(profile.id);
  return { status: 200, body: { data: await Promise.all(rows.map((d) => documentOut(d))) } };
});
route('GET', '/admin/audit', 'perm:audit.view', (ctx) => {
  // Phase 3: returns BOTH logs. `data` = audit_log (backwards compatible),
  // `admin_actions` = the admin_actions table (written since Phase 3).
  // Filters: action, admin_user_id (alias actor_id), target_type.
  const p = parsePagination(ctx.query);
  const actorId = ctx.query.admin_user_id || ctx.query.actor_id;
  const where = []; const vals = [];
  if (ctx.query.action) { where.push('action = ?'); vals.push(ctx.query.action); }
  if (actorId) { where.push('actor_id = ?'); vals.push(actorId); }
  if (ctx.query.target_type) { where.push('target_type = ?'); vals.push(ctx.query.target_type); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM audit_log' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM audit_log' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  const awhere = []; const avals = [];
  if (ctx.query.action) { awhere.push('action = ?'); avals.push(ctx.query.action); }
  if (actorId) { awhere.push('admin_id = ?'); avals.push(actorId); }
  if (ctx.query.target_type) { awhere.push('target_type = ?'); avals.push(ctx.query.target_type); }
  const aw = awhere.length ? ' WHERE ' + awhere.join(' AND ') : '';
  const atotal = db.prepare('SELECT COUNT(*) AS c FROM admin_actions' + aw).get(...avals).c;
  const arows = db.prepare('SELECT * FROM admin_actions' + aw + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...avals, p.page_size, p.offset);
  const out = pageWrap(rows.map((a) => ({ id: a.id, actor_id: a.actor_id || null, actor_role: a.actor_role || null, action: a.action, target_type: a.target_type || null, target_id: a.target_id || null, details: a.details ? JSON.parse(a.details) : null, created_at: a.created_at })), total, p);
  out.admin_actions = arows.map((a) => ({ id: a.id, admin_id: a.admin_id, action: a.action, target_type: a.target_type || null, target_id: a.target_id || null, details: a.details ? JSON.parse(a.details) : null, created_at: a.created_at }));
  out.admin_actions_total = atotal;
  return { status: 200, body: out };
});
// ---- Staff accounts (Phase 3, super_admin only) ----
// Staff log in with phone+OTP like everyone else (no password system is
// invented); a staff account is role='admin' plus explicit rows in
// staff_permissions. Creating staff for a phone that already belongs to a
// rider/driver promotes that account to staff; an existing admin or
// super_admin phone is a 409.
route('POST', '/admin/staff', 'super_admin', (ctx) => {
  const { phone, full_name, permissions } = ctx.body;
  if (!isPhone(phone)) throw badRequest('phone must match +213XXXXXXXXX', { field: 'phone' });
  if (!full_name || String(full_name).trim().length < 2) throw badRequest('full_name is required', { field: 'full_name' });
  checkTextLen(String(full_name), 100, 'full_name');
  const perms = validatePermissionsList(permissions === undefined ? [] : permissions);
  const existing = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  if (existing && (existing.role === 'admin' || existing.role === 'super_admin')) throw conflict('That phone is already an admin/super_admin account');
  if (existing && existing.deleted_at) throw conflict('That phone belongs to a deleted account');
  const t = nowIso();
  const user = withTransaction(db, () => {
    let u = existing;
    if (!u) {
      const id = uuid();
      db.prepare('INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)')
        .run(id, phone, String(full_name).trim(), 'admin', 'active', 'ar', t, t);
      u = getUser(id);
    } else {
      db.prepare("UPDATE users SET full_name = ?, role = 'admin', status = 'active', updated_at = ? WHERE id = ?")
        .run(String(full_name).trim(), t, u.id);
      u = getUser(u.id);
    }
    for (const perm of perms) {
      db.prepare('INSERT INTO staff_permissions (id, user_id, permission, granted_by, created_at) VALUES (?,?,?,?,?)')
        .run(uuid(), u.id, perm, ctx.user.id, t);
    }
    return getUser(u.id);
  });
  audit(ctx.user.id, ctx.user.role, 'staff_created', 'user', user.id, { phone, permissions: perms });
  return { status: 201, body: staffOut(user), resourceId: user.id };
});
route('GET', '/admin/staff', 'super_admin', (ctx) => {
  const p = parsePagination(ctx.query);
  const total = db.prepare("SELECT COUNT(*) AS c FROM users WHERE role = 'admin' AND deleted_at IS NULL").get().c;
  const rows = db.prepare("SELECT * FROM users WHERE role = 'admin' AND deleted_at IS NULL ORDER BY created_at DESC LIMIT ? OFFSET ?").all(p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(staffOut), total, p) };
});
route('PATCH', '/admin/staff/:staffId/permissions', 'super_admin', (ctx) => {
  const u = getUser(ctx.params.staffId);
  if (!u) throw notFound('User');
  if (u.role === 'super_admin') throw forbidden('Cannot change a super_admin permissions set (super_admin bypasses all checks)');
  if (u.role !== 'admin') throw badRequest('Target is not a staff account (role must be admin)', { field: 'role' });
  const perms = validatePermissionsList(ctx.body.permissions);
  const t = nowIso();
  withTransaction(db, () => {
    db.prepare('DELETE FROM staff_permissions WHERE user_id = ?').run(u.id);
    for (const perm of perms) {
      db.prepare('INSERT INTO staff_permissions (id, user_id, permission, granted_by, created_at) VALUES (?,?,?,?,?)')
        .run(uuid(), u.id, perm, ctx.user.id, t);
    }
  });
  audit(ctx.user.id, ctx.user.role, 'staff_permissions_updated', 'user', u.id, { permissions: perms });
  return { status: 200, body: staffOut(getUser(u.id)) };
});
route('PATCH', '/admin/staff/:staffId/suspend', 'super_admin', (ctx) => {
  const u = getUser(ctx.params.staffId);
  if (!u) throw notFound('User');
  if (u.role !== 'admin') throw badRequest('Target is not a staff account (role must be admin)', { field: 'role' });
  if (u.status === 'suspended') throw conflict('Staff account is already suspended');
  db.prepare("UPDATE users SET status = 'suspended', updated_at = ? WHERE id = ?").run(nowIso(), u.id);
  // Phase 4 — suspension revokes all refresh tokens (see PATCH /admin/users).
  revokeRefreshTokens(u.id);
  audit(ctx.user.id, ctx.user.role, 'staff_suspended', 'user', u.id, {});
  return { status: 200, body: staffOut(getUser(u.id)) };
});
route('PATCH', '/admin/staff/:staffId/reactivate', 'super_admin', (ctx) => {
  const u = getUser(ctx.params.staffId);
  if (!u) throw notFound('User');
  if (u.role !== 'admin') throw badRequest('Target is not a staff account (role must be admin)', { field: 'role' });
  if (u.status === 'active') throw conflict('Staff account is already active');
  db.prepare("UPDATE users SET status = 'active', updated_at = ? WHERE id = ?").run(nowIso(), u.id);
  audit(ctx.user.id, ctx.user.role, 'staff_reactivated', 'user', u.id, {});
  return { status: 200, body: staffOut(getUser(u.id)) };
});
// Manual digital-payment completion (see POST /payments): no provider is
// integrated, so an admin confirms a digital payment only after verifying
// the transfer off-system. This is the documented digital completion path.
route('POST', '/admin/payments/:paymentId/confirm', 'super_admin', (ctx) => {
  const p = db.prepare('SELECT * FROM payments WHERE id = ?').get(ctx.params.paymentId);
  if (!p) throw notFound('Payment');
  if (p.status === 'paid') throw conflict('Payment is already paid');
  if (p.status === 'refunded' || p.status === 'failed') throw conflict('Payment is ' + p.status + ' and cannot be confirmed');
  if (p.method !== 'digital') throw conflict('Only digital payments use manual admin confirmation (cash uses confirm-cash)');
  const now = nowIso();
  // Phase 8 (P6): status flip + ledger post in ONE transaction (see the
  // webhook paid path — same failure mode: paid with no ledger).
  withTransaction(db, () => {
    db.prepare("UPDATE payments SET status = 'paid', provider_reference = ?, updated_at = ? WHERE id = ?")
      .run(ctx.body.provider_reference || ('manual-admin-confirm:' + ctx.user.id), now, p.id);
    postPaymentLedgerTx(db.prepare('SELECT * FROM payments WHERE id = ?').get(p.id));
  });
  audit(ctx.user.id, ctx.user.role, 'payment_confirmed', 'payment', p.id, { method: 'digital', provider_reference: ctx.body.provider_reference || null });
  return { status: 200, body: paymentOut(db.prepare('SELECT * FROM payments WHERE id = ?').get(p.id)) };
});

// ------------------------------------------------------ Offline / SMS intake
// Intake requires either a logged-in user (the phone must match the caller's
// account phone, or the caller must be an admin) or the SMS gateway's shared
// secret (header X-SMS-Gateway-Secret = SMS_GATEWAY_SECRET). Unauthenticated
// intake is rejected — the old open endpoint accepted spoofed SMS requests.
// Constant-time string comparison for shared secrets (gateway secret).
// Plain `===` leaks the secret byte-by-byte through timing; the secret is
// short and the endpoint is unauthenticated, so this matters.
function safeEqualStr(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string') return false;
  const ba = Buffer.from(a, 'utf8'), bb = Buffer.from(b, 'utf8');
  return ba.length === bb.length && ba.length > 0 && crypto.timingSafeEqual(ba, bb);
}
function offlineAuth(ctx) {
  const header = ctx.req.headers.authorization || '';
  if (header.startsWith('Bearer ')) {
    const user = verifyAccessToken(header.slice(7));
    if (user) return { user, via: 'auth' };
    throw unauthorized('Invalid token');
  }
  const secret = ctx.req.headers['x-sms-gateway-secret'];
  if (secret && SMS_GATEWAY_SECRET && safeEqualStr(secret, SMS_GATEWAY_SECRET)) return { user: null, via: 'gateway' };
  // Brute force on the shared secret: failed attempts are counted per IP (durable) before answering 401.
  rateLimit('gw-fail:' + clientIp(ctx.req), 20, 10 * 60 * 1000, 'gateway authentication attempts');
  throw unauthorized('Offline intake requires a logged-in user or the SMS gateway secret');
}
function expireOfflineIfStale(row) {
  if (!row) return row;
  if (['pending_sms', 'dispatched'].includes(row.status) &&
      new Date(row.created_at).getTime() + 30 * 60 * 1000 < Date.now()) {
    db.prepare("UPDATE offline_requests SET status = 'expired', updated_at = ? WHERE id = ?").run(nowIso(), row.id);
    return db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(row.id);
  }
  return row;
}
route('POST', '/offline-requests', 'optional', (ctx) => {
  const auth = offlineAuth(ctx);
  const b = ctx.body;
  if (!isPhone(b.phone)) throw badRequest('phone must match +213XXXXXXXXX', { field: 'phone' });
  if (auth.via === 'auth' && !isAdminUser(auth.user) && auth.user.phone !== b.phone) throw forbidden('phone must match your account phone');
  // Replay safety (SMS gateway / offline queue): the same client_event_id (e.g. the SMS message id) never creates a second request.
  const ceid = readClientEventId(b);
  if (ceid) {
    const dup = db.prepare('SELECT * FROM offline_requests WHERE phone = ? AND client_event_id = ?').get(b.phone, ceid);
    if (dup) return { status: 200, body: offlineOut(dup), resourceId: dup.id };
  }
  // Rate limit: 5 offline requests per phone per hour (same cap as OTP).
  const hourAgo = new Date(Date.now() - 60 * 60 * 1000).toISOString();
  const recent = db.prepare('SELECT COUNT(*) AS c FROM offline_requests WHERE phone = ? AND created_at > ?').get(b.phone, hourAgo).c;
  if (recent >= 5) throw new ApiError(429, 'RATE_LIMITED', 'Too many offline requests for this phone; try again later');
  const pickup = typeof b.pickup === 'string' ? b.pickup : (b.pickup && b.pickup.address_text) || '';
  const dropoff = typeof b.dropoff === 'string' ? b.dropoff : (b.dropoff && b.dropoff.address_text) || '';
  if (!pickup || !dropoff) throw badRequest('pickup and dropoff are required');
  checkTextLen(pickup, 500, 'pickup');
  checkTextLen(dropoff, 500, 'dropoff');
  if (!b.vehicle_type || !['car', 'motorcycle'].includes(b.vehicle_type)) throw badRequest('vehicle_type must be car or motorcycle');
  if (b.channel && b.channel !== 'sms') throw badRequest('channel must be sms');
  // Phase 4 — offline proposed fares use the same 50%–300% bounds as
  // online rides (no coordinates arrive by SMS, so the default 5.2 km
  // estimate is used, exactly as ride creation does without coordinates).
  const fare = b.proposed_fare != null ? assertFareInRange(b.proposed_fare, estimateFare(b.vehicle_type, 5.2), 'proposed_fare') : null;
  // SMS format (documented): KHERJA <pickup> > <dropoff> <fare> DA
  const smsText = 'KHERJA ' + pickup + ' > ' + dropoff + (fare != null ? ' ' + fare + ' DA' : '');
  const confirmation = 'KHERJA: Your offline request ' + pickup + ' > ' + dropoff + (fare != null ? ' (' + fare + ' DA)' : '') +
    ' is pending via SMS. It is NOT booked yet. You will receive an SMS confirmation once an online driver accepts.';
  const id = uuid(), t = nowIso();
  db.prepare(`INSERT INTO offline_requests (id, phone, pickup_text, dropoff_text, vehicle_type, proposed_fare, channel, status, sms_text, confirmation_sms_text, created_at, updated_at, client_event_id)
    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(id, b.phone, pickup, dropoff, b.vehicle_type, fare, 'sms', 'pending_sms', smsText, confirmation, t, t, ceid);
  // Phase 5 — the confirmation SMS goes through the SMS provider interface
  // (default "log" keeps the old console behaviour). SMS here is
  // best-effort: a NOT_CONFIGURED provider is logged, never fatal — the
  // request itself is stored and stays pending_sms either way. Status is
  // NEVER confirmed/booked until a driver accepts.
  const smsResult = sms.sendSms(b.phone, confirmation, { sensitive: false });
  if (smsResult.code === 'NOT_CONFIGURED') console.error('[sms] offline confirmation NOT sent (provider not configured): ' + (smsResult.error || ''));
  const row = db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(id);
  return { status: 201, body: offlineOut(row), resourceId: id };
}, { idem: true });
function offlineOut(r) {
  return { id: r.id, phone: r.phone, pickup: r.pickup_text, dropoff: r.dropoff_text,
    pickup_address: r.pickup_text, dropoff_address: r.dropoff_text, vehicle_type: r.vehicle_type,
    proposed_fare: r.proposed_fare, channel: r.channel, status: r.status, sms_text: r.sms_text,
    confirmation_sms_text: r.confirmation_sms_text, ride_id: r.ride_id || null,
    created_at: r.created_at, updated_at: r.updated_at };
}
route('GET', '/offline-requests/:id', 'optional', (ctx) => {
  const auth = offlineAuth(ctx);
  let r = db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(ctx.params.id);
  if (!r) throw notFound('Offline request');
  // Phase 8 (P6): ownership check — any logged-in user could previously
  // read ANY offline request by id (phone + pickup/dropoff leak). The
  // owner (phone match) or an admin may read it; the trusted SMS gateway
  // (shared-secret intake) may read any, as before.
  if (auth.via === 'auth' && !isAdminUser(auth.user) && auth.user.phone !== r.phone)
    throw forbidden('Not your offline request');
  r = expireOfflineIfStale(r);
  return { status: 200, body: offlineOut(r) };
});
// Dispatch / accept / expire: pending_sms -> dispatched -> accepted ->
// matched (ride created, ride_id set) or expired. A request is NEVER a
// booking before a driver accepts and the confirmation SMS text is stored.
route('POST', '/offline-requests/:id/dispatch', 'perm:offline.manage', (ctx) => {
  let r = db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(ctx.params.id);
  if (!r) throw notFound('Offline request');
  r = expireOfflineIfStale(r);
  if (r.status !== 'pending_sms') throw conflict('Only a pending_sms request can be dispatched (status: ' + r.status + ')');
  db.prepare("UPDATE offline_requests SET status = 'dispatched', updated_at = ? WHERE id = ?").run(nowIso(), r.id);
  audit(ctx.user.id, ctx.user.role, 'offline_request_dispatched', 'offline_request', r.id, {});
  return { status: 200, body: offlineOut(db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(r.id)) };
});
route('POST', '/offline-requests/:id/accept', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  requireRideDriver(profile);
  let r = db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(ctx.params.id);
  if (!r) throw notFound('Offline request');
  r = expireOfflineIfStale(r);
  if (!['pending_sms', 'dispatched'].includes(r.status)) throw conflict('Offline request cannot be accepted in status ' + r.status);
  requireRideDriver(profile, r.vehicle_type, undefined, { bind: true });
  const t = nowIso();
  const out = withTransaction(db, () => {
    // The offline rider may not have an account yet: create a rider row for
    // the phone so the ride has a real rider_id (no fabricated UUIDs).
    let rider = db.prepare('SELECT * FROM users WHERE phone = ?').get(r.phone);
    if (!rider) {
      const rid = uuid();
      db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
        .run(rid, r.phone, 'Offline Rider', 'rider', 'active', 'ar', t, t);
      rider = getUser(rid);
    }
    const rideId = uuid();
    db.prepare(`INSERT INTO rides (id, rider_id, driver_id, pickup_text, dropoff_text, vehicle_type, status, fare_dzd, proposed_fare, distance_km, duration_minutes, eta_minutes, payment_method, sync_state, created_at, updated_at)
      VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(
      rideId, rider.id, profile.id, r.pickup_text, r.dropoff_text, r.vehicle_type, 'matched',
      r.proposed_fare != null ? r.proposed_fare : estimateFare(r.vehicle_type, 5.2), r.proposed_fare, 5.2, 14, 4, 'cash', 'confirmed_online', t, t);
    const tripId = uuid();
    db.prepare('INSERT INTO trips (id, ride_id, rider_id, driver_id, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?)')
      .run(tripId, rideId, rider.id, profile.id, 'matched', t, t);
    db.prepare('INSERT INTO trip_status_events (id, trip_id, from_status, to_status, actor, created_at) VALUES (?,?,?,?,?,?)')
      .run(uuid(), tripId, null, 'matched', 'driver', t);
    db.prepare("UPDATE offline_requests SET status = 'matched', ride_id = ?, updated_at = ? WHERE id = ?").run(rideId, t, r.id);
    return db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(r.id);
  });
  // Phase 5 — the "driver accepted" SMS goes through the SMS provider
  // interface (default "log" keeps the old console behaviour). Best-effort:
  // the ride is already created; a NOT_CONFIGURED provider is logged.
  const acceptSms = sms.sendSms(r.phone, 'KHERJA: A driver accepted your offline request ' + r.pickup_text + ' > ' + r.dropoff_text + '. Your ride is now booked.', { sensitive: false });
  if (acceptSms.code === 'NOT_CONFIGURED') console.error('[sms] offline acceptance NOT sent (provider not configured): ' + (acceptSms.error || ''));
  return { status: 200, body: offlineOut(out) };
}, { idem: true });
route('POST', '/offline-requests/:id/expire', 'perm:offline.manage', (ctx) => {
  const r = db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(ctx.params.id);
  if (!r) throw notFound('Offline request');
  if (!['pending_sms', 'dispatched'].includes(r.status)) throw conflict('Only a pending or dispatched request can expire (status: ' + r.status + ')');
  db.prepare("UPDATE offline_requests SET status = 'expired', updated_at = ? WHERE id = ?").run(nowIso(), r.id);
  audit(ctx.user.id, ctx.user.role, 'offline_request_expired', 'offline_request', r.id, {});
  return { status: 200, body: offlineOut(db.prepare('SELECT * FROM offline_requests WHERE id = ?').get(r.id)) };
});

// ------------------------------------------------------------- Legal + sync
// ================================================================ Weekly commission (2026-12-02)
// Passengers still pay the driver in CASH. The platform share is accrued per completed
// job (see commissionEngine.accrueCommission hooks), rolled into one settlement per
// driver per week, and paid by the driver (Flexy / BaridiMob / Chargily + proof).
// Staff review each payment. An overdue settlement blocks the driver (see
// assertNotCommissionBlocked). All of it is enforced here, never only in a client.
function cm(fn) {
  try { return fn(); } catch (e) {
    if (e instanceof commissionEngine.CommissionError) {
      const code = e.status === 404 ? 'NOT_FOUND' : e.status === 409 ? 'CONFLICT' : 'VALIDATION_ERROR';
      throw new ApiError(e.status, code, e.message, { reason: e.code });
    }
    throw e;
  }
}
function driverBrief(profileId) {
  const p = getDriverProfile(profileId);
  if (!p) return null;
  const u = getUser(p.user_id) || {};
  return { profile_id: p.id, user_id: p.user_id, full_name: u.full_name || null, phone: u.phone || null, approval_status: p.approval_status,
    is_online: !!p.is_online, role: u.role || null };
}
function userBrief(id) {
  const u = id ? getUser(id) : null;
  return u ? { id: u.id, full_name: u.full_name, phone: u.phone, status: u.status } : null;
}
function proofDownloadUrl(p) {
  if (p.proof_storage_key && storageClient) { try { return storageClient.presignedGetUrl(p.proof_storage_key, 900); } catch (_) { return null; } }
  return p.proof_url || null;
}
function paymentWithProof(p) { return { ...commissionEngine.paymentView(db, p, { staff: true }), proof_download_url: proofDownloadUrl(p) }; }
function settlementWithDriver(s) {
  return { ...commissionEngine.settlementOut(s), driver: driverBrief(s.driver_id) };
}
function notifyDriverUser(profileId, type, title, body, data) {
  const p = getDriverProfile(profileId);
  if (p) notify(p.user_id, type, title, body, data);
}
// Commission payment notifications go through the proactive-notification service (localized, deduped, priority + quiet hours).
function commissionNotify(profileId, type, vars, dedupe, data, now) {
  const p = getDriverProfile(profileId);
  if (!p) return 'skipped';
  return schedApi.sendProactive(p.user_id, type, vars, { dedupe, data, ...(now ? { now } : {}) });
}
function rejectReasonText(pay) {
  const p = getDriverProfile(pay.driver_id);
  const lang = (p && (getUser(p.user_id) || {}).language) || 'ar';
  const label = commissionEngine.reasonLabel(pay.rejection_code, lang);
  const text = pay.rejection_reason || '';
  if (!pay.rejection_code || pay.rejection_code === 'other') return text || label;
  return text && text !== commissionEngine.reasonLabel(pay.rejection_code, 'en') ? label + ' - ' + text : label;
}
const payData = (pay, extra) => ({ settlement_id: pay.settlement_id, payment_id: pay.id, ...(extra || {}) });
// Scheduler hook (sched.js tick, every minute) and POST /admin/commissions/run-reminders: roll-up, needs_info expiry, due / overdue reminders.
// The weekly roll-up itself stays on its existing hourly / request-driven cadence (maybeRollSettlements); only the explicit admin run forces it.
function commissionTick(nowMs, force) {
  const out = { rolled: false, expired: 0, reminders_sent: 0 };
  if (force) { commissionEngine.rollSettlements(db, nowMs); out.rolled = true; }
  for (const e of cp.expireNeedsInfo(db, nowMs)) {
    audit(null, 'system', 'commission_payment_expired', 'commission_payment', e.payment.id, { settlement_id: e.payment.settlement_id, reason_code: 'info_timeout' });
    commissionNotify(e.payment.driver_id, 'commission_payment_rejected', { reason: rejectReasonText(e.payment) }, 'cpay:' + e.eventId, payData(e.payment, { reason_code: 'info_timeout' }), nowMs);
    out.expired++;
  }
  for (const r of cp.collectReminders(db, nowMs)) {
    const res = commissionNotify(r.driverId, r.type, r.vars, r.dedupe, { settlement_id: r.settlementId, reference_code: r.vars.code }, nowMs);
    if (res === 'sent' || res === 'deferred') out.reminders_sent++;
  }
  return out;
}

setInterval(() => maybeRollSettlements(true), 60 * 60 * 1000).unref();
maybeRollSettlements(true);

// ---- driver side
route('GET', '/drivers/commission', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  return { status: 200, body: commissionEngine.driverSummary(db, profile.id) };
});
route('GET', '/drivers/commission/settlements', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  maybeRollSettlements();
  const p = parsePagination(ctx.query);
  const r = commissionEngine.listSettlements(db, { driverProfileId: profile.id, status: ctx.query.status || null, limit: p.page_size, offset: p.offset });
  return { status: 200, body: { data: r.rows, page: p.page, page_size: p.page_size, total: r.total } };
});
route('GET', '/drivers/commission/settlements/:id', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const d = commissionEngine.settlementDetail(db, ctx.params.id);
  if (!d || d.driver_id !== profile.id) throw notFound('Settlement');
  d.payments = db.prepare('SELECT * FROM commission_payments WHERE settlement_id = ? ORDER BY created_at DESC').all(d.id).map((p) => commissionEngine.paymentView(db, p));
  return { status: 200, body: d };
});
route('GET', '/drivers/commission/settlements/:id/payment-instructions', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  maybeRollSettlements();
  return { status: 200, body: cm(() => cp.instructionsFor(db, { settlementId: ctx.params.id, driverProfileId: profile.id })) };
});
route('GET', '/drivers/commission/settlements/:id/receipt', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  return { status: 200, body: cm(() => cp.settlementReceipt(db, { settlementId: ctx.params.id, driverProfileId: profile.id })) };
});
route('GET', '/drivers/commission/payments', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const p = parsePagination(ctx.query);
  const r = cm(() => cp.queuePayments(db, { status: ctx.query.status || '', settlement_id: ctx.query.settlement_id || '', driver_id: profile.id }, { limit: p.page_size, offset: p.offset }));
  return { status: 200, body: { data: r.rows.map((x) => commissionEngine.paymentView(db, x)), page: p.page, page_size: p.page_size, total: r.total } };
});
route('GET', '/drivers/commission/payments/:id', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const pay = db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(ctx.params.id);
  if (!pay || pay.driver_id !== profile.id) throw notFound('Payment');
  return { status: 200, body: { ...commissionEngine.paymentView(db, pay), thread: cp.driverThread(db, pay.id) } };
});
route('GET', '/drivers/commission/payments/:id/receipt', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  return { status: 200, body: cm(() => cp.paymentReceipt(db, { paymentId: ctx.params.id, driverProfileId: profile.id })) };
});
// A proof is a multipart file (type/size/magic bytes checked by the storage layer, SHA-256 kept for duplicate detection). `proof_url` links are for
// development only: production refuses them (same rule as driver documents).
function readCommissionProof(ctx, b) {
  const file = ctx.multipart && ctx.multipart.file && ctx.multipart.file.size > 0 ? ctx.multipart.file : null;
  if (file) {
    const validated = storage.validateUpload(file.data, file.content_type);
    return { file, validated, proof: { hash: crypto.createHash('sha256').update(file.data).digest('hex'), mime: validated.mime, size: file.data.length } };
  }
  if (b.proof_url) {
    if (NODE_ENV === 'production') throw new ApiError(400, 'UPLOAD_REQUIRED', 'Upload the proof file (multipart); external proof_url links are not accepted in production', { field: 'proof_url' });
    if (!/^https?:\/\/\S+$/.test(String(b.proof_url))) throw badRequest('proof_url must be a valid http(s) URL', { field: 'proof_url' });
    return { file: null, validated: null, proof: { url: String(b.proof_url) } };
  }
  return { file: null, validated: null, proof: null };
}
async function storeCommissionProof(profile, rp) {
  const client = requireStorage();
  const key = storage.buildObjectKey(profile.id, 'commission_proof', rp.validated.ext);
  await client.put(key, rp.file.data, rp.validated.mime);
  rp.proof.storageKey = key; rp.proof.url = client.presignedGetUrl(key, 900);
}
route('POST', '/drivers/commission/settlements/:id/payments', 'required', async (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const b = ctx.multipart ? ctx.multipart.fields : (ctx.body || {});
  const method = String(b.method || '');
  if (!commissionEngine.MANUAL_METHODS.includes(method)) { // chargily (online gateway, untouched) and unknown methods keep the original rules
    let proof = null;
    if (ctx.multipart && ctx.multipart.file && ctx.multipart.file.size > 0) {
      const client = requireStorage();
      const validated = storage.validateUpload(ctx.multipart.file.data, ctx.multipart.file.content_type);
      const key = storage.buildObjectKey(profile.id, 'commission_proof', validated.ext);
      await client.put(key, ctx.multipart.file.data, validated.mime);
      proof = { url: client.presignedGetUrl(key, 900), storageKey: key };
    } else if (b.proof_url) {
      if (!/^https?:\/\/\S+$/.test(String(b.proof_url))) throw badRequest('proof_url must be a valid http(s) URL', { field: 'proof_url' });
      proof = { url: String(b.proof_url) };
    }
    const pay = cm(() => commissionEngine.submitPayment(db, {
      settlementId: ctx.params.id, driverProfileId: profile.id, method, amountDzd: Number(b.amount_dzd),
      reference: b.reference ? String(b.reference) : null, proof }));
    audit(ctx.user.id, ctx.user.role, 'commission_payment_submitted', 'commission_payment', pay.id, { method: pay.method, amount_dzd: pay.amount_dzd });
    return { status: 201, body: commissionEngine.paymentView(db, pay), resourceId: pay.id };
  }
  rateLimit('commission-submit:' + profile.id, commissionEngine.policy().submit_per_hour, 60 * 60 * 1000, 'payment submissions');
  const rp = readCommissionProof(ctx, b);
  const args = { settlementId: ctx.params.id, driverProfileId: profile.id, method, amountDzd: Number(b.amount_dzd), reference: b.reference, proof: rp.proof };
  cm(() => cp.checkSubmission(db, args)); // every rule BEFORE the file is stored: a refused payment leaves no blob behind
  if (rp.file) await storeCommissionProof(profile, rp);
  const r = cm(() => cp.submitPayment(db, args));
  audit(ctx.user.id, ctx.user.role, 'commission_payment_submitted', 'commission_payment', r.payment.id, { method: r.payment.method, amount_dzd: r.payment.amount_dzd });
  commissionNotify(profile.id, 'commission_payment_submitted', { amount: r.payment.amount_dzd, method: r.payment.method === 'flexy' ? 'Flexy' : 'BaridiMob', reference: r.payment.reference }, 'cpay:' + r.eventId, payData(r.payment));
  return { status: 201, body: commissionEngine.paymentView(db, r.payment), resourceId: r.payment.id };
}, { idem: true });
route('POST', '/drivers/commission/payments/:id/respond', 'required', async (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const b = ctx.multipart ? ctx.multipart.fields : (ctx.body || {});
  rateLimit('commission-submit:' + profile.id, commissionEngine.policy().submit_per_hour, 60 * 60 * 1000, 'payment submissions');
  const rp = readCommissionProof(ctx, b);
  const args = { paymentId: ctx.params.id, driverProfileId: profile.id, message: b.message, reference: b.reference, proof: rp.proof };
  cm(() => cp.checkRespond(db, args));
  if (rp.file) await storeCommissionProof(profile, rp);
  const r = cm(() => cp.respondToInfo(db, args));
  audit(ctx.user.id, ctx.user.role, 'commission_payment_info_provided', 'commission_payment', r.payment.id, { new_proof: !!rp.proof });
  return { status: 200, body: { ...commissionEngine.paymentView(db, r.payment), thread: cp.driverThread(db, r.payment.id) } };
}, { idem: true });

// ---- admin side
route('GET', '/admin/commissions/overview', 'perm:commissions.view', () => ({ status: 200, body: { ...commissionEngine.adminOverview(db), policy: commissionEngine.publicPolicy(), queue: cp.queueSummary(db) } }));
route('GET', '/admin/commissions/payment-info', 'perm:commissions.view', () => ({ status: 200, body: commissionEngine.globalConfig(db).payment_info }));
route('PATCH', '/admin/commissions/payment-info', 'perm:commissions.manage', (ctx) => {
  const b = ctx.body || {};
  const cur = commissionEngine.globalConfig(db).payment_info;
  const str = (v, f, max) => { if (v === undefined) return undefined; const x = String(v == null ? '' : v).trim(); if (x.length > max) throw badRequest(f + ' too long', { field: f }); return x; };
  const next = {
    flexy: { number: str(b.flexy && b.flexy.number, 'flexy.number', 40) ?? (cur.flexy || {}).number ?? '', holder: str(b.flexy && b.flexy.holder, 'flexy.holder', 80) ?? (cur.flexy || {}).holder ?? '' },
    baridimob: { rip: str(b.baridimob && b.baridimob.rip, 'baridimob.rip', 40) ?? (cur.baridimob || {}).rip ?? '', holder: str(b.baridimob && b.baridimob.holder, 'baridimob.holder', 80) ?? (cur.baridimob || {}).holder ?? '' },
    chargily: { enabled: b.chargily && b.chargily.enabled !== undefined ? !!b.chargily.enabled : !!(cur.chargily || {}).enabled },
  };
  // shapes only (Algerian mobile / 20-digit RIP); an empty value clears the method. No checksum is verified.
  if (b.flexy && b.flexy.number !== undefined && next.flexy.number) next.flexy.number = cm(() => cp.normalizeFlexy(next.flexy.number));
  if (b.baridimob && b.baridimob.rip !== undefined && next.baridimob.rip) next.baridimob.rip = cm(() => cp.normalizeRip(next.baridimob.rip));
  db.prepare('UPDATE platform_config SET commission_payment_info = ?, updated_at = ?, updated_by = ? WHERE id = 1').run(JSON.stringify(next), nowIso(), ctx.user.id);
  audit(ctx.user.id, ctx.user.role, 'commission_payment_info_updated', 'platform_config', '1', { methods: Object.keys(next) });
  return { status: 200, body: next };
});
route('GET', '/admin/commissions/settlements', 'perm:commissions.view', (ctx) => {
  maybeRollSettlements();
  const p = parsePagination(ctx.query);
  const r = commissionEngine.listSettlements(db, { driverProfileId: ctx.query.driver_id || null, status: ctx.query.status || null, limit: p.page_size, offset: p.offset });
  const ids = r.rows.map((x) => x.id);
  const rows = ids.length ? db.prepare('SELECT * FROM commission_settlements WHERE id IN (' + ids.map(() => '?').join(',') + ') ORDER BY week_start DESC').all(...ids) : [];
  return { status: 200, body: { data: rows.map(settlementWithDriver), page: p.page, page_size: p.page_size, total: r.total } };
});
route('GET', '/admin/commissions/settlements/:id', 'perm:commissions.view', (ctx) => {
  const d = commissionEngine.settlementDetail(db, ctx.params.id);
  if (!d) throw notFound('Settlement');
  d.driver = driverBrief(d.driver_id);
  d.payments = db.prepare('SELECT * FROM commission_payments WHERE settlement_id = ? ORDER BY created_at DESC').all(d.id).map(paymentWithProof);
  return { status: 200, body: d };
});
route('GET', '/admin/commissions/unpaid', 'perm:commissions.view', () => {
  maybeRollSettlements();
  const rows = db.prepare(`SELECT driver_id, COUNT(*) AS settlements, SUM(due_dzd - paid_dzd) AS outstanding,
      SUM(CASE WHEN status = 'overdue' THEN due_dzd - paid_dzd ELSE 0 END) AS overdue, MIN(due_date) AS oldest_due_date
    FROM commission_settlements WHERE status IN ('due','partially_paid','overdue') AND (due_dzd - paid_dzd) > 0.005
    GROUP BY driver_id ORDER BY overdue DESC, outstanding DESC`).all();
  return { status: 200, body: { data: rows.map((r) => ({ driver: driverBrief(r.driver_id), settlements: r.settlements,
    outstanding_dzd: Math.round(r.outstanding * 100) / 100, overdue_dzd: Math.round(r.overdue * 100) / 100, oldest_due_date: r.oldest_due_date,
    blocked: r.overdue > 0.005 })) } };
});
route('GET', '/admin/commissions/payments', 'perm:commissions.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const nowMs = Date.now();
  const r = cm(() => cp.queuePayments(db, ctx.query, { limit: p.page_size, offset: p.offset }, nowMs));
  const data = r.rows.map((x) => ({ ...cp.decorateQueueRow(db, x, nowMs), proof_download_url: proofDownloadUrl(x), driver: driverBrief(x.driver_id) }));
  return { status: 200, body: { data, page: p.page, page_size: p.page_size, total: r.total, summary: cp.queueSummary(db, nowMs) } };
});
route('GET', '/admin/commissions/payments.csv', 'perm:commissions.view', (ctx) => {
  const r = cm(() => cp.paymentsCsv(db, ctx.query, (id) => (driverBrief(id) || {}).full_name));
  audit(ctx.user.id, ctx.user.role, 'commission_export', 'commission_payment', null, { rows: r.rows, from: ctx.query.from || null, to: ctx.query.to || null, week: ctx.query.week || null, status: ctx.query.status || null });
  return { status: 200, body: Buffer.from(r.csv, 'utf8'), contentType: 'text/csv; charset=utf-8', headers: { 'Content-Disposition': 'attachment; filename="commission-payments.csv"', 'Cache-Control': 'no-store' } };
});
route('GET', '/admin/commissions/payments/:id', 'perm:commissions.view', (ctx) => {
  const pay = db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(ctx.params.id);
  if (!pay) throw notFound('Payment');
  const nowMs = Date.now();
  return { status: 200, body: { ...cp.decorateQueueRow(db, pay, nowMs), proof_download_url: proofDownloadUrl(pay), driver: driverBrief(pay.driver_id), ...cp.paymentDetailStaff(db, pay, driverBrief) } };
});
route('GET', '/admin/commissions/consistency', 'perm:commissions.view', (ctx) => {
  return { status: 200, body: cm(() => cp.consistencyReport(db, { week: ctx.query.week || null, driverId: ctx.query.driver_id || null })) };
});
route('POST', '/admin/commissions/run-reminders', 'perm:commissions.manage', (ctx) => {
  const r = commissionTick(schedClock(), true);
  audit(ctx.user.id, ctx.user.role, 'commission_reminders_run', 'commission_settlement', null, r);
  return { status: 200, body: r };
});
function reviewCommissionPayment(ctx, approve) {
  const body = ctx.body || {};
  const r = cm(() => commissionEngine.reviewPayment(db, { paymentId: ctx.params.id, reviewerId: ctx.user.id, approve, reason: body.reason, reasonCode: body.reason_code, note: body.note }));
  audit(ctx.user.id, ctx.user.role, approve ? 'commission_payment_approved' : 'commission_payment_rejected', 'commission_payment', r.payment.id,
    { amount_dzd: r.payment.amount_dzd, settlement_id: r.payment.settlement_id, reason: approve ? undefined : r.payment.rejection_reason, reason_code: approve ? undefined : r.payment.rejection_code });
  const d = r.payment.driver_id;
  if (approve) {
    commissionNotify(d, 'commission_payment_approved', { amount: r.payment.amount_dzd, remaining: commissionEngine.outstandingOf(r.settlement) }, 'cpay:' + r.eventId, payData(r.payment));
    if (r.unblocked) commissionNotify(d, 'commission_unblocked', {}, 'cunblock:' + r.payment.id, { settlement_id: r.payment.settlement_id });
  } else {
    commissionNotify(d, 'commission_payment_rejected', { reason: rejectReasonText(r.payment) }, 'cpay:' + r.eventId, payData(r.payment, { reason_code: r.payment.rejection_code }));
  }
  return { status: 200, body: { payment: paymentWithProof(r.payment), settlement: commissionEngine.settlementOut(r.settlement), driver_unblocked: r.unblocked } };
}
route('POST', '/admin/commissions/payments/:id/request-info', 'perm:commissions.review', (ctx) => {
  const r = cm(() => cp.requestInfo(db, { paymentId: ctx.params.id, reviewerId: ctx.user.id, question: (ctx.body || {}).question }));
  audit(ctx.user.id, ctx.user.role, 'commission_payment_info_requested', 'commission_payment', r.payment.id, { settlement_id: r.payment.settlement_id });
  commissionNotify(r.payment.driver_id, 'commission_payment_needs_info', { question: r.question, days: commissionEngine.policy().needs_info_expiry_days }, 'cpay:' + r.eventId, payData(r.payment, { question: r.question }));
  return { status: 200, body: { payment: paymentWithProof(r.payment) } };
}, { idem: true });
route('POST', '/admin/commissions/payments/:id/notes', 'perm:commissions.review', (ctx) => {
  const id = cm(() => cp.addNote(db, { paymentId: ctx.params.id, userId: ctx.user.id, note: (ctx.body || {}).note }));
  audit(ctx.user.id, ctx.user.role, 'commission_payment_note_added', 'commission_payment', ctx.params.id, { event_id: id });
  return { status: 201, body: { id, payment_id: ctx.params.id, kind: 'note', visibility: 'staff' } };
});
route('POST', '/admin/commissions/payments/:id/approve', 'perm:commissions.review', (ctx) => reviewCommissionPayment(ctx, true), { idem: true });
route('POST', '/admin/commissions/payments/:id/reject', 'perm:commissions.review', (ctx) => reviewCommissionPayment(ctx, false), { idem: true });
route('POST', '/admin/commissions/settlements/:id/waive', 'perm:commissions.manage', (ctx) => {
  const r = cm(() => commissionEngine.waiveSettlement(db, { settlementId: ctx.params.id, by: ctx.user.id, reason: (ctx.body || {}).reason }));
  audit(ctx.user.id, ctx.user.role, 'commission_settlement_waived', 'commission_settlement', r.settlement.id, { reason: r.settlement.waived_reason, due_dzd: r.settlement.due_dzd });
  if (r.unblocked) commissionNotify(r.settlement.driver_id, 'commission_unblocked', {}, 'cunblock:w:' + r.settlement.id, { settlement_id: r.settlement.id });
  return { status: 200, body: { settlement: commissionEngine.settlementOut(r.settlement), driver_unblocked: r.unblocked } };
});
route('POST', '/admin/commissions/run-settlement', 'perm:commissions.manage', (ctx) => {
  const r = commissionEngine.rollSettlements(db);
  audit(ctx.user.id, ctx.user.role, 'commission_settlement_run', 'commission_settlement', null, r);
  return { status: 200, body: r };
});
route('GET', '/admin/commissions/rate-history', 'perm:commissions.view', (ctx) => {
  const rows = commissionEngine.rateHistory(db, { driverProfileId: ctx.query.driver_id || null, limit: 200 });
  return { status: 200, body: { data: rows.map((h) => ({ ...h, changed_by_user: userBrief(h.changed_by) })) } };
});
route('GET', '/admin/pricing/history', 'perm:config.view', () => {
  const pricing = db.prepare('SELECT * FROM pricing_history ORDER BY changed_at DESC LIMIT 200').all().map((h) => ({ ...h, changed_by_user: userBrief(h.changed_by) }));
  const commission = commissionEngine.rateHistory(db, { limit: 200 }).map((h) => ({ ...h, changed_by_user: userBrief(h.changed_by) }));
  return { status: 200, body: { pricing, commission } };
});
// ================================================================ Driver wallet V3 (2026-12-15, design/WALLET_V3.md)
// Prepaid balance + flat commission per completed ride (deducted in the trip-completion transaction, see POST /trips/:id/status).
// Money is stored as integer hundredths of a dinar (wallet.js). The flat amount is never returned by any driver / passenger endpoint.
function wm(fn) {
  try { return fn(); } catch (e) {
    if (e instanceof wallet.WalletError) {
      const code = e.status === 404 ? 'NOT_FOUND' : e.status === 409 ? 'CONFLICT' : 'VALIDATION_ERROR';
      throw new ApiError(e.status, code, e.message, { reason: e.code });
    }
    throw e;
  }
}
function walletNotify(profileId, type, vars, dedupe, data) {
  const p = getDriverProfile(profileId);
  if (!p) return 'skipped';
  return schedApi.sendProactive(p.user_id, type, vars, { dedupe, data: { wallet: true, ...(data || {}) } });
}
// After the completion commit: tell the driver when the balance just fell below 3 rides, or can no longer cover a ride (a notification failure never fails the ride).
function walletNotifyAfterRide(profileId, rideId, charge) {
  try {
    const c = wallet.crossing(charge);
    if (!c) return;
    walletNotify(profileId, c === 'empty' ? 'wallet_empty' : 'wallet_low', { rides: wallet.ridesLeft(db, profileId) }, 'wallet:' + c + ':' + rideId, { ride_id: rideId });
  } catch (e) { console.error('[wallet] notification failed (non-fatal): ' + (e && e.message ? e.message : e)); }
}
function walletProofCheck(ctx, b) { return readCommissionProof(ctx, b); }
async function storeWalletProof(profile, rp) {
  const client = requireStorage();
  const key = storage.buildObjectKey(profile.id, 'wallet_proof', rp.validated.ext);
  await client.put(key, rp.file.data, rp.validated.mime);
  rp.proof.storageKey = key; rp.proof.url = client.presignedGetUrl(key, 900);
}
function topupForDriver(profile, id) {
  const tp = wallet.get(db, id);
  if (!tp || tp.driver_id !== profile.id) throw notFound('Top-up'); // a driver can only ever see his own
  return tp;
}
const walletSubmitLimit = (profile) => rateLimit('wallet-topup:' + profile.id, wallet.policy().submit_per_hour, 60 * 60 * 1000, 'top-up submissions');

route('GET', '/drivers/wallet', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  return { status: 200, body: wallet.summary(db, profile.id) };
});
route('GET', '/drivers/wallet/ledger', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  return { status: 200, body: wm(() => wallet.ledgerPage(db, profile.id, { cursor: ctx.query.cursor, limit: ctx.query.limit })) };
});
route('GET', '/drivers/wallet/packages', 'required', (ctx) => {
  requireDriverProfile(ctx);
  const pol = wallet.policy();
  return { status: 200, body: { data: wallet.packages(db).map((x) => ({ id: x.id, price_dzd: x.price_dzd, rides: x.rides })), custom_amount: { min_dzd: pol.topup_min_dzd, max_dzd: pol.topup_max_dzd } } };
});
route('GET', '/drivers/wallet/topup-instructions', 'required', (ctx) => {
  requireDriverProfile(ctx);
  return { status: 200, body: wallet.instructions(db) };
});
route('POST', '/drivers/wallet/topups', 'required', async (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const b = ctx.multipart ? ctx.multipart.fields : (ctx.body || {});
  walletSubmitLimit(profile);
  const rp = walletProofCheck(ctx, b);
  const args = { driverProfileId: profile.id, method: String(b.method || ''), amountDzd: b.amount_dzd, packageId: b.package_id, reference: b.reference, proof: rp.proof };
  wm(() => wallet.checkTopup(db, args)); // every rule BEFORE the file is stored: a refused top-up leaves no blob behind
  if (rp.file) await storeWalletProof(profile, rp);
  const tp = wm(() => wallet.submitTopup(db, args));
  audit(ctx.user.id, ctx.user.role, 'wallet_topup_submitted', 'wallet_topup', tp.id, { method: tp.method, amount_dzd: wallet.fromCents(tp.amount_cents), package_id: tp.package_id });
  return { status: 201, body: wallet.topupOut(tp), resourceId: tp.id };
}, { idem: true });
route('GET', '/drivers/wallet/topups', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const p = parsePagination(ctx.query);
  const r = wallet.listForDriver(db, profile.id, { limit: p.page_size, offset: p.offset });
  return { status: 200, body: pageWrap(r.rows.map(wallet.topupOut), r.total, p) };
});
route('GET', '/drivers/wallet/topups/:id', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  return { status: 200, body: wallet.topupOut(topupForDriver(profile, ctx.params.id)) };
});
route('POST', '/drivers/wallet/topups/:id/respond', 'required', async (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  topupForDriver(profile, ctx.params.id);
  const b = ctx.multipart ? ctx.multipart.fields : (ctx.body || {});
  walletSubmitLimit(profile);
  const rp = walletProofCheck(ctx, b);
  const args = { topupId: ctx.params.id, driverProfileId: profile.id, message: b.message, reference: b.reference, proof: rp.proof };
  wm(() => wallet.checkRespond(db, args));
  if (rp.file) await storeWalletProof(profile, rp);
  const tp = wm(() => wallet.respond(db, args));
  audit(ctx.user.id, ctx.user.role, 'wallet_topup_info_provided', 'wallet_topup', tp.id, { new_proof: !!rp.proof });
  return { status: 200, body: wallet.topupOut(tp) };
}, { idem: true });

// ---- staff side (same permission model and audit trail as the commission payments)
function walletTopupStaff(tp) {
  return { ...wallet.topupStaffOut(tp), proof_download_url: proofDownloadUrl(tp), driver: driverBrief(tp.driver_id) };
}
route('GET', '/admin/wallet/topups', 'perm:commissions.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const r = wm(() => wallet.listForStaff(db, ctx.query, { limit: p.page_size, offset: p.offset }));
  const counts = {};
  for (const x of db.prepare('SELECT status, COUNT(*) AS c FROM wallet_topups GROUP BY status').all()) counts[x.status] = Number(x.c);
  return { status: 200, body: { ...pageWrap(r.rows.map(walletTopupStaff), r.total, p), summary: counts } };
});
route('GET', '/admin/wallet/topups/:id', 'perm:commissions.view', (ctx) => {
  const tp = wallet.get(db, ctx.params.id);
  if (!tp) throw notFound('Top-up');
  return { status: 200, body: { ...walletTopupStaff(tp), wallet: wallet.summary(db, tp.driver_id) } };
});
function reviewWalletTopup(ctx, action) {
  const body = ctx.body || {};
  const r = wm(() => wallet.review(db, withTransaction, { topupId: ctx.params.id, reviewerId: ctx.user.id, action, reasonCode: body.reason_code, reason: body.reason, question: body.question, note: body.note }));
  const tp = r.topup, amount = wallet.fromCents(tp.amount_cents);
  audit(ctx.user.id, ctx.user.role, 'wallet_topup_' + (action === 'approve' ? 'approved' : action === 'reject' ? 'rejected' : 'info_requested'), 'wallet_topup', tp.id,
    { driver_id: tp.driver_id, amount_dzd: amount, reason_code: tp.rejection_code || undefined });
  if (action === 'approve') walletNotify(tp.driver_id, 'wallet_topup_approved', { amount, rides: wallet.ridesLeft(db, tp.driver_id) }, 'wtopup:' + tp.id + ':approved', { topup_id: tp.id });
  else if (action === 'reject') walletNotify(tp.driver_id, 'wallet_topup_rejected', { amount, reason: rejectReasonText(tp) }, 'wtopup:' + tp.id + ':rejected', { topup_id: tp.id, reason_code: tp.rejection_code });
  else walletNotify(tp.driver_id, 'wallet_topup_needs_info', { question: tp.info_question }, 'wtopup:' + tp.id + ':info:' + Date.now(), { topup_id: tp.id });
  return { status: 200, body: { topup: walletTopupStaff(tp), wallet: wallet.summary(db, tp.driver_id), driver_unblocked: r.unblocked } };
}
route('POST', '/admin/wallet/topups/:id/approve', 'perm:commissions.review', (ctx) => reviewWalletTopup(ctx, 'approve'), { idem: true });
route('POST', '/admin/wallet/topups/:id/reject', 'perm:commissions.review', (ctx) => reviewWalletTopup(ctx, 'reject'), { idem: true });
route('POST', '/admin/wallet/topups/:id/request-info', 'perm:commissions.review', (ctx) => reviewWalletTopup(ctx, 'needs_info'), { idem: true });
route('GET', '/admin/wallet/packages', 'perm:commissions.view', () => ({ status: 200, body: { data: wallet.packages(db), reject_codes: wallet.REJECT_CODES } }));
route('PUT', '/admin/wallet/packages', 'perm:commissions.manage', (ctx) => {
  const next = wm(() => wallet.validatePackages((ctx.body || {}).packages));
  const before = wallet.packages(db), t = nowIso();
  withTransaction(db, () => {
    db.prepare('UPDATE platform_config SET wallet_packages = ?, updated_at = ?, updated_by = ? WHERE id = 1').run(JSON.stringify(next), t, ctx.user.id);
    db.prepare('INSERT INTO pricing_history (id, field, old_value, new_value, changed_by, changed_at) VALUES (?,?,?,?,?,?)').run(uuid(), 'wallet_packages', JSON.stringify(before), JSON.stringify(next), ctx.user.id, t);
  });
  invalidateConfig();
  audit(ctx.user.id, ctx.user.role, 'wallet_packages_updated', 'platform_config', '1', { count: next.length });
  return { status: 200, body: { data: next } };
});
route('GET', '/admin/wallet/drivers/:driverId', 'perm:commissions.view', (ctx) => {
  const p = getDriverProfile(ctx.params.driverId);
  if (!p) throw notFound('Driver');
  return { status: 200, body: { driver: driverBrief(p.id), wallet: wallet.summary(db, p.id), ...wm(() => wallet.ledgerPage(db, p.id, { cursor: ctx.query.cursor, limit: ctx.query.limit })) } };
});
// Staff correction of a balance (kind adjustment | refund). Needs an Idempotency-Key (or body.idempotency_key); the balance can never go below zero.
route('POST', '/admin/wallet/drivers/:driverId/adjustments', 'perm:commissions.manage', (ctx) => {
  const p = getDriverProfile(ctx.params.driverId);
  if (!p) throw notFound('Driver');
  const b = ctx.body || {};
  const key = ctx.req.headers['idempotency-key'] || b.idempotency_key;
  const reason = String(b.reason == null ? '' : b.reason).trim();
  if (reason.length < 3 || reason.length > 300) throw badRequest('reason is required (3-300 characters)', { field: 'reason' });
  const r = wm(() => wallet.adjust(db, withTransaction, { driverProfileId: p.id, kind: b.kind || 'adjustment', amountDzd: b.amount_dzd, key, reviewerId: ctx.user.id, rideId: isUuid(b.ride_id) ? b.ride_id : null }));
  if (r.applied) forceOfflineIfWalletBlocked(p.id);
  if (r.applied) audit(ctx.user.id, ctx.user.role, 'wallet_adjustment', 'driver_profile', p.id, { kind: b.kind || 'adjustment', amount_dzd: b.amount_dzd, reason });
  return { status: r.applied ? 201 : 200, body: { applied: r.applied, ledger_id: r.id, wallet: wallet.summary(db, p.id) } };
});

route('PATCH', '/admin/drivers/:driverId/commission-rate', 'perm:pricing.edit', (ctx) => {
  const p = getDriverProfile(ctx.params.driverId);
  if (!p) throw notFound('Driver');
  const r = (ctx.body || {}).rate;
  const v = cm(() => commissionEngine.setDriverRate(db, { driverProfileId: p.id, rate: r === undefined ? null : r, by: ctx.user.id, note: (ctx.body || {}).note }));
  audit(ctx.user.id, ctx.user.role, 'driver_commission_rate_set', 'driver_profile', p.id, { rate: v });
  return { status: 200, body: { driver_id: p.id, commission_rate: commissionEngine.effectiveRate(db, p.id), is_override: v !== null } };
});
route('GET', '/admin/drivers/:driverId/commission', 'perm:commissions.view', (ctx) => {
  const p = getDriverProfile(ctx.params.driverId);
  if (!p) throw notFound('Driver');
  const pg = parsePagination(ctx.query);
  const r = commissionEngine.listSettlements(db, { driverProfileId: p.id, limit: pg.page_size, offset: pg.offset });
  return { status: 200, body: { driver: driverBrief(p.id), summary: commissionEngine.driverSummary(db, p.id), settlements: r.rows, total: r.total,
    rate_history: commissionEngine.rateHistory(db, { driverProfileId: p.id, limit: 50 }) } };
});

// ================================================================ Admin: full detail by ID
route('GET', '/admin/rides/:id', 'perm:rides.view', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.id);
  if (!r) throw notFound('Ride');
  const trip = db.prepare('SELECT * FROM trips WHERE ride_id = ?').get(r.id);
  return { status: 200, body: {
    ride: rideOut(r), trip: trip ? tripOut(trip) : null,
    trip_events: trip ? db.prepare('SELECT * FROM trip_status_events WHERE trip_id = ? ORDER BY created_at').all(trip.id) : [],
    driver_offers: db.prepare('SELECT * FROM driver_offers WHERE ride_id = ? ORDER BY updated_at DESC').all(r.id).map((o) => offerOutFull(o, true)),
    offers: db.prepare('SELECT * FROM ride_offers WHERE ride_id = ? ORDER BY created_at').all(r.id).map(offerOut),
    payment: (() => { const p = db.prepare('SELECT * FROM payments WHERE reference_type = ? AND reference_id = ?').get('ride', r.id); return p ? paymentOut(p) : null; })(),
    commission: db.prepare('SELECT source_type, gross_dzd, rate, commission_dzd, status FROM commission_accruals WHERE source_type = ? AND source_id = ?').get('ride', r.id) || null,
    rider: userBrief(r.rider_id), driver: r.driver_id ? driverBrief(r.driver_id) : null } };
});
route('GET', '/admin/parcels/:id', 'perm:parcels.view', (ctx) => {
  const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.id);
  if (!p) throw notFound('Parcel');
  return { status: 200, body: {
    parcel: parcelOut(p), // never includes the PIN
    events: db.prepare('SELECT * FROM parcel_events WHERE parcel_id = ? ORDER BY created_at').all(p.id),
    pin_status: pinStatusOut(p), pin_events: pinEventsOut('parcel', p.id),
    sender: userBrief(p.sender_id), driver: p.driver_id ? driverBrief(p.driver_id) : null,
    commission: db.prepare('SELECT source_type, gross_dzd, rate, commission_dzd, status FROM commission_accruals WHERE source_type = ? AND source_id = ?').get('parcel', p.id) || null } };
});
route('GET', '/admin/goods-deliveries/:id', 'perm:goods.view', (ctx) => {
  const g = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(ctx.params.id);
  if (!g) throw notFound('Goods delivery');
  return { status: 200, body: {
    goods_delivery: goodsOut(g),
    pin_status: pinStatusOut(g), pin_events: pinEventsOut('goods', g.id),
    sender: userBrief(g.sender_id), driver: g.driver_id ? driverBrief(g.driver_id) : null,
    commission: db.prepare('SELECT source_type, gross_dzd, rate, commission_dzd, status FROM commission_accruals WHERE source_type = ? AND source_id = ?').get('goods_delivery', g.id) || null } };
});
route('GET', '/admin/food-orders/:id', 'perm:goods.view', (ctx) => {
  const o = getFoodOrder(ctx.params.id);
  if (!o) throw notFound('Food order');
  return { status: 200, body: {
    food_order: foodOrderOut(o),
    pin_status: pinStatusOut(o), pin_events: pinEventsOut('food', o.id),
    customer: userBrief(o.user_id), driver: o.driver_id ? driverBrief(o.driver_id) : null,
    commission: db.prepare('SELECT source_type, gross_dzd, rate, commission_dzd, status FROM commission_accruals WHERE source_type = ? AND source_id = ?').get('food_order', o.id) || null } };
});
route('GET', '/admin/drivers/:driverId', 'perm:drivers.view', (ctx) => {
  const p = getDriverProfile(ctx.params.driverId);
  if (!p) throw notFound('Driver');
  const docs = db.prepare('SELECT type, status FROM documents WHERE driver_id = ?').all(p.id);
  const counts = {
    rides: db.prepare('SELECT COUNT(*) AS c FROM rides WHERE driver_id = ?').get(p.id).c,
    parcels: db.prepare('SELECT COUNT(*) AS c FROM parcels WHERE driver_id = ?').get(p.id).c,
    goods: db.prepare('SELECT COUNT(*) AS c FROM goods_deliveries WHERE driver_id = ?').get(p.id).c,
    food_orders: db.prepare('SELECT COUNT(*) AS c FROM food_orders WHERE driver_id = ?').get(p.id).c };
  return { status: 200, body: { driver: driverSelfOut(p), user: userBrief(p.user_id), vehicle: vehicleOut(p.id), documents: docs, jobs: counts,
    commission: commissionEngine.driverSummary(db, p.id) } };
});

// ================================================================ Admin: cancellation (reason + audit + notify)
function adminCancelReason(body) {
  const r = String((body && body.reason) || '').trim();
  if (r.length < 3) throw badRequest('reason is required (min 3 characters)', { field: 'reason' });
  if (r.length > 500) throw badRequest('reason is too long (max 500)', { field: 'reason' });
  return r;
}
route('POST', '/admin/rides/:id/cancel', 'perm:rides.cancel', (ctx) => {
  const reason = adminCancelReason(ctx.body);
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.id);
  if (!r) throw notFound('Ride');
  if (['completed', 'cancelled'].includes(r.status)) throw conflict('Ride is already ' + r.status);
  const t = nowIso();
  withTransaction(db, () => {
    db.prepare("UPDATE rides SET status = 'cancelled', cancel_reason = 'other', cancel_note = ?, updated_at = ? WHERE id = ?").run('admin: ' + reason, t, r.id);
    db.prepare("UPDATE trips SET status = 'cancelled', updated_at = ? WHERE ride_id = ? AND status != 'completed'").run(t, r.id);
  });
  closeOffersForRide(r.id, 'closed_ride_cancelled');
  audit(ctx.user.id, ctx.user.role, 'admin_ride_cancelled', 'ride', r.id, { reason, previous_status: r.status });
  notify(r.rider_id, 'ride_cancelled_by_admin', 'Ride cancelled', 'Your ride was cancelled by BUBU support.', { ride_id: r.id });
  if (r.driver_id) notifyDriverUser(r.driver_id, 'ride_cancelled_by_admin', 'Ride cancelled', 'This ride was cancelled by BUBU support.', { ride_id: r.id });
  return { status: 200, body: rideOut(db.prepare('SELECT * FROM rides WHERE id = ?').get(r.id)) };
}, { idem: true });
route('POST', '/admin/parcels/:id/cancel', 'perm:parcels.cancel', (ctx) => {
  const reason = adminCancelReason(ctx.body);
  const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(ctx.params.id);
  if (!p) throw notFound('Parcel');
  if (['delivered', 'cancelled'].includes(p.status)) throw conflict('Parcel is already ' + p.status);
  db.prepare("UPDATE parcels SET status = 'cancelled', updated_at = ? WHERE id = ?").run(nowIso(), p.id);
  audit(ctx.user.id, ctx.user.role, 'admin_parcel_cancelled', 'parcel', p.id, { reason, previous_status: p.status });
  notify(p.sender_id, 'parcel_cancelled_by_admin', 'Parcel cancelled', 'Your parcel was cancelled by BUBU support.', { parcel_id: p.id });
  if (p.driver_id) notifyDriverUser(p.driver_id, 'parcel_cancelled_by_admin', 'Parcel cancelled', 'This parcel was cancelled by BUBU support.', { parcel_id: p.id });
  return { status: 200, body: parcelOut(db.prepare('SELECT * FROM parcels WHERE id = ?').get(p.id)) };
}, { idem: true });
route('POST', '/admin/goods-deliveries/:id/cancel', 'perm:goods.cancel', (ctx) => {
  const reason = adminCancelReason(ctx.body);
  const g = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(ctx.params.id);
  if (!g) throw notFound('Goods delivery');
  if (['delivered', 'cancelled'].includes(g.status)) throw conflict('Goods delivery is already ' + g.status);
  db.prepare("UPDATE goods_deliveries SET status = 'cancelled', updated_at = ? WHERE id = ?").run(nowIso(), g.id);
  audit(ctx.user.id, ctx.user.role, 'admin_goods_cancelled', 'goods_delivery', g.id, { reason, previous_status: g.status });
  notify(g.sender_id, 'goods_cancelled_by_admin', 'Delivery cancelled', 'Your delivery was cancelled by BUBU support.', { goods_delivery_id: g.id });
  if (g.driver_id) notifyDriverUser(g.driver_id, 'goods_cancelled_by_admin', 'Delivery cancelled', 'This delivery was cancelled by BUBU support.', { goods_delivery_id: g.id });
  return { status: 200, body: goodsOut(db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(g.id)) };
}, { idem: true });
route('POST', '/admin/food-orders/:id/cancel', 'perm:goods.cancel', (ctx) => {
  const reason = adminCancelReason(ctx.body);
  const o = getFoodOrder(ctx.params.id);
  if (!o) throw notFound('Food order');
  if (['delivered', 'cancelled'].includes(o.status)) throw conflict('Food order is already ' + o.status);
  db.prepare("UPDATE food_orders SET status = 'cancelled', updated_at = ? WHERE id = ?").run(nowIso(), o.id);
  audit(ctx.user.id, ctx.user.role, 'admin_food_order_cancelled', 'food_order', o.id, { reason, previous_status: o.status });
  notify(o.user_id, 'food_order_cancelled_by_admin', 'Order cancelled', 'Your food order was cancelled by BUBU support.', { food_order_id: o.id });
  if (o.driver_id) notifyDriverUser(o.driver_id, 'food_order_cancelled_by_admin', 'Order cancelled', 'This order was cancelled by BUBU support.', { food_order_id: o.id });
  return { status: 200, body: foodOrderOut(getFoodOrder(o.id)) };
}, { idem: true });

// ================================================================ Driver work history (My Trips / Deliveries / Parcels)
// One endpoint for the driver's finished work, filterable by kind. Scoped to the caller only.
route('GET', '/drivers/history', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const p = parsePagination(ctx.query);
  const kind = ctx.query.kind || 'all';
  if (!['all', 'rides', 'deliveries', 'parcels'].includes(kind)) throw badRequest('kind must be all, rides, deliveries or parcels', { field: 'kind' });
  const items = [];
  const acc = (type, id) => db.prepare('SELECT commission_dzd, rate FROM commission_accruals WHERE source_type = ? AND source_id = ?').get(type, id) || null;
  if (kind === 'all' || kind === 'rides') {
    for (const r of db.prepare("SELECT * FROM rides WHERE driver_id = ? AND status IN ('completed','cancelled') ORDER BY updated_at DESC LIMIT 200").all(profile.id))
      items.push({ kind: 'ride', id: r.id, status: r.status, amount_dzd: r.fare_dzd, pickup: r.pickup_text || null, dropoff: r.dropoff_text || null, at: r.updated_at, commission: acc('ride', r.id) });
  }
  if (kind === 'all' || kind === 'parcels') {
    for (const x of db.prepare("SELECT * FROM parcels WHERE driver_id = ? AND status IN ('delivered','cancelled') ORDER BY updated_at DESC LIMIT 200").all(profile.id))
      items.push({ kind: 'parcel', id: x.id, status: x.status, amount_dzd: x.price_dzd, pickup: x.pickup_text || null, dropoff: x.dropoff_text || null, at: x.updated_at, commission: acc('parcel', x.id) });
  }
  if (kind === 'all' || kind === 'deliveries') {
    for (const g of db.prepare("SELECT * FROM goods_deliveries WHERE driver_id = ? AND status IN ('delivered','cancelled') ORDER BY updated_at DESC LIMIT 200").all(profile.id))
      items.push({ kind: 'goods', id: g.id, status: g.status, amount_dzd: g.fare_dzd, pickup: g.pickup_text || null, dropoff: g.dropoff_text || null, at: g.updated_at, commission: acc('goods_delivery', g.id) });
    for (const o of db.prepare("SELECT * FROM food_orders WHERE driver_id = ? AND status IN ('delivered','cancelled') ORDER BY updated_at DESC LIMIT 200").all(profile.id))
      items.push({ kind: 'food', id: o.id, status: o.status, amount_dzd: o.delivery_fee_dzd, pickup: (getRestaurant(o.restaurant_id) || {}).name || null, dropoff: o.delivery_address_text || null, at: o.updated_at, commission: acc('food_order', o.id) });
  }
  items.sort((a, b) => (a.at < b.at ? 1 : -1));
  return { status: 200, body: { data: items.slice(p.offset, p.offset + p.page_size), page: p.page, page_size: p.page_size, total: items.length } };
});
// Admin vehicle management (drivers.manage): correct details or deactivate a vehicle; audited.
route('PATCH', '/admin/drivers/:driverId/vehicle', 'perm:drivers.manage', (ctx) => {
  const prof = getDriverProfile(ctx.params.driverId);
  if (!prof) throw notFound('Driver');
  const v = db.prepare('SELECT * FROM vehicles WHERE driver_id = ? ORDER BY is_active DESC, created_at DESC LIMIT 1').get(prof.id);
  if (!v) throw notFound('Vehicle');
  const b = ctx.body || {};
  const sets = [], vals = [];
  for (const [f, max] of [['make', 60], ['model', 60], ['color', 40], ['plate_number', 30]]) {
    if (b[f] === undefined) continue;
    const x = String(b[f] || '').trim();
    if (!x && f !== 'color') throw badRequest(f + ' cannot be empty', { field: f });
    checkTextLen(x, max, f); sets.push(f + ' = ?'); vals.push(x || null);
  }
  if (b.year !== undefined) { const y = Number(b.year); if (!Number.isInteger(y) || y < 1980 || y > new Date().getFullYear() + 1) throw badRequest('year out of range', { field: 'year' }); sets.push('year = ?'); vals.push(y); }
  if (b.is_active !== undefined) { sets.push('is_active = ?'); vals.push(b.is_active ? 1 : 0); }
  if (!sets.length) throw badRequest('nothing to update');
  sets.push('updated_at = ?'); vals.push(nowIso());
  db.prepare('UPDATE vehicles SET ' + sets.join(', ') + ' WHERE id = ?').run(...vals, v.id);
  audit(ctx.user.id, ctx.user.role, 'admin_vehicle_updated', 'vehicle', v.id, b);
  return { status: 200, body: db.prepare('SELECT * FROM vehicles WHERE id = ?').get(v.id) };
});

// ================================================================ Multi-driver competitive negotiation (2026-12-03)
// One ride request is visible to every eligible driver. EACH driver negotiates independently with the passenger in his own
// thread (driver_offers + offer_events). Invariants:
//  * a ride is NEVER confirmed by a driver's action — only when the PASSENGER accepts a specific thread;
//  * a driver accepting the passenger's counter only moves the thread to `driver_accepted`; the passenger must still confirm;
//  * confirmation is one transaction: ride + trip created, chosen thread accepted, every other thread closed_other_selected;
//  * turn-taking: a party can counter only when the OTHER party acted last; stale clients send expected_version (409 on mismatch);
//  * every fare is bounded server-side (50%–300% of the estimate); offers expire (OFFER_TTL_SEC) and late accepts are refused.
const OFFER_TTL_SEC = 120;
const OPEN_RIDE_STATUSES = ['searching', 'offered', 'counter_offered'];
const ACTIVE_OFFER = ['pending', 'countered', 'driver_accepted'];
function offerExpiry() { return new Date(Date.now() + OFFER_TTL_SEC * 1000).toISOString(); }
function addOfferEvent(offerId, role, actorId, type, fare) {
  db.prepare('INSERT INTO offer_events (id, offer_id, actor_role, actor_id, event_type, fare_dzd, created_at) VALUES (?,?,?,?,?,?,?)')
    .run(uuid(), offerId, role, actorId || null, type, fare ?? null, nowIso());
}
function expireStaleOffers(rideId) {
  const now = nowIso();
  const rows = db.prepare("SELECT id FROM driver_offers WHERE status IN ('pending','countered','driver_accepted') AND expires_at <= ?" + (rideId ? ' AND ride_id = ?' : ''))
    .all(...(rideId ? [now, rideId] : [now]));
  for (const r of rows) {
    db.prepare("UPDATE driver_offers SET status = 'expired', version = version + 1, updated_at = ? WHERE id = ? AND status IN ('pending','countered','driver_accepted')").run(now, r.id);
    addOfferEvent(r.id, 'system', null, 'expired', null);
  }
}
function closeOffersForRide(rideId, status, exceptOfferId) {
  const rows = db.prepare("SELECT id, driver_id FROM driver_offers WHERE ride_id = ? AND status IN ('pending','countered','driver_accepted')" + (exceptOfferId ? ' AND id != ?' : ''))
    .all(...(exceptOfferId ? [rideId, exceptOfferId] : [rideId]));
  const t = nowIso();
  for (const r of rows) {
    db.prepare('UPDATE driver_offers SET status = ?, version = version + 1, updated_at = ? WHERE id = ?').run(status, t, r.id);
    addOfferEvent(r.id, 'system', null, status === 'closed_ride_cancelled' ? 'closed_cancelled' : 'closed_other_selected', null);
    notifyDriverUser(r.driver_id, status === 'closed_ride_cancelled' ? 'offer_closed_cancelled' : 'offer_closed_other_selected',
      status === 'closed_ride_cancelled' ? 'Request cancelled' : 'Passenger chose another driver', 'This request is closed.', { ride_id: rideId, offer_id: r.id });
  }
  return rows.length;
}
// Driver -> pickup distance and ETA, computable only when both positions are known (straight-line / 25 km/h urban average; never invented).
function pickupEta(prof, ride) {
  if (!prof || !ride || prof.current_latitude == null || prof.current_longitude == null || ride.pickup_lat == null || ride.pickup_lng == null) return { distance_to_pickup_km: null, eta_minutes: null, eta_min: null };
  const km = haversineKm({ latitude: prof.current_latitude, longitude: prof.current_longitude }, { latitude: ride.pickup_lat, longitude: ride.pickup_lng });
  if (km == null) return { distance_to_pickup_km: null, eta_minutes: null, eta_min: null };
  const eta = Math.max(1, Math.ceil(km / 25 * 60));
  return { distance_to_pickup_km: round2(km), eta_minutes: eta, eta_min: eta };
}
function offerOutFull(o, withEvents) {
  const prof = getDriverProfile(o.driver_id);
  const u = prof ? getUser(prof.user_id) : null;
  const out = { id: o.id, ride_id: o.ride_id, driver_id: o.driver_id,
    driver: prof ? { id: prof.id, full_name: u ? u.full_name : null, average_rating: prof.average_rating, ratings_count: prof.ratings_count,
      total_trips: prof.total_trips, vehicle: vehicleOut(prof.id) } : null,
    current_fare_dzd: o.current_fare_dzd, last_actor: o.last_actor, status: o.status, version: o.version, expires_at: o.expires_at,
    ...pickupEta(prof, db.prepare('SELECT pickup_lat, pickup_lng FROM rides WHERE id = ?').get(o.ride_id)),
    created_at: o.created_at, updated_at: o.updated_at };
  if (withEvents) out.events = db.prepare('SELECT actor_role, event_type, fare_dzd, created_at FROM offer_events WHERE offer_id = ? ORDER BY created_at, rowid').all(o.id);
  return out;
}
function rideForNegotiation(rideId) {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(rideId);
  if (!r) throw notFound('Ride');
  if (r.expires_at && r.expires_at <= nowIso() && OPEN_RIDE_STATUSES.includes(r.status)) throw conflict('Request has expired');
  if (!OPEN_RIDE_STATUSES.includes(r.status)) throw conflict('Ride is no longer negotiating (status: ' + r.status + ')');
  return r;
}
function boundedFare(r, fare) { return assertFareInRange(fare, estimateFare(r.vehicle_type, r.distance_km ?? 5.2, r.pickup_wilaya), 'fare_dzd'); }
function loadOffer(id) {
  const o = db.prepare('SELECT * FROM driver_offers WHERE id = ?').get(id);
  if (!o) throw notFound('Offer');
  return o;
}
// Who is the caller in this thread? 'passenger' (ride owner) or 'driver' (thread's driver); anyone else is refused.
function offerParty(ctx, o, r) {
  if (r.rider_id === ctx.user.id) return 'passenger';
  const prof = getDriverProfileByUser(ctx.user.id);
  if (prof && prof.id === o.driver_id) return 'driver';
  throw forbidden('You are not a party to this offer');
}
function checkVersion(o, body) {
  if (body && body.expected_version !== undefined && Number(body.expected_version) !== o.version) throw conflict('Offer changed (version ' + o.version + '); refresh and retry');
}
function liveOffer(o) {
  if (!ACTIVE_OFFER.includes(o.status)) throw conflict('Offer is ' + o.status);
  if (o.expires_at <= nowIso()) { expireStaleOffers(o.ride_id); throw new ApiError(410, 'OFFER_EXPIRED', 'Offer has expired'); }
}

// ---- driver opens (or re-opens) his thread on a ride
route('POST', '/rides/:rideId/driver-offers', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const r = rideForNegotiation(ctx.params.rideId);
  requireRideDriver(profile, r.vehicle_type, r); // approved + online + vehicle match + NOT commission-blocked + women-only eligibility
  const id = openDriverOffer(ctx.user, profile, r, ctx.body || {}, 'driver');
  return { status: 201, body: offerOutFull(loadOffer(id), true), resourceId: id };
}, { idem: true });
// Shared by POST /rides/:id/driver-offers and mesh DRIVER_ACK (contracts v2 §3). The caller has already
// checked driver eligibility. Opens (or re-opens) the driver's thread; returns the offer id.
function openDriverOffer(user, profile, r, body, actorRole) {
  expireStaleOffers(r.id);
  const t = nowIso();
  const asIs = body.fare_dzd === undefined || body.fare_dzd === null;
  const fare = asIs ? r.fare_dzd : boundedFare(r, body.fare_dzd);
  const existing = db.prepare('SELECT * FROM driver_offers WHERE ride_id = ? AND driver_id = ?').get(r.id, profile.id);
  let id;
  withTransaction(db, () => {
    if (existing && ACTIVE_OFFER.includes(existing.status)) throw conflict('You already have an open offer on this ride (use /driver-offers/:id/counter)');
    if (existing) { // previous thread ended (expired/rejected): restart it
      id = existing.id;
      db.prepare("UPDATE driver_offers SET current_fare_dzd = ?, last_actor = 'driver', status = ?, version = version + 1, expires_at = ?, updated_at = ? WHERE id = ?")
        .run(fare, asIs ? 'driver_accepted' : 'pending', offerExpiry(), t, id);
    } else {
      id = uuid();
      db.prepare("INSERT INTO driver_offers (id, ride_id, driver_id, current_fare_dzd, last_actor, status, version, expires_at, created_at, updated_at) VALUES (?,?,?,?, 'driver', ?, 1, ?, ?, ?)")
        .run(id, r.id, profile.id, fare, asIs ? 'driver_accepted' : 'pending', offerExpiry(), t, t);
    }
    addOfferEvent(id, actorRole || 'driver', user.id, asIs ? 'driver_accepted' : 'offer_created', fare);
  });
  notify(r.rider_id, 'offer_received', 'New driver offer', (getUser(user.id) || {}).full_name + ' offers ' + fare + ' DA.', { ride_id: r.id, offer_id: id });
  return id;
}

// ---- rider: every driver's thread; driver: only his own
route('GET', '/rides/:rideId/driver-offers', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(ctx.params.rideId);
  if (!r) throw notFound('Ride');
  expireStaleOffers(r.id);
  let rows;
  if (r.rider_id === ctx.user.id || isAdminUser(ctx.user)) rows = db.prepare('SELECT * FROM driver_offers WHERE ride_id = ? ORDER BY updated_at DESC').all(r.id);
  else {
    const prof = getDriverProfileByUser(ctx.user.id);
    if (!prof) throw forbidden('Not allowed');
    rows = db.prepare('SELECT * FROM driver_offers WHERE ride_id = ? AND driver_id = ?').all(r.id, prof.id);
    // Security v3: a driver with no thread on this ride learns nothing about it (status / fare were readable by any driver).
    if (!rows.length) throw forbidden('You have no negotiation thread on this ride');
  }
  return { status: 200, body: { data: rows.map((o) => offerOutFull(o, true)), ride_status: r.status, passenger_fare_dzd: r.fare_dzd, offer_ttl_sec: OFFER_TTL_SEC } };
});
// ---- driver: his active threads (so the app can show waiting / countered / closed states)
route('GET', '/driver-offers/mine', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  expireStaleOffers();
  const rows = db.prepare("SELECT * FROM driver_offers WHERE driver_id = ? AND updated_at > ? ORDER BY updated_at DESC LIMIT 50")
    .all(profile.id, new Date(Date.now() - 3600 * 1000).toISOString());
  return { status: 200, body: { data: rows.map((o) => ({ ...offerOutFull(o, true), ride: rideOut(db.prepare('SELECT * FROM rides WHERE id = ?').get(o.ride_id)) })) } };
});

// ---- counter (either party, turn-based, versioned)
route('POST', '/driver-offers/:id/counter', 'required', (ctx) => {
  let o = loadOffer(ctx.params.id);
  const r0 = db.prepare('SELECT * FROM rides WHERE id = ?').get(o.ride_id);
  if (!r0) throw notFound('Ride');
  offerParty(ctx, o, r0); // authorise BEFORE revealing the ride's negotiation state (v3)
  const r = rideForNegotiation(o.ride_id);
  const party = offerParty(ctx, o, r);
  expireStaleOffers(r.id); o = loadOffer(o.id); liveOffer(o);
  checkVersion(o, ctx.body);
  if (o.last_actor === party) throw conflict('Waiting for the other party to respond');
  if (party === 'driver') requireRideDriver(getDriverProfile(o.driver_id), r.vehicle_type, r);
  const fare = boundedFare(r, (ctx.body || {}).fare_dzd);
  const t = nowIso();
  withTransaction(db, () => {
    db.prepare('UPDATE driver_offers SET current_fare_dzd = ?, last_actor = ?, status = ?, version = version + 1, expires_at = ?, updated_at = ? WHERE id = ? AND version = ?')
      .run(fare, party, party === 'driver' ? 'pending' : 'countered', offerExpiry(), t, o.id, o.version);
    addOfferEvent(o.id, party, ctx.user.id, 'counteroffer', fare);
  });
  if (party === 'passenger') notifyDriverUser(o.driver_id, 'offer_countered', 'Passenger countered', 'New price: ' + fare + ' DA.', { ride_id: r.id, offer_id: o.id });
  else notify(r.rider_id, 'offer_countered', 'Driver countered', 'New price: ' + fare + ' DA.', { ride_id: r.id, offer_id: o.id });
  return { status: 200, body: offerOutFull(loadOffer(o.id), true) };
}, { idem: true });

// ---- accept. Driver: agrees to the passenger's current price (thread → driver_accepted). Passenger: CONFIRMS the ride.
route('POST', '/driver-offers/:id/accept', 'required', (ctx) => {
  let o = loadOffer(ctx.params.id);
  let r = db.prepare('SELECT * FROM rides WHERE id = ?').get(o.ride_id);
  if (!r) throw notFound('Ride');
  const party = offerParty(ctx, o, r);
  expireStaleOffers(r.id); o = loadOffer(o.id); liveOffer(o);
  checkVersion(o, ctx.body);
  const t = nowIso();
  if (party === 'driver') {
    if (o.last_actor !== 'passenger') throw conflict('Nothing to accept: the passenger has not countered');
    requireRideDriver(getDriverProfile(o.driver_id), r.vehicle_type, r);
    withTransaction(db, () => {
      db.prepare("UPDATE driver_offers SET status = 'driver_accepted', last_actor = 'driver', version = version + 1, expires_at = ?, updated_at = ? WHERE id = ?").run(offerExpiry(), t, o.id);
      addOfferEvent(o.id, 'driver', ctx.user.id, 'driver_accepted', o.current_fare_dzd);
    });
    notify(r.rider_id, 'offer_driver_accepted', 'Driver accepted your price', 'Confirm to book this driver.', { ride_id: r.id, offer_id: o.id });
    return { status: 200, body: offerOutFull(loadOffer(o.id), true) };
  }
  return { status: 200, body: confirmOfferAsPassenger(ctx.user, o, r) };
}, { idem: true });
// Passenger confirmation (shared by POST /driver-offers/:id/accept and mesh BOOKING_CONFIRM): ride + trip
// created atomically, chosen thread accepted, every other thread closed. Only the PASSENGER can reach this.
function confirmOfferAsPassenger(user, o, r) {
  const t = nowIso();
  if (r.rider_id !== user.id) throw forbidden('Only the passenger can confirm a ride');
  // passenger confirms — only the driver's CURRENT price (last actor must be the driver)
  if (o.last_actor !== 'driver') throw conflict('Waiting for the driver to answer your counter-offer');
  r = rideForNegotiation(r.id);
  const driverProfile = getDriverProfile(o.driver_id);
  if (!driverProfile) throw conflict('Driver not found');
  requireRideDriver(driverProfile, r.vehicle_type, r, { bind: true }); // still approved / online / funded wallet / women-only eligible
  const ride = withTransaction(db, () => {
    const claimed = db.prepare("UPDATE rides SET status = 'accepted', fare_dzd = ?, driver_id = ?, updated_at = ? WHERE id = ? AND status IN ('searching','offered','counter_offered')")
      .run(o.current_fare_dzd, o.driver_id, t, r.id);
    if (claimed.changes !== 1) throw conflict('Ride was already confirmed or cancelled');
    db.prepare("UPDATE driver_offers SET status = 'accepted', version = version + 1, updated_at = ? WHERE id = ? AND status IN ('pending','countered','driver_accepted')").run(t, o.id);
    addOfferEvent(o.id, 'passenger', user.id, 'accepted', o.current_fare_dzd);
    closeOffersForRide(r.id, 'closed_other_selected', o.id);
    db.prepare("UPDATE ride_offers SET status = 'declined', updated_at = ? WHERE ride_id = ? AND status = 'pending'").run(t, r.id);
    const tripId = uuid();
    db.prepare('INSERT INTO trips (id, ride_id, rider_id, driver_id, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?)').run(tripId, r.id, r.rider_id, o.driver_id, 'matched', t, t);
    db.prepare('INSERT INTO trip_status_events (id, trip_id, from_status, to_status, actor, created_at) VALUES (?,?,?,?,?,?)').run(uuid(), tripId, null, 'matched', 'rider', t);
    return db.prepare('SELECT * FROM rides WHERE id = ?').get(r.id);
  });
  notifyDriverUser(o.driver_id, 'ride_confirmed', 'Ride confirmed', 'The passenger chose you at ' + o.current_fare_dzd + ' DA.', { ride_id: r.id, offer_id: o.id });
  notify(r.rider_id, 'ride_matched', 'Driver confirmed', 'Fare agreed at ' + o.current_fare_dzd + ' DA.', { ride_id: r.id });
  return { ride: rideOut(ride), offer: offerOutFull(loadOffer(o.id), true) };
}

// ---- reject (either party) — closes only THIS thread
route('POST', '/driver-offers/:id/reject', 'required', (ctx) => {
  let o = loadOffer(ctx.params.id);
  const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(o.ride_id);
  if (!r) throw notFound('Ride');
  const party = offerParty(ctx, o, r);
  if (!ACTIVE_OFFER.includes(o.status)) throw conflict('Offer is ' + o.status);
  checkVersion(o, ctx.body);
  const t = nowIso();
  withTransaction(db, () => {
    db.prepare("UPDATE driver_offers SET status = 'rejected', version = version + 1, updated_at = ? WHERE id = ?").run(t, o.id);
    addOfferEvent(o.id, party, ctx.user.id, 'rejected', o.current_fare_dzd);
  });
  if (party === 'passenger') notifyDriverUser(o.driver_id, 'offer_rejected', 'Offer declined', 'The passenger declined your offer.', { ride_id: r.id, offer_id: o.id });
  else notify(r.rider_id, 'offer_rejected', 'Driver withdrew', 'A driver withdrew his offer.', { ride_id: r.id, offer_id: o.id });
  return { status: 200, body: offerOutFull(loadOffer(o.id), true) };
}, { idem: true });

// ================================================================ Contracts v2 (2026-12-03) — design/CONTRACTS_V2.md
// ---- small in-memory rate limiter (single process; see design/status/security_backend.md for the multi-node caveat)
// Security v3 (N1): DB-backed fixed-window limiter (table rate_limits). Survives restarts and is shared by every instance
// on the same database (Postgres). Keys are hashed so phones / IPs are not stored in clear.
function rlTake(key, windowMs) {
  const now = Date.now(), k = sha256('rl:' + key).slice(0, 40), cut = now - windowMs;
  db.prepare(`INSERT INTO rate_limits (key, window_start, hits) VALUES (?,?,1)
    ON CONFLICT(key) DO UPDATE SET hits = CASE WHEN rate_limits.window_start <= ? THEN 1 ELSE rate_limits.hits + 1 END,
    window_start = CASE WHEN rate_limits.window_start <= ? THEN ? ELSE rate_limits.window_start END`).run(k, now, cut, cut, now);
  const b = db.prepare('SELECT window_start, hits FROM rate_limits WHERE key = ?').get(k);
  return { hits: b.hits, retry: Math.max(1, Math.ceil((b.window_start + windowMs - now) / 1000)) };
}
function rateLimit(key, max, windowMs, what) {
  const b = rlTake(key, windowMs);
  if (b.hits > max) throw new ApiError(429, 'RATE_LIMITED', 'Too many ' + (what || 'requests') + '; retry in ' + b.retry + ' s', { retry_after_sec: b.retry });
}
// Security v3 (N7): bounded retention for technical event tables (RETENTION_DAYS, default 90).
function purgeOldEvents() {
  const cut = new Date(Date.now() - Number(process.env.RETENTION_DAYS || 90) * 86400000).toISOString();
  for (const [t, col] of [['mesh_events', 'received_at'], ['delivery_pin_events', 'created_at'], ['offline_delivery_confirmations', 'received_at']]) {
    try { db.prepare('DELETE FROM ' + t + ' WHERE ' + col + ' < ?').run(cut); } catch (_) { /* table missing on a very old DB until migrate */ }
  }
}
function purgeRateLimits() {
  purgeOldEvents(); try { db.prepare('DELETE FROM rate_limits WHERE window_start < ?').run(Date.now() - 25 * 3600 * 1000); } catch (_) { /* table appears after migrate */ } }
purgeRateLimits();
setInterval(purgeRateLimits, 10 * 60 * 1000).unref();
function isIsoTime(v) { return typeof v === 'string' && v.length <= 40 && !Number.isNaN(Date.parse(v)); }
function isE164(p) { return typeof p === 'string' && /^\+[1-9]\d{7,14}$/.test(p); }
function shortStr(v, max) { return typeof v === 'string' && v.length >= 1 && v.length <= max; }

// ---- §1 owner re-shows the PIN: GET /parcels|goods-deliveries|food-orders/:id/pin
function ownerPin(ctx, orderType, label) {
  rateLimit('pin-view:' + ctx.user.id, 30, 10 * 60 * 1000, 'PIN views');
  const row = db.prepare('SELECT * FROM ' + PIN_TABLE[orderType] + ' WHERE id = ?').get(ctx.params.id);
  if (!row) throw notFound(label);
  // Owner ONLY — never the courier/driver, never staff (admin detail exposes status, not the PIN).
  if (row[PIN_OWNER_COL[orderType]] !== ctx.user.id) throw forbidden('Only the ' + (orderType === 'food' ? 'customer' : 'sender') + ' can view the delivery PIN');
  if (pinIsDelivered(row)) throw conflict(label + ' is already delivered — the PIN has been used');
  if (row.status === 'cancelled') throw conflict(label + ' is cancelled');
  if (pinIsExpired(row)) throw new ApiError(410, 'PIN_EXPIRED', 'Delivery PIN has expired; contact support');
  const pin = row.delivery_pin_enc ? pinDecrypt(row.delivery_pin_enc) : null;
  if (!pin) throw new ApiError(409, 'PIN_NOT_RECOVERABLE', 'This PIN was created before PIN re-display existed (or the key rotated); it was shown once at creation');
  recordPinEvent(orderType, row.id, ctx.user.id, 'owner_viewed', 'online');
  return { status: 200, body: { pin, pin_length: row.pin_length || pin.length, expires_at: row.pin_expires_at || null } };
}
route('GET', '/parcels/:id/pin', 'required', (ctx) => ownerPin(ctx, 'parcel', 'Parcel'));
route('GET', '/goods-deliveries/:id/pin', 'required', (ctx) => ownerPin(ctx, 'goods', 'Goods delivery'));
route('GET', '/food-orders/:id/pin', 'required', (ctx) => ownerPin(ctx, 'food', 'Food order'));

// ---- device keys (ECDSA P-256, SPKI DER base64). One ACTIVE key per (user, device_id).
function parseP256Spki(b64) {
  if (typeof b64 !== 'string' || b64.length > 400 || !/^[A-Za-z0-9+/]+={0,2}$/.test(b64)) return null;
  try {
    const key = crypto.createPublicKey({ key: Buffer.from(b64, 'base64'), format: 'der', type: 'spki' });
    if (key.asymmetricKeyType !== 'ec' || !key.asymmetricKeyDetails || key.asymmetricKeyDetails.namedCurve !== 'prime256v1') return null;
    return key;
  } catch (_) { return null; }
}
// ECDSA P-256 / SHA-256. Accepts DER (contract) and, for iOS CryptoKit rawRepresentation, 64-byte IEEE-P1363 r||s.
function verifyP256(spkiB64, data, sigB64) {
  const key = parseP256Spki(spkiB64);
  if (!key || typeof sigB64 !== 'string' || sigB64.length > 200) return false;
  let sig;
  try { sig = Buffer.from(sigB64, 'base64'); } catch (_) { return false; }
  if (!sig.length) return false;
  try {
    if (crypto.verify('sha256', Buffer.from(data, 'utf8'), { key, dsaEncoding: 'der' }, sig)) return true;
  } catch (_) { /* not DER */ }
  if (sig.length === 64) {
    try { return crypto.verify('sha256', Buffer.from(data, 'utf8'), { key, dsaEncoding: 'ieee-p1363' }, sig); } catch (_) { return false; }
  }
  return false;
}
route('POST', '/devices/keys', 'required', (ctx) => {
  const b = ctx.body || {};
  if (!shortStr(b.device_id, 128)) throw badRequest('device_id is required (1-128 chars)', { field: 'device_id' });
  if (!parseP256Spki(b.public_key_spki_b64)) throw badRequest('public_key_spki_b64 must be a base64 DER SPKI ECDSA P-256 public key', { field: 'public_key_spki_b64' });
  rateLimit('device-key:' + ctx.user.id, 10, 60 * 60 * 1000, 'device key registrations');
  const id = uuid(), t = nowIso();
  withTransaction(db, () => {
    db.prepare("UPDATE device_keys SET status = 'revoked', revoked_at = ? WHERE user_id = ? AND device_id = ? AND status = 'active'").run(t, ctx.user.id, b.device_id);
    db.prepare("INSERT INTO device_keys (id, user_id, device_id, public_key_spki_b64, status, created_at) VALUES (?,?,?,?, 'active', ?)").run(id, ctx.user.id, b.device_id, b.public_key_spki_b64, t);
  });
  audit(ctx.user.id, ctx.user.role, 'device_key_registered', 'device_key', id, { device_id: b.device_id });
  return { status: 201, body: { id, device_id: b.device_id, status: 'active', created_at: t }, resourceId: id };
});

// ---- §1 offline delivery confirmations
// signature = ECDSA P-256 / SHA-256 (base64 DER) over `event_id|order_type|order_id|pin|confirmed_at_device`,
// by the CALLER's active key for device_id. The PIN is re-validated now (expiry is judged at sync time).
function finalizeDelivery(orderType, row, pin, user, source) {
  const t = nowIso();
  withTransaction(db, () => {
    markPinUsed(orderType, row, pin, t);
    if (orderType === 'parcel') {
      db.prepare('INSERT INTO parcel_events (id, parcel_id, stage, note, recorded_by, created_at) VALUES (?,?,?,?,?,?)')
        .run(uuid(), row.id, 'delivered', source === 'offline_sync' ? 'Delivery confirmed with PIN (offline, synced)' : 'Delivery confirmed with PIN', 'driver', t);
      if (row.driver_id) commissionEngine.accrueCommission(db, { driverProfileId: row.driver_id, sourceType: 'parcel', sourceId: row.id, grossDzd: row.price_dzd, at: t });
    } else if (orderType === 'goods') {
      if (row.driver_id) commissionEngine.accrueCommission(db, { driverProfileId: row.driver_id, sourceType: 'goods_delivery', sourceId: row.id, grossDzd: row.fare_dzd, at: t });
    } else if (row.driver_id) {
      commissionEngine.accrueCommission(db, { driverProfileId: row.driver_id, sourceType: 'food_order', sourceId: row.id, grossDzd: row.delivery_fee_dzd, at: t });
    }
    if (pinNeedsRehash(row.delivery_pin_hash)) db.prepare('UPDATE ' + PIN_TABLE[orderType] + ' SET delivery_pin_hash = ? WHERE id = ?').run(pinHash(String(pin)), row.id);
  });
  recordPinEvent(orderType, row.id, user.id, 'verified', source);
  audit(user.id, user.role, orderType === 'parcel' ? 'parcel_delivered_pin' : orderType === 'goods' ? 'goods_delivered_pin' : 'food_delivered_pin',
    orderType === 'goods' ? 'goods_delivery' : orderType === 'food' ? 'food_order' : 'parcel', row.id, { source });
  if (orderType === 'food') notify(row.user_id, 'food_order_delivered', 'Order delivered', 'Your food order was delivered. Enjoy!', { food_order_id: row.id });
}
const OFFLINE_RESULT = { verified: 'verified', already_delivered: 'duplicate', locked: 'locked', expired: 'expired', bad_format: 'rejected_pin', wrong_pin: 'rejected_pin' };
async function processOfflineConfirmation(user, e) {
  const out = (result, detail) => ({ event_id: e && typeof e.event_id === 'string' ? e.event_id : null, order_type: e && e.order_type, order_id: e && e.order_id, result, ...(detail ? { detail } : {}) });
  if (!e || typeof e !== 'object' || !isUuid(e.event_id)) return out('invalid', 'event_id must be a uuid');
  if (!PIN_TABLE[e.order_type]) return out('invalid', 'order_type must be parcel, goods or food');
  if (!shortStr(e.order_id, 64) || typeof e.pin !== 'string' || e.pin.length > 12 || !isIsoTime(e.confirmed_at_device) || !shortStr(e.device_id, 128) || typeof e.signature !== 'string')
    return out('invalid', 'order_id, pin, confirmed_at_device (ISO-8601), device_id and signature are required');
  // Reserve the event id first: a concurrent or later resubmission is a duplicate, never a second attempt.
  const t = nowIso();
  const ins = db.prepare(`INSERT INTO offline_delivery_confirmations (user_id, event_id, device_id, order_type, order_id, confirmed_at_device, result, received_at)
    VALUES (?,?,?,?,?,?, 'processing', ?) ON CONFLICT (user_id, event_id) DO NOTHING`).run(user.id, e.event_id, e.device_id, e.order_type, e.order_id, e.confirmed_at_device, t);
  if (ins.changes !== 1) {
    const prev = db.prepare('SELECT result, received_at FROM offline_delivery_confirmations WHERE user_id = ? AND event_id = ?').get(user.id, e.event_id);
    // Crash recovery (v3): a reservation stuck in 'processing' for > 2 min means the server died mid-way; the driver's resubmission takes it over
    // (conditional update: only one resubmission wins) instead of being told 'duplicate' forever while the delivery never completed.
    const stale = prev && prev.result === 'processing' && Date.parse(prev.received_at) < Date.now() - 120 * 1000;
    const taken = stale && db.prepare("UPDATE offline_delivery_confirmations SET received_at = ? WHERE user_id = ? AND event_id = ? AND result = 'processing' AND received_at = ?").run(t, user.id, e.event_id, prev.received_at).changes === 1;
    if (!taken) return out('duplicate', 'event already processed (' + (prev ? prev.result : 'unknown') + ')');
  }
  const finish = (result, detail) => {
    db.prepare('UPDATE offline_delivery_confirmations SET result = ? WHERE user_id = ? AND event_id = ?').run(result, user.id, e.event_id);
    return out(result, detail);
  };
  const keys = db.prepare("SELECT public_key_spki_b64 FROM device_keys WHERE user_id = ? AND device_id = ? AND status = 'active'").all(user.id, e.device_id);
  const signed = [e.event_id, e.order_type, e.order_id, e.pin, e.confirmed_at_device].join('|');
  if (!keys.length) return finish('rejected_signature', 'no active key for this device (POST /devices/keys)');
  if (!keys.some((k) => verifyP256(k.public_key_spki_b64, signed, e.signature))) return finish('rejected_signature', 'signature does not verify');
  if (Date.parse(e.confirmed_at_device) > Date.now() + 5 * 60 * 1000) return finish('invalid', 'confirmed_at_device is in the future');
  const row = db.prepare('SELECT * FROM ' + PIN_TABLE[e.order_type] + ' WHERE id = ?').get(e.order_id);
  if (!row) return finish('invalid', 'order not found');
  const prof = getDriverProfileByUser(user.id);
  if (!prof || row.driver_id !== prof.id) return finish('invalid', 'only the assigned driver/courier can confirm this delivery');
  if (row.status === 'cancelled') return finish('invalid', 'order is cancelled');
  const r = await checkDeliveryPin(e.order_type, row, e.pin, user.id, 'offline_sync');
  if (r !== 'verified') return finish(OFFLINE_RESULT[r], r);
  try { finalizeDelivery(e.order_type, db.prepare('SELECT * FROM ' + PIN_TABLE[e.order_type] + ' WHERE id = ?').get(row.id), e.pin, user, 'offline_sync'); }
  catch (err) { if (err instanceof ApiError && err.status === 409) return finish('duplicate', 'already delivered'); throw err; }
  return finish('verified');
}
route('POST', '/sync/delivery-confirmations', 'required', async (ctx) => {
  const events = (ctx.body || {}).events;
  if (!Array.isArray(events) || events.length === 0 || events.length > 50) throw badRequest('events must be an array of 1-50 items', { field: 'events' });
  rateLimit('offline-confirm:' + ctx.user.id, 30, 10 * 60 * 1000, 'offline confirmation syncs');
  const results = [];
  for (const e of events) results.push(await processOfflineConfirmation(ctx.user, e));
  return { status: 200, body: { results } };
});

// ---- §2 emergency contacts
function contactOut(c) { return { id: c.id, name: c.name, phone: c.phone, relation: c.relation || null, created_at: c.created_at, updated_at: c.updated_at }; }
route('GET', '/users/me/emergency-contacts', 'required', (ctx) => ({ status: 200, body: { data:
  db.prepare('SELECT * FROM emergency_contacts WHERE user_id = ? ORDER BY created_at').all(ctx.user.id).map(contactOut), max: 5 } }));
route('POST', '/users/me/emergency-contacts', 'required', (ctx) => {
  const b = ctx.body || {};
  if (!shortStr(typeof b.name === 'string' ? b.name.trim() : b.name, 100)) throw badRequest('name is required (1-100 chars)', { field: 'name' });
  if (!isE164(b.phone)) throw badRequest('phone must be E.164, e.g. +213555123456', { field: 'phone' });
  if (b.relation !== undefined && b.relation !== null && !shortStr(b.relation, 50)) throw badRequest('relation must be at most 50 characters', { field: 'relation' });
  const id = uuid(), t = nowIso();
  withTransaction(db, () => {
    const n = db.prepare('SELECT COUNT(*) AS c FROM emergency_contacts WHERE user_id = ?').get(ctx.user.id).c;
    if (n >= 5) throw conflict('Maximum 5 emergency contacts');
    if (db.prepare('SELECT 1 FROM emergency_contacts WHERE user_id = ? AND phone = ?').get(ctx.user.id, b.phone)) throw conflict('This phone is already an emergency contact');
    db.prepare('INSERT INTO emergency_contacts (id, user_id, name, phone, relation, created_at, updated_at) VALUES (?,?,?,?,?,?,?)')
      .run(id, ctx.user.id, b.name.trim(), b.phone, b.relation || null, t, t);
  });
  return { status: 201, body: contactOut(db.prepare('SELECT * FROM emergency_contacts WHERE id = ?').get(id)), resourceId: id };
}, { idem: true });
function deleteContact(ctx, id) {
  if (!shortStr(id, 64)) throw badRequest('contact id is required', { field: 'id' });
  const r = db.prepare('DELETE FROM emergency_contacts WHERE id = ? AND user_id = ?').run(id, ctx.user.id);
  if (r.changes !== 1) throw notFound('Emergency contact');
  return { status: 204, body: null };
}
route('DELETE', '/users/me/emergency-contacts/:contactId', 'required', (ctx) => deleteContact(ctx, ctx.params.contactId));
// Collection form (contract text "DELETE /users/me/emergency-contacts"): id in the body or ?id=.
route('DELETE', '/users/me/emergency-contacts', 'required', (ctx) => deleteContact(ctx, (ctx.body && ctx.body.id) || ctx.query.id));

// ---- §2 SOS
const SOS_SOURCES = ['online', 'sms_fallback', 'mesh'];
function sosOut(a, withAdmin) {
  const out = { id: a.id, status: a.status, source: a.source, client_event_id: a.client_event_id,
    latitude: a.latitude, longitude: a.longitude, accuracy_m: a.accuracy_m, captured_at: a.captured_at,
    ride_id: a.ride_id || null, trip_id: a.trip_id || null, channels: JSON.parse(a.channels || '[]'),
    acknowledged_at: a.acknowledged_at || null, resolved_at: a.resolved_at || null, cancelled_at: a.cancelled_at || null,
    created_at: a.created_at, updated_at: a.updated_at };
  if (withAdmin) {
    out.user = userBrief(a.user_id); out.user_id = a.user_id;
    out.acknowledged_by = a.acknowledged_by || null; out.resolved_by = a.resolved_by || null; out.admin_note = a.admin_note || null;
    out.emergency_contacts = db.prepare('SELECT * FROM emergency_contacts WHERE user_id = ? ORDER BY created_at').all(a.user_id).map(contactOut);
  }
  return out;
}
function safetyStaff() {
  return db.prepare("SELECT * FROM users WHERE role IN ('admin','super_admin') AND status = 'active' AND deleted_at IS NULL").all()
    .filter((u) => hasPermission(u, 'safety.view'));
}
function sosChannels(user, a) {
  const contacts = db.prepare('SELECT * FROM emergency_contacts WHERE user_id = ? ORDER BY created_at').all(user.id);
  const where = a.latitude != null && a.longitude != null ? ' Last known location: ' + a.latitude + ',' + a.longitude + (a.accuracy_m != null ? ' (±' + Math.round(a.accuracy_m) + ' m)' : '') + '.' : ' Location unavailable.';
  const channels = [];
  // push_contacts: contacts who are BUBU users get an in-app notification (+ push when a provider is configured).
  if (!contacts.length) channels.push({ channel: 'push_contacts', status: 'not_configured', detail: 'no emergency contacts saved' });
  else {
    const appUsers = contacts.map((c) => db.prepare("SELECT id FROM users WHERE phone = ? AND status = 'active' AND deleted_at IS NULL").get(c.phone)).filter(Boolean);
    for (const u of appUsers) notify(u.id, 'sos_contact_alert', 'SOS from ' + user.full_name, user.full_name + ' triggered an SOS.' + where, { sos_id: a.id, latitude: a.latitude, longitude: a.longitude });
    const pc = push.getPushConfig();
    const pushReady = pc.ios.configured || pc.android.configured;
    channels.push(appUsers.length
      ? { channel: 'push_contacts', status: 'queued', detail: 'in-app notification created for ' + appUsers.length + ' of ' + contacts.length + ' contacts who use BUBU' + (pushReady ? '; push queued (delivery not confirmed)' : '; push provider not configured — in-app only') }
      : { channel: 'push_contacts', status: 'failed', detail: 'none of your ' + contacts.length + ' emergency contacts uses the BUBU app' });
  }
  // sms_contacts: NEVER reported as sent. SMS_PROVIDER=log sends nothing -> not_configured.
  const sc = sms.getSmsConfig();
  if (sc.provider === 'log') channels.push({ channel: 'sms_contacts', status: 'not_configured', detail: 'SMS provider not configured (SMS_PROVIDER=log) — no SMS was sent' });
  else if (!sc.configured) channels.push({ channel: 'sms_contacts', status: 'not_configured', detail: 'SMS provider credentials missing — no SMS was sent' });
  else if (!contacts.length) channels.push({ channel: 'sms_contacts', status: 'not_configured', detail: 'no emergency contacts saved' });
  else {
    const res = contacts.map((c) => sms.sendSms(c.phone, 'BUBU SOS: ' + user.full_name + ' needs help.' + where, { sensitive: true, purpose: 'sos' }));
    const queued = res.filter((r) => r.ok).length;
    channels.push(queued === contacts.length
      ? { channel: 'sms_contacts', status: 'queued', detail: queued + ' SMS handed to the provider (delivery not confirmed)' }
      : res.some((r) => r.code === 'NOT_CONFIGURED') ? { channel: 'sms_contacts', status: 'not_configured', detail: 'SMS provider is not configured' }
        : { channel: 'sms_contacts', status: 'failed', detail: queued + ' of ' + contacts.length + ' SMS handed to the provider' });
  }
  const staff = safetyStaff();
  for (const s of staff) notify(s.id, 'sos_alert', 'SOS alert', user.full_name + ' triggered an SOS (' + a.source + ').', { sos_id: a.id });
  channels.push({ channel: 'admin_queue', status: 'queued', detail: 'in the admin SOS queue; ' + staff.length + ' safety staff notified in-app' });
  return channels;
}
function createSosCore(user, b) {
  if (!SOS_SOURCES.includes(b.source)) throw badRequest('source must be online, sms_fallback or mesh', { field: 'source' });
  if (!shortStr(b.client_event_id, 128)) throw badRequest('client_event_id is required (1-128 chars)', { field: 'client_event_id' });
  if (!isIsoTime(b.captured_at)) throw badRequest('captured_at must be an ISO-8601 time', { field: 'captured_at' });
  const num = (v, lo, hi, f) => { if (v === undefined || v === null) return null; const n = Number(v); if (!Number.isFinite(n) || n < lo || n > hi) throw badRequest(f + ' out of range', { field: f }); return n; };
  const lat = num(b.latitude, -90, 90, 'latitude'), lng = num(b.longitude, -180, 180, 'longitude'), acc = num(b.accuracy_m, 0, 1e6, 'accuracy_m');
  const existing = db.prepare('SELECT * FROM sos_alerts WHERE user_id = ? AND client_event_id = ?').get(user.id, b.client_event_id);
  if (existing) return { alert: existing, replayed: true };
  if (b.ride_id != null) { const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(String(b.ride_id)); if (!r) throw notFound('Ride'); canAccessRide(user, r); }
  if (b.trip_id != null) { const tr = db.prepare('SELECT * FROM trips WHERE id = ?').get(String(b.trip_id)); if (!tr) throw notFound('Trip'); canAccessTrip(user, tr); }
  rateLimit('sos:' + user.id, 10, 10 * 60 * 1000, 'SOS alerts');
  const id = uuid(), t = nowIso();
  const ins = db.prepare(`INSERT INTO sos_alerts (id, user_id, client_event_id, source, status, latitude, longitude, accuracy_m, captured_at, ride_id, trip_id, channels, created_at, updated_at)
    VALUES (?,?,?,?, 'open', ?,?,?,?,?,?, '[]', ?, ?) ON CONFLICT (user_id, client_event_id) DO NOTHING`)
    .run(id, user.id, b.client_event_id, b.source, lat, lng, acc, b.captured_at, b.ride_id ?? null, b.trip_id ?? null, t, t);
  if (ins.changes !== 1) return { alert: db.prepare('SELECT * FROM sos_alerts WHERE user_id = ? AND client_event_id = ?').get(user.id, b.client_event_id), replayed: true };
  const a = db.prepare('SELECT * FROM sos_alerts WHERE id = ?').get(id);
  const channels = sosChannels(user, a);
  db.prepare('UPDATE sos_alerts SET channels = ? WHERE id = ?').run(JSON.stringify(channels), id);
  audit(user.id, user.role, 'sos_created', 'sos_alert', id, { source: b.source });
  return { alert: db.prepare('SELECT * FROM sos_alerts WHERE id = ?').get(id), replayed: false };
}
route('POST', '/sos', 'required', (ctx) => {
  const { alert, replayed } = createSosCore(ctx.user, ctx.body || {});
  return { status: 201, body: { ...sosOut(alert), replayed }, resourceId: alert.id };
});
function ownSos(ctx) {
  const a = db.prepare('SELECT * FROM sos_alerts WHERE id = ?').get(ctx.params.id);
  if (!a) throw notFound('SOS alert');
  if (a.user_id !== ctx.user.id) throw forbidden('Not your SOS alert');
  return a;
}
route('GET', '/sos/:id', 'required', (ctx) => ({ status: 200, body: sosOut(ownSos(ctx)) }));
route('POST', '/sos/:id/cancel', 'required', (ctx) => {
  const a = ownSos(ctx);
  if (!['open', 'acknowledged'].includes(a.status)) throw conflict('SOS alert is already ' + a.status);
  const t = nowIso();
  db.prepare("UPDATE sos_alerts SET status = 'cancelled', cancelled_at = ?, updated_at = ? WHERE id = ? AND status IN ('open','acknowledged')").run(t, t, a.id);
  audit(ctx.user.id, ctx.user.role, 'sos_cancelled', 'sos_alert', a.id, {});
  return { status: 200, body: sosOut(db.prepare('SELECT * FROM sos_alerts WHERE id = ?').get(a.id)) };
});
route('GET', '/admin/sos', 'perm:safety.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = [], vals = [];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM sos_alerts' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM sos_alerts' + w + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map((a) => sosOut(a, true)), total, p) };
});
route('GET', '/admin/sos/:id', 'perm:safety.view', (ctx) => {
  const a = db.prepare('SELECT * FROM sos_alerts WHERE id = ?').get(ctx.params.id);
  if (!a) throw notFound('SOS alert');
  return { status: 200, body: sosOut(a, true) };
});
function adminSosTransition(ctx, to) {
  const note = ctx.body && ctx.body.note;
  if (note !== undefined && note !== null && (typeof note !== 'string' || note.length > 1000)) throw badRequest('note must be a string of at most 1000 characters', { field: 'note' });
  const a = db.prepare('SELECT * FROM sos_alerts WHERE id = ?').get(ctx.params.id);
  if (!a) throw notFound('SOS alert');
  const from = to === 'acknowledged' ? ['open'] : ['open', 'acknowledged'];
  if (!from.includes(a.status)) throw conflict('SOS alert is ' + a.status);
  const t = nowIso();
  const col = to === 'acknowledged' ? 'acknowledged' : 'resolved';
  db.prepare('UPDATE sos_alerts SET status = ?, ' + col + '_by = ?, ' + col + '_at = ?, admin_note = COALESCE(?, admin_note), updated_at = ? WHERE id = ? AND status = ?')
    .run(to, ctx.user.id, t, note || null, t, a.id, a.status);
  audit(ctx.user.id, ctx.user.role, 'sos_' + to, 'sos_alert', a.id, { note: note || null });
  notify(a.user_id, 'sos_' + to, to === 'acknowledged' ? 'BUBU safety team is on it' : 'SOS resolved',
    to === 'acknowledged' ? 'Your SOS was received by the BUBU safety team.' : 'Your SOS alert was marked resolved.', { sos_id: a.id });
  return { status: 200, body: sosOut(db.prepare('SELECT * FROM sos_alerts WHERE id = ?').get(a.id), true) };
}
route('POST', '/admin/sos/:id/acknowledge', 'perm:safety.manage', (ctx) => adminSosTransition(ctx, 'acknowledged'));
route('POST', '/admin/sos/:id/resolve', 'perm:safety.manage', (ctx) => adminSosTransition(ctx, 'resolved'));

// ---- §3 BUBU Mesh (BUBU_MESH_V1). Signed string (UTF-8), '|'-joined, every value as sent (String()):
//   'BUBU_MESH_V1'|protocol_version|message_id|request_id|origin_device_id|created_at_utc|expires_at_utc|max_hops|message_type|payload
// hop_count is NOT signed (relays increment it); max_hops is signed, and hop_count > max_hops is refused.
// The 'BUBU_MESH_V1' prefix separates mesh signatures from offline-confirmation signatures made with the same key.
const MESH_TYPES = ['RIDE_REQUEST', 'DELIVERY_REQUEST', 'DRIVER_ACK', 'BOOKING_CONFIRM', 'SOS_ALERT', 'CANCEL'];
const MESH_MAX_HOPS = 5, MESH_MAX_TTL_MS = 24 * 3600 * 1000, MESH_CLOCK_SKEW_MS = 5 * 60 * 1000, MESH_MAX_PAYLOAD = 8192;
const meshInFlight = new Set();
function meshSigningString(e) {
  return ['BUBU_MESH_V1', e.protocol_version, e.message_id, e.request_id, e.origin_device_id, e.created_at_utc, e.expires_at_utc, e.max_hops, e.message_type, e.payload].map(String).join('|');
}
function meshTime(v) {
  if (typeof v === 'number' && Number.isFinite(v)) return v;
  if (typeof v === 'string' && /^\d{10,16}$/.test(v)) return Number(v);
  if (isIsoTime(v)) return Date.parse(v);
  return NaN;
}
function meshRecord(e, relayUser, result, detail, originUserId, resourceType, resourceId) {
  const cr = meshTime(e && e.created_at_utc), ex = meshTime(e && e.expires_at_utc);
  db.prepare(`INSERT INTO mesh_events (id, message_id, request_id, message_type, origin_device_id, origin_user_id, relay_user_id, hop_count, max_hops,
    result, detail, resource_type, resource_id, created_at_utc, expires_at_utc, received_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(
    uuid(), String((e && e.message_id) || '').slice(0, 128) || '(missing)', e && typeof e.request_id === 'string' ? e.request_id.slice(0, 128) : null,
    e && MESH_TYPES.includes(e.message_type) ? e.message_type : null, e && typeof e.origin_device_id === 'string' ? e.origin_device_id.slice(0, 128) : null,
    originUserId || null, relayUser.id, Number.isInteger(e && e.hop_count) ? e.hop_count : null, Number.isInteger(e && e.max_hops) ? e.max_hops : null,
    result, detail ? String(detail).slice(0, 300) : null, resourceType || null, resourceId || null,
    Number.isFinite(cr) ? new Date(cr).toISOString() : null, Number.isFinite(ex) ? new Date(ex).toISOString() : null, nowIso());
}
function meshPayload(e) {
  try { const j = JSON.parse(Buffer.from(e.payload, 'base64').toString('utf8')); return j && typeof j === 'object' && !Array.isArray(j) ? j : null; } catch (_) { return null; }
}
function meshRequestRow(originUserId, requestId, type) {
  return db.prepare('SELECT * FROM mesh_requests WHERE origin_user_id = ? AND request_id = ? AND message_type = ?').get(originUserId, requestId, type);
}
function meshSaveRequest(originUserId, requestId, type, resourceType, resourceId) {
  db.prepare('INSERT INTO mesh_requests (id, request_id, origin_user_id, message_type, resource_type, resource_id, created_at) VALUES (?,?,?,?,?,?,?) ON CONFLICT (origin_user_id, request_id, message_type) DO NOTHING')
    .run(uuid(), requestId, originUserId, type, resourceType, resourceId, nowIso());
}
function meshRideFor(e, payload) {
  if (payload.ride_id) return db.prepare('SELECT * FROM rides WHERE id = ?').get(String(payload.ride_id)) || null;
  const rows = db.prepare("SELECT resource_id FROM mesh_requests WHERE request_id = ? AND message_type = 'RIDE_REQUEST'").all(e.request_id);
  if (rows.length !== 1) return null; // unknown or ambiguous request_id: the ACK must name ride_id
  return db.prepare('SELECT * FROM rides WHERE id = ?').get(rows[0].resource_id) || null;
}
// Returns { type: resource type, id } or throws ApiError (-> result 'invalid').
async function meshApply(e, payload, origin) {
  switch (e.message_type) {
    case 'RIDE_REQUEST': {
      const { ride } = await createRideCore(origin, { payment_method: 'cash', ...payload }, { syncState: 'pending_sync' });
      meshSaveRequest(origin.id, e.request_id, e.message_type, 'ride', ride.id);
      db.prepare("UPDATE rides SET sync_state = 'confirmed_online', updated_at = ? WHERE id = ? AND sync_state = 'pending_sync'").run(nowIso(), ride.id);
      notify(origin.id, 'mesh_request_synced', 'Request is online', 'Your offline ride request reached BUBU and drivers can now answer.', { ride_id: ride.id, request_id: e.request_id });
      return { type: 'ride', id: ride.id };
    }
    case 'DELIVERY_REQUEST': {
      if (payload.kind === 'parcel' || (!payload.kind && payload.recipient_phone)) {
        const { parcel } = await createParcelCore(origin, payload, { syncState: 'pending_sync' });
        meshSaveRequest(origin.id, e.request_id, e.message_type, 'parcel', parcel.id);
        db.prepare("UPDATE parcels SET sync_state = 'confirmed_online', updated_at = ? WHERE id = ? AND sync_state = 'pending_sync'").run(nowIso(), parcel.id);
        // The PIN is never sent back through the relay: the sender reads it with GET /parcels/:id/pin.
        notify(origin.id, 'mesh_request_synced', 'Delivery is online', 'Your offline parcel request reached BUBU. Open it to see the delivery PIN.', { parcel_id: parcel.id, request_id: e.request_id });
        return { type: 'parcel', id: parcel.id };
      }
      const { goods } = await createGoodsCore(origin, payload);
      meshSaveRequest(origin.id, e.request_id, e.message_type, 'goods_delivery', goods.id);
      notify(origin.id, 'mesh_request_synced', 'Delivery is online', 'Your offline delivery request reached BUBU. Open it to see the delivery PIN.', { goods_delivery_id: goods.id, request_id: e.request_id });
      return { type: 'goods_delivery', id: goods.id };
    }
    case 'DRIVER_ACK': {
      const profile = getDriverProfileByUser(origin.id);
      if (!profile) throw forbidden('DRIVER_ACK origin is not a driver');
      const r = meshRideFor(e, payload);
      if (!r) throw notFound('Ride for this request (send payload.ride_id)');
      if (!OPEN_RIDE_STATUSES.includes(r.status) || (r.expires_at && r.expires_at <= nowIso())) throw conflict('Ride is no longer negotiating');
      // Mesh drivers are offline by definition, so is_online is not required; approval, commission block,
      // courier exclusion and vehicle type are enforced exactly as online.
      if (origin.role === 'courier') throw forbidden('Couriers cannot accept passenger rides');
      if (profile.approval_status !== 'approved') throw forbidden('Driver is not approved');
      assertDriverFunded(profile);
      const v = vehicleOut(profile.id);
      if (!v || v.type !== r.vehicle_type) throw conflict('Driver vehicle does not match the requested ' + r.vehicle_type);
      const existing = db.prepare('SELECT * FROM driver_offers WHERE ride_id = ? AND driver_id = ?').get(r.id, profile.id);
      if (existing && ACTIVE_OFFER.includes(existing.status)) return { type: 'driver_offer', id: existing.id, duplicate: true };
      const id = openDriverOffer(origin, profile, r, { fare_dzd: payload.fare_dzd }, 'driver');
      return { type: 'driver_offer', id };
    }
    case 'BOOKING_CONFIRM': {
      let o = loadOffer(String(payload.offer_id || ''));
      const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(o.ride_id);
      expireStaleOffers(r.id); o = loadOffer(o.id); liveOffer(o);
      confirmOfferAsPassenger(origin, o, r); // passenger-only final confirmation, same transaction as online
      return { type: 'ride', id: r.id };
    }
    case 'SOS_ALERT': {
      const { alert } = createSosCore(origin, { ...payload, source: 'mesh', client_event_id: payload.client_event_id || ('mesh:' + e.message_id),
        captured_at: payload.captured_at || new Date(meshTime(e.created_at_utc)).toISOString() });
      return { type: 'sos_alert', id: alert.id };
    }
    case 'CANCEL': {
      const req = payload.ride_id ? { resource_type: 'ride', resource_id: String(payload.ride_id) }
        : meshRequestRow(origin.id, e.request_id, 'RIDE_REQUEST') || meshRequestRow(origin.id, e.request_id, 'DELIVERY_REQUEST');
      if (!req) throw notFound('Request to cancel');
      const t = nowIso();
      if (req.resource_type === 'ride') {
        const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(req.resource_id);
        if (!r) throw notFound('Ride');
        if (r.rider_id !== origin.id) throw forbidden('Only the passenger can cancel this request');
        if (['completed', 'cancelled'].includes(r.status)) throw conflict('Ride is already ' + r.status);
        withTransaction(db, () => {
          db.prepare("UPDATE rides SET status = 'cancelled', cancel_reason = 'other', cancel_note = 'mesh cancel', updated_at = ? WHERE id = ?").run(t, r.id);
          db.prepare("UPDATE trips SET status = 'cancelled', updated_at = ? WHERE ride_id = ? AND status != 'completed'").run(t, r.id);
        });
        closeOffersForRide(r.id, 'closed_ride_cancelled');
        return { type: 'ride', id: r.id };
      }
      const table = req.resource_type === 'parcel' ? 'parcels' : 'goods_deliveries';
      const row = db.prepare('SELECT * FROM ' + table + ' WHERE id = ?').get(req.resource_id);
      if (!row || row.sender_id !== origin.id) throw notFound('Delivery');
      if (['delivered', 'cancelled'].includes(row.status)) throw conflict('Delivery is already ' + row.status);
      db.prepare('UPDATE ' + table + " SET status = 'cancelled', updated_at = ? WHERE id = ?").run(t, row.id);
      return { type: req.resource_type, id: row.id };
    }
    default: throw badRequest('unsupported message_type');
  }
}
async function processEnvelope(e, relayUser) {
  const res = (result, detail, extra) => ({ message_id: e && typeof e.message_id === 'string' ? e.message_id : null, result, ...(detail ? { detail } : {}), ...(extra || {}) });
  const reject = (result, detail, originUserId) => { meshRecord(e || {}, relayUser, result, detail, originUserId); return res(result, detail); };
  if (!e || typeof e !== 'object') return reject('invalid', 'envelope must be an object');
  if (e.protocol_version !== 1) return reject('invalid', 'protocol_version must be 1');
  if (!shortStr(e.message_id, 128) || !shortStr(e.request_id, 128) || !shortStr(e.origin_device_id, 128)) return reject('invalid', 'message_id, request_id and origin_device_id are required (1-128 chars)');
  if (!MESH_TYPES.includes(e.message_type)) return reject('invalid', 'message_type must be one of ' + MESH_TYPES.join(', '));
  if (!Number.isInteger(e.max_hops) || e.max_hops < 1 || e.max_hops > MESH_MAX_HOPS) return reject('invalid', 'max_hops must be an integer 1-' + MESH_MAX_HOPS);
  if (!Number.isInteger(e.hop_count) || e.hop_count < 0) return reject('invalid', 'hop_count must be an integer >= 0');
  if (e.hop_count > e.max_hops) return reject('invalid', 'over_hop: hop_count ' + e.hop_count + ' > max_hops ' + e.max_hops);
  if (typeof e.payload !== 'string' || !e.payload.length || e.payload.length > MESH_MAX_PAYLOAD) return reject('invalid', 'payload must be base64 JSON, at most ' + MESH_MAX_PAYLOAD + ' chars');
  if (typeof e.signature !== 'string') return reject('bad_signature', 'signature missing');
  const created = meshTime(e.created_at_utc), expires = meshTime(e.expires_at_utc), now = Date.now();
  if (!Number.isFinite(created) || !Number.isFinite(expires)) return reject('invalid', 'created_at_utc / expires_at_utc must be epoch ms or ISO-8601');
  if (expires - created > MESH_MAX_TTL_MS || expires <= created) return reject('invalid', 'ttl must be > 0 and at most 24 h');
  if (created > now + MESH_CLOCK_SKEW_MS) return reject('invalid', 'created_at_utc is in the future');
  if (expires <= now) return reject('expired', 'expired at ' + new Date(expires).toISOString());
  const prior = db.prepare("SELECT resource_id FROM mesh_events WHERE message_id = ? AND result = 'accepted'").get(e.message_id);
  if (prior) { meshRecord(e, relayUser, 'duplicate', 'message already accepted', null); return res('duplicate', 'message already accepted', { resource_id: prior.resource_id }); }
  // Signature by the ORIGIN device key. Several users may have registered the same device_id string
  // (device ids are visible over BLE); the envelope is attributed to the user whose key verifies it.
  const keys = db.prepare("SELECT user_id, public_key_spki_b64 FROM device_keys WHERE device_id = ? AND status = 'active'").all(e.origin_device_id);
  const signed = meshSigningString(e);
  const key = keys.find((k) => verifyP256(k.public_key_spki_b64, signed, e.signature));
  if (!key) return reject('bad_signature', keys.length ? 'signature does not verify' : 'no registered key for origin_device_id');
  const origin = getUser(key.user_id);
  if (!origin || accountStatusError(origin)) return reject('invalid', 'origin account is not active', key.user_id);
  if (relayUser.id !== origin.id && !relayUser.mesh_relay_enabled) return reject('invalid', 'relay_consent_required: enable mesh_relay_enabled (PATCH /users/me) to relay for others', origin.id);
  const payload = meshPayload(e);
  if (!payload) return reject('invalid', 'payload is not base64-encoded JSON object', origin.id);
  // Single process: an in-flight set closes the window between the duplicate check and the insert.
  const reqKey = origin.id + '|' + e.request_id + '|' + e.message_type;
  if (meshInFlight.has(e.message_id) || meshInFlight.has(reqKey)) return reject('duplicate', 'same message/request is being processed', origin.id);
  if (['RIDE_REQUEST', 'DELIVERY_REQUEST'].includes(e.message_type)) {
    const done = meshRequestRow(origin.id, e.request_id, e.message_type);
    if (done) { meshRecord(e, relayUser, 'duplicate', 'request_id already created', origin.id, done.resource_type, done.resource_id); return res('duplicate', 'request_id already created', { resource_id: done.resource_id, resource_type: done.resource_type }); }
  }
  meshInFlight.add(e.message_id); meshInFlight.add(reqKey);
  try {
    let applied;
    try { applied = await meshApply(e, payload, origin); }
    catch (err) {
      if (err instanceof ApiError) return reject('invalid', err.code + ': ' + err.message, origin.id);
      throw err;
    }
    const result = applied.duplicate ? 'duplicate' : 'accepted';
    try { meshRecord(e, relayUser, result, applied.duplicate ? 'thread already open' : null, origin.id, applied.type, applied.id); }
    catch (err) { if (String(err.message).includes('UNIQUE')) return res('duplicate', 'message already accepted', { resource_id: applied.id }); throw err; }
    return res(result, applied.duplicate ? 'thread already open' : null, { resource_id: applied.id, resource_type: applied.type });
  } finally { meshInFlight.delete(e.message_id); meshInFlight.delete(reqKey); }
}
route('POST', '/mesh/sync', 'required', async (ctx) => {
  const envelopes = (ctx.body || {}).envelopes;
  if (!Array.isArray(envelopes) || envelopes.length === 0 || envelopes.length > 50) throw badRequest('envelopes must be an array of 1-50 items', { field: 'envelopes' });
  rateLimit('mesh-sync:' + ctx.user.id, 60, 10 * 60 * 1000, 'mesh syncs');
  const results = [];
  for (const e of envelopes) results.push(await processEnvelope(e, ctx.user));
  return { status: 200, body: { results } };
});
route('GET', '/mesh/requests/:request_id', 'required', (ctx) => {
  const rows = db.prepare('SELECT * FROM mesh_requests WHERE request_id = ? AND origin_user_id = ? ORDER BY created_at').all(ctx.params.request_id, ctx.user.id);
  if (!rows.length) throw notFound('Mesh request');
  const main = rows.find((r) => ['RIDE_REQUEST', 'DELIVERY_REQUEST'].includes(r.message_type)) || rows[0];
  let resource = null, status = null, syncState = null, offers = null;
  if (main.resource_type === 'ride') {
    const r = db.prepare('SELECT * FROM rides WHERE id = ?').get(main.resource_id);
    if (r) { resource = rideOut(r); status = r.status; syncState = r.sync_state;
      offers = db.prepare("SELECT COUNT(*) AS c FROM driver_offers WHERE ride_id = ? AND status IN ('pending','countered','driver_accepted')").get(r.id).c; }
  } else if (main.resource_type === 'parcel') {
    const p = db.prepare('SELECT * FROM parcels WHERE id = ?').get(main.resource_id);
    if (p) { resource = parcelOut(p); status = p.status; syncState = p.sync_state; }
  } else if (main.resource_type === 'goods_delivery') {
    const g = db.prepare('SELECT * FROM goods_deliveries WHERE id = ?').get(main.resource_id);
    if (g) { resource = goodsOut(g); status = g.status; syncState = 'confirmed_online'; }
  }
  return { status: 200, body: { request_id: main.request_id, message_type: main.message_type, resource_type: main.resource_type, resource_id: main.resource_id,
    sync_state: syncState, status, open_driver_offers: offers, resource,
    messages: rows.map((r) => ({ message_type: r.message_type, resource_type: r.resource_type, resource_id: r.resource_id, created_at: r.created_at })) } };
});
route('GET', '/admin/mesh/stats', 'perm:mesh.view', () => {
  const since = new Date(Date.now() - 24 * 3600 * 1000).toISOString();
  const by = (sql, ...a) => Object.fromEntries(db.prepare(sql).all(...a).map((r) => [r.k, r.c]));
  return { status: 200, body: {
    envelopes_total: db.prepare('SELECT COUNT(*) AS c FROM mesh_events').get().c,
    envelopes_last_24h: db.prepare('SELECT COUNT(*) AS c FROM mesh_events WHERE received_at > ?').get(since).c,
    by_result: by('SELECT result AS k, COUNT(*) AS c FROM mesh_events GROUP BY result'),
    accepted_by_type: by("SELECT message_type AS k, COUNT(*) AS c FROM mesh_events WHERE result = 'accepted' GROUP BY message_type"),
    avg_hops_accepted: (db.prepare("SELECT AVG(hop_count) AS a FROM mesh_events WHERE result = 'accepted'").get().a ?? null),
    distinct_relays_last_24h: db.prepare('SELECT COUNT(DISTINCT relay_user_id) AS c FROM mesh_events WHERE received_at > ?').get(since).c,
    requests_created: db.prepare('SELECT COUNT(*) AS c FROM mesh_requests').get().c,
    relay_opt_in_users: db.prepare('SELECT COUNT(*) AS c FROM users WHERE mesh_relay_enabled = 1').get().c,
    active_device_keys: db.prepare("SELECT COUNT(*) AS c FROM device_keys WHERE status = 'active'").get().c,
  } };
});
route('GET', '/admin/mesh/events', 'perm:mesh.view', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = [], vals = [];
  for (const f of ['result', 'message_type', 'request_id', 'message_id']) if (ctx.query[f]) { where.push(f + ' = ?'); vals.push(ctx.query[f]); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM mesh_events' + w).get(...vals).c;
  const rows = db.prepare('SELECT * FROM mesh_events' + w + ' ORDER BY received_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows, total, p) };
});

// ---- §4 regional pricing overrides (per wilaya). pricing_history keeps every change as field 'region:<wilaya>:<field>'.
function regionOut(wilaya) {
  const rows = db.prepare('SELECT field, value, updated_at, updated_by FROM pricing_regions WHERE wilaya = ? ORDER BY field').all(wilaya);
  return { wilaya, overrides: Object.fromEntries(rows.map((r) => [r.field, r.value])),
    updated_at: rows.reduce((m, r) => (r.updated_at > m ? r.updated_at : m), '') || null };
}
function wilayaParam(ctx) {
  const w = normWilaya(ctx.params.wilaya);
  if (!w || w.length > 64) throw badRequest('wilaya must be 1-64 characters', { field: 'wilaya' });
  return w;
}
route('GET', '/admin/pricing/regions', 'perm:config.view', () => ({ status: 200, body: { fields: REGIONAL_PRICING_FIELDS,
  data: db.prepare('SELECT DISTINCT wilaya FROM pricing_regions ORDER BY wilaya').all().map((r) => regionOut(r.wilaya)) } }));
route('GET', '/admin/pricing/regions/:wilaya', 'perm:config.view', (ctx) => ({ status: 200, body: regionOut(wilayaParam(ctx)) }));
route('PUT', '/admin/pricing/regions/:wilaya', 'perm:pricing.edit', (ctx) => {
  const w = wilayaParam(ctx);
  const b = ctx.body || {};
  const entries = Object.entries(b).filter(([k]) => k !== 'note');
  if (!entries.length) throw badRequest('body must contain at least one field');
  for (const [k, v] of entries) {
    if (!REGIONAL_PRICING_FIELDS.includes(k)) throw badRequest('unknown regional pricing field: ' + k + ' (allowed: ' + REGIONAL_PRICING_FIELDS.join(', ') + ')', { field: k });
    if (v !== null && !(typeof v === 'number' && Number.isFinite(v) && v >= 0 && v <= 1e6)) throw badRequest(k + ' must be a number 0-1000000, or null to remove it', { field: k });
  }
  const t = nowIso();
  withTransaction(db, () => {
    for (const [k, v] of entries) {
      const prev = db.prepare('SELECT value FROM pricing_regions WHERE wilaya = ? AND field = ?').get(w, k);
      if (v === null) db.prepare('DELETE FROM pricing_regions WHERE wilaya = ? AND field = ?').run(w, k);
      else db.prepare('INSERT INTO pricing_regions (wilaya, field, value, updated_by, updated_at) VALUES (?,?,?,?,?) ON CONFLICT (wilaya, field) DO UPDATE SET value = excluded.value, updated_by = excluded.updated_by, updated_at = excluded.updated_at')
        .run(w, k, v, ctx.user.id, t);
      if ((prev ? prev.value : null) !== v) db.prepare('INSERT INTO pricing_history (id, field, old_value, new_value, changed_by, changed_at) VALUES (?,?,?,?,?,?)')
        .run(uuid(), 'region:' + w + ':' + k, prev ? String(prev.value) : null, v === null ? null : String(v), ctx.user.id, t);
    }
  });
  invalidateConfig();
  audit(ctx.user.id, ctx.user.role, 'pricing_region_updated', 'pricing_region', w, b);
  return { status: 200, body: regionOut(w) };
});
route('DELETE', '/admin/pricing/regions/:wilaya', 'perm:pricing.edit', (ctx) => {
  const w = wilayaParam(ctx);
  const t = nowIso();
  const rows = db.prepare('SELECT field, value FROM pricing_regions WHERE wilaya = ?').all(w);
  withTransaction(db, () => {
    db.prepare('DELETE FROM pricing_regions WHERE wilaya = ?').run(w);
    for (const r of rows) db.prepare('INSERT INTO pricing_history (id, field, old_value, new_value, changed_by, changed_at) VALUES (?,?,?,?,?,?)')
      .run(uuid(), 'region:' + w + ':' + r.field, String(r.value), null, ctx.user.id, t);
  });
  invalidateConfig();
  audit(ctx.user.id, ctx.user.role, 'pricing_region_deleted', 'pricing_region', w, { removed: rows.length });
  return { status: 200, body: { ...regionOut(w), removed: rows.length } };
});

route('GET', '/privacy', 'none', (ctx) => {
  const lang = pickLang(ctx.req);
  const doc = LEGAL.privacy[lang];
  return { status: 200, body: { lang, title: doc.title, updated_at: doc.updated_at, body: doc.body } };
});
route('GET', '/terms', 'none', (ctx) => {
  const lang = pickLang(ctx.req);
  const doc = LEGAL.terms[lang];
  return { status: 200, body: { lang, title: doc.title, updated_at: doc.updated_at, body: doc.body } };
});
route('POST', '/sync/queue', 'required', async (ctx) => {
  const ops = ctx.body.operations;
  if (!Array.isArray(ops) || ops.length === 0 || ops.length > 100) throw badRequest('operations must be an array of 1-100 items');
  const results = [];
  for (const op of ops) {
    // Validate client_mutation_id PER OP: a bad op fails as one failed
    // result, it never rejects the whole batch.
    const clientMutationId = op && op.client_mutation_id;
    const method = op && typeof op.method === 'string' ? op.method.toUpperCase() : 'POST';
    const path = op && typeof op.path === 'string' ? op.path : '';
    if (!clientMutationId || typeof clientMutationId !== 'string' || clientMutationId.length > 128) {
      results.push({ client_mutation_id: clientMutationId || null, status: 'failed', http_status: 400, resource_id: null,
        error: { code: 'VALIDATION_ERROR', message: 'client_mutation_id is required (string, max 128 chars)', request_id: ctx.requestId || null }, conflict_reason: null });
      continue;
    }
    // Security v3: the replay queue is for user mutations only — never auth, admin, or the queue itself (nested queues = amplification).
    if (/^\/(sync|auth|admin)(\/|$)/.test(path) || (method === 'DELETE' && path === '/users/me')) {
      results.push({ client_mutation_id: clientMutationId, status: 'failed', http_status: 400, resource_id: null,
        error: { code: 'VALIDATION_ERROR', message: 'this path cannot be replayed through the offline queue', request_id: ctx.requestId || null }, conflict_reason: null });
      continue;
    }
    if (!['GET', 'POST', 'PATCH', 'PUT', 'DELETE'].includes(method) || !path.startsWith('/')) {
      results.push({ client_mutation_id: clientMutationId, status: 'failed', http_status: 400, resource_id: null,
        error: { code: 'VALIDATION_ERROR', message: 'operation method/path is invalid', request_id: ctx.requestId || null }, conflict_reason: null });
      continue;
    }
    // Records are scoped by (user_id, client_mutation_id): another user's
    // record with the same id is invisible here.
    let rec = db.prepare('SELECT * FROM sync_records WHERE client_mutation_id = ? AND user_id = ?').get(clientMutationId, ctx.user.id);
    if (!rec) {
      try {
        db.prepare('INSERT INTO sync_records (id, user_id, client_mutation_id, method, path, status, created_at) VALUES (?,?,?,?,?,?,?)')
          .run(uuid(), ctx.user.id, clientMutationId, method, path, 'pending', nowIso());
      } catch (e) {
        if (String(e.message).includes('UNIQUE')) {
          // Race: the same (user_id, client_mutation_id) was inserted
          // concurrently — fall through and re-read the record below.
        } else {
          // P-H2: a bad op fails alone, never the whole batch. The raw DB
          // error is not thrown out of the batch and not returned (but it
          // is logged server-side for debugging).
          console.error('[kherja] sync_records insert failed (non-UNIQUE):', e.message, e.stack || '');
          results.push({ client_mutation_id: clientMutationId, status: 'failed', http_status: 500, resource_id: null,
            error: { code: 'INTERNAL_ERROR', message: 'Internal error', request_id: ctx.requestId || null }, conflict_reason: null });
          continue;
        }
      }
      rec = db.prepare('SELECT * FROM sync_records WHERE client_mutation_id = ? AND user_id = ?').get(clientMutationId, ctx.user.id);
    }
    // Short-circuit: an already-confirmed record replays its stored result
    // without re-dispatching (no duplicate ride/parcel/payment).
    if (rec.status === 'confirmed') {
      results.push({ client_mutation_id: clientMutationId, status: 'confirmed', http_status: rec.http_status, resource_id: rec.resource_id || null, error: null, conflict_reason: null });
      continue;
    }
    // Query params and multipart pass through to the replayed dispatch.
    const syncCtx = { req: { headers: { authorization: ctx.req.headers.authorization, 'idempotency-key': clientMutationId }, url: '/api/v1' + path }, query: (op.query && typeof op.query === 'object') ? op.query : {}, multipart: op.multipart || null };
    try {
      const res = await dispatch(method, path, op.body || {}, syncCtx);
      const resourceId = res.resourceId || (res.body && res.body.id) || null;
      db.prepare("UPDATE sync_records SET status = 'confirmed', http_status = ?, resource_id = ?, resolved_at = ? WHERE id = ?")
        .run(res.status, resourceId, nowIso(), rec.id);
      results.push({ client_mutation_id: clientMutationId, status: 'confirmed', http_status: res.status, resource_id: resourceId, error: null, conflict_reason: null });
    } catch (e) {
      const isConflict = e instanceof ApiError && e.status === 409;
      const isApi = e instanceof ApiError;
      const status = isConflict ? 'conflict' : 'failed';
      const httpStatus = isApi ? e.status : 500;
      // P-H2: a raw DB/driver message during a replayed op is neither
      // persisted nor returned — non-ApiError errors get the generic text.
      // The raw detail is logged server-side for debugging.
      const safeMessage = isApi ? e.message : 'Internal error';
      if (!isApi) console.error('[kherja] sync replay failed:', clientMutationId, e.message, e.stack || '');
      db.prepare('UPDATE sync_records SET status = ?, http_status = ?, error_message = ?, resolved_at = ? WHERE id = ?')
        .run(status, httpStatus, safeMessage, nowIso(), rec.id);
      results.push({ client_mutation_id: clientMutationId, status, http_status: httpStatus, resource_id: null,
        error: { code: isApi ? (e.code || 'INTERNAL_ERROR') : 'INTERNAL_ERROR', message: safeMessage, request_id: ctx.requestId || null },
        conflict_reason: isConflict ? e.message : null });
    }
  }
  return { status: 200, body: { results } };
});
route('GET', '/sync/status/:clientMutationId', 'required', (ctx) => {
  const r = db.prepare('SELECT * FROM sync_records WHERE client_mutation_id = ? AND user_id = ?').get(ctx.params.clientMutationId, ctx.user.id);
  if (!r) throw notFound('Sync record');
  return { status: 200, body: syncOut(r) };
});
route('GET', '/sync/records', 'required', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = ['user_id = ?']; const vals = [ctx.user.id];
  if (ctx.query.status) { where.push('status = ?'); vals.push(ctx.query.status); }
  const total = db.prepare('SELECT COUNT(*) AS c FROM sync_records WHERE ' + where.join(' AND ')).get(...vals).c;
  const rows = db.prepare('SELECT * FROM sync_records WHERE ' + where.join(' AND ') + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows.map(syncOut), total, p) };
});
function syncOut(r) {
  return { id: r.id, user_id: r.user_id, client_mutation_id: r.client_mutation_id, method: r.method, path: r.path,
    status: r.status, http_status: r.http_status, resource_id: r.resource_id || null,
    error_message: r.error_message || null, created_at: r.created_at, resolved_at: r.resolved_at || null };
}

// ================================================================ Backend v3 (2026-12-05)
// capabilities, privacy/consent/export/data requests, women-driver admin + nearby count, active jobs, goods estimate,
// tester admin. See design/status/security_backend_v3.md, tester_accounts.md, offline_matrix.md.

// ---- GET /config/capabilities — what this deployment can REALLY do (apps hide the rest; nothing here is a promise).
function capabilities() {
  const s = sms.getSmsConfig(), pay = payments.getPaymentsConfig(), pu = push.getPushConfig(), m = maps.getMapsConfig();
  const smsLive = s.provider === 'http' && s.configured;
  // 'log' is a configured-but-fake provider (it only prints); only a real provider counts as live push.
  const pushLive = !!((pu.ios && pu.ios.provider !== 'log' && pu.ios.configured) || (pu.android && pu.android.provider !== 'log' && pu.android.configured));
  return {
    version: 3, privacy_policy_version: legal.PRIVACY_VERSION, privacy_policy_status: 'DRAFT: needs legal review before launch',
    features: {
      otp_sms_delivery: smsLive,                   // real SMS OTP; false => only DEMO_OTP / tester accounts can sign in
      demo_otp: DEMO_OTP,                          // dev only
      tester_mode: tester.TESTER_MODE,
      push_notifications: pushLive,
      digital_payments_provider: pay.provider === 'http' && pay.configured,
      digital_payments_manual: pay.provider === 'manual', // admin confirms a transfer made off-system
      cash_payments: true,
      live_routing: m.provider !== 'haversine' && !!m.configured, // false => straight-line distance estimates
      document_upload: !!storageClient,
      sos_alerts: true, sos_sms_to_contacts: smsLive, sos_push_to_contacts: pushLive,
      mesh_sync: true,                             // server side only; BLE relaying is a device feature
      offline_sms_intake: !!SMS_GATEWAY_SECRET,    // SMS-gateway endpoint (POST /offline-requests)
      offline_queue_replay: true, client_event_ids: true,
      delivery_pin: true, women_driver_option: true, goods_estimate: true,
      driver_withdrawals: 'request_only',          // requests are recorded; payout is processed manually by staff
      commission_online_payment: pay.provider === 'http' && pay.configured,
      food_ordering: db.prepare('SELECT COUNT(*) AS c FROM restaurants WHERE is_active = 1').get().c > 0, // catalogue is admin/seed data; no restaurant self-service
      bubu_assistant: require('./gemini').aiConfig().configured ? 'gemini' : 'rule_based', // support bot (/bubu/chat) is always rule-based; 'gemini' = BUBU AI available
      bubu_ai: require('./gemini').aiConfig().configured,          // Gemini key configured server-side (false => /ai/* answers 503 AI_NOT_CONFIGURED)
      ai_voice: require('./gemini').aiConfig().configured,         // voice = on-device STT/TTS + the text endpoint; same truth value as bubu_ai
      routines: true, scheduled_rides: true, night_dispatch: true, // work without Gemini (REST)
      data_export: true, account_deletion: true, consent_recording: true,
    },
  };
}
route('GET', '/config/capabilities', 'none', () => ({ status: 200, body: capabilities() }));

// ---- privacy policy (DRAFT) — JSON, plus consent recording / export / data requests
route('GET', '/legal/privacy', 'none', (ctx) => {
  const lang = pickLang(ctx.req);
  const doc = LEGAL.privacy[lang];
  return { status: 200, body: { lang, title: doc.title, version: legal.PRIVACY_VERSION, updated_at: doc.updated_at,
    status: 'DRAFT: needs legal review before launch', body: doc.body, html_url: '/privacy?lang=' + lang } };
});
route('POST', '/users/me/consents', 'required', (ctx) => {
  const { doc, version } = ctx.body || {};
  if (doc !== 'privacy') throw badRequest('doc must be "privacy"', { field: 'doc' });
  if (typeof version !== 'string' || !version) throw badRequest('version is required', { field: 'version' });
  if (version !== legal.PRIVACY_VERSION) throw new ApiError(409, 'CONSENT_VERSION_MISMATCH', 'Current privacy policy version is ' + legal.PRIVACY_VERSION, { current_version: legal.PRIVACY_VERSION });
  const t = nowIso();
  const r = db.prepare('INSERT INTO user_consents (id, user_id, doc, version, accepted_at, source) VALUES (?,?,?,?,?,?) ON CONFLICT(user_id, doc, version) DO NOTHING')
    .run(uuid(), ctx.user.id, doc, version, t, String(ctx.req.headers['x-bubu-app'] || 'unknown').slice(0, 20));
  const row = db.prepare('SELECT doc, version, accepted_at FROM user_consents WHERE user_id = ? AND doc = ? AND version = ?').get(ctx.user.id, doc, version);
  if (r.changes) audit(ctx.user.id, ctx.user.role, 'consent_recorded', 'user', ctx.user.id, { doc, version });
  return { status: r.changes ? 201 : 200, body: { ...row, current: true } };
});
route('GET', '/users/me/consents', 'required', (ctx) => ({ status: 200, body: {
  current_version: legal.PRIVACY_VERSION,
  data: db.prepare('SELECT doc, version, accepted_at FROM user_consents WHERE user_id = ? ORDER BY accepted_at DESC').all(ctx.user.id) } }));

const EXPORT_SECRET_COLS = /pin_hash|pin_enc|token_hash|code_hash|signature/;
function exportRows(sql, ...params) {
  return db.prepare(sql).all(...params).map((r) => Object.fromEntries(Object.entries(r).filter(([k]) => !EXPORT_SECRET_COLS.test(k))));
}
// Right of access: everything BUBU holds about the caller (own rows only; other people appear as ids, never as profiles).
route('GET', '/users/me/export', 'required', (ctx) => {
  rateLimit('export:' + ctx.user.id, 5, 24 * 3600 * 1000, 'data exports');
  const u = ctx.user.id;
  const prof = getDriverProfileByUser(u);
  const body = {
    exported_at: nowIso(), format: 'bubu-export-1', privacy_policy_version: legal.PRIVACY_VERSION,
    user: userSelfOut(getUser(u)),
    addresses: exportRows('SELECT * FROM addresses WHERE user_id = ?', u),
    emergency_contacts: exportRows('SELECT name, phone, relation, created_at FROM emergency_contacts WHERE user_id = ?', u),
    consents: exportRows('SELECT doc, version, accepted_at FROM user_consents WHERE user_id = ?', u),
    rides: exportRows('SELECT * FROM rides WHERE rider_id = ? ORDER BY created_at DESC LIMIT 1000', u),
    parcels: exportRows('SELECT * FROM parcels WHERE sender_id = ? ORDER BY created_at DESC LIMIT 1000', u),
    goods_deliveries: exportRows('SELECT * FROM goods_deliveries WHERE sender_id = ? ORDER BY created_at DESC LIMIT 1000', u),
    food_orders: exportRows('SELECT * FROM food_orders WHERE user_id = ? ORDER BY created_at DESC LIMIT 1000', u),
    payments: exportRows('SELECT * FROM payments WHERE payer_id = ? ORDER BY created_at DESC LIMIT 1000', u),
    transactions: exportRows('SELECT * FROM transactions WHERE user_id = ? ORDER BY created_at DESC LIMIT 1000', u),
    ratings_given: exportRows('SELECT * FROM ratings WHERE rater_id = ?', u),
    support_tickets: exportRows('SELECT * FROM support_tickets WHERE user_id = ?', u),
    notifications: exportRows('SELECT type, title, body, created_at FROM notifications WHERE user_id = ? ORDER BY created_at DESC LIMIT 200', u),
    sos_alerts: exportRows('SELECT id, source, status, latitude, longitude, captured_at, created_at FROM sos_alerts WHERE user_id = ?', u),
    device_keys: exportRows('SELECT device_id, status, created_at, revoked_at FROM device_keys WHERE user_id = ?', u),
    data_requests: exportRows('SELECT kind, status, created_at, completed_at FROM data_requests WHERE user_id = ?', u),
    ai_conversations: exportRows('SELECT id, lang, title, created_at, updated_at FROM ai_conversations WHERE user_id = ?', u),
    ai_messages: exportRows('SELECT conversation_id, role, content, created_at FROM ai_messages WHERE user_id = ? ORDER BY created_at LIMIT 2000', u),
    ai_memory: exportRows('SELECT pref_key, value_json, source, updated_at FROM user_mobility_prefs WHERE user_id = ?', u),
    scheduled_rides: exportRows('SELECT * FROM scheduled_rides WHERE rider_id = ? ORDER BY scheduled_at DESC LIMIT 1000', u),
    routines: exportRows('SELECT * FROM routines WHERE user_id = ? ORDER BY created_at DESC LIMIT 100', u),
  };
  if (prof) {
    body.driver_profile = exportRows('SELECT * FROM driver_profiles WHERE id = ?', prof.id)[0];
    body.vehicles = exportRows('SELECT * FROM vehicles WHERE driver_id = ?', prof.id);
    body.documents = exportRows('SELECT id, type, status, uploaded_at, reviewed_at FROM documents WHERE driver_id = ?', prof.id); // metadata only, not the files
    body.withdrawals = exportRows('SELECT * FROM withdrawals WHERE driver_id = ?', prof.id);
  }
  audit(u, ctx.user.role, 'data_exported', 'user', u, null);
  return { status: 200, body, headers: { 'Content-Disposition': 'attachment; filename="bubu-export.json"' } };
});
route('POST', '/users/me/data-requests', 'required', (ctx) => {
  const kind = (ctx.body || {}).kind;
  if (!['export', 'deletion'].includes(kind)) throw badRequest('kind must be export or deletion', { field: 'kind' });
  checkTextLen(ctx.body.note, 500, 'note');
  rateLimit('data-request:' + ctx.user.id, 5, 24 * 3600 * 1000, 'data requests');
  if (db.prepare("SELECT 1 FROM data_requests WHERE user_id = ? AND kind = ? AND status = 'pending'").get(ctx.user.id, kind)) throw conflict('A ' + kind + ' request is already pending');
  const id = uuid(), t = nowIso();
  // An export is served immediately by GET /users/me/export, so its request record is completed on creation (audit trail only).
  db.prepare('INSERT INTO data_requests (id, user_id, kind, status, note, created_at, completed_at) VALUES (?,?,?,?,?,?,?)').run(id, ctx.user.id, kind, kind === 'export' ? 'completed' : 'pending', ctx.body.note || null, t, kind === 'export' ? t : null);
  audit(ctx.user.id, ctx.user.role, 'data_request_created', 'data_request', id, { kind });
  return { status: 201, body: { id, kind, status: kind === 'export' ? 'completed' : 'pending', created_at: t, hint: kind === 'export' ? 'GET /users/me/export returns your data immediately' : 'Staff will process the deletion; you can also delete instantly with DELETE /users/me and an OTP' }, resourceId: id };
});
route('GET', '/users/me/data-requests', 'required', (ctx) => ({ status: 200, body: { data: db.prepare('SELECT id, kind, status, created_at, completed_at FROM data_requests WHERE user_id = ? ORDER BY created_at DESC').all(ctx.user.id) } }));
route('GET', '/admin/data-requests', 'perm:users.manage', (ctx) => {
  const p = parsePagination(ctx.query);
  const where = ctx.query.status ? 'WHERE status = ?' : '';
  const vals = ctx.query.status ? [ctx.query.status] : [];
  const total = db.prepare('SELECT COUNT(*) AS c FROM data_requests ' + where).get(...vals).c;
  const rows = db.prepare('SELECT id, user_id, kind, status, note, created_at, completed_at, completed_by FROM data_requests ' + where + ' ORDER BY created_at DESC LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
  return { status: 200, body: pageWrap(rows, total, p) };
});
route('POST', '/admin/data-requests/:id/complete', 'perm:users.manage', (ctx) => {
  const r = db.prepare('SELECT * FROM data_requests WHERE id = ?').get(ctx.params.id);
  if (!r) throw notFound('Data request');
  if (r.status !== 'pending') throw conflict('Request is already ' + r.status);
  const u = getUser(r.user_id);
  if (r.kind === 'deletion' && u && !u.deleted_at) {
    if (isAdminUser(u)) throw forbidden('Staff accounts are removed through the staff endpoints');
    anonymiseAccount(u, 'staff_data_request');
  }
  db.prepare("UPDATE data_requests SET status = 'completed', completed_at = ?, completed_by = ? WHERE id = ?").run(nowIso(), ctx.user.id, r.id);
  audit(ctx.user.id, ctx.user.role, 'data_request_completed', 'data_request', r.id, { kind: r.kind });
  return { status: 200, body: db.prepare('SELECT id, user_id, kind, status, created_at, completed_at FROM data_requests WHERE id = ?').get(r.id) };
});

// ---- women-driver option: staff verification + nearby count
// Staff set/clear the verified flag after reviewing the driver's documents. Verification needs gender=female, an approved national_id and profile_photo.
route('PATCH', '/admin/drivers/:driverId/gender', 'perm:drivers.manage', (ctx) => {
  const p = getDriverProfile(ctx.params.driverId);
  if (!p) throw notFound('Driver');
  const b = ctx.body || {};
  if (b.gender === undefined && b.verified === undefined) throw badRequest('gender and/or verified required');
  if (b.gender !== undefined) assertGenderValue(b.gender);
  if (b.verified !== undefined && typeof b.verified !== 'boolean') throw badRequest('verified must be a boolean', { field: 'verified' });
  const u = getUser(p.user_id);
  const nextGender = b.gender !== undefined ? b.gender : u.gender;
  if (b.verified === true) {
    if (nextGender !== 'female') throw conflict('Only a driver whose gender is female can be verified for the women-driver option');
    const okDocs = db.prepare("SELECT type FROM documents WHERE driver_id = ? AND status = 'approved' AND type IN ('national_id','profile_photo')").all(p.id).map((x) => x.type);
    if (okDocs.length < 2) throw new ApiError(409, 'DOCUMENTS_NOT_APPROVED', 'national_id and profile_photo must be approved before gender verification');
  }
  withTransaction(db, () => {
    if (b.gender !== undefined && b.gender !== u.gender) db.prepare('UPDATE users SET gender = ?, updated_at = ? WHERE id = ?').run(b.gender, nowIso(), u.id);
    const verify = b.verified === true, t = nowIso();
    if (b.verified !== undefined || (b.gender !== undefined && b.gender !== u.gender))
      db.prepare('UPDATE driver_profiles SET gender_verified = ?, gender_verified_by = ?, gender_verified_at = ?, updated_at = ? WHERE id = ?')
        .run(verify ? 1 : 0, verify ? ctx.user.id : null, verify ? t : null, t, p.id);
  });
  audit(ctx.user.id, ctx.user.role, 'driver_gender_review', 'driver_profile', p.id, { gender: nextGender || null, verified: b.verified === true });
  return { status: 200, body: driverSelfOut(getDriverProfile(p.id)) };
});
// Count of online drivers around a point. With prefer_female_driver=true only verified women drivers count (and only female passengers may ask).
route('GET', '/drivers/nearby-count', 'required', (ctx) => {
  const q = ctx.query;
  const lat = Number(q.latitude), lng = Number(q.longitude);
  if (!Number.isFinite(lat) || !Number.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) throw badRequest('latitude and longitude are required');
  const radius = Math.min(25, Math.max(0.5, Number(q.radius_km) || 5));
  if (q.vehicle_type !== undefined && !['car', 'motorcycle'].includes(q.vehicle_type)) throw badRequest('vehicle_type must be car or motorcycle', { field: 'vehicle_type' });
  const women = q.prefer_female_driver === 'true';
  if (women) readFemalePreference(ctx.user, { prefer_female_driver: true });
  const me = getUser(ctx.user.id);
  const fresh = new Date(Date.now() - 10 * 60 * 1000).toISOString();
  const rows = db.prepare("SELECT dp.* FROM driver_profiles dp JOIN users u ON u.id = dp.user_id WHERE dp.is_online = 1 AND dp.approval_status = 'approved' AND u.role = 'driver' AND u.is_tester = ? AND dp.last_location_at > ? AND dp.current_latitude IS NOT NULL")
    .all(me.is_tester ? 1 : 0, fresh);
  let count = 0;
  for (const dp of rows) {
    if (haversineKm({ latitude: lat, longitude: lng }, { latitude: dp.current_latitude, longitude: dp.current_longitude }) > radius) continue;
    if (q.vehicle_type) { const v = vehicleOut(dp.id); if (!v || v.type !== q.vehicle_type) continue; }
    if (women && !isWomenDriver(dp)) continue;
    count++;
  }
  return { status: 200, body: { count, radius_km: radius, women_only: women, vehicle_type: q.vehicle_type || null } };
});

// ---- active job / active request
route('GET', '/drivers/jobs/active', 'required', (ctx) => {
  const { profile } = requireDriverProfile(ctx);
  const cands = [];
  const trip = db.prepare("SELECT * FROM trips WHERE driver_id = ? AND status NOT IN ('completed','cancelled') ORDER BY updated_at DESC LIMIT 1").get(profile.id);
  if (trip) cands.push({ at: trip.updated_at, job: { kind: 'ride', ride: rideOut(db.prepare('SELECT * FROM rides WHERE id = ?').get(trip.ride_id)), trip: tripOut(trip) } });
  const pr = db.prepare("SELECT * FROM parcels WHERE driver_id = ? AND status IN ('matched','picked_up','in_transit','out_for_delivery') ORDER BY updated_at DESC LIMIT 1").get(profile.id);
  if (pr) cands.push({ at: pr.updated_at, job: { kind: 'parcel', parcel: parcelOut(pr) } });
  const gd = db.prepare("SELECT * FROM goods_deliveries WHERE driver_id = ? AND status IN ('matched','picked_up','in_transit') ORDER BY updated_at DESC LIMIT 1").get(profile.id);
  if (gd) cands.push({ at: gd.updated_at, job: { kind: 'goods', goods: goodsOut(gd) } });
  const fo = db.prepare("SELECT * FROM food_orders WHERE driver_id = ? AND status NOT IN ('delivered','cancelled') ORDER BY updated_at DESC LIMIT 1").get(profile.id);
  if (fo) cands.push({ at: fo.updated_at, job: { kind: 'food', food_order: foodOrderOut(fo) } });
  cands.sort((a, b) => (a.at < b.at ? 1 : -1));
  return { status: 200, body: { job: cands.length ? cands[0].job : null, others: cands.slice(1).map((c) => c.job.kind) } };
});
route('GET', '/requests/active', 'required', (ctx) => {
  const u = ctx.user.id, cands = [];
  const r = db.prepare("SELECT * FROM rides WHERE rider_id = ? AND status NOT IN ('completed','cancelled','no_driver_found') ORDER BY updated_at DESC LIMIT 1").get(u);
  if (r) cands.push({ at: r.updated_at, request: { kind: 'ride', status: r.status, ride: rideOut(r) } });
  const p = db.prepare("SELECT * FROM parcels WHERE sender_id = ? AND status NOT IN ('delivered','cancelled','failed') ORDER BY updated_at DESC LIMIT 1").get(u);
  if (p) cands.push({ at: p.updated_at, request: { kind: 'parcel', status: p.status, parcel: parcelOut(p) } });
  const g = db.prepare("SELECT * FROM goods_deliveries WHERE sender_id = ? AND status NOT IN ('delivered','cancelled','failed') ORDER BY updated_at DESC LIMIT 1").get(u);
  if (g) cands.push({ at: g.updated_at, request: { kind: 'goods', status: g.status, goods: goodsOut(g) } });
  const f = db.prepare("SELECT * FROM food_orders WHERE user_id = ? AND status NOT IN ('delivered','cancelled') ORDER BY updated_at DESC LIMIT 1").get(u);
  if (f) cands.push({ at: f.updated_at, request: { kind: 'food', status: f.status, food_order: foodOrderOut(f) } });
  cands.sort((a, b) => (a.at < b.at ? 1 : -1));
  return { status: 200, body: { request: cands.length ? cands[0].request : null, others: cands.slice(1).map((c) => ({ kind: c.request.kind, status: c.request.status })) } };
});

// ---- goods price estimate (same body as POST /goods-deliveries)
route('POST', '/goods-deliveries/estimate', 'required', async (ctx) => {
  const b = ctx.body || {};
  const p = placeIn(b.pickup || b.pickup_address), d = placeIn(b.dropoff || b.dropoff_address);
  if (!p.address_text || !d.address_text) throw badRequest('pickup_address and dropoff_address are required');
  if (!b.category || !GOODS_CATEGORIES.includes(b.category)) throw badRequest('category must be one of ' + GOODS_CATEGORIES.join(', '), { field: 'category' });
  const routed = (p.latitude != null && p.longitude != null && d.latitude != null && d.longitude != null)
    ? await maps.routeDistanceForFare(p, d) : { distance_km: null, duration_minutes: null };
  const km = routed.distance_km;
  const w = pickupWilaya(p, b);
  return { status: 200, body: { fare_dzd: estimateGoodsPrice(b.category, km == null ? 0 : round2(km), w), distance_km: km, distance_unknown: km == null,
    eta_minutes: routed.duration_minutes ?? (km == null ? null : Math.max(5, Math.round(km / 22 * 60))), currency: 'DZD', category: b.category,
    pricing_wilaya: getConfig(w).pricing_wilaya || null } };
});

// ---- tester accounts (admin). Seeding through the API needs TESTER_MODE=true; purge is always allowed.
route('GET', '/admin/testers', 'perm:users.view', () => ({ status: 200, body: {
  tester_mode: tester.TESTER_MODE,
  data: db.prepare('SELECT id, phone, full_name, role, gender, status, created_at FROM users WHERE is_tester = 1 ORDER BY phone').all() } }));
route('POST', '/admin/testers/seed', 'super_admin', (ctx) => {
  if (!tester.TESTER_MODE) throw new ApiError(409, 'TESTER_MODE_OFF', 'Set TESTER_MODE=true to create tester accounts');
  const out = withTransaction(db, () => tester.seedTesters(db));
  audit(ctx.user.id, ctx.user.role, 'testers_seeded', 'user', null, { count: out.length });
  return { status: 200, body: { data: out } };
});
route('POST', '/admin/testers/purge', 'super_admin', (ctx) => {
  const r = tester.purgeTesters(db);
  audit(ctx.user.id, ctx.user.role, 'testers_purged', 'user', null, r);
  return { status: 200, body: r };
});

// ------------------------------------------------------------- BUBU AI (design/AI_CONTRACT_V1.md): scheduling, routines, night dispatch, AI chat
// Runs a registered route handler as `user` (same validation/authz/audit as the REST call; used by the AI function registry and the scheduler).
async function callRoute(user, method, pathname, body) {
  const found = matchRoute(method, pathname);
  if (!found) throw notFound('Route ' + method + ' ' + pathname);
  return found.route.handler({ req: { headers: {} }, params: found.params, user, body: body || {}, query: {}, internal: true });
}
const aiDeps = { commissionTick, db, route, ApiError, badRequest, forbidden, notFound, conflict, notify, audit, getUser, getDriverProfile, getDriverProfileByUser, requireDriverProfile, estimateFare, maps,
  placeIn, pickupWilaya, normWilaya, round2, haversineKm, isUuid, parsePagination, pageWrap, createRideCore, callRoute, driverOut, vehicleOut, isWomenDriver, assertSameRealm,
  commissionBlocked: (p) => driverWalletBlocked(p), withTransaction, uuid, nowIso, rlTake, rateLimit, readClientEventId, readFemalePreference, legal };
const schedApi = require('./sched').install(aiDeps);
const aiApi = require('./ai').install({ ...aiDeps, sched: schedApi });

// ----------------------------------------------------------------- HTTP layer
function readBody(req, maxBytes) {
  // Phase 8 (P6): the limit is a parameter, not a hardcoded 5 MiB —
  // multipart document uploads may legitimately be up to STORAGE_MAX_FILE_BYTES
  // (10 MiB default) + multipart overhead, while JSON stays at 5 MiB.
  // The running total is tracked incrementally (the old code re-summed all
  // chunks on every chunk: O(n^2) on a large body).
  const limit = maxBytes || 5 * 1024 * 1024;
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    const onData = (c) => {
      total += c.length;
      // Security v3: answer 413 and close after the response is flushed (destroying the socket here made clients see a reset, not an error).
      if (total > limit) { req.removeListener('data', onData); req.pause(); chunks.length = 0; reject(new ApiError(413, 'PAYLOAD_TOO_LARGE', 'Body too large')); return; }
      chunks.push(c);
    };
    req.on('data', onData);
    req.on('end', () => resolve(Buffer.concat(chunks)));
    req.on('error', reject);
  });
}
const server = http.createServer(async (req, res) => {
  const requestId = 'req_' + crypto.randomUUID().replace(/-/g, '').slice(0, 20);
  // P-H3 (Phase 7, option a): one access-log line per request — method,
  // path, status, duration. Never logs bodies, headers, tokens, OTP/PIN
  // values, or query strings (the path is taken without the query).
  // Implemented by wrapping res.writeHead once: every response path in
  // this handler (send(), direct writes, implicit headers) goes through it.
  const startedMs = Date.now();
  let accessPath = '/';
  try { accessPath = new URL(req.url || '/', 'http://localhost').pathname; } catch (_) { accessPath = (req.url || '/').split('?')[0]; }
  let accessLogged = false;
  const _writeHead = res.writeHead.bind(res);
  res.writeHead = (...args) => {
    if (!accessLogged) {
      accessLogged = true;
      console.log('[kherja] access', requestId, req.method, accessPath, args[0], (Date.now() - startedMs) + 'ms');
    }
    return _writeHead(...args);
  };
  // Phase 4 — security headers on EVERY response (API, errors, /health,
  // /admin): no MIME sniffing, no framing, no referrer leak. CORS: only
  // origins in CORS_ORIGINS get Access-Control-Allow-Origin (default:
  // none — same-origin only). /admin additionally gets a strict CSP
  // (same-origin scripts/styles only, no plugins/objects).
  const securityHeaders = (isAdminPage) => {
    const h = {
      'X-Content-Type-Options': 'nosniff',
      'X-Frame-Options': 'DENY',
      'Referrer-Policy': 'no-referrer',
      // Phase 8 (P6): HSTS at the app layer too — nginx already sends it,
      // but a deployment without the proxy (or a misconfigured one) must
      // not silently lose it. Browsers ignore it over plain HTTP.
      'Strict-Transport-Security': 'max-age=63072000; includeSubDomains',
      'Vary': 'Origin',
    };
    const origin = req.headers.origin;
    if (isAllowedOrigin(origin)) {
      h['Access-Control-Allow-Origin'] = origin;
      h['Access-Control-Allow-Headers'] = 'Authorization, Content-Type, Idempotency-Key, X-SMS-Gateway-Secret';
      h['Access-Control-Allow-Methods'] = 'GET, POST, PATCH, DELETE, OPTIONS';
    }
    if (isAdminPage) h['Content-Security-Policy'] = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; object-src 'none'; base-uri 'self'; frame-ancestors 'none'";
    return h;
  };
  const send = (status, body, extraHeaders) => {
    const headers = { 'Content-Type': 'application/json', 'X-Request-Id': requestId, ...securityHeaders(false), ...(extraHeaders || {}) };
    if (status === 204 || body === null || body === undefined) {
      // A 204 has no body: do not label it JSON. Behind Cloudflare/Render an empty body with Content-Type: application/json is compressed
      // (content-encoding: br) and clients that fetch over HTTP/1.1 then get a 502 from the edge (found on the live staging by staging-smoke).
      if (status === 204) delete headers['Content-Type'];
      res.writeHead(status, headers); res.end(); return;
    }
    res.writeHead(status, headers);
    res.end(JSON.stringify(body));
  };
  const sendError = (e) => {
    // Phase 7 (storage): map StorageError codes to HTTP statuses — the
    // storage module throws these instead of ApiError.
    if (e && e.name === 'StorageError') {
      const map = { NOT_CONFIGURED: [503, 'STORAGE_NOT_CONFIGURED'], VALIDATION: [400, 'VALIDATION_ERROR'],
        INVALID_KEY: [400, 'VALIDATION_ERROR'], NOT_FOUND: [404, 'NOT_FOUND'], UPSTREAM: [502, 'STORAGE_UPSTREAM_ERROR'] };
      const mapped = map[e.code] || [500, 'INTERNAL_ERROR'];
      // P-H2: a 500 never echoes the raw internal message to the client
      // (it could disclose engine / storage internals); log it instead.
      const is500 = mapped[0] === 500;
      console.error('[kherja]', requestId, mapped[0], mapped[1], e.message, e.stack || '');
      send(mapped[0], { code: mapped[1], message: is500 ? 'Internal error' : e.message, details: null, request_id: requestId });
      return;
    }
    // P-H2: for non-ApiError errors return a generic message — a raw
    // SQLite / driver message (e.g. SQLITE_CONSTRAINT, table/column
    // names) must never reach the client. The detail is logged
    // server-side (message + stack) for debugging.
    // Security v3: a wrongly-typed JSON value (object/array/NaN where an id or number is expected) reaches the SQL layer as an unbindable
    // parameter. That is the CLIENT's malformed input, not a server fault: answer 400 instead of 500 (root cause class found by the body-fuzz sweep).
    if (!(e instanceof ApiError) && e && /cannot be bound to SQLite parameter|invalid input syntax|out of range for type/i.test(String(e.message))) e = badRequest('A request field has an invalid type or value');
    const isApi = e instanceof ApiError;
    const status = isApi ? e.status : 500;
    const code = isApi ? e.code : 'INTERNAL_ERROR';
    // Security v3 (N6): client errors (4xx) log one short line, no stack; stacks only for 5xx.
    if (status >= 500) console.error('[kherja]', requestId, status, code, e.message, e.stack || '');
    else console.log('[kherja]', requestId, status, code);
    send(status, { code, message: isApi ? e.message : 'Internal error', details: isApi ? (e.details || null) : null, request_id: requestId }, status === 413 ? { Connection: 'close' } : undefined);
    if (status === 413) res.once('finish', () => req.destroy());
  };
  try {
    const url = new URL(req.url, 'http://localhost');
    const pathname = url.pathname;
    const query = Object.fromEntries(url.searchParams.entries());
    // Security v3: NUL characters are never valid input (Postgres rejects them as 0x00 -> 500; SQLite would store them). Refuse at the edge.
    for (const v of Object.values(query)) if (v.includes('\u0000')) throw badRequest('Invalid character in query string');
    // Phase 4 — CORS preflight: allowed origins get a 204 with
    // Access-Control-Allow-Origin (+ a 1 h cache); any other origin gets a
    // 204 WITHOUT it, so the browser blocks the cross-origin call. No
    // preflight ever reaches the router (there is no OPTIONS route).
    if (req.method === 'OPTIONS') {
      const h = { 'X-Request-Id': requestId, ...securityHeaders(false) };
      if (isAllowedOrigin(req.headers.origin)) h['Access-Control-Max-Age'] = '3600';
      res.writeHead(204, h); res.end(); return;
    }
    if (pathname === '/health') {
      // Phase 5: provider status (names + configured?, never secrets) so
      // ops can see at a glance which external services are wired.
      // Phase 7: storage status added (never includes secrets).
      send(200, { status: 'ok', service: 'bubu-api', version: '1.0.0', demo_otp: DEMO_OTP, tester_mode: tester.TESTER_MODE,
        providers: { sms: sms.getSmsConfig(), payments: payments.getPaymentsConfig(), push: push.getPushConfig(), maps: maps.getMapsConfig() },
        storage: storage.getStorageStatus() });
      return;
    }
    if (pathname === '/privacy' || pathname === '/privacy/') {
      // Public privacy-policy page (DRAFT text, backend/legal/privacy.<lang>.md). Same-origin, no scripts.
      const lang = pickLang(req);
      const html = legal.privacyHtml(lang);
      if (!html) { sendError(notFound('Privacy policy')); return; }
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'public, max-age=300', 'X-Request-Id': requestId, ...securityHeaders(false),
        'Content-Security-Policy': "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'" });
      res.end(html); return;
    }
    if (pathname === '/admin/bubu-logo.png') {
      // BUBU logo for the admin console header (backend/admin/bubu-logo.png).
      const png = fs.readFileSync(path.join(__dirname, '..', 'admin', 'bubu-logo.png'));
      res.writeHead(200, { 'Content-Type': 'image/png', 'Cache-Control': 'public, max-age=86400', 'X-Request-Id': requestId, ...securityHeaders(true) });
      res.end(png); return;
    }
    // Legacy single-file console (backend/admin/admin.html). Its inline <script> is allowed by a per-response nonce (injected <script> tags stay
    // blocked, and the page is not blank under script-src without 'unsafe-inline'); its onclick= attributes need script-src-attr (same-origin page,
    // dynamic values are HTML-escaped by esc()). Restored from remote ca43c43 (test-admin.js "CSP carries a nonce").
    const sendLegacyAdmin = () => {
      const nonce = crypto.randomBytes(16).toString('base64');
      const html = fs.readFileSync(path.join(__dirname, '..', 'admin', 'admin.html'), 'utf8').replace(/<script>/g, '<script nonce="' + nonce + '">');
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'X-Request-Id': requestId, ...securityHeaders(true),
        'Content-Security-Policy': "default-src 'self'; script-src 'nonce-" + nonce + "'; script-src-attr 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; object-src 'none'; base-uri 'self'; frame-ancestors 'none'" });
      res.end(html);
    };
    if (pathname === '/admin-legacy' || pathname === '/admin-legacy/') { sendLegacyAdmin(); return; }
    if (pathname === '/admin' || pathname.startsWith('/admin/')) {
      // Redesigned admin dashboard = static files from admin-site/ (plain HTML/CSS/ES modules, same origin, talks to
      // /api/v1). If admin-site/ is not deployed next to the server, fall back to the legacy console.
      const siteRoot = path.resolve(__dirname, '..', '..', 'admin-site');
      if (!fs.existsSync(path.join(siteRoot, 'index.html'))) {
        sendLegacyAdmin(); return;
      }
      let rel = pathname === '/admin' ? '/' : pathname.slice('/admin'.length);
      try { rel = decodeURIComponent(rel); } catch (_) { sendError(notFound('Route')); return; }
      if (rel.endsWith('/')) rel += 'index.html';
      const file = path.resolve(siteRoot, '.' + rel);
      const MIME = { '.html': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.mjs': 'text/javascript; charset=utf-8',
        '.json': 'application/json; charset=utf-8', '.svg': 'image/svg+xml', '.png': 'image/png', '.webp': 'image/webp', '.jpg': 'image/jpeg', '.ico': 'image/x-icon',
        '.ttf': 'font/ttf', '.woff2': 'font/woff2', '.woff': 'font/woff' };
      const ext = path.extname(file).toLowerCase();
      if (!file.startsWith(siteRoot + path.sep) || !MIME[ext] || !fs.existsSync(file) || !fs.statSync(file).isFile()) { sendError(notFound('Route')); return; }
      const data = fs.readFileSync(file);
      res.writeHead(200, { 'Content-Type': MIME[ext], 'Content-Length': data.length, 'Cache-Control': 'no-cache', 'X-Request-Id': requestId, ...securityHeaders(true) });
      res.end(data); return;
    }
    if (pathname === '/' || pathname === '/api/v1' || pathname === '/api/v1/') {
      send(200, { name: 'BUBU API', version: '1.0.0', base: '/api/v1', health: '/health', docs: 'See backend/openapi.yaml' }); return;
    }
    if (!pathname.startsWith('/api/v1/')) { sendError(notFound('Route')); return; }
    const bare = pathname.slice('/api/v1'.length);
    const ct = req.headers['content-type'] || '';
    // Phase 8 (P6): multipart document uploads get a body cap of the
    // storage max + 1 MiB overhead (the old flat 5 MiB cap rejected
    // legitimate 5–10 MiB documents the storage layer allows; nginx also
    // needed the matching raise — see backend/deploy/nginx/kherja.conf).
    const bodyLimit = ct.includes('multipart/form-data')
      ? storage.storageConfig().maxBytes + 1024 * 1024
      : 5 * 1024 * 1024;
    const raw = await readBody(req, bodyLimit);
    if (!ct.includes('multipart/form-data') && raw.includes('\\u0000')) throw badRequest('Invalid character in request body');
    let body = {};
    let multipart = null;
    if (raw.length) {
      if (ct.includes('multipart/form-data')) multipart = parseMultipart(req, raw);
      else { try { body = JSON.parse(raw.toString('utf8')); } catch (_) { throw badRequest('Request body must be valid JSON'); } }
    }
    if (multipart) body = multipart.fields;
    // Phase 5: keep the raw body for webhook signature verification
    // (HMAC is computed over the exact bytes the provider signed).
    const ctx = { req, query, multipart, requestId, rawBody: raw.toString('utf8') };
    const result = await dispatch(req.method, bare, body, ctx);
    const headers = result.replayed ? { 'Idempotency-Replayed': 'true' } : {};
    // Phase 7 (storage): raw-binary responses (e.g. GET /documents/file/*)
    // bypass JSON encoding — Content-Type from the handler, Content-Length
    // set here, Content-Disposition inline.
    if (Buffer.isBuffer(result.body)) {
      const h = { 'Content-Type': result.contentType || 'application/octet-stream', 'Content-Length': result.body.length,
        'X-Request-Id': requestId, ...securityHeaders(false), ...headers, ...(result.headers || {}) };
      res.writeHead(result.status, h); res.end(result.body); return;
    }
    send(result.status, result.body, { ...headers, ...(result.headers || {}) });
  } catch (e) { sendError(e); }
});

// Graceful shutdown (2026-12-03): stop accepting connections, close the DB (SQLite checkpoints its
// WAL on close), exit 0. Also lets `node --cpu-prof` flush its profile under a process manager's SIGTERM.
let shuttingDown = false;
function shutdown(sig) {
  if (shuttingDown) return;
  shuttingDown = true;
  console.log('[kherja] ' + sig + ' received — shutting down');
  const finish = () => { try { db.close(); } catch (_) { /* already closed */ } process.exit(0); };
  server.close(finish);
  server.closeIdleConnections && server.closeIdleConnections();
  setTimeout(finish, 3000).unref();
}
process.on('SIGTERM', () => shutdown('SIGTERM'));
process.on('SIGINT', () => shutdown('SIGINT'));
server.listen(PORT, () => {
  console.log('[kherja] BUBU API listening on http://localhost:' + PORT + '/api/v1 (health: /health)');
  console.log('[kherja] DB: ' + require('./db').DB_PATH);
});
