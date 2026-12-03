// BUBU backend — database layer (Node.js 24, zero dependencies).
// Two drivers behind one synchronous API (see "Driver selection" below):
//   - sqlite (default, local dev): node:sqlite DatabaseSync, file kherja.db
//   - postgres (production): a zero-dependency wire-protocol client
//     (pgwire.js) run in a worker thread (pg-worker.js) and driven
//     synchronously through SharedArrayBuffers, so the ~380 existing
//     db.prepare(...).get/.all/.run + db.exec + withTransaction call sites
//     in server.js / bubu.js / push.js work unchanged on either engine.
// All money is DZD (numeric stored as REAL rounded to 2 decimals).
// All ids are UUID v4 strings. All JSON field names are snake_case.
'use strict';
const { DatabaseSync } = require('node:sqlite');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const { Worker } = require('node:worker_threads');
const { resolvePgConfig } = require('./pgwire');

const DB_PATH = process.env.KHERJA_DB || path.join(__dirname, 'kherja.db');

function uuid() { return crypto.randomUUID(); }
function nowIso() { return new Date().toISOString(); }
function sha256(s) { return crypto.createHash('sha256').update(String(s)).digest('hex'); }

const SCHEMA = `
PRAGMA foreign_keys = ON;
CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY, phone TEXT UNIQUE NOT NULL, email TEXT, full_name TEXT NOT NULL,
  role TEXT NOT NULL DEFAULT 'rider' CHECK (role IN ('rider','driver','courier','admin','super_admin')),
  status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active','suspended','banned')),
  language TEXT NOT NULL DEFAULT 'ar' CHECK (language IN ('ar','fr','en')),
  avatar_url TEXT, notifications_enabled INTEGER NOT NULL DEFAULT 1,
  average_rating REAL NOT NULL DEFAULT 0, ratings_count INTEGER NOT NULL DEFAULT 0,
  deleted_at TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS driver_profiles (
  id TEXT PRIMARY KEY, user_id TEXT UNIQUE NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  approval_status TEXT NOT NULL DEFAULT 'pending_documents'
    CHECK (approval_status IN ('pending_documents','under_review','approved','rejected','suspended')),
  rejection_reason TEXT, reviewed_at TEXT, reviewed_by TEXT REFERENCES users(id),
  is_online INTEGER NOT NULL DEFAULT 0, current_latitude REAL, current_longitude REAL,
  last_location_at TEXT, city TEXT, wilaya TEXT,
  average_rating REAL NOT NULL DEFAULT 0, ratings_count INTEGER NOT NULL DEFAULT 0,
  total_trips INTEGER NOT NULL DEFAULT 0, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS vehicles (
  id TEXT PRIMARY KEY, driver_id TEXT NOT NULL REFERENCES driver_profiles(id) ON DELETE CASCADE,
  type TEXT NOT NULL CHECK (type IN ('car','motorcycle')),
  make TEXT NOT NULL, model TEXT NOT NULL, year INTEGER, color TEXT,
  plate_number TEXT NOT NULL, is_active INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS documents (
  id TEXT PRIMARY KEY, driver_id TEXT NOT NULL REFERENCES driver_profiles(id) ON DELETE CASCADE,
  type TEXT NOT NULL CHECK (type IN ('driving_licence','vehicle_registration','insurance','national_id','profile_photo')),
  file_url TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','approved','rejected')),
  rejection_reason TEXT, uploaded_at TEXT NOT NULL, reviewed_at TEXT, reviewed_by TEXT REFERENCES users(id),
  storage_key TEXT, content_type TEXT, size_bytes INTEGER, storage_provider TEXT
);
CREATE TABLE IF NOT EXISTS addresses (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  label TEXT NOT NULL CHECK (label IN ('home','work','other')), name TEXT,
  address_text TEXT NOT NULL, latitude REAL, longitude REAL,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS rides (
  id TEXT PRIMARY KEY, rider_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  pickup_text TEXT NOT NULL, pickup_lat REAL, pickup_lng REAL,
  dropoff_text TEXT NOT NULL, dropoff_lat REAL, dropoff_lng REAL,
  vehicle_type TEXT NOT NULL CHECK (vehicle_type IN ('car','motorcycle')),
  status TEXT NOT NULL DEFAULT 'searching'
    CHECK (status IN ('searching','offered','counter_offered','accepted','matched','driver_en_route','arrived','in_progress','completed','cancelled','no_driver_found')),
  fare_dzd REAL NOT NULL, proposed_fare REAL,
  distance_km REAL, duration_minutes INTEGER, eta_minutes INTEGER,
  payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash','digital')),
  scheduled_for TEXT, cancel_reason TEXT, cancel_note TEXT,
  sync_state TEXT NOT NULL DEFAULT 'confirmed_online'
    CHECK (sync_state IN ('available_offline','pending_sync','confirmed_online','sync_failed')),
  idempotency_key TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS ride_offers (
  id TEXT PRIMARY KEY, ride_id TEXT NOT NULL REFERENCES rides(id) ON DELETE CASCADE,
  offered_by_user_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  kind TEXT NOT NULL CHECK (kind IN ('offer','counter_offer')),
  fare_dzd REAL NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','accepted','declined')),
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS trips (
  id TEXT PRIMARY KEY, ride_id TEXT UNIQUE NOT NULL REFERENCES rides(id),
  rider_id TEXT NOT NULL REFERENCES users(id), driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  status TEXT NOT NULL DEFAULT 'matched'
    CHECK (status IN ('matched','driver_en_route','arrived','in_progress','completed','cancelled')),
  driver_lat REAL, driver_lng REAL, started_at TEXT, arrived_at TEXT, completed_at TEXT,
  final_fare_dzd REAL, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS trip_status_events (
  id TEXT PRIMARY KEY, trip_id TEXT NOT NULL REFERENCES trips(id),
  from_status TEXT, to_status TEXT NOT NULL,
  actor TEXT NOT NULL CHECK (actor IN ('rider','driver','system','admin')),
  latitude REAL, longitude REAL, created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS goods_deliveries (
  id TEXT PRIMARY KEY, sender_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  category TEXT NOT NULL CHECK (category IN ('food','parcel','clothes','documents')),
  pickup_text TEXT NOT NULL, pickup_lat REAL, pickup_lng REAL,
  dropoff_text TEXT NOT NULL, dropoff_lat REAL, dropoff_lng REAL,
  description TEXT, weight_kg REAL, fare_dzd REAL NOT NULL,
  status TEXT NOT NULL DEFAULT 'created'
    CHECK (status IN ('created','searching','matched','picked_up','in_transit','delivered','cancelled','failed')),
  delivery_pin_hash TEXT, delivery_pin_attempts INTEGER NOT NULL DEFAULT 0,
  payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash','digital')),
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS parcels (
  id TEXT PRIMARY KEY, sender_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  pickup_text TEXT NOT NULL, pickup_lat REAL, pickup_lng REAL,
  dropoff_text TEXT NOT NULL, dropoff_lat REAL, dropoff_lng REAL,
  recipient_name TEXT NOT NULL, recipient_phone TEXT NOT NULL,
  size TEXT NOT NULL CHECK (size IN ('small','medium','large')),
  weight_kg REAL, description TEXT, price_dzd REAL NOT NULL,
  status TEXT NOT NULL DEFAULT 'created'
    CHECK (status IN ('created','searching','matched','picked_up','in_transit','out_for_delivery','delivered','cancelled','failed')),
  current_stage TEXT NOT NULL DEFAULT 'created'
    CHECK (current_stage IN ('created','driver_assigned','picked_up','in_transit','at_hub','out_for_delivery','delivered')),
  delivery_pin_hash TEXT NOT NULL, delivery_pin_attempts INTEGER NOT NULL DEFAULT 0,
  payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash','digital')),
  sync_state TEXT NOT NULL DEFAULT 'confirmed_online',
  idempotency_key TEXT, delivered_at TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS parcel_events (
  id TEXT PRIMARY KEY, parcel_id TEXT NOT NULL REFERENCES parcels(id) ON DELETE CASCADE,
  stage TEXT NOT NULL CHECK (stage IN ('created','driver_assigned','picked_up','in_transit','at_hub','out_for_delivery','delivered')),
  note TEXT, latitude REAL, longitude REAL,
  recorded_by TEXT NOT NULL DEFAULT 'system' CHECK (recorded_by IN ('system','driver','admin')),
  created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS payments (
  id TEXT PRIMARY KEY, reference_type TEXT NOT NULL CHECK (reference_type IN ('ride','parcel','goods_delivery')),
  reference_id TEXT NOT NULL, payer_id TEXT NOT NULL REFERENCES users(id),
  amount_dzd REAL NOT NULL, currency TEXT NOT NULL DEFAULT 'DZD',
  method TEXT NOT NULL CHECK (method IN ('cash','digital')),
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','paid','failed','refunded')),
  provider_reference TEXT, cash_confirmed_at TEXT, idempotency_key TEXT,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS transactions (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
  kind TEXT NOT NULL CHECK (kind IN ('ride_fare','parcel_fee','commission','withdrawal','refund')),
  amount_dzd REAL NOT NULL, currency TEXT NOT NULL DEFAULT 'DZD',
  payment_id TEXT REFERENCES payments(id), description TEXT, created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS withdrawals (
  id TEXT PRIMARY KEY, driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  amount_dzd REAL NOT NULL, method TEXT NOT NULL CHECK (method IN ('bank_transfer','ccp','cash_pickup')),
  account_reference TEXT, status TEXT NOT NULL DEFAULT 'requested'
    CHECK (status IN ('requested','processing','paid','rejected')),
  idempotency_key TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS ratings (
  id TEXT PRIMARY KEY, rater_id TEXT NOT NULL REFERENCES users(id),
  target_type TEXT NOT NULL CHECK (target_type IN ('trip','parcel','driver','rider')),
  target_id TEXT NOT NULL, stars INTEGER NOT NULL CHECK (stars BETWEEN 1 AND 5),
  comment TEXT, created_at TEXT NOT NULL,
  UNIQUE (rater_id, target_type, target_id)
);
CREATE TABLE IF NOT EXISTS notifications (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  type TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, data TEXT,
  read_at TEXT, created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS push_devices (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  platform TEXT NOT NULL CHECK (platform IN ('ios','android')), token TEXT NOT NULL,
  app_version TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL,
  UNIQUE (user_id, platform, token)
);
CREATE TABLE IF NOT EXISTS support_tickets (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
  subject TEXT NOT NULL, category TEXT NOT NULL CHECK (category IN ('ride','parcel','payment','account','driver','other')),
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open','in_progress','resolved','closed')),
  reference_id TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS support_messages (
  id TEXT PRIMARY KEY, ticket_id TEXT NOT NULL REFERENCES support_tickets(id) ON DELETE CASCADE,
  author TEXT NOT NULL CHECK (author IN ('user','admin')), message TEXT NOT NULL, created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS bubu_chats (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
  role TEXT NOT NULL CHECK (role IN ('user','bubu')),
  message TEXT NOT NULL, language TEXT NOT NULL DEFAULT 'ar',
  intent TEXT, ticket_id TEXT REFERENCES support_tickets(id),
  created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS offline_requests (
  id TEXT PRIMARY KEY, phone TEXT NOT NULL,
  pickup_text TEXT NOT NULL, dropoff_text TEXT NOT NULL,
  vehicle_type TEXT NOT NULL CHECK (vehicle_type IN ('car','motorcycle')),
  proposed_fare REAL, channel TEXT NOT NULL DEFAULT 'sms' CHECK (channel IN ('sms')),
  status TEXT NOT NULL DEFAULT 'pending_sms'
    CHECK (status IN ('pending_sms','dispatched','accepted','matched','expired','failed')),
  sms_text TEXT NOT NULL, confirmation_sms_text TEXT,
  ride_id TEXT REFERENCES rides(id), created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS idempotency_keys (
  key TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
  method TEXT NOT NULL, path TEXT NOT NULL, request_hash TEXT NOT NULL,
  response_status INTEGER, response_body TEXT, resource_id TEXT, created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS sync_records (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
  client_mutation_id TEXT NOT NULL UNIQUE, method TEXT NOT NULL, path TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','confirmed','conflict','failed')),
  http_status INTEGER, resource_id TEXT, error_message TEXT,
  created_at TEXT NOT NULL, resolved_at TEXT
);
CREATE TABLE IF NOT EXISTS admin_actions (
  id TEXT PRIMARY KEY, admin_id TEXT NOT NULL REFERENCES users(id),
  action TEXT NOT NULL, target_type TEXT, target_id TEXT, details TEXT,
  created_at TEXT NOT NULL
);
-- Phase 3: staff permissions. One row per (staff user, permission).
-- A user with role='admin' and NO rows here is a legacy full admin (keeps
-- all admin powers except super-admin-only powers). A user with role='admin'
-- WITH rows is restricted staff: only the listed permissions apply.
-- role='super_admin' bypasses all permission checks and needs no rows.
CREATE TABLE IF NOT EXISTS staff_permissions (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  permission TEXT NOT NULL, granted_by TEXT REFERENCES users(id),
  created_at TEXT NOT NULL,
  UNIQUE (user_id, permission)
);
CREATE TABLE IF NOT EXISTS audit_log (
  id TEXT PRIMARY KEY, actor_id TEXT, actor_role TEXT, action TEXT NOT NULL,
  target_type TEXT, target_id TEXT, details TEXT, created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS platform_config (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  base_fare_car_dzd REAL NOT NULL DEFAULT 250, per_km_car_dzd REAL NOT NULL DEFAULT 40,
  base_fare_motorcycle_dzd REAL NOT NULL DEFAULT 150, per_km_motorcycle_dzd REAL NOT NULL DEFAULT 40,
  parcel_base_dzd REAL NOT NULL DEFAULT 0, parcel_per_km_dzd REAL NOT NULL DEFAULT 60,
  food_delivery_fee_dzd REAL NOT NULL DEFAULT 0, food_delivery_per_km_dzd REAL NOT NULL DEFAULT 90,
  commission_grace_days INTEGER NOT NULL DEFAULT 3,
  commission_payment_info TEXT NOT NULL DEFAULT '{"flexy":{"number":"","holder":""},"baridimob":{"rip":"","holder":""},"chargily":{"enabled":false}}',
  commission_rate REAL NOT NULL DEFAULT 0.15,
  service_cities TEXT NOT NULL DEFAULT '["Algiers","Oran","Constantine"]',
  support_phone TEXT NOT NULL DEFAULT '+21323000000',
  updated_at TEXT NOT NULL, updated_by TEXT REFERENCES users(id)
);
-- Food ordering (Phase 9, 2026-12-01): restaurants + menus + food orders.
-- Food used to exist only as a goods-delivery category; restaurants/menus
-- are a separate feature now. Delivery is confirmed by PIN only, exactly
-- like parcels and goods deliveries — NEVER a QR/barcode scan.
CREATE TABLE IF NOT EXISTS restaurants (
  id TEXT PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL DEFAULT 'restaurant',
  rating REAL NOT NULL DEFAULT 0, reviews_count INTEGER NOT NULL DEFAULT 0,
  eta_minutes INTEGER NOT NULL DEFAULT 30, image_url TEXT, address TEXT, latitude REAL, longitude REAL,
  is_active INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS menu_items (
  id TEXT PRIMARY KEY, restaurant_id TEXT NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
  name TEXT NOT NULL, description TEXT, price_dzd REAL NOT NULL,
  category TEXT NOT NULL DEFAULT 'main', is_available INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS food_orders (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
  restaurant_id TEXT NOT NULL REFERENCES restaurants(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  status TEXT NOT NULL DEFAULT 'placed'
    CHECK (status IN ('placed','confirmed','preparing','ready','picked_up','delivered','cancelled')),
  items_total_dzd REAL NOT NULL, delivery_fee_dzd REAL NOT NULL, total_dzd REAL NOT NULL,
  delivery_address_text TEXT NOT NULL, delivery_lat REAL, delivery_lng REAL,
  note TEXT, delivery_pin_hash TEXT NOT NULL, delivery_pin_attempts INTEGER NOT NULL DEFAULT 0,
  payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash')),
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS food_order_items (
  id TEXT PRIMARY KEY, order_id TEXT NOT NULL REFERENCES food_orders(id) ON DELETE CASCADE,
  menu_item_id TEXT NOT NULL REFERENCES menu_items(id),
  name_snapshot TEXT NOT NULL, unit_price_dzd REAL NOT NULL, quantity INTEGER NOT NULL,
  created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS ride_declines (
  id TEXT PRIMARY KEY, ride_id TEXT NOT NULL REFERENCES rides(id) ON DELETE CASCADE,
  driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  reason TEXT, created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS otp_codes (
  id TEXT PRIMARY KEY, phone TEXT NOT NULL, purpose TEXT NOT NULL,
  code_hash TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0,
  expires_at TEXT NOT NULL, verified_at TEXT, created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS refresh_tokens (
  id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL, expires_at TEXT NOT NULL, revoked_at TEXT, created_at TEXT NOT NULL
);
-- Phase 8 (P6): revoked access tokens (logout denylist). Access tokens are
-- stateless HMAC tokens, so a logout must be recorded server-side: the
-- token's jti is stored here until its exp, and verifyAccessToken rejects
-- it. Rows are purged once expired (purgeExpiredOtps in server.js).
CREATE TABLE IF NOT EXISTS revoked_access_tokens (
  jti TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  expires_at TEXT NOT NULL, created_at TEXT NOT NULL
);
-- Weekly commission system (2026-12-02). Cash model: the passenger pays the
-- driver in cash; the platform share is ACCRUED per completed job and settled
-- weekly by the driver (Flexy / BaridiMob / Chargily + proof, reviewed by staff).
CREATE TABLE IF NOT EXISTS schema_migrations (version TEXT PRIMARY KEY);
CREATE TABLE IF NOT EXISTS commission_settlements (
  id TEXT PRIMARY KEY, driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  week_start TEXT NOT NULL, week_end TEXT NOT NULL,
  due_dzd REAL NOT NULL DEFAULT 0, paid_dzd REAL NOT NULL DEFAULT 0,
  status TEXT NOT NULL DEFAULT 'due' CHECK (status IN ('due','partially_paid','paid','overdue','waived')),
  due_date TEXT NOT NULL, waived_reason TEXT, waived_by TEXT,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL,
  UNIQUE (driver_id, week_start)
);
CREATE TABLE IF NOT EXISTS commission_accruals (
  id TEXT PRIMARY KEY, driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  source_type TEXT NOT NULL CHECK (source_type IN ('ride','parcel','goods_delivery','food_order')),
  source_id TEXT NOT NULL, gross_dzd REAL NOT NULL, rate REAL NOT NULL, commission_dzd REAL NOT NULL,
  settlement_id TEXT REFERENCES commission_settlements(id),
  status TEXT NOT NULL DEFAULT 'accrued' CHECK (status IN ('accrued','reversed')),
  created_at TEXT NOT NULL,
  UNIQUE (source_type, source_id)
);
CREATE TABLE IF NOT EXISTS commission_payments (
  id TEXT PRIMARY KEY, settlement_id TEXT NOT NULL REFERENCES commission_settlements(id),
  driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  method TEXT NOT NULL CHECK (method IN ('flexy','baridimob','chargily')),
  amount_dzd REAL NOT NULL, reference TEXT, proof_url TEXT, proof_storage_key TEXT,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','approved','rejected')),
  rejection_reason TEXT, reviewed_by TEXT, reviewed_at TEXT,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS commission_rate_history (
  id TEXT PRIMARY KEY, scope TEXT NOT NULL CHECK (scope IN ('global','driver')),
  driver_id TEXT, old_rate REAL, new_rate REAL, changed_by TEXT, note TEXT, changed_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS pricing_history (
  id TEXT PRIMARY KEY, field TEXT NOT NULL, old_value TEXT, new_value TEXT,
  changed_by TEXT, changed_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_comm_accr_driver ON commission_accruals(driver_id, settlement_id);
CREATE INDEX IF NOT EXISTS idx_comm_settle_driver ON commission_settlements(driver_id, status);
CREATE INDEX IF NOT EXISTS idx_comm_pay_settle ON commission_payments(settlement_id, status);
-- Multi-driver competitive negotiation (2026-12-03): ONE independent thread per (ride, driver); the passenger
-- sees every thread, counters each driver separately, and confirms exactly one atomically.
CREATE TABLE IF NOT EXISTS driver_offers (
  id TEXT PRIMARY KEY, ride_id TEXT NOT NULL REFERENCES rides(id) ON DELETE CASCADE,
  driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  current_fare_dzd REAL NOT NULL, last_actor TEXT NOT NULL CHECK (last_actor IN ('driver','passenger')),
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','countered','driver_accepted','accepted','rejected','expired','closed_other_selected','closed_ride_cancelled')),
  version INTEGER NOT NULL DEFAULT 1, expires_at TEXT NOT NULL,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL,
  UNIQUE (ride_id, driver_id)
);
CREATE TABLE IF NOT EXISTS offer_events (
  id TEXT PRIMARY KEY, offer_id TEXT NOT NULL REFERENCES driver_offers(id) ON DELETE CASCADE,
  actor_role TEXT NOT NULL, actor_id TEXT, event_type TEXT NOT NULL, fare_dzd REAL, created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_driver_offers_ride ON driver_offers(ride_id, status);
CREATE INDEX IF NOT EXISTS idx_driver_offers_driver ON driver_offers(driver_id, status);
CREATE INDEX IF NOT EXISTS idx_offer_events_offer ON offer_events(offer_id, created_at);
CREATE INDEX IF NOT EXISTS idx_rides_rider ON rides(rider_id);
CREATE INDEX IF NOT EXISTS idx_rides_driver ON rides(driver_id);
CREATE INDEX IF NOT EXISTS idx_rides_status ON rides(status);
CREATE INDEX IF NOT EXISTS idx_ride_offers_ride ON ride_offers(ride_id);
CREATE INDEX IF NOT EXISTS idx_trips_rider ON trips(rider_id);
CREATE INDEX IF NOT EXISTS idx_trips_driver ON trips(driver_id);
CREATE INDEX IF NOT EXISTS idx_parcels_sender ON parcels(sender_id);
CREATE INDEX IF NOT EXISTS idx_parcels_driver ON parcels(driver_id);
CREATE INDEX IF NOT EXISTS idx_parcels_status ON parcels(status);
CREATE INDEX IF NOT EXISTS idx_goods_sender ON goods_deliveries(sender_id);
CREATE INDEX IF NOT EXISTS idx_goods_driver ON goods_deliveries(driver_id);
CREATE INDEX IF NOT EXISTS idx_goods_status ON goods_deliveries(status);
CREATE INDEX IF NOT EXISTS idx_payments_payer ON payments(payer_id);
CREATE INDEX IF NOT EXISTS idx_ratings_target ON ratings(target_type, target_id);
CREATE INDEX IF NOT EXISTS idx_tickets_user ON support_tickets(user_id);
CREATE INDEX IF NOT EXISTS idx_offline_phone ON offline_requests(phone);
CREATE INDEX IF NOT EXISTS idx_offline_status ON offline_requests(status);
CREATE INDEX IF NOT EXISTS idx_documents_driver ON documents(driver_id);
CREATE INDEX IF NOT EXISTS idx_withdrawals_driver ON withdrawals(driver_id);
CREATE INDEX IF NOT EXISTS idx_sync_user ON sync_records(user_id);
CREATE INDEX IF NOT EXISTS idx_push_devices_user ON push_devices(user_id);
CREATE INDEX IF NOT EXISTS idx_ride_declines_ride ON ride_declines(ride_id);
CREATE INDEX IF NOT EXISTS idx_parcel_events_parcel ON parcel_events(parcel_id);
CREATE INDEX IF NOT EXISTS idx_payments_ref ON payments(reference_type, reference_id);
CREATE INDEX IF NOT EXISTS idx_transactions_user ON transactions(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id);
CREATE INDEX IF NOT EXISTS idx_restaurants_active ON restaurants(is_active);
CREATE INDEX IF NOT EXISTS idx_menu_restaurant ON menu_items(restaurant_id);
CREATE INDEX IF NOT EXISTS idx_food_orders_user ON food_orders(user_id);
CREATE INDEX IF NOT EXISTS idx_food_orders_restaurant ON food_orders(restaurant_id);
CREATE INDEX IF NOT EXISTS idx_food_orders_driver ON food_orders(driver_id);
CREATE INDEX IF NOT EXISTS idx_food_orders_status ON food_orders(status);
CREATE INDEX IF NOT EXISTS idx_food_order_items_order ON food_order_items(order_id);
CREATE INDEX IF NOT EXISTS idx_otp_phone ON otp_codes(phone, purpose);
CREATE INDEX IF NOT EXISTS idx_refresh_user ON refresh_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_bubu_chats_user ON bubu_chats(user_id, created_at);
CREATE INDEX IF NOT EXISTS idx_staff_permissions_user ON staff_permissions(user_id);
`;

function openDb() {
  // ---- Driver selection + fail-closed guards (Phase 8) ------------------
  // DB_DRIVER=postgres|sqlite (default sqlite for local dev; 'pg' is an
  // accepted alias for postgres). An unknown value refuses to start.
  // Production NEVER silently falls back to SQLite: NODE_ENV=production
  // with anything but DB_DRIVER=postgres refuses to start, and
  // DB_DRIVER=postgres with Postgres unreachable / unconfigured throws a
  // FATAL error from the PgHandle handshake below (no fallback path).
  // These guards run AFTER server.js's own P-H1/P-H4 guards (DEMO_OTP,
  // TOKEN_SECRET), which exit(1) first when they trip — so the existing
  // production-refusal tests keep seeing their own FATAL lines.
  const nodeEnv = process.env.NODE_ENV || 'development';
  const driverRaw = (process.env.DB_DRIVER || 'sqlite').trim().toLowerCase();
  if (driverRaw !== 'sqlite' && driverRaw !== 'postgres' && driverRaw !== 'pg') {
    throw new Error('FATAL: unknown DB_DRIVER=' + JSON.stringify(process.env.DB_DRIVER)
      + ' (expected "sqlite" or "postgres") — refusing to start.');
  }
  const driver = driverRaw === 'pg' ? 'postgres' : driverRaw;
  if (nodeEnv === 'production' && driver !== 'postgres') {
    throw new Error('FATAL: NODE_ENV=production requires DB_DRIVER=postgres — SQLite is '
      + 'development-only and must never serve production traffic. Refusing to start. '
      + 'Set DB_DRIVER=postgres and DATABASE_URL (or PGDATABASE/PGHOST/PGPORT/PGUSER/PGPASSWORD).');
  }
  if (driver === 'postgres') {
    const cfg = resolvePgConfig(process.env); // throws FATAL when unconfigured
    const handle = new PgHandle(cfg);
    try {
      pgMigrate(handle);
    } catch (e) {
      try { handle.close(); } catch (_) { /* already closed */ }
      throw new Error('FATAL: Postgres schema migration failed: ' + e.message + ' — refusing to start.');
    }
    module.exports.DB_PATH = cfg.redacted;
    console.log('[kherja] DB: postgres ' + cfg.redacted + ' (driver=postgres)');
    return handle;
  }
  const db = new DatabaseSync(DB_PATH);
  db.exec(SCHEMA);
  migrate(db);
  seedFood(db);
  return db;
}

// ---------------------------------------------------------------------------
// PostgreSQL driver (Phase 8) — synchronous facade over pg-worker.js.
// ---------------------------------------------------------------------------
// The worker thread owns the single async PgClient; this handle talks to
// it through SharedArrayBuffers + Atomics.wait (see pg-worker.js). Every
// call is one request/response round trip. prepare() deliberately does
// NOT validate SQL (unlike node:sqlite, which throws at prepare time):
// a bad statement fails at the first .get/.all/.run instead — the same
// call site, one line later. run() returns { changes, lastInsertRowid }:
// lastInsertRowid is always null on Postgres (there is no rowid; nothing
// in the codebase reads it — verified by grep, 2026-11-29).
const PG_REQ_BUF_BYTES = 4 * 1024 * 1024;   // max request (SQL + params) JSON
const PG_RES_BUF_BYTES = 64 * 1024 * 1024;  // max response (rows) JSON
const PG_CALL_TIMEOUT_MS = 30000;
const PG_CONNECT_TIMEOUT_MS = 60000;

function pgNormalizeParams(args) {
  // Accept both .all(a, b, c) and .all([a, b, c]) (node:sqlite accepts both).
  if (args.length === 1 && Array.isArray(args[0])) return args[0];
  return args;
}

class PgHandle {
  constructor(config) {
    this.config = config;
    this.driver = 'postgres';
    this.ctlSab = new SharedArrayBuffer(16);
    this.reqSab = new SharedArrayBuffer(PG_REQ_BUF_BYTES);
    this.resSab = new SharedArrayBuffer(PG_RES_BUF_BYTES);
    this.ctl = new Int32Array(this.ctlSab);
    this.reqBuf = Buffer.from(this.reqSab);
    this.resBuf = Buffer.from(this.resSab);
    this.dead = false;
    this.closed = false;
    this.workerError = null;
    this.worker = new Worker(path.join(__dirname, 'pg-worker.js'), {
      workerData: { config, ctlSab: this.ctlSab, reqSab: this.reqSab, resSab: this.resSab },
    });
    this.worker.on('error', (e) => { this.dead = true; this.workerError = e; });
    this.worker.on('exit', () => { this.dead = true; });
    // Never keep the process alive on the worker's account alone; close()
    // still terminates it explicitly (test-push Part B relies on that).
    if (typeof this.worker.unref === 'function') this.worker.unref();
    // Handshake: the worker connects and reports success/failure as its
    // first response. A failure throws here, inside openDb(), so the
    // server never starts on a dead database.
    const res = this._waitForResponse(PG_CONNECT_TIMEOUT_MS, 'connect to Postgres');
    if (!res.ok) {
      try { this.worker.terminate(); } catch (_) { /* already gone */ }
      throw new Error('FATAL: DB_DRIVER=postgres but the Postgres connection failed: '
        + (res.error && res.error.message ? res.error.message : 'unknown error')
        + ' — refusing to start on SQLite (no silent fallback). Check DATABASE_URL / PG* settings and that Postgres is reachable.');
    }
  }

  _waitForResponse(timeoutMs, what) {
    const deadline = Date.now() + timeoutMs;
    for (;;) {
      if (Atomics.load(this.ctl, 0) === 2) break;
      if (this.dead) {
        throw new Error('FATAL: Postgres worker thread exited while waiting for ' + what
          + (this.workerError ? ': ' + this.workerError.message : '') + ' — restart the server.');
      }
      const remaining = deadline - Date.now();
      if (remaining <= 0) {
        try { this.worker.terminate(); } catch (_) { /* already gone */ }
        this.dead = true;
        throw new Error('FATAL: timed out after ' + timeoutMs + ' ms waiting for ' + what
          + ' — the Postgres worker was terminated; restart the server.');
      }
      Atomics.wait(this.ctl, 0, Atomics.load(this.ctl, 0), Math.min(remaining, 5000));
    }
    const len = Atomics.load(this.ctl, 2);
    const res = JSON.parse(this.resBuf.subarray(0, len).toString('utf8'));
    Atomics.store(this.ctl, 0, 0);
    Atomics.notify(this.ctl, 0);
    return res;
  }

  _call(req) {
    if (this.closed) throw new Error('Postgres handle is closed');
    if (this.dead) {
      throw new Error('FATAL: Postgres worker thread exited'
        + (this.workerError ? ': ' + this.workerError.message : '')
        + ' — refusing to continue; restart the server.');
    }
    if (Atomics.load(this.ctl, 0) !== 0) {
      throw new Error('Postgres driver: channel busy — concurrent use of one handle is a bug (handles are single-threaded by design)');
    }
    const bytes = Buffer.from(JSON.stringify(req), 'utf8');
    if (bytes.length > this.reqBuf.length) {
      throw new Error('Postgres driver: request too large (' + bytes.length + ' bytes, limit is ' + this.reqBuf.length + ') — split the SQL/params');
    }
    bytes.copy(this.reqBuf);
    Atomics.store(this.ctl, 1, bytes.length);
    Atomics.store(this.ctl, 0, 1);
    Atomics.notify(this.ctl, 0);
    const res = this._waitForResponse(PG_CALL_TIMEOUT_MS, 'Postgres query');
    if (!res.ok) {
      const e = new Error(res.error.message || 'Postgres error');
      e.code = res.error.code || 'ERR_PG_ERROR';
      e.sqlState = res.error.sqlState || '';
      throw e;
    }
    return res.data;
  }

  prepare(sql) {
    const self = this;
    return {
      get(...args) {
        const out = self._call({ type: 'query', sql, params: pgNormalizeParams(args) });
        return out.rows && out.rows.length ? out.rows[0] : undefined;
      },
      all(...args) {
        const out = self._call({ type: 'query', sql, params: pgNormalizeParams(args) });
        return out.rows || [];
      },
      run(...args) {
        const out = self._call({ type: 'query', sql, params: pgNormalizeParams(args) });
        return { changes: out.changes || 0, lastInsertRowid: null };
      },
    };
  }

  // Multi-statement DDL, BEGIN/COMMIT/ROLLBACK, SET. PRAGMA is a no-op
  // (bubu.js only uses exec for transaction control; migrate() is SQLite).
  exec(sql) { return this._call({ type: 'exec', sql }); }

  close() {
    if (this.closed) return;
    this.closed = true;
    try {
      if (Atomics.load(this.ctl, 0) === 0) { Atomics.store(this.ctl, 0, 3); Atomics.notify(this.ctl, 0); }
    } catch (_) { /* channel already gone */ }
    try { this.worker.terminate(); } catch (_) { /* already gone */ }
  }
}

// Postgres schema bootstrap + one-off migrations. Idempotent by design:
// postgres.sql is all CREATE TABLE/INDEX IF NOT EXISTS, the ALTERs are
// ADD COLUMN IF NOT EXISTS, the promotion only matches role='admin' rows,
// and the schema_migrations insert is ON CONFLICT DO NOTHING. Safe on a
// fresh database AND on an existing one (e.g. loaded by
// scripts/migrate-sqlite-to-pg.js from SQLite, or created by an older
// postgres.sql that predates a column). Never deletes rows.
function pgMigrate(db) {
  const ddlPath = path.join(__dirname, '..', 'migrations', 'postgres.sql');
  const ddl = fs.readFileSync(ddlPath, 'utf8');
  db.exec(ddl);
  // Columns added after the initial DDL (db.js migrate() steps 3/6/7/8/10).
  const extraCols = [
    ['rides', 'expires_at', 'TIMESTAMPTZ'],
    ['payments', 'checkout_url', 'TEXT'],
    ['users', 'token_version', 'INTEGER'],
    ['users', 'email', 'TEXT'],
    ['documents', 'storage_key', 'TEXT'],
    ['documents', 'content_type', 'TEXT'],
    ['documents', 'size_bytes', 'INTEGER'],
    ['documents', 'storage_provider', 'TEXT'],
    ['platform_config', 'food_delivery_fee_dzd', 'DOUBLE PRECISION'],
    ['restaurants', 'address', 'TEXT'],
  ];
  for (const [table, col, type] of extraCols) {
    db.exec(`ALTER TABLE ${table} ADD COLUMN IF NOT EXISTS ${col} ${type}`);
  }
  // Same promotion as sqlite migrate() step 5.
  const promoted = db.prepare("UPDATE users SET role = 'super_admin' WHERE phone = '+213555000000' AND role = 'admin'").run();
  if (promoted.changes > 0) console.log('[kherja] migrated +213555000000 admin -> super_admin (postgres)');
  // Phase 9: 'courier' role (Postgres CHECK constraints cannot be altered in
  // place either — recreate the constraint only when it lacks 'courier').
  const userSql = db.prepare("SELECT pg_get_constraintdef(oid) AS def FROM pg_constraint WHERE conrelid = 'users'::regclass AND contype = 'c'").all()
    .map((r) => r.def).join(' ');
  if (userSql && !userSql.includes('courier')) {
    db.exec(`ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check`);
    db.exec(`ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('rider','driver','courier','admin','super_admin'))`);
    console.log('[kherja] migrated users.role: added courier (postgres)');
  }
  seedFood(db);
  // Fix round (2026-12-01): backfill demo restaurant addresses on PG DBs
  // migrated from SQLite (same values as sqlite migrate() step 12). Only
  // fills rows that still have no address — an admin-edited address is
  // never overwritten. (Without this, restaurants migrated from SQLite
  // would show address NULL even though the column exists.)
  db.prepare("UPDATE restaurants SET address = ? WHERE name = 'Pizza House' AND (address IS NULL OR address = '')")
    .run('12 Rue Didouche Mourad, Alger Centre');
  db.prepare("UPDATE restaurants SET address = ? WHERE name = 'Burger King' AND (address IS NULL OR address = '')")
    .run('24 Rue Hassiba Ben Bouali, Alger');
  db.prepare('INSERT INTO schema_migrations (version) VALUES (?) ON CONFLICT (version) DO NOTHING').run('phase8-pg-driver-001');
}

// One-off migrations for databases created before Phase 2 (live kherja.db).
// Safe to re-run: each step checks the current schema first. Never deletes rows.
function migrate(db) {
  try {
    const tableSql = (name) => {
      const row = db.prepare("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = ?").get(name);
      return row ? row.sql : '';
    };
    const cols = (name) => db.prepare(`PRAGMA table_info(${name})`).all().map((c) => c.name);
    // 1) idempotency_keys: scope the key to (user_id, method, path, key) instead
    //    of a single global PRIMARY KEY on `key` (Phase 2, G-idempotency).
    if (tableSql('idempotency_keys').includes('key TEXT PRIMARY KEY')) {
      db.exec('BEGIN IMMEDIATE');
      try {
        db.exec(`CREATE TABLE idempotency_keys_new (
          key TEXT NOT NULL, user_id TEXT NOT NULL REFERENCES users(id),
          method TEXT NOT NULL, path TEXT NOT NULL, request_hash TEXT NOT NULL,
          response_status INTEGER, response_body TEXT, resource_id TEXT, created_at TEXT NOT NULL,
          PRIMARY KEY (user_id, method, path, key))`);
        db.exec(`INSERT INTO idempotency_keys_new (key, user_id, method, path, request_hash, response_status, response_body, resource_id, created_at)
          SELECT key, user_id, method, path, request_hash, response_status, response_body, resource_id, created_at FROM idempotency_keys`);
        db.exec('DROP TABLE idempotency_keys');
        db.exec('ALTER TABLE idempotency_keys_new RENAME TO idempotency_keys');
        db.exec('COMMIT');
        console.log('[kherja] migrated idempotency_keys to scoped PK (user_id, method, path, key)');
      } catch (e) { db.exec('ROLLBACK'); throw e; }
    }
    // 2) sync_records: scope client_mutation_id per user instead of globally UNIQUE.
    if (tableSql('sync_records').includes('client_mutation_id TEXT NOT NULL UNIQUE')) {
      db.exec('BEGIN IMMEDIATE');
      try {
        db.exec(`CREATE TABLE sync_records_new (
          id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
          client_mutation_id TEXT NOT NULL, method TEXT NOT NULL, path TEXT NOT NULL,
          status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','confirmed','conflict','failed')),
          http_status INTEGER, resource_id TEXT, error_message TEXT,
          created_at TEXT NOT NULL, resolved_at TEXT,
          UNIQUE (user_id, client_mutation_id))`);
        db.exec(`INSERT INTO sync_records_new (id, user_id, client_mutation_id, method, path, status, http_status, resource_id, error_message, created_at, resolved_at)
          SELECT id, user_id, client_mutation_id, method, path, status, http_status, resource_id, error_message, created_at, resolved_at FROM sync_records`);
        db.exec('DROP TABLE sync_records');
        db.exec('ALTER TABLE sync_records_new RENAME TO sync_records');
        // Dropping the table also dropped its indexes — recreate them.
        db.exec('CREATE INDEX IF NOT EXISTS idx_sync_user ON sync_records(user_id)');
        db.exec('COMMIT');
        console.log('[kherja] migrated sync_records to UNIQUE (user_id, client_mutation_id)');
      } catch (e) { db.exec('ROLLBACK'); throw e; }
    }
    // 4) Phase 3: users.role gains 'super_admin'. SQLite CHECK constraints
    //    cannot be altered in place, so rebuild the table preserving all rows.
    if (!tableSql('users').includes('super_admin')) {
      db.exec('PRAGMA foreign_keys = OFF');
      db.exec('BEGIN IMMEDIATE');
      try {
        db.exec(`CREATE TABLE users_new (
          id TEXT PRIMARY KEY, phone TEXT UNIQUE NOT NULL, email TEXT, full_name TEXT NOT NULL,
          role TEXT NOT NULL DEFAULT 'rider' CHECK (role IN ('rider','driver','admin','super_admin')),
          status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active','suspended','banned')),
          language TEXT NOT NULL DEFAULT 'ar' CHECK (language IN ('ar','fr','en')),
          avatar_url TEXT, notifications_enabled INTEGER NOT NULL DEFAULT 1,
          average_rating REAL NOT NULL DEFAULT 0, ratings_count INTEGER NOT NULL DEFAULT 0,
          deleted_at TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
        )`);
        db.exec(`INSERT INTO users_new (id, phone, full_name, role, status, language, avatar_url,
          notifications_enabled, average_rating, ratings_count, deleted_at, created_at, updated_at)
          SELECT id, phone, full_name, role, status, language, avatar_url,
          notifications_enabled, average_rating, ratings_count, deleted_at, created_at, updated_at FROM users`);
        db.exec('DROP TABLE users');
        db.exec('ALTER TABLE users_new RENAME TO users');
        db.exec('COMMIT');
        db.exec('PRAGMA foreign_keys = ON');
        console.log('[kherja] migrated users.role: added super_admin');
      } catch (e) { try { db.exec('ROLLBACK'); } catch (_) {} db.exec('PRAGMA foreign_keys = ON'); throw e; }
    }
    // 5) Phase 3: the seeded admin account (+213555000000) becomes
    //    super_admin — only if it exists and is currently role='admin'.
    //    Safe to re-run: the WHERE clause matches only role='admin' rows.
    try {
      const promoted = db.prepare("UPDATE users SET role = 'super_admin' WHERE phone = '+213555000000' AND role = 'admin'").run();
      if (promoted.changes > 0) console.log('[kherja] migrated +213555000000 admin -> super_admin');
    } catch (e) { console.error('[kherja] super_admin promotion warning (non-fatal):', e.message); }
    // 3) rides.expires_at: driver-request expiry (Phase 2, G-driver-requests).
    if (!cols('rides').includes('expires_at')) {
      db.exec('ALTER TABLE rides ADD COLUMN expires_at TEXT');
      console.log('[kherja] migrated rides: added expires_at');
    }
    // 6) Phase 5: payments.checkout_url — the provider checkout link for a
    // digital payment (set when the provider answers createPaymentIntent;
    // null for manual/cash payments). The client polls GET /payments/:id.
    if (!cols('payments').includes('checkout_url')) {
      db.exec('ALTER TABLE payments ADD COLUMN checkout_url TEXT');
      console.log('[kherja] migrated payments: added checkout_url');
    }
    // 7) Phase 7: documents gain object-storage columns (storage_key,
    // content_type, size_bytes, storage_provider). Rows uploaded before
    // this keep NULLs (legacy local:// / seed:// / https file_url rows).
    for (const [col, def] of [['storage_key', 'TEXT'], ['content_type', 'TEXT'], ['size_bytes', 'INTEGER'], ['storage_provider', 'TEXT']]) {
      if (!cols('documents').includes(col)) {
        db.exec('ALTER TABLE documents ADD COLUMN ' + col + ' ' + def);
        console.log('[kherja] migrated documents: added ' + col);
      }
    }
    // 8) Phase 8 (P6): users.token_version — access-token generation counter
    // for all-devices logout. verifyAccessToken rejects tokens whose `v`
    // does not match the user's current version; logout with
    // all_devices=true bumps it, instantly invalidating every access token
    // the user holds (previously only refresh tokens were revoked and
    // access tokens lived out their 15 minutes).
    if (!cols('users').includes('token_version')) {
      db.exec('ALTER TABLE users ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0');
      console.log('[kherja] migrated users: added token_version');
    }
    // 9) Phase 9 (2026-12-01): users.role gains 'courier' (board: "Become a
    // driver — Choose your role: Driver / Courier"). Same table-rebuild
    // pattern as step 4; token_version (step 8) is preserved in the rebuild.
    if (!tableSql('users').includes("'courier'")) {
      db.exec('PRAGMA foreign_keys = OFF');
      db.exec('BEGIN IMMEDIATE');
      try {
        db.exec(`CREATE TABLE users_new (
          id TEXT PRIMARY KEY, phone TEXT UNIQUE NOT NULL, email TEXT, full_name TEXT NOT NULL,
          role TEXT NOT NULL DEFAULT 'rider' CHECK (role IN ('rider','driver','courier','admin','super_admin')),
          status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active','suspended','banned')),
          language TEXT NOT NULL DEFAULT 'ar' CHECK (language IN ('ar','fr','en')),
          avatar_url TEXT, notifications_enabled INTEGER NOT NULL DEFAULT 1,
          average_rating REAL NOT NULL DEFAULT 0, ratings_count INTEGER NOT NULL DEFAULT 0,
          token_version INTEGER NOT NULL DEFAULT 0,
          deleted_at TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
        )`);
        db.exec(`INSERT INTO users_new (id, phone, full_name, role, status, language, avatar_url,
          notifications_enabled, average_rating, ratings_count, token_version, deleted_at, created_at, updated_at)
          SELECT id, phone, full_name, role, status, language, avatar_url,
          notifications_enabled, average_rating, ratings_count, token_version, deleted_at, created_at, updated_at FROM users`);
        db.exec('DROP TABLE users');
        db.exec('ALTER TABLE users_new RENAME TO users');
        db.exec('COMMIT');
        db.exec('PRAGMA foreign_keys = ON');
        console.log('[kherja] migrated users.role: added courier');
      } catch (e) { try { db.exec('ROLLBACK'); } catch (_) {} db.exec('PRAGMA foreign_keys = ON'); throw e; }
    }
    // 10) Phase 9 (2026-12-01): platform_config.food_delivery_fee_dzd — the
    // flat courier fee added to every food order (admin-editable, super_admin
    // only, via PATCH /admin/config like the other pricing fields).
    if (!cols('platform_config').includes('food_delivery_fee_dzd')) {
      db.exec('ALTER TABLE platform_config ADD COLUMN food_delivery_fee_dzd REAL NOT NULL DEFAULT 150');
      console.log('[kherja] migrated platform_config: added food_delivery_fee_dzd');
    }
    // 11) Fix round (2026-12-01): users.email — optional email stored at
    // signup (POST /auth/register). Nullable, no verification flow, no
    // uniqueness constraint. Runs last so the step-4/9 table rebuilds above
    // (which already carry email in their users_new definition) never drop it.
    if (!cols('users').includes('email')) {
      db.exec('ALTER TABLE users ADD COLUMN email TEXT');
      console.log('[kherja] migrated users: added email');
    }
    // 12) Fix round (2026-12-01): restaurants.address — the street address
    // shown on the restaurant card / food checkout. The backfill values are
    // demo seed data for the two design-board restaurants (Algiers street
    // addresses from the board's city) — NOT verified real addresses for
    // these businesses. Runs on every start but only fills rows that still
    // have no address, so an admin-edited address is never overwritten.
    if (!cols('restaurants').includes('address')) {
      db.exec('ALTER TABLE restaurants ADD COLUMN address TEXT');
      console.log('[kherja] migrated restaurants: added address');
    }
    db.prepare("UPDATE restaurants SET address = ? WHERE name = 'Pizza House' AND (address IS NULL OR address = '')")
      .run('12 Rue Didouche Mourad, Alger Centre');
    db.prepare("UPDATE restaurants SET address = ? WHERE name = 'Burger King' AND (address IS NULL OR address = '')")
      .run('24 Rue Hassiba Ben Bouali, Alger');
    // 13) 2026-12-02 — weekly commission + owner-approved pricing.
    //  - platform_config: per-km delivery rates (food 90, courier/parcel 60 DZD/km,
    //    motorcycle), commission grace days + payment instructions.
    //  - driver_profiles.commission_rate_override: per-driver rate (NULL = global).
    //  - restaurants.latitude/longitude: needed to price food delivery per km.
    //  Old defaults are rewritten ONLY when still exactly at the previous seeded
    //  default (parcel 300 + 30/km, food flat 150) so an admin-edited value is kept.
    for (const [col, def] of [
      ['food_delivery_per_km_dzd', 'REAL NOT NULL DEFAULT 90'],
      ['commission_grace_days', 'INTEGER NOT NULL DEFAULT 3'],
      ['commission_payment_info', "TEXT NOT NULL DEFAULT '{\"flexy\":{\"number\":\"\",\"holder\":\"\"},\"baridimob\":{\"rip\":\"\",\"holder\":\"\"},\"chargily\":{\"enabled\":false}}'"],
    ]) {
      if (!cols('platform_config').includes(col)) {
        db.exec('ALTER TABLE platform_config ADD COLUMN ' + col + ' ' + def);
        console.log('[kherja] migrated platform_config: added ' + col);
      }
    }
    if (!cols('driver_profiles').includes('commission_rate_override')) {
      db.exec('ALTER TABLE driver_profiles ADD COLUMN commission_rate_override REAL');
      console.log('[kherja] migrated driver_profiles: added commission_rate_override');
    }
    for (const col of ['latitude', 'longitude']) {
      if (!cols('restaurants').includes(col)) {
        db.exec('ALTER TABLE restaurants ADD COLUMN ' + col + ' REAL');
        console.log('[kherja] migrated restaurants: added ' + col);
      }
    }
    db.prepare("UPDATE restaurants SET latitude = 36.7708, longitude = 3.0589 WHERE name = 'Pizza House' AND latitude IS NULL").run();
    db.prepare("UPDATE restaurants SET latitude = 36.7538, longitude = 3.0588 WHERE name = 'Burger King' AND latitude IS NULL").run();
    // Pricing rewrite (once): marker row in schema_migrations when available.
    let pricingDone = false;
    try { pricingDone = !!db.prepare("SELECT 1 FROM schema_migrations WHERE version = 'pricing-90-60-2026-12-02'").get(); } catch (_) { pricingDone = false; }
    if (!pricingDone) {
      db.prepare('UPDATE platform_config SET parcel_per_km_dzd = 60 WHERE id = 1 AND parcel_per_km_dzd = 30').run();
      db.prepare('UPDATE platform_config SET parcel_base_dzd = 0 WHERE id = 1 AND parcel_base_dzd = 300').run();
      db.prepare('UPDATE platform_config SET food_delivery_fee_dzd = 0 WHERE id = 1 AND food_delivery_fee_dzd = 150').run();
      try { db.prepare("INSERT INTO schema_migrations (version) VALUES ('pricing-90-60-2026-12-02') ON CONFLICT (version) DO NOTHING").run(); } catch (_) { /* table may not exist on pre-pg DBs */ }
    }
  } catch (e) {
    console.error('[kherja] migration warning (non-fatal):', e.message);
  }
}

// Run fn() inside a single SQLite transaction (BEGIN IMMEDIATE). On any
// throw, rolls back and rethrows. Use for every multi-write flow (B10).
function withTransaction(db, fn) {
  db.exec('BEGIN IMMEDIATE');
  try {
    const out = fn();
    db.exec('COMMIT');
    return out;
  } catch (e) {
    try { db.exec('ROLLBACK'); } catch (_) { /* already rolled back */ }
    throw e;
  }
}

// Delivery PINs — Phase 7 (BUBU): scrypt hashing, versioned format.
// ------------------------------------------------------------------
// Current format (all NEW PINs — parcel/goods create, rotate, seed
// re-hash): "scrypt$v1$<N>$<r>$<p>$<salt hex>$<key hex>", produced by
// node:crypto.scrypt (built-in, zero new dependencies). Parameters
// N=16384, r=8, p=1, 32-byte key, 16-byte random salt per PIN: the
// OWASP-recommended scrypt baseline. Cost is ~16 MiB and ~50-100 ms
// per hash — negligible for a low-frequency confirm endpoint, but
// orders of magnitude more expensive offline than the old salted
// SHA-256 (millions of hashes/sec on a GPU). p=1 keeps per-request
// latency low; the 5-attempt per-parcel lockout remains the primary
// ONLINE defence (a 4-digit PIN has only 10,000 values, so no hash
// function alone can protect it — the lockout is what stops guessing).
//
// MIGRATION (lazy upgrade, no bulk re-hash, no downtime):
// - pinVerify() accepts ALL formats: scrypt$v1$, the previous salted
//   SHA-256 "salt$hash", and the legacy unsalted seed format
//   sha256(pin + '|kherja-pin-salt') — so every stored PIN keeps
//   working the moment this code ships.
// - pinNeedsRehash() is true for anything that is not a valid
//   scrypt$v1$ hash. After a SUCCESSFUL verify, the confirm-delivery
//   handlers (server.js) re-hash the PIN with scrypt and store it, so
//   old hashes disappear one confirm at a time. Wrong PINs never
//   trigger a re-hash (nothing to upgrade from a failed guess).
// - The seed parcel keeps its legacy unsalted hash on purpose: it
//   exercises the legacy verify path in every test run. (It is already
//   'delivered', so it is never re-confirmed; a live parcel with a
//   legacy hash is upgraded on its first successful confirm.)
// - All comparisons use crypto.timingSafeEqual — no early-exit string
//   comparison anywhere in the PIN path.
const PIN_SCRYPT = { N: 16384, r: 8, p: 1, keyLen: 32, saltLen: 16 };
function pinHash(pin) {
  const salt = crypto.randomBytes(PIN_SCRYPT.saltLen);
  const key = crypto.scryptSync(String(pin), salt, PIN_SCRYPT.keyLen,
    { N: PIN_SCRYPT.N, r: PIN_SCRYPT.r, p: PIN_SCRYPT.p });
  return ['scrypt', 'v1', PIN_SCRYPT.N, PIN_SCRYPT.r, PIN_SCRYPT.p,
    salt.toString('hex'), key.toString('hex')].join('$');
}
// Constant-time hex comparison: false on bad hex or length mismatch
// (timingSafeEqual throws on unequal lengths, so check first).
function safeEqualHex(a, b) {
  try {
    const ba = Buffer.from(a, 'hex'), bb = Buffer.from(b, 'hex');
    return ba.length === bb.length && ba.length > 0 && crypto.timingSafeEqual(ba, bb);
  } catch (_) { return false; }
}
function pinVerify(pin, stored) {
  if (!stored || typeof stored !== 'string') return false;
  const pinStr = String(pin);
  if (stored.startsWith('scrypt$v1$')) {
    const parts = stored.split('$');
    if (parts.length !== 7) return false;
    const N = Number(parts[2]), r = Number(parts[3]), p = Number(parts[4]);
    if (![N, r, p].every((n) => Number.isInteger(n) && n > 0)) return false;
    if (N > 1 << 20 || r > 32 || p > 8) return false; // refuse absurd params (DoS guard)
    let key;
    try {
      key = crypto.scryptSync(pinStr, Buffer.from(parts[5], 'hex'), PIN_SCRYPT.keyLen, { N, r, p });
    } catch (_) { return false; }
    return safeEqualHex(key.toString('hex'), parts[6]);
  }
  if (stored.includes('$')) {
    // Previous format: salted SHA-256 "salt$hash".
    const [salt, hash] = stored.split('$');
    if (!salt || !hash) return false;
    return safeEqualHex(crypto.createHash('sha256').update(salt + '|' + pinStr).digest('hex'), hash);
  }
  return safeEqualHex(sha256(pinStr + '|kherja-pin-salt'), stored); // legacy seed format
}
// True unless `stored` is already a well-formed scrypt$v1$ hash.
function pinNeedsRehash(stored) {
  if (typeof stored !== 'string' || !stored.startsWith('scrypt$v1$')) return true;
  const parts = stored.split('$');
  return parts.length !== 7 || ![2, 3, 4].every((i) => Number.isInteger(Number(parts[i])) && Number(parts[i]) > 0);
}

// OTP codes — Phase 8 (P6): same scrypt hashing as delivery PINs.
// Previously OTP codes were stored as fast SHA-256 (code + fixed salt):
// a leaked otp_codes table let anyone brute-force every live 4-digit code
// offline in seconds (10,000 values, SHA-256 is ~ns each). scrypt (~60 ms)
// makes that offline search ~16 hours per code, past the 5-minute expiry.
// Dual-format verify keeps rows written before this change (and the
// security suite's direct inserts) working: scrypt rows verify via
// pinVerify; legacy rows via the old salted SHA-256. No migration needed —
// OTP rows live at most 5 minutes (+1 h for spent rows before purge).
function otpHash(code) { return pinHash(code); }
function otpVerify(code, stored) {
  if (!stored || typeof stored !== 'string') return false;
  if (stored.startsWith('scrypt$v1$')) return pinVerify(code, stored);
  return safeEqualHex(sha256(String(code) + '|kherja-otp-salt'), stored);
}

// Food catalog seed (Phase 9, 2026-12-01) — the two restaurants from the
// approved design board. Idempotent: runs only when the restaurants table
// is empty, so it fills both fresh databases AND existing ones (whose
// seed() already ran long ago) on the next server start. This is catalog
// data, not demo accounts, so it also runs in production — an admin can
// deactivate a restaurant via the API; there is no delete-catalog endpoint
// yet. Runs from openDb() (sqlite) and pgMigrate() (postgres).
function seedFood(db) {
  try {
    const count = db.prepare('SELECT COUNT(*) AS c FROM restaurants').get().c;
    if (count > 0) return false;
  } catch (_) { return false; } // table missing (very old DB) — SCHEMA creates it next start
  const t = nowIso();
  // Demo seed addresses (Algiers, from the design board's city) — demo
  // seed data, NOT verified real addresses for these businesses.
  const restaurants = [
    { name: 'Pizza House', category: 'pizza', rating: 4.7, reviews_count: 12000, eta_minutes: 30,
      address: '12 Rue Didouche Mourad, Alger Centre', latitude: 36.7708, longitude: 3.0589,
      items: [
        { name: 'Margherita', description: 'Tomato, mozzarella, fresh basil', price_dzd: 460, category: 'pizza' },
        { name: 'Pepperoni', description: 'Tomato, mozzarella, pepperoni', price_dzd: 520, category: 'pizza' },
        { name: 'Coca Cola', description: '33 cl can, chilled', price_dzd: 120, category: 'drinks' },
      ] },
    { name: 'Burger King', category: 'burgers', rating: 4.6, reviews_count: 9000, eta_minutes: 25,
      address: '24 Rue Hassiba Ben Bouali, Alger', latitude: 36.7538, longitude: 3.0588,
      items: [
        { name: 'Whopper', description: 'Flame-grilled beef, salad, sauce', price_dzd: 650, category: 'burgers' },
        { name: 'Chicken Burger', description: 'Crispy chicken, salad, mayo', price_dzd: 480, category: 'burgers' },
        { name: 'French Fries', description: 'Golden fries, salted', price_dzd: 180, category: 'sides' },
        { name: 'Coca Cola', description: '33 cl can, chilled', price_dzd: 120, category: 'drinks' },
      ] },
  ];
  for (const r of restaurants) {
    const id = uuid();
    db.prepare('INSERT INTO restaurants (id, name, category, rating, reviews_count, eta_minutes, address, latitude, longitude, is_active, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)')
      .run(id, r.name, r.category, r.rating, r.reviews_count, r.eta_minutes, r.address, r.latitude, r.longitude, 1, t, t);
    for (const item of r.items) {
      db.prepare('INSERT INTO menu_items (id, restaurant_id, name, description, price_dzd, category, is_available, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
        .run(uuid(), id, item.name, item.description, item.price_dzd, item.category, 1, t, t);
    }
  }
  console.log('[kherja] seeded food catalog: Pizza House + Burger King');
  return true;
}

function seed(db) {
  const count = db.prepare('SELECT COUNT(*) AS c FROM users').get().c;
  if (count > 0) return false;
  const t = nowIso();
  // Phase 8 (P6): NEVER seed demo accounts in production. A fresh
  // production database used to be seeded with a super_admin
  // (+213555000000), Samira and Ahmed plus a completed ride/parcel — all
  // reachable by phone number the moment a real SMS provider was wired,
  // and test pollution in the production database. In production only the
  // platform_config row is created (getConfig() needs it); the operator
  // creates the real super_admin account afterwards. Dev keeps the demo
  // seed exactly as before.
  if (process.env.NODE_ENV === 'production') {
    db.prepare(`INSERT INTO platform_config (id, base_fare_car_dzd, per_km_car_dzd, base_fare_motorcycle_dzd, per_km_motorcycle_dzd,
      parcel_base_dzd, parcel_per_km_dzd, food_delivery_fee_dzd, commission_rate, service_cities, support_phone, updated_at, updated_by)
      VALUES (1, 250, 40, 150, 40, 0, 60, 0, 0.15, ?, '+21323000000', ?, NULL)`)
      .run(JSON.stringify(['Algiers', 'Oran', 'Constantine']), t);
    console.log('[kherja] production database: platform_config only, no demo accounts seeded');
    return false;
  }
  const insertUser = db.prepare(
    'INSERT INTO users (id, phone, full_name, role, status, language, average_rating, ratings_count, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)');
  const adminId = uuid(), samiraId = uuid(), ahmedId = uuid();
  insertUser.run(adminId, '+213555000000', 'BUBU Admin', 'super_admin', 'active', 'ar', 0, 0, t, t);
  insertUser.run(samiraId, '+213555123456', 'Samira', 'rider', 'active', 'ar', 5.0, 1, t, t);
  insertUser.run(ahmedId, '+213555987654', 'Ahmed B.', 'driver', 'active', 'ar', 4.9, 42, t, t);
  const ahmedProfileId = uuid();
  db.prepare(`INSERT INTO driver_profiles (id, user_id, approval_status, is_online, city, wilaya, average_rating, ratings_count, total_trips, created_at, updated_at)
    VALUES (?,?,?,?,?,?,?,?,?,?,?)`).run(ahmedProfileId, ahmedId, 'approved', 1, 'Algiers', 'Alger', 4.9, 42, 342, t, t);
  db.prepare(`INSERT INTO vehicles (id, driver_id, type, make, model, year, color, plate_number, is_active, created_at, updated_at)
    VALUES (?,?,?,?,?,?,?,?,?,?,?)`).run(uuid(), ahmedProfileId, 'car', 'Toyota', 'Corolla', 2021, 'White', '12345 112 16', 1, t, t);
  const docTypes = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
  for (const dt of docTypes) {
    db.prepare(`INSERT INTO documents (id, driver_id, type, file_url, status, uploaded_at, reviewed_at, reviewed_by)
      VALUES (?,?,?,?,?,?,?,?)`).run(uuid(), ahmedProfileId, dt, 'seed://documents/' + dt, 'approved', t, t, adminId);
  }
  // Completed seed ride: Hay Hydra -> Grande Poste, 850 DA, car.
  const rideId = uuid();
  db.prepare(`INSERT INTO rides (id, rider_id, driver_id, pickup_text, pickup_lat, pickup_lng, dropoff_text, dropoff_lat, dropoff_lng,
    vehicle_type, status, fare_dzd, distance_km, duration_minutes, eta_minutes, payment_method, sync_state, created_at, updated_at)
    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(
    rideId, samiraId, ahmedProfileId, 'Hay Hydra, Algiers', 36.745, 3.05, 'Grande Poste, Algiers', 36.771, 3.059,
    'car', 'completed', 850, 5.2, 14, 4, 'cash', 'confirmed_online', t, t);
  const tripId = uuid();
  db.prepare(`INSERT INTO trips (id, ride_id, rider_id, driver_id, status, started_at, arrived_at, completed_at, final_fare_dzd, created_at, updated_at)
    VALUES (?,?,?,?,?,?,?,?,?,?,?)`).run(tripId, rideId, samiraId, ahmedProfileId, 'completed', t, t, t, 850, t, t);
  db.prepare(`INSERT INTO trip_status_events (id, trip_id, from_status, to_status, actor, created_at)
    VALUES (?,?,?,?,?,?)`).run(uuid(), tripId, null, 'matched', 'system', t);
  db.prepare(`INSERT INTO trip_status_events (id, trip_id, from_status, to_status, actor, created_at)
    VALUES (?,?,?,?,?,?)`).run(uuid(), tripId, 'matched', 'completed', 'driver', t);
  // Seed parcel: 450 DA, 7 stages, PIN 4821.
  const parcelId = uuid();
  db.prepare(`INSERT INTO parcels (id, sender_id, driver_id, pickup_text, dropoff_text, recipient_name, recipient_phone,
    size, weight_kg, description, price_dzd, status, current_stage, delivery_pin_hash, payment_method, sync_state, delivered_at, created_at, updated_at)
    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(
    parcelId, samiraId, ahmedProfileId, 'Hay Hydra, Algiers', 'Grande Poste, Algiers', 'Ahmed B.', '+213555987654',
    'medium', 2.5, 'Documents in an envelope', 450, 'delivered', 'delivered', sha256('4821' + '|kherja-pin-salt'), 'cash', 'confirmed_online', t, t, t);
  const stages = ['created', 'driver_assigned', 'picked_up', 'in_transit', 'at_hub', 'out_for_delivery', 'delivered'];
  for (const stage of stages) {
    db.prepare(`INSERT INTO parcel_events (id, parcel_id, stage, note, recorded_by, created_at)
      VALUES (?,?,?,?,?,?)`).run(uuid(), parcelId, stage, 'Seed stage: ' + stage, 'system', t);
  }
  // Seed payment + ledger rows for the completed ride and the parcel.
  const pay1 = uuid(), pay2 = uuid();
  db.prepare(`INSERT INTO payments (id, reference_type, reference_id, payer_id, amount_dzd, currency, method, status, cash_confirmed_at, created_at, updated_at)
    VALUES (?,?,?,?,?,?,?,?,?,?,?)`).run(pay1, 'ride', rideId, samiraId, 850, 'DZD', 'cash', 'paid', t, t, t);
  db.prepare(`INSERT INTO payments (id, reference_type, reference_id, payer_id, amount_dzd, currency, method, status, cash_confirmed_at, created_at, updated_at)
    VALUES (?,?,?,?,?,?,?,?,?,?,?)`).run(pay2, 'parcel', parcelId, samiraId, 450, 'DZD', 'cash', 'paid', t, t, t);
  db.prepare(`INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at)
    VALUES (?,?,?,?,?,?,?,?)`).run(uuid(), samiraId, 'ride_fare', -850, 'DZD', pay1, 'Ride Hay Hydra -> Grande Poste', t);
  db.prepare(`INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at)
    VALUES (?,?,?,?,?,?,?,?)`).run(uuid(), ahmedId, 'ride_fare', 722.5, 'DZD', pay1, 'Ride Hay Hydra -> Grande Poste (net of 15% commission)', t);
  db.prepare(`INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at)
    VALUES (?,?,?,?,?,?,?,?)`).run(uuid(), ahmedId, 'commission', -127.5, 'DZD', pay1, 'Commission 15% on ride', t);
  db.prepare(`INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at)
    VALUES (?,?,?,?,?,?,?,?)`).run(uuid(), samiraId, 'parcel_fee', -450, 'DZD', pay2, 'Parcel Hay Hydra -> Grande Poste', t);
  db.prepare(`INSERT INTO transactions (id, user_id, kind, amount_dzd, currency, payment_id, description, created_at)
    VALUES (?,?,?,?,?,?,?,?)`).run(uuid(), ahmedId, 'parcel_fee', 382.5, 'DZD', pay2, 'Parcel delivery (net of 15% commission)', t);
  db.prepare(`INSERT INTO notifications (id, user_id, type, title, body, data, created_at)
    VALUES (?,?,?,?,?,?,?)`).run(uuid(), samiraId, 'trip_completed', 'Trip completed',
    'Your ride with Ahmed B. (Toyota Corolla) is complete. Fare 850 DA.', JSON.stringify({ ride_id: rideId }), t);
  db.prepare(`INSERT INTO platform_config (id, base_fare_car_dzd, per_km_car_dzd, base_fare_motorcycle_dzd, per_km_motorcycle_dzd,
    parcel_base_dzd, parcel_per_km_dzd, food_delivery_fee_dzd, commission_rate, service_cities, support_phone, updated_at, updated_by)
    VALUES (1, 250, 40, 150, 40, 0, 60, 0, 0.15, ?, '+21323000000', ?, ?)`)
    .run(JSON.stringify(['Algiers', 'Oran', 'Constantine']), t, adminId);
  return true;
}

module.exports = { openDb, seed, seedFood, uuid, nowIso, sha256, DB_PATH, withTransaction, pinHash, pinVerify, pinNeedsRehash, otpHash, otpVerify, PgHandle, pgMigrate };
