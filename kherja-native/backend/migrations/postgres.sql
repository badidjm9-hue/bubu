-- ============================================================================
-- BUBU — PostgreSQL schema (Phase 7, workstream H)
-- ----------------------------------------------------------------------------
-- Full Postgres DDL derived from the SQLite schema in
-- backend/server/db.js, as MIGRATED on the live dev database
-- (backend/server/kherja.db). Source of truth for the migration was the
-- live schema dump (`.schema` on a COPY of kherja.db, 2026-11-29), NOT the
-- raw SCHEMA string in db.js: db.js's SCHEMA still contains the PRE-migration
-- definitions of idempotency_keys (global PRIMARY KEY on `key`) and
-- sync_records (global UNIQUE on client_mutation_id), while migrate() in
-- db.js rebuilds both tables at startup. This file contains the POST-migration
-- shapes (scoped composite PK / scoped UNIQUE). It also includes the
-- ALTER TABLE migrations: rides.expires_at, payments.checkout_url, and
-- documents.storage_key/content_type/size_bytes/storage_provider (Phase 7,
-- db.js migrate() step 7 — the live kherja.db had NOT received step 7 yet
-- when this file was first written; the DDL was corrected 2026-11-29 after
-- booting a scratch server against a fresh copy let migrate() apply it).
--
-- STATUS (updated 2026-11-29, Phase 7 + Phase 8): this DDL HAS been
-- executed against live PostgreSQL 16 on this VM (Phase 7: migration into
-- clean DBs bubu_clean / bubu_clean2, 644 rows verified; Phase 8: applied
-- by the production driver in backend/server/db.js pgMigrate() on every
-- server boot, fresh and existing databases). It is still validated by
-- dry-run as well: structural checks in
-- backend/scripts/migrate-sqlite-to-pg.js --validate (balanced statements,
-- FK targets resolve, COPY column counts match) plus manual review against
-- the live SQLite schema. Run it for real on staging before any cutover.
-- Phase 8 additions: users.token_version + revoked_access_tokens (P6
-- logout denylist) — keep this file in sync with db.js SCHEMA + migrate();
-- the drift check is: node /tmp/drift-check.js (see PHASE8 report) or
-- re-run scripts/migrate-sqlite-to-pg.js validate against a migrated copy.
--
-- TYPE MAPPING (SQLite -> Postgres)
--   TEXT id / phone / enum-ish / free text .... TEXT (ids stay TEXT, not
--       UUID, so the existing code that treats ids as opaque strings and the
--       COPY loader need no casts; add a UUID type later only with a
--       db-pg.js that casts on read/write)
--   TEXT ISO-8601 timestamps (*_at, expires_at, scheduled_for) -> TIMESTAMPTZ
--       (values are stored as UTC 'Z' ISO strings, e.g. 2026-11-29T18:00:00.000Z,
--       which TIMESTAMPTZ parses exactly)
--   INTEGER counts / attempts / stars / minutes / year / codes -> INTEGER
--   INTEGER 0/1 flags (notifications_enabled, is_online, is_active) -> BOOLEAN
--       (the COPY loader converts 0 -> f, 1 -> t; see migrate-sqlite-to-pg.js)
--   REAL money (*_dzd, amount_dzd, fare_dzd, proposed_fare, price_dzd,
--       base_fare_*, per_km_*) -> NUMERIC(12,2)  (exact decimal money; the
--       server rounds to 2 decimals in JS already, so no value changes)
--   REAL commission_rate -> NUMERIC(5,4)  (0.15 etc.)
--   REAL other (average_rating, distance_km, weight_kg, lat/lng) -> DOUBLE PRECISION
--   TEXT JSON blobs (notifications.data, admin_actions.details,
--       audit_log.details, idempotency_keys.response_body,
--       platform_config.service_cities) -> TEXT (kept as JSON text so the
--       future db-pg.js needs no JSON/JSONB handling change; consider JSONB
--       later — it would require the data layer to stringify/parse, which it
--       already does for these columns)
--
-- NOTES
-- - Postgres enforces foreign keys by default (no PRAGMA foreign_keys needed).
-- - ON DELETE actions are preserved exactly as in SQLite.
-- - parcels.sync_state has NO CHECK constraint in SQLite either (only a
--   DEFAULT); none is added here — do not "fix" it silently, it is a
--   separate decision for the coordinator.
-- - platform_config is a single-row table (id = 1); seed only the
--   super_admin row in production, never the demo users/rides/parcel.
-- - The loader (migrate-sqlite-to-pg.js) emits COPY statements in FK-safe
--   dependency order; this file only creates the schema.
-- ============================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS schema_migrations (
  version TEXT PRIMARY KEY,
  applied_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY,
  phone TEXT UNIQUE NOT NULL,
  email TEXT,
  full_name TEXT NOT NULL,
  role TEXT NOT NULL DEFAULT 'rider'
    CHECK (role IN ('rider', 'driver', 'courier', 'admin', 'super_admin')),
  status TEXT NOT NULL DEFAULT 'active'
    CHECK (status IN ('active', 'suspended', 'banned')),
  language TEXT NOT NULL DEFAULT 'ar'
    CHECK (language IN ('ar', 'fr', 'en')),
  avatar_url TEXT,
  notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
  average_rating DOUBLE PRECISION NOT NULL DEFAULT 0,
  ratings_count INTEGER NOT NULL DEFAULT 0,
  token_version INTEGER NOT NULL DEFAULT 0,
  deleted_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS driver_profiles (
  id TEXT PRIMARY KEY,
  user_id TEXT UNIQUE NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  approval_status TEXT NOT NULL DEFAULT 'pending_documents'
    CHECK (approval_status IN ('pending_documents', 'under_review', 'approved', 'rejected', 'suspended')),
  rejection_reason TEXT,
  reviewed_at TIMESTAMPTZ,
  reviewed_by TEXT REFERENCES users(id),
  is_online BOOLEAN NOT NULL DEFAULT FALSE,
  current_latitude DOUBLE PRECISION,
  current_longitude DOUBLE PRECISION,
  last_location_at TIMESTAMPTZ,
  city TEXT,
  wilaya TEXT,
  average_rating DOUBLE PRECISION NOT NULL DEFAULT 0,
  ratings_count INTEGER NOT NULL DEFAULT 0,
  total_trips INTEGER NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS vehicles (
  id TEXT PRIMARY KEY,
  driver_id TEXT NOT NULL REFERENCES driver_profiles(id) ON DELETE CASCADE,
  type TEXT NOT NULL CHECK (type IN ('car', 'motorcycle')),
  make TEXT NOT NULL,
  model TEXT NOT NULL,
  year INTEGER,
  color TEXT,
  plate_number TEXT NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS documents (
  id TEXT PRIMARY KEY,
  driver_id TEXT NOT NULL REFERENCES driver_profiles(id) ON DELETE CASCADE,
  type TEXT NOT NULL CHECK (type IN ('driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo')),
  file_url TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'approved', 'rejected')),
  rejection_reason TEXT,
  uploaded_at TIMESTAMPTZ NOT NULL,
  reviewed_at TIMESTAMPTZ,
  reviewed_by TEXT REFERENCES users(id),
  storage_key TEXT,
  content_type TEXT,
  size_bytes INTEGER,
  storage_provider TEXT
);

CREATE TABLE IF NOT EXISTS addresses (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  label TEXT NOT NULL CHECK (label IN ('home', 'work', 'other')),
  name TEXT,
  address_text TEXT NOT NULL,
  latitude DOUBLE PRECISION,
  longitude DOUBLE PRECISION,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS rides (
  id TEXT PRIMARY KEY,
  rider_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  pickup_text TEXT NOT NULL,
  pickup_lat DOUBLE PRECISION,
  pickup_lng DOUBLE PRECISION,
  dropoff_text TEXT NOT NULL,
  dropoff_lat DOUBLE PRECISION,
  dropoff_lng DOUBLE PRECISION,
  vehicle_type TEXT NOT NULL CHECK (vehicle_type IN ('car', 'motorcycle')),
  status TEXT NOT NULL DEFAULT 'searching'
    CHECK (status IN ('searching', 'offered', 'counter_offered', 'accepted', 'matched', 'driver_en_route', 'arrived', 'in_progress', 'completed', 'cancelled', 'no_driver_found')),
  fare_dzd NUMERIC(12,2) NOT NULL,
  proposed_fare NUMERIC(12,2),
  distance_km DOUBLE PRECISION,
  duration_minutes INTEGER,
  eta_minutes INTEGER,
  payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash', 'digital')),
  scheduled_for TIMESTAMPTZ,
  cancel_reason TEXT,
  cancel_note TEXT,
  sync_state TEXT NOT NULL DEFAULT 'confirmed_online'
    CHECK (sync_state IN ('available_offline', 'pending_sync', 'confirmed_online', 'sync_failed')),
  idempotency_key TEXT,
  expires_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS ride_offers (
  id TEXT PRIMARY KEY,
  ride_id TEXT NOT NULL REFERENCES rides(id) ON DELETE CASCADE,
  offered_by_user_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  kind TEXT NOT NULL CHECK (kind IN ('offer', 'counter_offer')),
  fare_dzd NUMERIC(12,2) NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'declined')),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS trips (
  id TEXT PRIMARY KEY,
  ride_id TEXT UNIQUE NOT NULL REFERENCES rides(id),
  rider_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  status TEXT NOT NULL DEFAULT 'matched'
    CHECK (status IN ('matched', 'driver_en_route', 'arrived', 'in_progress', 'completed', 'cancelled')),
  driver_lat DOUBLE PRECISION,
  driver_lng DOUBLE PRECISION,
  started_at TIMESTAMPTZ,
  arrived_at TIMESTAMPTZ,
  completed_at TIMESTAMPTZ,
  final_fare_dzd NUMERIC(12,2),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS trip_status_events (
  id TEXT PRIMARY KEY,
  trip_id TEXT NOT NULL REFERENCES trips(id),
  from_status TEXT,
  to_status TEXT NOT NULL,
  actor TEXT NOT NULL CHECK (actor IN ('rider', 'driver', 'system', 'admin')),
  latitude DOUBLE PRECISION,
  longitude DOUBLE PRECISION,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS goods_deliveries (
  id TEXT PRIMARY KEY,
  sender_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  category TEXT NOT NULL CHECK (category IN ('food', 'parcel', 'clothes', 'documents')),
  pickup_text TEXT NOT NULL,
  pickup_lat DOUBLE PRECISION,
  pickup_lng DOUBLE PRECISION,
  dropoff_text TEXT NOT NULL,
  dropoff_lat DOUBLE PRECISION,
  dropoff_lng DOUBLE PRECISION,
  description TEXT,
  weight_kg DOUBLE PRECISION,
  fare_dzd NUMERIC(12,2) NOT NULL,
  status TEXT NOT NULL DEFAULT 'created'
    CHECK (status IN ('created', 'searching', 'matched', 'picked_up', 'in_transit', 'delivered', 'cancelled', 'failed')),
  delivery_pin_hash TEXT,
  delivery_pin_attempts INTEGER NOT NULL DEFAULT 0,
  payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash', 'digital')),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS parcels (
  id TEXT PRIMARY KEY,
  sender_id TEXT NOT NULL REFERENCES users(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  pickup_text TEXT NOT NULL,
  pickup_lat DOUBLE PRECISION,
  pickup_lng DOUBLE PRECISION,
  dropoff_text TEXT NOT NULL,
  dropoff_lat DOUBLE PRECISION,
  dropoff_lng DOUBLE PRECISION,
  recipient_name TEXT NOT NULL,
  recipient_phone TEXT NOT NULL,
  size TEXT NOT NULL CHECK (size IN ('small', 'medium', 'large')),
  weight_kg DOUBLE PRECISION,
  description TEXT,
  price_dzd NUMERIC(12,2) NOT NULL,
  status TEXT NOT NULL DEFAULT 'created'
    CHECK (status IN ('created', 'searching', 'matched', 'picked_up', 'in_transit', 'out_for_delivery', 'delivered', 'cancelled', 'failed')),
  current_stage TEXT NOT NULL DEFAULT 'created'
    CHECK (current_stage IN ('created', 'driver_assigned', 'picked_up', 'in_transit', 'at_hub', 'out_for_delivery', 'delivered')),
  delivery_pin_hash TEXT NOT NULL,
  delivery_pin_attempts INTEGER NOT NULL DEFAULT 0,
  payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash', 'digital')),
  sync_state TEXT NOT NULL DEFAULT 'confirmed_online',
  idempotency_key TEXT,
  delivered_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS parcel_events (
  id TEXT PRIMARY KEY,
  parcel_id TEXT NOT NULL REFERENCES parcels(id) ON DELETE CASCADE,
  stage TEXT NOT NULL CHECK (stage IN ('created', 'driver_assigned', 'picked_up', 'in_transit', 'at_hub', 'out_for_delivery', 'delivered')),
  note TEXT,
  latitude DOUBLE PRECISION,
  longitude DOUBLE PRECISION,
  recorded_by TEXT NOT NULL DEFAULT 'system' CHECK (recorded_by IN ('system', 'driver', 'admin')),
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS payments (
  id TEXT PRIMARY KEY,
  reference_type TEXT NOT NULL CHECK (reference_type IN ('ride', 'parcel', 'goods_delivery')),
  reference_id TEXT NOT NULL,
  payer_id TEXT NOT NULL REFERENCES users(id),
  amount_dzd NUMERIC(12,2) NOT NULL,
  currency TEXT NOT NULL DEFAULT 'DZD',
  method TEXT NOT NULL CHECK (method IN ('cash', 'digital')),
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'paid', 'failed', 'refunded')),
  provider_reference TEXT,
  cash_confirmed_at TIMESTAMPTZ,
  idempotency_key TEXT,
  checkout_url TEXT,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS transactions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id),
  kind TEXT NOT NULL CHECK (kind IN ('ride_fare', 'parcel_fee', 'commission', 'withdrawal', 'refund')),
  amount_dzd NUMERIC(12,2) NOT NULL,
  currency TEXT NOT NULL DEFAULT 'DZD',
  payment_id TEXT REFERENCES payments(id),
  description TEXT,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS withdrawals (
  id TEXT PRIMARY KEY,
  driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  amount_dzd NUMERIC(12,2) NOT NULL,
  method TEXT NOT NULL CHECK (method IN ('bank_transfer', 'ccp', 'cash_pickup')),
  account_reference TEXT,
  status TEXT NOT NULL DEFAULT 'requested'
    CHECK (status IN ('requested', 'processing', 'paid', 'rejected')),
  idempotency_key TEXT,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS ratings (
  id TEXT PRIMARY KEY,
  rater_id TEXT NOT NULL REFERENCES users(id),
  target_type TEXT NOT NULL CHECK (target_type IN ('trip', 'parcel', 'driver', 'rider')),
  target_id TEXT NOT NULL,
  stars INTEGER NOT NULL CHECK (stars BETWEEN 1 AND 5),
  comment TEXT,
  created_at TIMESTAMPTZ NOT NULL,
  UNIQUE (rater_id, target_type, target_id)
);

CREATE TABLE IF NOT EXISTS notifications (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  type TEXT NOT NULL,
  title TEXT NOT NULL,
  body TEXT NOT NULL,
  data TEXT,
  read_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS push_devices (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  platform TEXT NOT NULL CHECK (platform IN ('ios', 'android')),
  token TEXT NOT NULL,
  app_version TEXT,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  UNIQUE (user_id, platform, token)
);

CREATE TABLE IF NOT EXISTS support_tickets (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id),
  subject TEXT NOT NULL,
  category TEXT NOT NULL CHECK (category IN ('ride', 'parcel', 'payment', 'account', 'driver', 'other')),
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'in_progress', 'resolved', 'closed')),
  reference_id TEXT,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS support_messages (
  id TEXT PRIMARY KEY,
  ticket_id TEXT NOT NULL REFERENCES support_tickets(id) ON DELETE CASCADE,
  author TEXT NOT NULL CHECK (author IN ('user', 'admin')),
  message TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS bubu_chats (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id),
  role TEXT NOT NULL CHECK (role IN ('user', 'bubu')),
  message TEXT NOT NULL,
  language TEXT NOT NULL DEFAULT 'ar',
  intent TEXT,
  ticket_id TEXT REFERENCES support_tickets(id),
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS offline_requests (
  id TEXT PRIMARY KEY,
  phone TEXT NOT NULL,
  pickup_text TEXT NOT NULL,
  dropoff_text TEXT NOT NULL,
  vehicle_type TEXT NOT NULL CHECK (vehicle_type IN ('car', 'motorcycle')),
  proposed_fare NUMERIC(12,2),
  channel TEXT NOT NULL DEFAULT 'sms' CHECK (channel IN ('sms')),
  status TEXT NOT NULL DEFAULT 'pending_sms'
    CHECK (status IN ('pending_sms', 'dispatched', 'accepted', 'matched', 'expired', 'failed')),
  sms_text TEXT NOT NULL,
  confirmation_sms_text TEXT,
  ride_id TEXT REFERENCES rides(id),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS idempotency_keys (
  key TEXT NOT NULL,
  user_id TEXT NOT NULL REFERENCES users(id),
  method TEXT NOT NULL,
  path TEXT NOT NULL,
  request_hash TEXT NOT NULL,
  response_status INTEGER,
  response_body TEXT,
  resource_id TEXT,
  created_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (user_id, method, path, key)
);

CREATE TABLE IF NOT EXISTS sync_records (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id),
  client_mutation_id TEXT NOT NULL,
  method TEXT NOT NULL,
  path TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'confirmed', 'conflict', 'failed')),
  http_status INTEGER,
  resource_id TEXT,
  error_message TEXT,
  created_at TIMESTAMPTZ NOT NULL,
  resolved_at TIMESTAMPTZ,
  UNIQUE (user_id, client_mutation_id)
);

CREATE TABLE IF NOT EXISTS admin_actions (
  id TEXT PRIMARY KEY,
  admin_id TEXT NOT NULL REFERENCES users(id),
  action TEXT NOT NULL,
  target_type TEXT,
  target_id TEXT,
  details TEXT,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS staff_permissions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  permission TEXT NOT NULL,
  granted_by TEXT REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL,
  UNIQUE (user_id, permission)
);

CREATE TABLE IF NOT EXISTS audit_log (
  id TEXT PRIMARY KEY,
  actor_id TEXT,
  actor_role TEXT,
  action TEXT NOT NULL,
  target_type TEXT,
  target_id TEXT,
  details TEXT,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS platform_config (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  base_fare_car_dzd NUMERIC(12,2) NOT NULL DEFAULT 250,
  per_km_car_dzd NUMERIC(12,2) NOT NULL DEFAULT 100.75,
  base_fare_motorcycle_dzd NUMERIC(12,2) NOT NULL DEFAULT 150,
  per_km_motorcycle_dzd NUMERIC(12,2) NOT NULL DEFAULT 85.75,
  parcel_base_dzd NUMERIC(12,2) NOT NULL DEFAULT 300,
  parcel_per_km_dzd NUMERIC(12,2) NOT NULL DEFAULT 30,
  food_delivery_fee_dzd NUMERIC(12,2) NOT NULL DEFAULT 150,
  commission_rate NUMERIC(5,4) NOT NULL DEFAULT 0.15,
  service_cities TEXT NOT NULL DEFAULT '["Algiers","Oran","Constantine"]',
  support_phone TEXT NOT NULL DEFAULT '+21323000000',
  updated_at TIMESTAMPTZ NOT NULL,
  updated_by TEXT REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS ride_declines (
  id TEXT PRIMARY KEY,
  ride_id TEXT NOT NULL REFERENCES rides(id) ON DELETE CASCADE,
  driver_id TEXT NOT NULL REFERENCES driver_profiles(id),
  reason TEXT,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS otp_codes (
  id TEXT PRIMARY KEY,
  phone TEXT NOT NULL,
  purpose TEXT NOT NULL,
  code_hash TEXT NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 0,
  expires_at TIMESTAMPTZ NOT NULL,
  verified_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS refresh_tokens (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL,
  expires_at TIMESTAMPTZ NOT NULL,
  revoked_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL
);

-- Phase 8 (P6): revoked access tokens (logout denylist). Mirrors db.js
-- SCHEMA: the token's jti is stored here until its exp; verifyAccessToken
-- rejects it. Rows are purged once expired.
CREATE TABLE IF NOT EXISTS revoked_access_tokens (
  jti TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  expires_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL
);

-- Phase 9 (2026-12-01): food ordering. Mirrors db.js SCHEMA. Delivery is
-- confirmed by PIN only — never a QR/barcode scan.
CREATE TABLE IF NOT EXISTS restaurants (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  category TEXT NOT NULL DEFAULT 'restaurant',
  rating DOUBLE PRECISION NOT NULL DEFAULT 0,
  reviews_count INTEGER NOT NULL DEFAULT 0,
  eta_minutes INTEGER NOT NULL DEFAULT 30,
  image_url TEXT,
  address TEXT,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS menu_items (
  id TEXT PRIMARY KEY,
  restaurant_id TEXT NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
  name TEXT NOT NULL,
  description TEXT,
  price_dzd NUMERIC(12,2) NOT NULL,
  category TEXT NOT NULL DEFAULT 'main',
  is_available BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS food_orders (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id),
  restaurant_id TEXT NOT NULL REFERENCES restaurants(id),
  driver_id TEXT REFERENCES driver_profiles(id),
  status TEXT NOT NULL DEFAULT 'placed'
    CHECK (status IN ('placed', 'confirmed', 'preparing', 'ready', 'picked_up', 'delivered', 'cancelled')),
  items_total_dzd NUMERIC(12,2) NOT NULL,
  delivery_fee_dzd NUMERIC(12,2) NOT NULL,
  total_dzd NUMERIC(12,2) NOT NULL,
  delivery_address_text TEXT NOT NULL,
  delivery_lat DOUBLE PRECISION,
  delivery_lng DOUBLE PRECISION,
  note TEXT,
  delivery_pin_hash TEXT NOT NULL,
  delivery_pin_attempts INTEGER NOT NULL DEFAULT 0,
  payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash')),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS food_order_items (
  id TEXT PRIMARY KEY,
  order_id TEXT NOT NULL REFERENCES food_orders(id) ON DELETE CASCADE,
  menu_item_id TEXT NOT NULL REFERENCES menu_items(id),
  name_snapshot TEXT NOT NULL,
  unit_price_dzd NUMERIC(12,2) NOT NULL,
  quantity INTEGER NOT NULL,
  created_at TIMESTAMPTZ NOT NULL
);

-- ---------------------------------------------------------------- indexes
-- Same 30 indexes as db.js (names preserved so the future db-pg.js and any
-- EXPLAIN-based checks keep working).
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
CREATE INDEX IF NOT EXISTS idx_otp_phone ON otp_codes(phone, purpose);
CREATE INDEX IF NOT EXISTS idx_refresh_user ON refresh_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_bubu_chats_user ON bubu_chats(user_id, created_at);
CREATE INDEX IF NOT EXISTS idx_staff_permissions_user ON staff_permissions(user_id);
CREATE INDEX IF NOT EXISTS idx_restaurants_active ON restaurants(is_active);
CREATE INDEX IF NOT EXISTS idx_menu_restaurant ON menu_items(restaurant_id);
CREATE INDEX IF NOT EXISTS idx_food_orders_user ON food_orders(user_id);
CREATE INDEX IF NOT EXISTS idx_food_orders_restaurant ON food_orders(restaurant_id);
CREATE INDEX IF NOT EXISTS idx_food_orders_driver ON food_orders(driver_id);
CREATE INDEX IF NOT EXISTS idx_food_orders_status ON food_orders(status);
CREATE INDEX IF NOT EXISTS idx_food_order_items_order ON food_order_items(order_id);

INSERT INTO schema_migrations (version) VALUES ('postgres.sql v1 (Phase 7, 2026-11-29)')
  ON CONFLICT (version) DO NOTHING;

COMMIT;

-- ============================================================================
-- END. Apply with:  psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f postgres.sql
-- Then load data with the dump produced by:
--   node backend/scripts/migrate-sqlite-to-pg.js dump --db <copy-of-kherja.db>
--   --out /tmp/bubu-pg-data.sql
-- and verify row counts with:
--   node backend/scripts/migrate-sqlite-to-pg.js verify-counts --db <sqlite-copy>
-- (verify-counts prints the expected per-table counts; compare against
--  SELECTs on the Postgres side, or use `migrate --database-url ...` which
--  runs psql and then re-checks counts automatically when psql exists.)
-- ============================================================================
