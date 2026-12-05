# BUBU — API contracts v2 (2026-12-03) — shared by backend, Android, iOS, Admin

Backend implements exactly this; clients code against it. Additive only: every existing route keeps working.

## 1. Delivery PIN (parcels, goods deliveries, food orders)
- 6 digits, generated with `crypto.randomInt(0, 1_000_000)` zero-padded; stored as scrypt hash; `pin_length` column (4 for legacy rows, 6 new).
- Returned ONCE in the creation response (`delivery_pin`) to the SENDER/customer only; courier/driver responses never contain it.
  `GET /parcels/:id/pin`, `GET /goods-deliveries/:id/pin`, `GET /food-orders/:id/pin` → `{pin}` for the owner only, while not delivered/expired (lets the sender re-show it to the recipient).
- Policy (platform_config): `delivery_pin_ttl_hours` (default 72), `delivery_pin_max_attempts` (default 5).
- `POST …/confirm-delivery {pin}`: 400 wrong format (length must equal pin_length) · 401 wrong PIN (attempts++) · 409 locked (attempts ≥ max) · 410 `PIN_EXPIRED` · 409 already delivered (reuse impossible: `pin_used_at` set on success).
  Every attempt writes `delivery_pin_events(order_type, order_id, actor_id, result, created_at)`; admin detail exposes attempts/locked/expired/used_at, never the PIN.
- Offline confirmation: `POST /sync/delivery-confirmations` body `{events:[{event_id(uuid), order_type: parcel|goods|food, order_id, pin, confirmed_at_device, device_id, signature}]}`;
  signature = ECDSA P-256 / SHA-256, base64 DER, over `event_id|order_type|order_id|pin|confirmed_at_device`, key registered via
  `POST /devices/keys {device_id, public_key_spki_b64}` (one active key per user+device). Result per event: `verified | rejected_pin | rejected_signature | duplicate | expired | locked`.
  The server re-validates the PIN at sync time. Clients show "Confirmed offline — waiting for sync" (PENDING_SYNC) until `verified`.

## 2. SOS
- `GET/POST/DELETE /users/me/emergency-contacts` (`{id, name, phone, relation}`; max 5).
- `POST /sos {latitude?, longitude?, accuracy_m?, captured_at, ride_id?, trip_id?, source: online|sms_fallback|mesh, client_event_id}` → 201 `{id, status, channels:[{channel: push_contacts|sms_contacts|admin_queue, status: queued|sent|not_configured|failed, detail}]}`.
  Idempotent on client_event_id. SMS status is `not_configured` while SMS_PROVIDER=log — clients must say so, never "sent".
- `GET /sos/:id` (owner), `POST /sos/:id/cancel` (owner).
- Admin: `GET /admin/sos` (filters status), `GET /admin/sos/:id`, `POST /admin/sos/:id/acknowledge|resolve {note}` — permission `safety.manage` (view: `safety.view`).

## 3. BUBU Mesh (offline BLE relay) — envelope BUBU_MESH_V1 (see design/stitch_reference/bubu_offline_mesh_gps_sos_architecture_feasibility.md)
- `POST /mesh/sync {envelopes:[...]}` from any online device (the originator or a relay). Envelope fields: protocol_version=1, message_id, request_id,
  origin_device_id, created_at_utc, expires_at_utc, hop_count, max_hops(≤5), message_type RIDE_REQUEST|DELIVERY_REQUEST|DRIVER_ACK|BOOKING_CONFIRM|SOS_ALERT|CANCEL,
  payload (JSON, base64) , signature (ECDSA P-256 over header+payload by the ORIGIN device key from /devices/keys).
  (Payload encryption to the server: v1 = TLS on sync + signature; on-air confidentiality = per-hop GATT encryption + minimal payload; documented limitation.)
- Server: verifies signature, rejects expired/over-hop/replayed (`mesh_events.message_id` unique), and for RIDE_REQUEST/DELIVERY_REQUEST creates the real request
  with `sync_state='pending_sync'→'confirmed_online'`; DRIVER_ACK attaches to the driver's negotiation thread (driver_offers). Result per envelope:
  `accepted(resource_id) | duplicate | expired | bad_signature | invalid`.
- `GET /mesh/requests/:request_id` (originator) → current server state.
- Consent: `PATCH /users/me {mesh_relay_enabled: bool}` (default false).
- Admin: `GET /admin/mesh/stats`, `GET /admin/mesh/events` — permission `mesh.view`.

## 4. Pricing (admin, permission pricing.edit; history kept)
New config fields: `min_fare_car_dzd` (default 250), `min_fare_motorcycle_dzd` (150), `service_fee_dzd` (0), `grocery_per_km_dzd` (90),
`shopping_per_km_dzd` (60), `delivery_pin_ttl_hours`, `delivery_pin_max_attempts`. Goods categories: food, grocery, shopping, parcel, documents, clothes
(food→food rate, grocery→grocery rate, shopping→shopping rate, others→parcel rate). Regional overrides: `GET/PUT/DELETE /admin/pricing/regions/:wilaya`
`{field: value}` for any per-km/base/min field; estimates use the pickup wilaya when known. Fare = max(min_fare, base + per_km·km) + service_fee.

## 5. Apps split
Two Android applications from one codebase (Gradle flavors): `dz.bubu.passenger` and `dz.bubu.driver`; two iOS targets (`BUBU` and `BUBU Driver`).
Clients send header `X-Bubu-App: passenger|driver` (informational; authorization stays role-based on the server).

## 6. New permissions
`safety.view`, `safety.manage`, `mesh.view`.

## 7. Backend v3 additions (2026-12-05) — additive; details in `status/*_v3.md`, `status/tester_accounts.md`, `status/offline_matrix.md`
- **Gender (optional, self-declared, sensitive)**: `PATCH /users/me {gender: female|male|unspecified|null}` (also `PATCH /drivers/me`). Returned only on the caller's own profile / driver profile and admin views, never on nested rider/driver objects.
  Staff: `PATCH /admin/drivers/{id}/gender {gender?, verified?}` (verify needs gender female + approved `national_id` and `profile_photo`; changing gender drops verification).
- **Women-driver option**: `prefer_female_driver: boolean` on `POST /rides`, `/parcels`, `/goods-deliveries` (echoed in the objects). Only a passenger whose gender is `female` may set it (403 `WOMEN_DRIVER_NOT_ALLOWED`). Such requests appear only for verified women drivers; others get 403 `WOMEN_ONLY_REQUEST` on accept / open offer / counter; admin assignment 409 `WOMEN_ONLY_REQUEST`. `GET /drivers/nearby-count?latitude&longitude&[vehicle_type]&[prefer_female_driver=true]` -> `{count, radius_km, women_only}`.
- **Capabilities**: `GET /config/capabilities` (public) lists real feature flags; apps hide what is false. Honest errors: 503 `SMS_NOT_CONFIGURED`, 501 `PAYMENTS_NOT_CONFIGURED`.
- **Privacy**: `GET /privacy` (HTML, root path), `GET /legal/privacy` (JSON, version, DRAFT status), `POST /users/me/consents {doc:"privacy", version}`, `GET /users/me/consents`, `GET /users/me/export`, `POST/GET /users/me/data-requests`; `DELETE /users/me` (OTP) unchanged.
- **Orders**: `pin_length` on parcel/goods/food objects; `GET /drivers/jobs/active`, `GET /requests/active`; `POST /goods-deliveries/estimate`; `eta_minutes` (alias `eta_min`) + `distance_to_pickup_km` on driver offers and `eta_minutes` on queue items (null when positions are unknown); `/drivers/earnings` adds `ledger_*`, `cash_*`, `total_*` fields (old `gross_dzd/commission_dzd/net_dzd` unchanged = ledger).
- **Offline**: `client_event_id` (8-64 chars) on ride/parcel/goods creation and `POST /offline-requests` makes replays return the same object (200).
- **Tester accounts**: `TESTER_MODE=true` only; see `status/tester_accounts.md`.
