# BUBU — Data Model (V1)

Companion to `openapi.yaml`. This document is the database-level source of
truth for the BUBU backend. It is implementation-agnostic (PostgreSQL is
the recommended store), but every table, column, type, and rule below must
hold in whatever store is used.

Conventions:

- All ids are UUID v4, primary keys named `id`.
- All tables have `created_at timestamptz NOT NULL DEFAULT now()` and
  `updated_at timestamptz NOT NULL DEFAULT now()` (updated by trigger or
  application on every write), except append-only event tables, which have
  only `created_at`.
- Money is always Algerian Dinar (DZD). Store amounts as `numeric(12,2)`,
  never float. Currency is fixed to `DZD`; no multi-currency in V1.
- Phone numbers are E.164, Algerian format `+213[567]XXXXXXXX`
  (e.g. `+213555123456`). Unique per user.
- Language codes: `ar` (Arabic, RTL), `fr`, `en`.
- Soft delete: `deleted_at timestamptz NULL` on `users` only (account
  deletion anonymises the row after the retention window; see `users`).
  Other tables use status fields, not deletion.
- Food is a goods-delivery category (`goods_deliveries.category = 'food'`,
  alongside `parcel`, `clothes`, `documents`). There is no
  restaurant/menu/catalog entity. New tables since V1: `ride_offers`
  (price negotiation), `goods_deliveries`, `offline_requests` (SMS intake).

## ER overview

```
users 1───0..1 driver_profiles 1───0..* vehicles
users 1───* saved_addresses
users 1───* ride_requests 1───0..1 trips 1───* trip_status_events (audit)
users 1───* parcels 1───* parcel_tracking_events
users 1───* payments 1───* transactions
users 1───* ratings (as rater)      drivers/users 1───* ratings (as target)
users 1───* notifications, push_devices, support_tickets
driver_profiles 1───* documents, withdrawals, earnings_daily
idempotency_keys 1───1 sync_records (per client mutation)
platform_config 1 row (singleton)
```

## Tables

### users

One row per account (rider, driver, or admin). A driver is a `users` row
with `role = 'driver'` plus a `driver_profiles` row.

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| phone | varchar(16) | UNIQUE, NOT NULL, `^\+213[567]\d{8}$` |
| full_name | varchar(120) | NOT NULL, e.g. `Samira`, `Karim B.` |
| role | enum | `rider`, `driver`, `admin`. NOT NULL, default `rider` |
| status | enum | `active`, `suspended`, `banned`. NOT NULL, default `active` |
| language | char(2) | `ar`, `fr`, `en`. NOT NULL, default `ar` |
| avatar_url | text | NULL |
| notifications_enabled | boolean | NOT NULL, default true |
| average_rating | numeric(3,2) | Denormalised, recomputed on rating insert. 0–5 |
| ratings_count | integer | NOT NULL, default 0 |
| deleted_at | timestamptz | NULL = alive |
| created_at / updated_at | timestamptz | |

Indexes: `phone` (unique), `role`, `status`.
Validation: phone format enforced at API and DB (CHECK); `full_name`
trimmed, 2–120 chars.

### driver_profiles

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| user_id | uuid FK → users.id | UNIQUE, NOT NULL, ON DELETE CASCADE |
| approval_status | enum | `pending_documents`, `under_review`, `approved`, `rejected`, `suspended`. NOT NULL, default `pending_documents` |
| rejection_reason | text | NULL unless `rejected` |
| reviewed_at | timestamptz | NULL until an admin reviews |
| reviewed_by | uuid FK → users.id | Admin who reviewed, NULL |
| is_online | boolean | NOT NULL, default false. Only meaningful when `approved` |
| current_latitude | numeric(9,6) | NULL when offline |
| current_longitude | numeric(9,6) | NULL when offline |
| last_location_at | timestamptz | NULL |
| city | varchar(80) | e.g. `Algiers` |
| wilaya | varchar(80) | e.g. `Alger` |
| average_rating | numeric(3,2) | Denormalised |
| ratings_count | integer | NOT NULL, default 0 |
| total_trips | integer | NOT NULL, default 0 |
| created_at / updated_at | timestamptz | |

Indexes: `user_id` (unique), `approval_status`, `is_online`,
`(current_latitude, current_longitude)` (geo lookup for matching).
Rule: `is_online = true` is only allowed when `approval_status =
'approved'` and `status` of the linked user is `active` (enforce in
application; add a trigger or check in the DB if supported).

### vehicles

One active vehicle per driver in V1 (history kept by never deleting rows;
`is_active` marks the current one).

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| driver_id | uuid FK → driver_profiles.id | NOT NULL, ON DELETE CASCADE |
| type | enum | `car`, `motorcycle`. NOT NULL |
| make | varchar(60) | NOT NULL, e.g. `Dacia` |
| model | varchar(60) | NOT NULL, e.g. `Logan` |
| year | smallint | 1990–current year + 1 |
| color | varchar(40) | e.g. `White` |
| plate_number | varchar(20) | NOT NULL, e.g. `12345-116-16` |
| is_active | boolean | NOT NULL, default true |
| created_at / updated_at | timestamptz | |

Indexes: `driver_id`, `plate_number`.
Rule: at most one `is_active = true` row per driver (partial unique
index on `(driver_id) WHERE is_active`).

### documents

Driver verification documents. Files live in object storage; only the
URL is stored here.

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| driver_id | uuid FK → driver_profiles.id | NOT NULL, ON DELETE CASCADE |
| type | enum | `driving_licence`, `vehicle_registration`, `insurance`, `national_id`, `profile_photo`. NOT NULL |
| file_url | text | NOT NULL (signed object-storage URL) |
| status | enum | `pending`, `approved`, `rejected`. NOT NULL, default `pending` |
| rejection_reason | text | NULL |
| uploaded_at | timestamptz | NOT NULL, default now() |
| reviewed_at | timestamptz | NULL |
| reviewed_by | uuid FK → users.id | NULL |

Indexes: `driver_id`, `(driver_id, type)`.
Rule: a driver can be `approved` only when one `approved` document of
each required type exists (`driving_licence`, `vehicle_registration`,
`insurance`, `national_id`, `profile_photo`).

### saved_addresses

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| user_id | uuid FK → users.id | NOT NULL, ON DELETE CASCADE |
| label | enum | `home`, `work`, `other`. NOT NULL |
| name | varchar(80) | e.g. `Home` |
| address_text | varchar(255) | NOT NULL, e.g. `Hay Hydra, Algiers` |
| latitude | numeric(9,6) | NULL (NULL = no map pin; still usable as text) |
| longitude | numeric(9,6) | NULL |
| created_at / updated_at | timestamptz | |

Indexes: `user_id`. Rule: max 20 saved addresses per user.

### ride_requests

The booking. One row per ride request from a rider.

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| rider_id | uuid FK → users.id | NOT NULL |
| driver_id | uuid FK → driver_profiles.id | NULL until matched |
| pickup_text | varchar(255) | NOT NULL, e.g. `Hay Hydra, Algiers` |
| pickup_lat / pickup_lng | numeric(9,6) | NULL if text-only |
| dropoff_text | varchar(255) | NOT NULL, e.g. `Grande Poste, Algiers` |
| dropoff_lat / dropoff_lng | numeric(9,6) | NULL if text-only |
| vehicle_type | enum | `car`, `motorcycle`. NOT NULL |
| status | enum | `searching`, `matched`, `driver_en_route`, `arrived`, `in_progress`, `completed`, `cancelled`, `no_driver_found`. NOT NULL, default `searching` |
| fare_dzd | numeric(12,2) | NOT NULL, e.g. `850.00` |
| distance_km | numeric(8,2) | NULL until estimated |
| duration_minutes | integer | NULL until estimated |
| eta_minutes | integer | NULL until matched |
| payment_method | enum | `cash`, `digital`. NOT NULL |
| scheduled_for | timestamptz | NULL = ASAP |
| cancel_reason | enum | `changed_plans`, `driver_too_far`, `wrong_pickup`, `other`, `driver_cancelled`, `system`. NULL |
| cancel_note | text | NULL |
| sync_state | enum | `available_offline`, `pending_sync`, `confirmed_online`, `sync_failed`. Server-side rows are always `confirmed_online`; the other states live on the client and in `sync_records` |
| idempotency_key | uuid | UNIQUE, NOT NULL (the `Idempotency-Key` header) |
| created_at / updated_at | timestamptz | |

Indexes: `rider_id`, `driver_id`, `status`, `created_at`,
`idempotency_key` (unique).
Rules: `driver_id` is NULL while `status = 'searching'`; `fare_dzd > 0`;
`scheduled_for`, when set, must be in the future.

### trips

One trip per matched ride. The trip is the live, driver-driven lifecycle.

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| ride_id | uuid FK → ride_requests.id | UNIQUE, NOT NULL |
| rider_id | uuid FK → users.id | NOT NULL |
| driver_id | uuid FK → driver_profiles.id | NOT NULL |
| status | enum | `matched`, `driver_en_route`, `arrived`, `in_progress`, `completed`, `cancelled`. NOT NULL, default `matched` |
| driver_lat / driver_lng | numeric(9,6) | Last known driver position, NULL |
| started_at | timestamptz | NULL until `in_progress` |
| arrived_at | timestamptz | NULL until `arrived` |
| completed_at | timestamptz | NULL until `completed` |
| final_fare_dzd | numeric(12,2) | NULL until completed; defaults to the ride fare |
| created_at / updated_at | timestamptz | |

Indexes: `ride_id` (unique), `rider_id`, `driver_id`, `status`.
State machine (enforced server-side, never trust the client):

```
matched → driver_en_route → arrived → in_progress → completed
any non-terminal state → cancelled
```

Any other transition is rejected with 409. `ride_requests.status` is
kept in lock-step with `trips.status` in the same transaction.

### trip_status_events (audit, append-only)

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| trip_id | uuid FK → trips.id | NOT NULL |
| from_status | enum (TripStatus) | NULL for creation |
| to_status | enum (TripStatus) | NOT NULL |
| actor | enum | `rider`, `driver`, `system`, `admin` |
| latitude / longitude | numeric(9,6) | NULL |
| created_at | timestamptz | |

Indexes: `trip_id`, `created_at`. No updates or deletes.

### parcels

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| sender_id | uuid FK → users.id | NOT NULL |
| driver_id | uuid FK → driver_profiles.id | NULL until assigned |
| pickup_text / pickup_lat / pickup_lng | varchar(255) / numeric | Same pattern as rides |
| dropoff_text / dropoff_lat / dropoff_lng | varchar(255) / numeric | Same pattern as rides |
| recipient_name | varchar(120) | NOT NULL, e.g. `Karim B.` |
| recipient_phone | varchar(16) | NOT NULL, `+213…` format |
| size | enum | `small`, `medium`, `large`. NOT NULL |
| weight_kg | numeric(6,2) | NULL, must be > 0 when set |
| description | text | NULL, e.g. `Documents in an envelope` |
| price_dzd | numeric(12,2) | NOT NULL, e.g. `450.00` |
| status | enum | `created`, `searching`, `matched`, `picked_up`, `in_transit`, `out_for_delivery`, `delivered`, `cancelled`, `failed`. NOT NULL, default `created` |
| current_stage | enum | `created`, `driver_assigned`, `picked_up`, `in_transit`, `at_hub`, `out_for_delivery`, `delivered`. NOT NULL, default `created` |
| delivery_pin_hash | varchar(60) | bcrypt hash of the 4-digit PIN. **The plaintext PIN is never stored.** |
| delivery_pin_attempts | smallint | NOT NULL, default 0. Lock after 5 failed attempts |
| payment_method | enum | `cash`, `digital`. NOT NULL |
| sync_state | enum | Same as rides |
| idempotency_key | uuid | UNIQUE, NOT NULL |
| delivered_at | timestamptz | NULL |
| created_at / updated_at | timestamptz | |

Indexes: `sender_id`, `driver_id`, `status`, `current_stage`,
`idempotency_key` (unique).
Rules: `price_dzd > 0`; `delivery_pin_hash` is set at creation; PIN
verification compares against the hash only.

### parcel_tracking_events (append-only)

The 7-stage timeline. Stages must advance in this order:

```
created → driver_assigned → picked_up → in_transit → at_hub (optional)
→ out_for_delivery → delivered
```

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| parcel_id | uuid FK → parcels.id | NOT NULL, ON DELETE CASCADE |
| stage | enum (ParcelStage) | NOT NULL |
| note | text | NULL |
| latitude / longitude | numeric(9,6) | NULL |
| recorded_by | enum | `system`, `driver`, `admin`. NOT NULL |
| created_at | timestamptz | |

Indexes: `parcel_id`, `(parcel_id, created_at)`. No updates or
deletes. Out-of-order stage inserts are rejected with 409; the
`at_hub` stage may be skipped for direct deliveries.

### payments

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| reference_type | enum | `ride`, `parcel`. NOT NULL |
| reference_id | uuid | NOT NULL (ride_requests.id or parcels.id) |
| payer_id | uuid FK → users.id | NOT NULL |
| amount_dzd | numeric(12,2) | NOT NULL, > 0 |
| currency | char(3) | NOT NULL, default `DZD` |
| method | enum | `cash`, `digital`. NOT NULL |
| status | enum | `pending`, `paid`, `failed`, `refunded`. NOT NULL, default `pending` |
| provider_reference | varchar(120) | NULL. Digital provider id; NULL for cash and while digital is a placeholder |
| cash_confirmed_at | timestamptz | NULL until the driver confirms cash |
| idempotency_key | uuid | UNIQUE, NOT NULL |
| created_at / updated_at | timestamptz | |

Indexes: `(reference_type, reference_id)`, `payer_id`, `status`,
`idempotency_key` (unique).
Rules: one `paid` payment per reference (partial unique index on
`(reference_type, reference_id) WHERE status = 'paid'`). Cash payments
become `paid` only via `POST /payments/{id}/confirm-cash` by the
assigned driver.

### transactions (ledger)

Append-only money ledger. Every payment, commission, payout, and refund
writes rows here; balances are derived, never stored as a single
mutable number.

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| user_id | uuid FK → users.id | NOT NULL (whose balance this moves) |
| kind | enum | `ride_fare`, `parcel_fee`, `commission`, `withdrawal`, `refund`. NOT NULL |
| amount_dzd | numeric(12,2) | NOT NULL. Negative = money out, positive = money in |
| currency | char(3) | NOT NULL, default `DZD` |
| payment_id | uuid FK → payments.id | NULL |
| description | varchar(255) | e.g. `Ride Hay Hydra → Grande Poste` |
| created_at | timestamptz | |

Indexes: `user_id`, `kind`, `created_at`, `payment_id`. No updates
or deletes.

### earnings_daily (driver rollups)

| Column | Type | Constraints / notes |
|---|---|---|
| driver_id | uuid FK → driver_profiles.id | NOT NULL |
| day | date | NOT NULL |
| gross_dzd | numeric(12,2) | NOT NULL, default 0 |
| commission_dzd | numeric(12,2) | NOT NULL, default 0 |
| net_dzd | numeric(12,2) | NOT NULL, default 0 |
| trips_count | integer | NOT NULL, default 0 |
| online_seconds | integer | NOT NULL, default 0 |
| updated_at | timestamptz | |

PK: `(driver_id, day)`. Recomputed from `transactions` + `trips`;
safe to rebuild.

### withdrawals

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| driver_id | uuid FK → driver_profiles.id | NOT NULL |
| amount_dzd | numeric(12,2) | NOT NULL, > 0 |
| method | enum | `bank_transfer`, `ccp`, `cash_pickup`. NOT NULL |
| account_reference | varchar(120) | e.g. `CCP 12345678` |
| status | enum | `requested`, `processing`, `paid`, `rejected`. NOT NULL, default `requested` |
| idempotency_key | uuid | UNIQUE, NOT NULL |
| created_at / updated_at | timestamptz | |

Indexes: `driver_id`, `status`.
Rule: `amount_dzd` must not exceed the driver's available balance
(sum of `transactions` for that driver); enforce in a transaction.

### ratings

One rating per rater per target (a rider rates a trip once; a driver
rates a rider once).

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| rater_id | uuid FK → users.id | NOT NULL |
| target_type | enum | `trip`, `parcel`, `driver`, `rider`. NOT NULL |
| target_id | uuid | NOT NULL |
| stars | smallint | NOT NULL, 1–5 (CHECK) |
| comment | text | NULL, max 500 chars |
| created_at | timestamptz | |

Unique index: `(rater_id, target_type, target_id)`.
Rule: the target must be a completed trip/parcel (or an existing
driver/rider profile); enforced in the application layer.

### notifications

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| user_id | uuid FK → users.id | NOT NULL, ON DELETE CASCADE |
| type | enum | `ride_matched`, `driver_arrived`, `trip_completed`, `parcel_update`, `payment`, `rating`, `driver_approved`, `support_reply`, `system`. NOT NULL |
| title | varchar(160) | NOT NULL |
| body | text | NOT NULL |
| data | jsonb | NULL, e.g. `{"ride_id": "…"}` |
| read_at | timestamptz | NULL = unread |
| created_at | timestamptz | |

Indexes: `user_id`, `(user_id, read_at)`, `created_at`.

### push_devices

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| user_id | uuid FK → users.id | NOT NULL, ON DELETE CASCADE |
| platform | enum | `ios`, `android`. NOT NULL |
| token | text | NOT NULL |
| app_version | varchar(20) | NULL |
| created_at / updated_at | timestamptz | |

Unique index: `(user_id, platform, token)`.

### support_tickets

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| user_id | uuid FK → users.id | NOT NULL |
| subject | varchar(200) | NOT NULL |
| category | enum | `ride`, `parcel`, `payment`, `account`, `driver`, `other`. NOT NULL |
| status | enum | `open`, `in_progress`, `resolved`, `closed`. NOT NULL, default `open` |
| reference_id | uuid | NULL (ride/parcel/payment id) |
| created_at / updated_at | timestamptz | |

Indexes: `user_id`, `status`, `created_at`.

### support_messages

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| ticket_id | uuid FK → support_tickets.id | NOT NULL, ON DELETE CASCADE |
| author | enum | `user`, `admin`. NOT NULL |
| message | text | NOT NULL |
| created_at | timestamptz | |

Indexes: `ticket_id`, `created_at`. Append-only.

### otp_codes

Short-lived, hashed OTPs. Never store plaintext codes.

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| phone | varchar(16) | NOT NULL |
| purpose | enum | `login`, `register`, `reset`. NOT NULL |
| code_hash | varchar(60) | bcrypt hash of the 6-digit code |
| attempts | smallint | NOT NULL, default 0. Max 5, then invalidated |
| expires_at | timestamptz | NOT NULL (created + 5 min) |
| verified_at | timestamptz | NULL until verified |
| created_at | timestamptz | |

Indexes: `(phone, purpose)`, `expires_at`. Rows are deleted by a
periodic job after expiry. Rate limit: max 5 sends per phone per hour.

### refresh_tokens

| Column | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| user_id | uuid FK → users.id | NOT NULL, ON DELETE CASCADE |
| token_hash | varchar(128) | SHA-256 hash of the opaque token. Never store plaintext |
| expires_at | timestamptz | NOT NULL (created + 30 days) |
| revoked_at | timestamptz | NULL |
| created_at | timestamptz | |

Indexes: `user_id`, `token_hash`. Rotated on every refresh; old token
revoked.

### idempotency_keys + sync_records

One row per client mutation, keyed by the client's `Idempotency-Key`.
This is what makes offline replay safe.

| Column (idempotency_keys) | Type | Constraints / notes |
|---|---|---|
| key | uuid PK | The client-supplied `Idempotency-Key` |
| user_id | uuid FK → users.id | NOT NULL |
| method | varchar(10) | `POST`, `PATCH`, `DELETE` |
| path | varchar(255) | e.g. `/rides` |
| request_hash | varchar(64) | SHA-256 of the canonical request body |
| response_status | smallint | NULL until executed |
| response_body | jsonb | NULL until executed (the exact response to replay) |
| resource_id | uuid | NULL until executed |
| created_at | timestamptz | |

| Column (sync_records) | Type | Constraints / notes |
|---|---|---|
| id | uuid PK | |
| user_id | uuid FK → users.id | NOT NULL |
| client_mutation_id | uuid FK → idempotency_keys.key | NOT NULL |
| method / path | varchar | Denormalised from the key row |
| status | enum | `pending`, `confirmed`, `conflict`, `failed`. NOT NULL, default `pending` |
| http_status | smallint | NULL |
| resource_id | uuid | NULL |
| error_message | text | NULL |
| created_at / resolved_at | timestamptz | `resolved_at` NULL until terminal |

Indexes: `user_id`, `client_mutation_id` (unique), `status`.
Rules: replaying the same key with the same `request_hash` returns
the stored `response_body` with `Idempotency-Replayed: true`; the same
key with a different body is a 409. Keys are retained ≥ 30 days.

### platform_config (singleton, one row, id = 1)

| Column | Type | Constraints / notes |
|---|---|---|
| id | smallint PK | Always `1` |
| base_fare_car_dzd | numeric(12,2) | e.g. `200` |
| per_km_car_dzd | numeric(12,2) | e.g. `60` |
| base_fare_motorcycle_dzd | numeric(12,2) | e.g. `150` |
| per_km_motorcycle_dzd | numeric(12,2) | e.g. `40` |
| parcel_base_dzd | numeric(12,2) | e.g. `300` |
| parcel_per_km_dzd | numeric(12,2) | e.g. `30` |
| commission_rate | numeric(4,3) | e.g. `0.150` = 15% (CHECK 0–0.5) |
| service_cities | text[] | e.g. `{Algiers, Oran, Constantine}` |
| support_phone | varchar(16) | e.g. `+21323000000` |
| updated_at | timestamptz | |
| updated_by | uuid FK → users.id | Admin who changed it |

## Validation rules summary

- Algerian phone: `^\+213[567]\d{8}$` (users.phone, parcels.recipient_phone).
- Stars: 1–5. Commission rate: 0–0.5. Amounts: `> 0` where money moves.
- Coordinates: latitude −90…90, longitude −180…180 (CHECK).
- Trip transitions and parcel stage order are enforced server-side;
  illegal transitions return 409.
- Parcel PIN: 4 digits, bcrypt-hashed, max 5 attempts, then the parcel
  must be re-issued by support/admin.
- OTP: 6 digits, bcrypt-hashed, 5-minute expiry, max 5 attempts,
  max 5 sends per phone per hour.
- Idempotency: every mutating endpoint accepts `Idempotency-Key`;
  replays return the stored response; mismatched bodies return 409.
- Money: `numeric(12,2)` everywhere; ledger (`transactions`) is
  append-only and is the source of truth for balances.
