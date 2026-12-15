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

## 8. Driver wallet V3 (2026-12-15) - prepaid balance, flat commission per ride (see `design/WALLET_V3.md`)
Passengers still pay the driver in cash. The commission is a FLAT amount per COMPLETED ride deducted from the driver's prepaid balance inside the trip-completion transaction (once per ride id). Cancelled rides are never charged. The percentage
`commission_rate` and the weekly settlement no longer apply to rides (old tables/data kept). Money is returned as decimal DA numbers (stored as integer hundredths). The flat amount is never a response field.

**Block rule** (computed on read): balance < flat => cannot go online, counter-offer, open a driver-offer thread or accept; `GET /drivers/requests` is empty with `commission_blocked: true, blocked_reason: "wallet_low"`. Same error shape as the weekly block:
`403 {"code":"COMMISSION_OVERDUE","message":"Your balance is too low ...","details":{"reason":"wallet_low","overdue_dzd":0,"oldest_due_date":null,"balance_dzd":0,"rides_left":0}}`. A driver mid-trip can finish it.

Driver (driver token, own wallet only; 401 no token, 404 `Driver profile` for a non-driver):
- `GET /drivers/wallet` -> `{"balance_dzd":593.75,"rides_left":19,"blocked":false,"blocked_reason":null,"pending_topup_dzd":0}` (`blocked_reason` is `"wallet_low"` when blocked).
- `GET /drivers/wallet/ledger?cursor=&limit=30` (limit 1..100) -> `{"data":[{"id":"...","kind":"ride_fee","amount_dzd":-31.25,"created_at":"...","label_key":"wallet.ride_fee"}],"next_cursor":null|"..."}`. `kind` = `topup|ride_fee|refund|adjustment`, `label_key` = `wallet.topup|wallet.ride_fee|wallet.refund|wallet.adjustment`.
- `GET /drivers/wallet/packages` -> `{"data":[{"id":"pack_20","price_dzd":625,"rides":20},{"id":"pack_40","price_dzd":1250,"rides":40},{"id":"pack_100","price_dzd":3125,"rides":100}],"custom_amount":{"min_dzd":100,"max_dzd":100000}}` (staff-editable suggestions).
- `GET /drivers/wallet/topup-instructions` -> `{"methods":[{"method":"baridimob","enabled":true,"rip":"0079...","holder":"...","copy_value":"...","requires_proof":true,"copy_text":"..."},{"method":"flexy","enabled":true,"number":"05...","holder":"...","copy_value":"...","requires_proof":true,"copy_text":"..."}],"steps":["wallet.step.pay_outside_app","wallet.step.note_your_name","wallet.step.photo_of_receipt","wallet.step.upload_with_receipt_number","wallet.step.wait_for_review"],"min_amount_dzd":100,"max_amount_dzd":100000}` (a disabled method has `enabled:false`).
- `POST /drivers/wallet/topups` (multipart/form-data, or JSON with a dev `proof_url`; `Idempotency-Key` honoured; rate limited) fields: `method` (`baridimob|flexy`), `package_id` and/or `amount_dzd` (<= 2 decimals, within min/max; a package fixes the amount), `reference` (operator receipt number, 4-40 chars), `proof` (file) -> `201 {"id":"...","method":"baridimob","amount_dzd":625,"package_id":"pack_20","reference":"REC-1","status":"pending","needs_info_question":null,"rejection_code":null,"rejection_reason":null,"has_proof":true,"created_at":"...","updated_at":"...","reviewed_at":null}`.
  Errors (`400/409`, `details.reason`): `bad_method`, `method_unavailable` (409), `bad_amount`, `bad_package`, `amount_mismatch`, `reference_required`, `bad_reference`, `proof_required`, `duplicate_reference` (409), `duplicate_proof` (409), `too_many_pending` (409); `429 RATE_LIMITED`.
- `GET /drivers/wallet/topups?page&page_size`, `GET /drivers/wallet/topups/{id}` (own only, 404 otherwise) - status `pending|approved|rejected|needs_info`.
- `POST /drivers/wallet/topups/{id}/respond` (multipart or JSON: `message` and/or new `proof`, optional `reference`) answers a `needs_info` question -> status back to `pending`.

Staff (admin token; permission model and audit identical to commission payments):
- `GET /admin/wallet/topups?status&method&driver_id&page&page_size` (`commissions.view`) -> page of `{...topup, driver_id, flags, proof_download_url, driver:{...}}` + `summary:{pending, needs_info, approved, rejected}`; `GET /admin/wallet/topups/{id}` adds `wallet`.
- `POST /admin/wallet/topups/{id}/approve | reject {reason_code, reason?, note?} | request-info {question}` (`commissions.review`, `Idempotency-Key`) -> `{"topup":{...},"wallet":{...},"driver_unblocked":true}`. Approve credits the ledger exactly once (second call 409 `already_reviewed`). Reject codes: `proof_unreadable|amount_mismatch|reference_not_found|wrong_recipient|duplicate_proof|suspected_fraud|other`.
- `GET /admin/wallet/packages` (`commissions.view`), `PUT /admin/wallet/packages {"packages":[{"id","price_dzd","rides"}]}` (`commissions.manage`, max 12, audited in `pricing_history` as `wallet_packages`).
- `GET /admin/wallet/drivers/{driverId}` (`commissions.view`) -> `{driver, wallet, data:[ledger lines], next_cursor}`; `POST /admin/wallet/drivers/{driverId}/adjustments {"kind":"adjustment|refund","amount_dzd":-50,"reason":"..."}` with `Idempotency-Key` (`commissions.manage`): signed, bounded, never below zero (nor below the fee of the trips in progress).
- Pricing: `PATCH /admin/config` (`pricing.edit`, audited in `pricing_history`) accepts `per_km_car_dzd`, `per_km_motorcycle_dzd` and `commission_flat_dzd` (0.01..1000, 2 decimals). New installs: 100.75 / 85.75 / 31.25. `base_fare_*`, `min_fare_*`, `service_fee_dzd` are unchanged.

**Never in a passenger/driver response:** `per_km_*`, `commission_flat_dzd`, `commission_rate` (config is admin-only: `GET /admin/config` is 403 for rider/driver tokens; estimates return fares only).
Notification types (push + in-app): `wallet_topup_approved`, `wallet_topup_rejected`, `wallet_topup_needs_info`, `wallet_low` (fewer than 3 rides left), `wallet_empty`; data carries `{wallet:true, topup_id?, ride_id?}`.

