# BUBU backend — security review notes (contracts v2 work, 2026-12-03)

Scope: findings noticed while implementing design/CONTRACTS_V2.md in `backend/server` (server.js, db.js, sms.js,
storage.js, deploy/nginx). This is not a full audit. Severity: **H** high · **M** medium · **L** low · **I** info.

## Fixed in this change

| # | Sev | Finding | Fix / evidence |
|---|---|---|---|
| F1 | H | **Delivery PIN was 4 digits from `Math.random()`** (non-CSPRNG, 10 000 values) | 6 digits from `crypto.randomInt(0, 1_000_000)`; scrypt hash; `pin_length` column (legacy rows stay 4 and keep verifying). test-pin.js |
| F2 | H | **OTP codes generated with `Math.random()`** | `crypto.randomInt(1000, 10000)` (`sendOtpCode`). Length unchanged (4) — the OTP contract was not changed. |
| F3 | H | **Synchronous scrypt (~50–60 ms) on the request path** (OTP send/verify, every parcel/goods/food create, PIN confirm): each call froze the whole server — an unauthenticated `send-otp` flood was a cheap DoS. Measured: probe `GET /restaurants` p99 **8.96 s** while parcels were being created | Async scrypt on the libuv pool (`pinHashAsync/pinVerifyAsync/otpVerifyAsync`); probe p99 now **6.1 ms** (load_test.md) |
| F4 | H | **Migrations swallowed errors** ("migration warning (non-fatal)") → server ran on a partial schema (found by test-migration-crash.js) | Each step in its own `BEGIN IMMEDIATE…COMMIT`; any error rolls back the step and propagates; `server.js` exits with `FATAL` instead of serving. test-migration-crash.js: 39/39 fault points refuse to start, 274/274 checks pass |
| F5 | M | PIN attempt counting with async verify could race (check-then-increment around an `await`) | The attempt is **reserved** with a conditional `UPDATE … WHERE attempts < max` *before* the await; 10 concurrent wrong guesses → exactly 5 counted, rest 409 (test-pin.js) |
| F6 | M | OTP "verified" marking with async verify could let one code verify twice | Conditional `UPDATE … WHERE verified_at IS NULL`; only the first success counts |
| F7 | M | PIN had no expiry and could be re-confirmed only by status check | `pin_expires_at` (config `delivery_pin_ttl_hours`, default 72 → 410 `PIN_EXPIRED`), `pin_used_at` + conditional update (double confirm impossible under a race), max attempts from config (`delivery_pin_max_attempts`), every attempt logged in `delivery_pin_events`; admin sees status, never the PIN |
| F8 | M | Re-showing the PIN to the owner required storing it recoverably | AES-256-GCM copy (`delivery_pin_enc`) with a key derived via HKDF from `PIN_ENC_KEY` (or `TOKEN_SECRET`); owner-only `GET …/pin` (driver, strangers **and staff** get 403), rate limited 30/10 min, each view logged; never returned through mesh relays or in notifications |
| F9 | M | Offline confirmations / mesh envelopes need origin authentication | ECDSA P-256 verification with `node:crypto` (DER or IEEE-P1363); one active key per user+device (rotation revokes); event ids reserved before processing (replay = `duplicate`); domain separation (`BUBU_MESH_V1|…` prefix) between mesh and confirmation signatures made with the same key; payloads are never stored |
| F10 | M | Mesh replay/poisoning: if *rejected* envelopes claimed `message_id` uniqueness, an attacker could pre-submit garbage with a victim's message_id | Uniqueness is a **partial** index on accepted rows only; dedup also by (originator, request_id, type); in-process in-flight set closes the check/insert window (concurrent identical syncs → 1 accepted, 1 duplicate, tested) |
| F11 | M | Device ids are visible over BLE → "device-id squatting" | Several users may register the same device_id; an envelope is attributed to the user whose key verifies it, so squatting gains nothing |
| F12 | M | Relaying for others without consent | Server enforces `mesh_relay_enabled` (default false) for any relay that is not the originator |
| F13 | M | SMS honesty: SOS must not claim SMS was sent | `SMS_PROVIDER=log` → `sms_contacts: not_configured` and **no `sendSms` call** (the log provider would have written location + phone numbers to the log); with a real provider the status is `queued`, never `sent` |
| F14 | M | Abuse of new endpoints | Per-user limits: SOS 10/10 min, PIN views 30/10 min, device keys 10/h, offline sync 30/10 min, mesh sync 60/10 min; batch caps 50; payload ≤ 8 KB; TTL ≤ 24 h; max_hops ≤ 5; clock-skew 5 min |
| F15 | L | Internal `sync_state` must not be client-controllable | Mesh-created rides/parcels pass `syncState` as an internal option, never from the request body |
| F16 | L | No graceful shutdown (DB never closed on SIGTERM) | SIGTERM/SIGINT handler closes the server and the DB |

## Not fixed (open)

| # | Sev | Finding | Recommendation |
|---|---|---|---|
| N1 | M | **New rate limits are in-memory, per process** — reset on restart, not shared across instances | Move to a shared store (Postgres/Redis) before running >1 instance |
| N2 | M | **Only `/api/v1/auth/` is rate limited at nginx** (`kherja_auth` 10 r/s/IP); no per-IP limit on other routes, and send-otp is limited per phone (5/h) but not per IP → SMS pumping across many numbers is possible once a paid SMS provider is wired | Add per-IP limits for send-otp and a global `limit_req` for `/api/v1/` |
| N3 | M | `POST /rides/:rideId/offers/:offerId/decline` (legacy negotiation): **any user with a driver profile may decline any passenger `offer`** on any ride, possibly pushing it back to `searching` | Restrict to drivers eligible for that ride. Left unchanged because the owner required the negotiation flows to stay exactly as they are |
| N4 | L | `PIN_ENC_KEY` falls back to `TOKEN_SECRET` (key reuse across purposes; rotating TOKEN_SECRET makes stored PIN copies unreadable → `PIN_NOT_RECOVERABLE`, verification unaffected) | Set a dedicated `PIN_ENC_KEY` in production |
| N5 | L | Phone numbers (PII) are written to logs by `sms.js` (`[sms-log] SMS to <phone>: <text>`, delivery lines) | Mask numbers in logs |
| N6 | L | Every 4xx `ApiError` is logged with a full stack trace (log volume, CPU; no secrets observed) | Log 4xx without stacks |
| N7 | L | No retention/purge for `mesh_events`, `delivery_pin_events`, `offline_delivery_confirmations` (rejected mesh envelopes are logged; bounded by the per-user limits) | Add a periodic purge (e.g. 90 days) |
| N8 | L | Offline confirmations judge PIN expiry at **sync** time (strict): a confirmation made offline before expiry but synced after it is `expired` | Product decision; documented in openapi |
| N9 | L | Mesh payloads are not end-to-end encrypted (contract v1: TLS on sync + signature; on-air relies on per-hop GATT encryption + minimal payload) | Documented limitation; add payload encryption to the server key in v2 |
| N10 | L | `POST /drivers/documents` still accepts a JSON `file_url` (any https URL) besides multipart uploads; the server never fetches it, but staff may open attacker-chosen links | Accept only storage-backed uploads in production |
| N11 | I | Legacy admins (role admin, no staff rows) implicitly get the new `safety.*` / `mesh.view` permissions (by design of the legacy model) | Migrate legacy admins to explicit permission rows |
| N12 | I | `synchronous=NORMAL` (WAL) can lose the last commits on power loss (never corrupts) | `SQLITE_SYNCHRONOUS=FULL` if required; production uses Postgres |

## Checked, no issue found

- Multipart uploads: size cap (`STORAGE_MAX_FILE_BYTES`), MIME allow-list **and** magic-byte sniffing (declared type must match), server-generated keys.
- `GET /documents/file/…` (auth `none`): requires a valid HMAC-presigned URL (`verifyLocalPresignedUrl`).
- PIN/OTP never logged; access log has no bodies, headers or query strings; 500s return a generic message.
- Every new admin route is permission-gated (`safety.view` / `safety.manage` / `mesh.view` / `config.view` / `pricing.edit`) and tested with restricted staff (403) and riders (403).
- Owner checks: SOS (owner only), mesh request state (originator only, 404 otherwise), emergency contacts (scoped by user), `ride_id`/`trip_id` on SOS must belong to the caller, offline confirmations only by the assigned driver, mesh `BOOKING_CONFIRM` only by the passenger (driver-signed → `invalid`), `DRIVER_ACK` never confirms a ride.

> **Update 2026-12-05:** N1-N7 and N10 are fixed, N4 in production; see `security_backend_v3.md` for status, evidence and new findings.
