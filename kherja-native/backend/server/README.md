# BUBU Backend Server — real implementation (V1)

Node.js 24, **zero npm dependencies** — only Node built-ins
(`node:http`, `node:sqlite` `DatabaseSync`, `node:crypto`).
No `npm install` needed. SQLite file `kherja.db` is created on first
run and seeded automatically.

## Run

```bash
cd ~/workspace/kherja-native/backend/server
node server.js            # listens on http://localhost:8080/api/v1
PORT=8080 node server.js  # explicit port
```

Health check: `curl http://localhost:8080/health`

Minimal admin client (same data as the apps): open
`http://localhost:8080/admin` and log in as `+213555000000` (demo OTP
`1234`). Source: `../admin/admin.html`; wiring notes for the hosted
`kherja-admin` dashboard: `../admin/README.md`.

## Environment variables

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `8080` | HTTP port |
| `KHERJA_DB` | `./kherja.db` | SQLite file path (only when `DB_DRIVER=sqlite`; ignored on Postgres) |
| `DB_DRIVER` | `sqlite` | **Phase 8.** Database driver: `sqlite` (local dev) or `postgres` (production). `NODE_ENV=production` refuses to start with anything but `postgres` — SQLite must never serve production traffic, and there is no silent fallback: `DB_DRIVER=postgres` with Postgres unreachable/unconfigured fails loudly at startup. See "PostgreSQL driver" below. |
| `DATABASE_URL` | *(unset)* | **Phase 8.** Postgres connection URL, e.g. `postgres://user:pass@127.0.0.1:5432/bubu`. Append `?sslmode=require` for managed Postgres that enforces TLS. Wins over the `PG*` parts below when both are set. |
| `PGDATABASE`, `PGHOST`, `PGPORT`, `PGUSER`, `PGPASSWORD` | *(unset)* | **Phase 8.** libpq-style Postgres connection parts (alternative to `DATABASE_URL`). `PGDATABASE` is required; `PGHOST` defaults to `127.0.0.1`, `PGPORT` to `5432`. |
| `TOKEN_SECRET` | `dev-secret-change-me-do-not-use-in-production` | HMAC secret for access tokens. **Set a real random secret in production — the server refuses to start when `NODE_ENV=production` and `TOKEN_SECRET` is unset.** |
| `DEMO_OTP` | `false` (since Phase 2) | Demo OTP is opt-in local-dev only: set `DEMO_OTP=true` explicitly and `POST /auth/phone/send-otp` returns `demo_otp: "1234"` and logs it. With the default (`false`/unset) the code is never returned and never logged. **Never enable it in production — wire a real SMS provider.** |
| `SMS_GATEWAY_SECRET` | *(unset)* | Shared secret the SMS gateway uses to submit offline requests (`X-SMS-Gateway-Secret` header). Unset = gateway intake disabled; logged-in users can still submit their own requests. |
| `CORS_ORIGINS` | *(unset = same-origin only)* | **Phase 4.** Comma-separated allow-list of origins that may call the API cross-origin (e.g. `https://app.kherja.dz,https://admin.kherja.dz`). Unset/empty = no cross-origin access: no `Access-Control-Allow-Origin` is ever sent and preflights get no CORS headers. The admin console is same-origin and needs no entry. |
| `OTP_PURGE_INTERVAL_MS` | `600000` (10 min) | **Phase 4.** How often the OTP cleanup job purges expired/spent OTP codes (see "OTP cleanup job" below). Tests use a short value to observe the purge. |
| `SMS_PROVIDER` | `log` | **Phase 5.** SMS provider: `log` (dev — nothing sent, console only; OTP codes never logged) or `http` (real provider, see "SMS provider" below). |
| `SMS_PROVIDER_KIND` | `generic` | **Phase 5.** `generic` (JSON POST with Bearer key), `twilio` or `vonage`. Only used when `SMS_PROVIDER=http`. |
| `SMS_PROVIDER_URL` | *(unset)* | **Phase 5.** Provider endpoint URL. Generic: your aggregator's send endpoint. Twilio/Vonage: optional override (defaults are Twilio's Messages endpoint / Vonage's SMS endpoint). |
| `SMS_API_KEY` | *(unset)* | **Phase 5.** Provider credential 1: generic = API key; Twilio = Account SID; Vonage = API key. Empty = provider NOT_CONFIGURED. |
| `SMS_API_SECRET` | *(unset)* | **Phase 5.** Provider credential 2: Twilio = Auth Token; Vonage = API secret. Unused by `generic`. |
| `SMS_SENDER_ID` | *(unset)* | **Phase 5.** Sender identity: generic = sender name (if the provider supports it); Twilio = your Twilio number; Vonage = sender ID/number. |
| `PAYMENTS_PROVIDER` | `manual` | **Phase 5.** Digital payments: `manual` (default — super_admin confirms after off-system verification; no real charge) or `http` (generic checkout API, see "Digital payments" below). |
| `PAYMENTS_PROVIDER_URL` | *(unset)* | **Phase 5.** Checkout endpoint of the payment provider/aggregator (e.g. Chargily Pay's checkout endpoint). Empty = provider NOT_CONFIGURED. |
| `PAYMENTS_API_KEY` | *(unset)* | **Phase 5.** Provider secret key (Chargily: secret key from Developers Corner). Empty = provider NOT_CONFIGURED. |
| `PAYMENTS_WEBHOOK_SECRET` | *(unset)* | **Phase 5.** Secret for verifying webhook signatures (HMAC-SHA256). While unset, `POST /payments/webhook` refuses everything with 503 — unsigned webhooks are never trusted. |
| `PAYMENTS_SUCCESS_URL`, `PAYMENTS_CANCEL_URL` | *(unset)* | **Phase 5.** Where the provider redirects the rider after paying / cancelling. Redirects only — never proof of payment. |
| `PUSH_PROVIDER` | `log` | **Phase 5.** Push provider: `log` (dev — console only), `fcm` (Firebase Cloud Messaging HTTP v1) or `apns` (Apple Push Notification service). |
| `PUSH_PROVIDER_IOS` | *(falls back to `PUSH_PROVIDER`)* | **Phase 7.** Provider for iOS devices (`apns` / `fcm` / `log`). iOS must use APNs while Android uses FCM; unknown values fall back to `log` for that platform. |
| `PUSH_PROVIDER_ANDROID` | *(falls back to `PUSH_PROVIDER`)* | **Phase 7.** Provider for Android devices (`fcm` / `apns` / `log`). Unknown values fall back to `log` for that platform. |
| `PUSH_RETRY_MAX_ATTEMPTS` | `3` | **Phase 7.** Max send attempts for transient push failures (clamped 1–10). |
| `PUSH_RETRY_BASE_DELAY_MS` | `200` | **Phase 7.** Base delay (ms) for exponential-backoff push retries (clamped 0–10000). |
| `FCM_OAUTH_URL` | `https://oauth2.googleapis.com/token` | **Phase 7.** Test/advanced override for the FCM OAuth token endpoint (tests point it at a local fake server). |
| `FCM_API_BASE_URL` | `https://fcm.googleapis.com` | **Phase 7.** Test/advanced override for the FCM HTTP v1 API base URL. |
| `APNS_BASE_URL` | *(real Apple endpoint by env)* | **Phase 7.** Test/advanced override for the APNs base URL (tests point it at a local cleartext HTTP/2 fake). |
| `STORAGE_PROVIDER` | `local` | **Phase 7.** Object storage for driver documents: `local` (dev — files under `STORAGE_LOCAL_DIR`, served via HMAC-signed `/api/v1/documents/file/...` URLs) or `s3` (S3-compatible, SigV4 presigned GET URLs). Unknown values = NOT_CONFIGURED. |
| `STORAGE_ENDPOINT`, `STORAGE_BUCKET`, `STORAGE_REGION`, `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY` | *(unset)* | **Phase 7.** Required for `STORAGE_PROVIDER=s3`. Missing any = NOT_CONFIGURED; document uploads fail with 503 `STORAGE_NOT_CONFIGURED`, never a fake success. |
| `STORAGE_PUBLIC_BASE_URL` | *(unset)* | **Phase 7.** Optional base URL for objects the operator made public. Leave unset for documents (private, presigned URLs only). |
| `STORAGE_LOCAL_DIR` | `./storage-data` | **Phase 7.** Local-provider root directory. |
| `STORAGE_LOCAL_SIGNING_SECRET` | *(random per process)* | **Phase 7.** HMAC secret for local presigned URLs. Unset = a random per-process secret (URLs stop working after a restart — fine for dev). Set a stable secret in production. |
| `STORAGE_MAX_FILE_BYTES` | `10485760` (10 MiB) | **Phase 7.** Max document upload size. Allowed types: JPEG, PNG, WebP, PDF (MIME + magic-byte verified; declared type must match sniffed content). |
| `FCM_SERVICE_ACCOUNT_PATH` | *(unset)* | **Phase 5.** Path to the Firebase service-account JSON (Console > Project settings > Service accounts > Generate new private key). Required for `PUSH_PROVIDER=fcm`. The file must live on the server, never in git. |
| `FCM_PROJECT_ID` | *(unset)* | **Phase 5.** Firebase project id (may be omitted if the service-account JSON has `project_id`). |
| `FCM_SERVER_KEY` | *(unset)* | **Phase 5.** Legacy FCM server key — **NOT supported**: Google shut the legacy FCM API down in 2024. Setting it alone returns NOT_SUPPORTED; use a service account instead. |
| `APNS_KEY_ID`, `APNS_TEAM_ID`, `APNS_BUNDLE_ID` | *(unset)* | **Phase 5.** APNs token-auth ids (10-char Key ID, 10-char Team ID, app bundle ID). Required for `PUSH_PROVIDER=apns`. |
| `APNS_KEY_PATH` | *(unset)* | **Phase 5.** Path to the `.p8` APNs auth key (downloadable ONCE from Apple Developer > Keys). Never commit it. |
| `APNS_ENVIRONMENT` | `production` | **Phase 5.** `production` (App Store builds) or `sandbox` (dev builds). |
| `MAPS_PROVIDER` | `haversine` | **Phase 5.** Distance provider: `haversine` (default — straight-line, no key) or `google` / `mapbox` (live routing, async-only — see "Maps" below). |
| `MAPS_API_KEY` | *(unset)* | **Phase 5.** Google Cloud API key (Directions API enabled) or Mapbox access token. Empty = live routing NOT_CONFIGURED (haversine fallback). |
| `BUBU_LLM_API_KEY` | *(unset)* | **Not set / not wired yet.** Reserved for a future hosted-LLM backend for BUBU (see "BUBU AI agent" below). Do not set it — nothing reads it today. |
| `BUBU_LLM_PROVIDER` | *(unset)* | **Not set / not wired yet.** Reserved provider name for the future LLM backend (e.g. `"claude"` for the Muse API). Do not set it — nothing reads it today. |

## Auth

Phone + OTP. Access tokens are HMAC-SHA256-signed opaque tokens
(`base64url(payload).base64url(HMAC)`), valid 15 minutes.
Refresh tokens are random opaque tokens, SHA-256-hashed in the DB,
valid 30 days, rotated on every `/auth/refresh`.

```bash
# 1. Send OTP (demo mode returns demo_otp)
curl -s -X POST http://localhost:8080/api/v1/auth/phone/send-otp \
  -H 'Content-Type: application/json' \
  -d '{"phone":"+213555123456","purpose":"login"}'

# 2. Verify OTP -> tokens
curl -s -X POST http://localhost:8080/api/v1/auth/phone/verify-otp \
  -H 'Content-Type: application/json' \
  -d '{"phone":"+213555123456","otp":"1234"}'

# 3. Use the token
curl -s http://localhost:8080/api/v1/users/me \
  -H 'Authorization: Bearer <access_token>'
```

OTP rules: 4 digits, 5-minute expiry, 5 attempts, max 5 sends per
phone per hour. Demo OTP `1234` only when `DEMO_OTP=true` is set
explicitly (default off since Phase 2). The OTP purpose is stored and
verified: a code sent for `login` cannot verify a `register` flow, etc.
Expired OTP codes are purged on send (see "OTP cleanup job" below).

**Suspended / banned / deleted accounts (Phase 4):** `send-otp` and
`verify-otp` (and `POST /auth/login`) refuse suspended/banned/deleted
accounts with 403 and a distinct code — `ACCOUNT_SUSPENDED`,
`ACCOUNT_BANNED` or `ACCOUNT_DELETED` — and issue no token. The OTP is
verified *before* the status check, so a wrong OTP still returns 401
and does not leak the account's status. Suspending or banning a user
(`PATCH /admin/users/:id`, `PATCH /admin/staff/:id/suspend`) revokes
**all** of that user's refresh tokens immediately (their access token
already dies within 15 min — `verifyAccessToken` rejects non-active
accounts). Reactivation restores normal login.

## PostgreSQL driver (Phase 8)

Production runs on PostgreSQL; local dev stays on SQLite. One synchronous
API (`db.prepare(...).get/.all/.run`, `db.exec`, `withTransaction`) works
on both engines, so no handler code changes between them.

- **Driver selection:** `DB_DRIVER=postgres|sqlite` (default `sqlite`).
  `NODE_ENV=production` + anything but `postgres` refuses to start, and
  `DB_DRIVER=postgres` with Postgres unreachable, wrong password, or no
  `DATABASE_URL`/`PGDATABASE` fails loudly at startup — never a silent
  SQLite fallback.
- **Zero dependencies:** no `pg` npm package. `pgwire.js` implements the
  PostgreSQL wire protocol (TCP/TLS, MD5 + SCRAM-SHA-256 auth, extended
  query protocol) with `node:net`/`node:tls`/`node:crypto` only.
  `pg-worker.js` runs the async client in a worker thread and the main
  thread drives it synchronously via `SharedArrayBuffer` + `Atomics.wait`
  (the same blocking shape SQLite already had). One connection,
  serialised; the claim race stays safe through atomic `UPDATE ... WHERE`
  + `changes`, exactly as on SQLite.
- **Normalisation to SQLite semantics:** `NUMERIC` → JS `Number`,
  `BOOLEAN` → `1`/`0`, `TIMESTAMPTZ` → ISO `Z` string, `?` → `$1…`,
  `rowid` → `ctid`, `LIKE` → `ILIKE`, `is_online = 1` → `= TRUE`,
  `BEGIN IMMEDIATE` → `BEGIN`, `PRAGMA` → no-op. Postgres errors are
  reworded SQLite-style (`UNIQUE constraint failed: ...`, SQLSTATE kept
  on `err.code`) because `server.js` matches on `UNIQUE` for 409s.
  Inside a transaction every statement is wrapped in a `SAVEPOINT`, so a
  caught error mid-transaction does not poison the rest of it (SQLite
  semantics; Postgres would abort the whole transaction). Session
  timezone is forced to UTC so `date(created_at)` never shifts a day.
- **Schema:** applied from `backend/migrations/postgres.sql` on every
  boot (all `IF NOT EXISTS`), plus `ADD COLUMN IF NOT EXISTS` for later
  columns — safe on fresh AND existing databases. Data moves from SQLite
  with `backend/scripts/migrate-sqlite-to-pg.js migrate` (schema + COPY +
  count verification). Keep `postgres.sql` in sync with `db.js` SCHEMA +
  `migrate()`; the drift check is in `PHASE8_WORKSTREAM_P1.md`.
- **Verification:** `node test-pg-driver.js` (48 checks: fresh/existing
  migration, round-trips, FK/UNIQUE/CHECK, idempotency, transactions,
  fail-closed guards) and the full suites against Postgres — see
  `PHASE8_WORKSTREAM_P1.md` for the exact commands and counts.
- **Limits (honest):** one connection, no pool (localhost round trips
  are sub-millisecond; same serialisation as SQLite). TLS `sslmode=require`
  is implemented but was only exercised against plain local Postgres here
  (no TLS endpoint on this VM). The response channel caps a single result
  set at 64 MiB (loud error, never truncation).

## Seed data (created on first run)

- Admin: `+213555000000` (role `super_admin` since Phase 3, name "KHERJA Admin")
- Rider Samira: `+213555123456`
- Driver Ahmed B.: `+213555987654`, rating 4.9, vehicle Toyota Corolla,
  plate `12345 112 16`, approved, all 5 documents approved
- Completed ride: Hay Hydra → Grande Poste, 850 DA, car
- Parcel: 450 DA, all 7 tracking stages, delivery PIN `4821`
- `platform_config`: car base 250 DA, per_km 100.75 DA, moto base 150 DA,
  per_km 85.75 DA (wallet V3), flat commission 31.25 DA per completed ride,
  legacy `commission_rate` 0.15 (no longer used for rides). The demo driver
  starts with a funded wallet (3125 DA = 100 rides).

Log in as any seeded user with the demo OTP `1234`
(`send-otp` then `verify-otp`).

## Price negotiation (inDrive-style)

```bash
# Passenger proposes 700 DA
curl -s -X POST http://localhost:8080/api/v1/rides \
  -H "Authorization: Bearer $RIDER" -H 'Content-Type: application/json' \
  -d '{"pickup":{"address_text":"Hay Hydra, Algiers"},"dropoff":{"address_text":"Grande Poste, Algiers"},"vehicle_type":"car","payment_method":"cash","proposed_fare":700}'
# -> status "offered"

# Driver counters 800 DA (as Ahmed, driver_id is his driver_profiles id)
curl -s -X POST http://localhost:8080/api/v1/rides/$RIDE/counter-offer \
  -H "Authorization: Bearer $DRIVER" -H 'Content-Type: application/json' \
  -d '{"counter_fare":800,"driver_id":"<ahmed-driver-profile-id>"}'
# -> status "counter_offered"

# Passenger accepts -> status "accepted", fare 800 DA
curl -s -X POST http://localhost:8080/api/v1/rides/$RIDE/offers/$OFFER/accept \
  -H "Authorization: Bearer $RIDER"

# List offers
curl -s http://localhost:8080/api/v1/rides/$RIDE/offers -H "Authorization: Bearer $RIDER"
```

Ride statuses include the negotiating states: `offered`,
`counter_offered`, `accepted`, then `matched`, `driver_en_route`,
`arrived`, `in_progress`, `completed`, `cancelled`.

## Goods delivery (includes food)

`POST /goods-deliveries` — categories: `food`, `parcel`, `clothes`,
`documents`. Food is a goods category; there is no restaurant/menu
feature.

```bash
curl -s -X POST http://localhost:8080/api/v1/goods-deliveries \
  -H "Authorization: Bearer $RIDER" -H 'Content-Type: application/json' \
  -d '{"category":"food","pickup_address":"Hay Hydra, Algiers","dropoff_address":"Grande Poste, Algiers","description":"Lunch order","weight_kg":1.5,"fare":500}'
# -> 201, delivery_pin returned ONLY at creation (sender only)
```

## BUBU Offline — SMS ride requests

A passenger without internet sends an SMS. The server stores the
request as `pending_sms` and **never** marks it confirmed/booked
until an online driver accepts it and a confirmation SMS is sent.

**SMS format (what the passenger texts):**

```
KHERJA <pickup> > <dropoff> <fare> DA
```

Example: `KHERJA Hay Hydra > Grande Poste 700 DA`

```bash
# Authenticated (phone must match the caller's account phone), or with the
# SMS gateway secret: -H 'X-SMS-Gateway-Secret: <SMS_GATEWAY_SECRET>'
curl -s -X POST http://localhost:8080/api/v1/offline-requests \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <access_token>' \
  -d '{"phone":"+213555123456","pickup":"Hay Hydra","dropoff":"Grande Poste","vehicle_type":"car","proposed_fare":700,"channel":"sms"}'
# -> 201 { status: "pending_sms", sms_text: "KHERJA Hay Hydra > Grande Poste 700 DA", ... }
# Unauthenticated intake is rejected (401).
```

**SMS gateway (Phase 5):** outbound SMS goes through the provider
interface in `sms.js` (`SMS_PROVIDER=log` by default — the confirmation
text is logged and stored on the row; `SMS_PROVIDER=http` sends it via
the configured provider). Inbound SMS (a passenger texting the BUBU
number) is not built yet — the endpoint accepts submissions from a
logged-in user or from a gateway presenting `SMS_GATEWAY_SECRET`.

## Privacy, terms, account deletion

- `GET /privacy?lang=ar|fr|en|dz` (or `Accept-Language`), default `ar`
  (`dz` falls back to Arabic content with `lang: "ar"`)
- `GET /terms?lang=ar|fr|en|dz`, default `ar` (same `dz` fallback)
- `DELETE /users/me` with body `{"otp":"1234"}` (OTP re-check):
  anonymises the user row (name/phone replaced, `deleted_at` set),
  revokes tokens, deletes addresses/devices/OTP codes, keeps
  anonymised financial records. Returns `200 {"deleted": true}`.
  `DELETE /auth/account` is an alias with the same behaviour.

## BUBU AI agent

`POST /bubu/chat` (auth required) — chat with BUBU, the shy BUBU
mascot-assistant. `GET /bubu/chat/history?limit=50` returns the user's own
chat history **oldest-first** (the most recent `limit` messages, max 200,
then ordered oldest-first for chat display). Both the user message and
BUBU's reply are stored in the `bubu_chats` table.

```bash
curl -s -X POST http://localhost:8080/api/v1/bubu/chat \
  -H "Authorization: Bearer $RIDER" -H 'Content-Type: application/json' \
  -d '{"message":"واش شحال من Hay Hydra ل Grande Poste؟"}'
# -> 200 { reply, language: "dz", intents: ["price_advice"], actions: [...], ticket_id: null, data: {...} }
```

**Request:** `message` (required, non-empty string, max 1000 chars),
optional `language` (`ar` | `dz` | `fr` | `en`), optional `ride_id` /
`parcel_id` (UUID) to point BUBU at a specific ride/parcel. Accepts an
`Idempotency-Key` header like other mutations.

**Response:** `{ reply, language, intents, actions, ticket_id, data }`.
`actions` are quick-action objects for the client to render as buttons:
`{type:"book_ride"}`, `{type:"negotiate", ride_id}`, `{type:"track_parcel",
parcel_id}`, `{type:"track_ride", ride_id}`, `{type:"offline_help"}`,
`{type:"support"}` — each with a `label` in the reply language. `data`
carries the structured facts behind the reply (e.g. `parcel_id` +
`current_stage` + `events`, or `ride_id` + `fair_min_dzd`/`fair_max_dzd` +
`suggested_fare_dzd`), or `null` when the reply needed no data.

**Rate limit (Phase 4):** 20 messages per user per minute. The 21st
returns **429** `{ code: "RATE_LIMITED", details: { retry_after_seconds } }`
— a real HTTP 429, not a 200 reply with a flag (that was the pre-Phase-4
behaviour; clients should treat 429 as "wait and retry").

**Language detection:** explicit `language` wins; otherwise BUBU detects
from the message — Arabic script → `ar`, Darija markers (واش/باش/شحال/
كيفاش/راني/بزاف/ديال…) → `dz` with Darija replies; otherwise French vs
English word scores decide `fr`/`en` (words shared by both languages, e.g.
`support`, are in neither list, so they cannot tip the score); on a tie or
no signal it falls back to the user's stored language, else `en`. Replies
are short, playful and shy, in the detected language; some end with "BUBU!".

**Intents (all answered with real DB reads, never invented data):**

| Intent | What BUBU does |
|---|---|
| `greeting` | Short hello in the detected language |
| `book_ride` | Car/motorcycle, Hay Hydra → Grande Poste reference fares: 850 DA car / 400 DA moto; final price is negotiated |
| `price_advice` / `negotiation` | Fair range 700–900 DA car / 350–450 DA moto for that route. If `ride_id` is given or the user has a latest `offered`/`counter_offered` ride, BUBU reads `ride_offers` and advises: accept when the driver's counter is inside the fair range, or counter with a specific number (midpoint, rounded to 50 DA) |
| `track_parcel` / `track_ride` | UUID from the message, `ride_id`/`parcel_id` params, or the user's latest parcel/ride. Parcel replies use the real 7-stage `current_stage` + `parcel_events`; ride replies use the real status + fare |
| `offline_help` | BUBU Offline: SMS format `KHERJA <pickup> > <dropoff> <fare> DA`, driver must be online, status `pending_sms`, **never booked before the SMS confirmation** |
| `payments` | Cash works now; digital is coming soon and no real charge happens |
| `goods_delivery` | Food / parcel / clothes / documents; delivery confirmed by PIN only, no scanning |
| `privacy` | Delete account via Settings (OTP re-check, anonymisation); privacy/terms in the app |
| `support_handoff` | When the message asks for a human / support / agent, or says BUBU cannot help: BUBU creates a **real** `support_tickets` row (category `other`, with the user's message) and returns its `ticket_id`, saying a human will reply |
| `fallback` | Short apology + a menu of what BUBU can do |

**Rule engine works offline — no API key.** BUBU is a rule-based engine
in `bubu.js`: no external LLM call, no network, no key. A hosted LLM can
later replace the rule engine behind the same endpoint — config env names
`BUBU_LLM_API_KEY` and `BUBU_LLM_PROVIDER` (e.g. `"claude"` for the Muse
API), with the rule engine kept as fallback. **`BUBU_LLM_*` are NOT set
and NOT wired yet**: nothing in the server reads them, and no LLM call
exists in the code.

## Idempotency & offline sync

- Mutations accept an `Idempotency-Key` header (client UUID). Keys are
  scoped to `(user, method, path)` — the same key value used by another
  user, method or path is a different key. Replays return the stored
  response with `Idempotency-Replayed: true`; the same key with a
  different body returns `409`.
- `POST /sync/queue` replays up to 100 queued operations
  (`{client_mutation_id, method, path, body, query?, multipart?}`) and
  returns one result per operation (`confirmed` / `conflict` / `failed`).
  `client_mutation_id` is validated per operation (a bad op fails alone,
  never the batch); records are scoped per user; an already-`confirmed`
  record short-circuits and replays its stored result without
  re-dispatching.
- `GET /sync/status/{clientMutationId}`, `GET /sync/records`.

## Security model (Phase 2)

- Ownership is enforced server-side on every read/mutation: rides,
  parcels, goods deliveries, trips, payments/receipts, ride offers and
  support tickets are visible only to their rider/sender, their assigned
  driver, or an admin (403 otherwise).
- Parcel/goods `delivered` can NEVER be set via a status/events endpoint —
  delivery is PIN-only (`POST /parcels/:id/confirm-delivery`,
  `POST /goods-deliveries/:id/confirm-delivery`, 4 digits, 5-attempt lock).
- Counter-offers derive `driver_id` only from the caller's own approved
  driver profile — the request body cannot name a driver.
- Multi-write flows (offer accept + trip creation, trip completion +
  payment, ledger posting, withdrawals, account deletion, BUBU ticket +
  chat rows) run inside a single SQLite transaction (`withTransaction`
  in `db.js`).
- Delivery PINs are stored as per-PIN random salt + SHA-256
  (`salt$hash`); legacy unsalted seed PINs still verify. **Residual risk:**
  salted SHA-256 is not bcrypt/scrypt/argon2 — it is fast to brute-force.
  A proper password-hashing function needs an npm dependency, which the
  zero-dependency policy forbids adding silently. If a dependency is ever
  allowed, replace `pinHash`/`pinVerify` in `db.js` with bcrypt and re-hash
  PINs on next confirm. PINs are 4-digit and additionally protected by
  the 5-attempt lockout.
- Malformed bearer tokens return 401, never 500.

## Goods lifecycle (Phase 2)

`created -> searching -> matched` (admin assign) `-> picked_up ->
in_transit -> delivered` (PIN-only). Endpoints:
`POST /goods-deliveries/:id/assign` (admin),
`POST /goods-deliveries/:id/status` (assigned driver/admin),
`POST /goods-deliveries/:id/confirm-delivery` (PIN),
`POST /goods-deliveries/:id/cancel`. Goods deliveries can be paid for
like parcels (`reference_type: goods_delivery`) and appear in the ledger.

## Food ordering (Phase 9, 2026-12-01)

Food used to exist only as a `goods-deliveries` category. Restaurants, menus
and food orders are now a separate feature (tables `restaurants`,
`menu_items`, `food_orders`, `food_order_items` in `db.js`; seed: Pizza House
4.7★ 30 min — Margherita 460 DZD, Pepperoni 520 DZD, Coca Cola 120 DZD;
Burger King 4.6★ 25 min — Whopper 650 DZD, Chicken Burger 480 DZD, French
Fries 180 DZD, Coca Cola 120 DZD).

Lifecycle: `placed -> confirmed` (courier/driver accepts) `-> preparing ->
ready -> picked_up -> delivered` (PIN-only). `delivered` can never be set via
the status endpoint, and there is NO QR/barcode scan anywhere — delivery is
confirmed only with the 4-digit PIN via
`POST /food-orders/:id/confirm-delivery` (5 failed attempts lock the PIN,
same scrypt hashing + lazy re-hash as parcels/goods).

Endpoints: `GET /restaurants`, `GET /restaurants/:id` (with menu),
`GET /restaurants/:id/menu`, `POST /food-orders` (prices always come from the
server menu — client prices are ignored; total = items + flat
`food_delivery_fee_dzd` from `platform_config`, default 150 DZD, editable by
super_admin via `PATCH /admin/config`), `GET /food-orders`
(`scope=queue` = unassigned orders awaiting a courier, drivers/couriers
only), `GET /food-orders/:id`, `POST /food-orders/:id/accept` (approved +
online driver/courier only, atomic claim), `PATCH /food-orders/:id/status`,
`POST /food-orders/:id/confirm-delivery`, `POST /food-orders/:id/cancel`,
`GET /admin/food-orders` (permission `goods.view`). Payment is cash on
delivery for V1 — `POST /payments` does NOT accept `reference_type:
food_order` yet. `GET /admin/stats` also returns `food_orders_today`,
`total_food_orders` and `total_orders` (rides + parcels + goods + food).

## Courier role (Phase 9, 2026-12-01)

Board flow "Become a driver — Choose your role": `POST /drivers/register`
accepts `role: driver | courier` (default `driver`) and `vehicle.type: car |
motorcycle` (invalid type is now a 400, not a DB 500). A courier delivers
parcels and food only: they can never accept passenger rides
(`requireRideDriver` refuses them on offer accept, request accept and
offline-request accept), and `GET /drivers/requests` shows them parcels only
(food has its own queue: `GET /food-orders?scope=queue`). Couriers still need
the same 5 approved documents and the same manual admin approval before they
can go online. `PATCH /admin/users/:userId` accepts role `courier`.

## Driver approval — manual, locked until all documents verified

Unchanged in Phase 9, restated because the admin site depends on it:
`driver_profiles.approval_status` is `pending_documents -> under_review ->
approved | rejected` (plus `suspended`). Uploading the 5th document
(`driving_licence`, `vehicle_registration`, `insurance`, `national_id`,
`profile_photo`) moves a driver to `under_review`. An admin approves each
document individually
(`POST /admin/drivers/:driverId/documents/:documentId/review`), then approves
the driver (`POST /admin/drivers/:driverId/approve`) — the endpoint refuses
(409) unless ALL 5 documents are `approved`; there is no bulk auto-approve.
Reject needs a reason (`POST /admin/drivers/:driverId/reject`); the reason is
visible to the driver via `GET /drivers/approval-status` (`status`,
`missing_documents`, `rejection_reason`). `POST /drivers/online` refuses
(403) until `approved`, so a pending driver can never receive requests.

## Digital payments — completion path (Phase 2, provider interface Phase 5)

No payment provider is integrated by default, so no real charge ever happens.
A digital payment is recorded as `pending` and completes ONLY via
`POST /admin/payments/:paymentId/confirm`, where a super_admin confirms after
verifying the transfer off-system (optional `provider_reference`).
Cash completes via `POST /payments/:id/confirm-cash` (payer or assigned
driver only). With `PAYMENTS_PROVIDER=http` (Phase 5) a checkout is also
created with the provider and the signed webhook
`POST /payments/webhook` can complete the payment — see "External
services (Phase 5)" above.

## BUBU Offline (Phase 2)

Intake (`POST /offline-requests`) requires a logged-in user (phone must
match the account phone) or the SMS gateway secret, and is rate-limited
to 5/phone/hour. Lifecycle: `pending_sms -> dispatched` (admin
`POST /offline-requests/:id/dispatch`) `-> accepted/matched` (approved,
online driver `POST /offline-requests/:id/accept`, creates the ride +
trip and sets `ride_id`) or `expired` (admin expire, or auto-expire
after 30 minutes). A request is never a booking before a driver accepts.

## Roles & staff permissions (Phase 3)

Roles: `rider` | `driver` | `courier` (Phase 9: parcels/food only, never passenger rides) | `admin` | `super_admin`.

- **`super_admin`** bypasses every permission check. The seeded account
  `+213555000000` was migrated from `admin` to `super_admin` on first
  server start after Phase 3 (migration in `db.js`: only if that account
  exists and is currently `admin`; fresh databases seed it as
  `super_admin` directly). There is a last-super-admin guard: demoting,
  suspending or banning the last active `super_admin` returns `409`.
- **`admin` with no `staff_permissions` rows** is a *legacy full admin*:
  it keeps every admin power it had before Phase 3, **except** the
  super-admin-only powers below.
- **`admin` with rows in `staff_permissions`** is *restricted staff*:
  it may only do what its listed permissions allow. Staff accounts are
  created by a super_admin via `POST /admin/staff` (phone + full name +
  permission list) and log in with phone+OTP like everyone else — no
  password system was invented. Permissions are replaced via
  `PATCH /admin/staff/:id/permissions`, staff are suspended/reactivated
  via `PATCH /admin/staff/:id/suspend|reactivate` (suspended staff
  tokens are rejected with 401 until reactivated). `GET /admin/staff`
  lists staff with their permissions. All staff endpoints are
  super_admin-only.
- **Staff can never escalate**: no endpoint lets a non-super-admin change
  a role or a permission set — including their own (`PATCH /admin/users`
  role changes and staff suspensions require super_admin; staff
  endpoints require super_admin). Verified by tests (self-escalation
  attempts return 403).

### Super-admin-only powers (403 otherwise)

Changing pricing/commission/fees (`PATCH /admin/config` pricing fields),
managing staff (create, assign/revoke permissions, suspend/reactivate),
changing any user's role, demoting/promoting admins, confirming digital
payments (`POST /admin/payments/:id/confirm`), and deleting data. There
is currently no admin delete-data endpoint, so the delete power is
reserved, not wired to any route.

### Permission → route matrix

`super_admin` bypasses all checks; a legacy full admin passes all of
these; restricted staff need the listed permission.

| Route | Required permission |
|---|---|
| `GET /admin/stats` | `stats.view` |
| `GET /admin/users`, `GET /admin/users/:id` | `users.view` |
| `PATCH /admin/users/:id` (status of rider/driver) | `users.manage` |
| `PATCH /admin/users/:id` (any role change; suspend/ban staff) | super_admin |
| `GET /admin/drivers`, `GET /admin/drivers/:id/documents` | `drivers.view` |
| `POST /admin/drivers/:id/approve|reject`, `POST .../documents/:id/review` | `drivers.approve` |
| `GET /admin/rides` | `rides.view` |
| `GET /admin/parcels`, `POST /parcels/:id/assign` | `parcels.view` / `parcels.manage` |
| `GET /admin/goods-deliveries`, `POST /goods-deliveries/:id/assign` | `goods.view` / `goods.manage` |
| `GET /admin/finance`, `GET /admin/finance/transactions` | `finance.view` |
| `GET /admin/config` | `config.view` |
| `PATCH /admin/config` (non-pricing fields) | `config.edit` |
| `PATCH /admin/config` (pricing/commission/fees) | super_admin |
| `GET /admin/support-tickets` | `tickets.view` |
| `POST /admin/support-tickets/:id/reply` | `tickets.manage` |
| `GET /admin/offline-requests` | `offline.view` |
| `POST /offline-requests/:id/dispatch|expire` | `offline.manage` |
| `GET /admin/audit` | `audit.view` |
| `POST /admin/payments/:id/confirm` | super_admin |
| `POST /admin/staff`, `GET /admin/staff`, `PATCH /admin/staff/:id/permissions|suspend|reactivate` | super_admin |

Permissions defined but with no staff-usable route yet (reserved):
`rides.manage`, `finance.manage`, `payments.confirm` (payment confirm
is super_admin-only by design), `staff.manage` (staff management is
super_admin-only by design). All 22 permissions are enumerated in
`openapi.yaml` (`StaffPermission`) and in `PERMISSIONS` in `server.js`.

### Audit trail

Every admin/staff action is written to **both** `audit_log` and
`admin_actions` (the latter existed since V1 but was never written
before Phase 3). `GET /admin/audit` returns both (`data` = `audit_log`,
`admin_actions` = `admin_actions`, each paginated), filterable by
`action`, `admin_user_id` (alias `actor_id`) and `target_type`.

## Quality & security (Phase 4)

- **Suspended-login gap (Phase 3 carry-over) — fixed.** `send-otp`,
  `verify-otp` and `POST /auth/login` refuse suspended/banned/deleted
  accounts with 403 (`ACCOUNT_SUSPENDED` / `ACCOUNT_BANNED` /
  `ACCOUNT_DELETED`) and issue no token. Suspending/banning
  (`PATCH /admin/users/:id`, `PATCH /admin/staff/:id/suspend`) revokes
  all of the user's refresh tokens at once. Verified by
  `test-security.js` (suspended staff + suspended rider + banned rider).
- **Fare bounds (price tampering).** Client-proposed fares are bounded
  to 50%–300% of the server estimate for the same vehicle type and
  distance — ride `proposed_fare`, re-offers, counter-offers, goods
  `fare` and offline `proposed_fare` (400 otherwise). `fare_dzd`,
  `commission_rate` and `status` in request bodies are ignored:
  commission always comes from `platform_config`, the fare is the
  validated proposal or the server estimate. Payments still require
  `amount_dzd` to equal the reference fare/price exactly.
- **Free-text length caps.** Oversized strings are a 400, never
  silently truncated: `full_name` ≤ 100, ticket subject ≤ 200, ticket /
  reply message ≤ 5000, rating comment ≤ 500 (pre-existing), address
  text ≤ 500, pickup/dropoff text ≤ 500, description ≤ 1000,
  recipient name ≤ 100. SQL-injection strings (e.g. `' OR '1'='1`) are
  stored literally via parameterised SQL and match literally only;
  XSS payloads are returned only inside `application/json` bodies,
  never as HTML.
- **CORS allow-list + security headers.** Default: no cross-origin
  access. Only origins in `CORS_ORIGINS` receive
  `Access-Control-Allow-Origin` (preflights: 204 with ACAO for listed
  origins, 204 without it otherwise). Every response carries
  `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` and
  `Referrer-Policy: no-referrer`; `/admin` additionally sends a strict
  `Content-Security-Policy` (`default-src 'self'`, no objects, no
  framing). Error responses are always JSON `{ code, message, details,
  request_id }` — no stack traces, no HTML, no 500 on malformed input
  (fuzzed in `test-security.js`).
- **Rate limits (all 429 `RATE_LIMITED`).** OTP send 5/phone/hour,
  BUBU chat 20/user/min (now a real 429 — see above), offline intake
  5/phone/hour.
- **OTP cleanup job.** `purgeExpiredOtps()` runs at startup and every
  `OTP_PURGE_INTERVAL_MS` (default 10 min, unref'd timer): it deletes
  expired OTP codes and spent (verified) codes older than 1 h. This is
  what the privacy policy's retention section now states — the old text
  ("OTP codes are deleted after expiry (5 minutes)") over-claimed,
  because codes were only purged opportunistically on the next send.
  The Arabic §7 also no longer mentions passwords (BUBU has no
  passwords — only hashed OTP codes and PINs).
- **Tests.** `node test-security.js` — self-contained security battery
  (121 checks, runs its own server on :8091 against a copy DB, never
  the live DB). `node test-smoke.js` passes 145/145 on a copy DB
  (incl. 5 Phase 5 provider checks). `node test-providers.js` — provider
  unit tests, 37/37 (no server, no real keys).

## Admin endpoints (Phase 2)

`GET /admin/goods-deliveries`, `GET /admin/offline-requests`,
`GET /admin/drivers/:id/documents`,
`POST /admin/drivers/:id/documents/:documentId/review` (approve/reject
one document — the only way a document becomes approved; no bulk
auto-approve, and driver approval requires `under_review` + all 5
documents approved), `GET /admin/audit` (audit_log),
`POST /admin/payments/:id/confirm`. `GET /admin/finance` now returns
`net_dzd` (gross − commission) and its date filter works.

## Errors

Every error is `{ code, message, details, request_id }`:
`VALIDATION_ERROR` 400, `UNAUTHORIZED` 401, `FORBIDDEN` 403,
`ACCOUNT_SUSPENDED` / `ACCOUNT_BANNED` / `ACCOUNT_DELETED` 403
(suspended/banned/deleted accounts — no token issued),
`NOT_FOUND` 404, `CONFLICT` 409, `OTP_EXPIRED` 410,
`RATE_LIMITED` 429.

## External services (Phase 5)

Provider interfaces live in `sms.js`, `payments.js`, `push.js`, `maps.js`
(zero new dependencies). Every provider reads its env on each call and
returns a `NOT_CONFIGURED` result instead of sending when unconfigured —
nothing is ever sent with a fake or missing key. Defaults preserve the
pre-Phase-5 behaviour. `GET /health` reports each provider's name and
`configured` flag (never secrets). Full provider research, pricing notes
and the production deployment guide: `../PRODUCTION.md`. All provider
variables (empty by default) are in `.env.example`.

### SMS provider (`sms.js`)

`sendSms(phone, text, { sensitive })` — `SMS_PROVIDER=log` (default:
console only; `sensitive` messages such as OTP codes are logged as
"content redacted", never with the code) or `http` (generic JSON POST with
Bearer key, Twilio form POST with Basic auth, or Vonage form POST).
OTP delivery goes through it: with `SMS_PROVIDER=http` but missing
credentials, `send-otp` fails loudly with **503 `SMS_NOT_CONFIGURED`**
instead of storing an undeliverable code. Offline confirmation SMS
(intake + driver-accept) also go through it, best-effort (a missing
provider is logged, never fatal — the request stays `pending_sms`).
The HTTP call is fire-and-forget (the server's dispatch is synchronous):
`sendSms` returns `{ status: "queued" }` immediately and logs delivery
success/failure afterwards. **Inbound SMS is not built yet** (see
`../PRODUCTION.md` §5).

### Digital payments (`payments.js`)

`createPaymentIntent()` / `confirmPayment()` / `verifyWebhookSignature()`
(HMAC-SHA256, constant-time; accepts raw-hex, `sha256=<hex>`, or
`t=<unix>,v1=<hex>` signatures). With `PAYMENTS_PROVIDER=manual`
(default) nothing changes: digital payments are `pending` until a
super_admin confirms them. With `PAYMENTS_PROVIDER=http`, creating a
digital payment also creates a checkout with the provider (fire-and-
forget); `checkout_url` / `provider_reference` land on the payment row
(new `payments.checkout_url` column) and the client polls
`GET /payments/:id` for them.

**SATIM / CIB / EDAHABIA:** there is no direct public REST API a merchant
can call with just a key. The official route is a web-merchant contract
via your bank + GIE Monétique/CIBWEB (register at https://cibweb.dz/ —
needs registre de commerce + CNRC e-commerce code + business bank account
+ SATIM certification with test cards from SATIM's own pack). The fastest
real route for a small merchant is an aggregator on SATIM such as
**Chargily Pay** (https://pay.chargily.net/ — test mode first, public +
secret keys from Developers Corner, webhook URL registered in the
dashboard) or DzWallet (https://dzwallet.app/api-documentation). Set
`PAYMENTS_PROVIDER_URL` to the aggregator's checkout endpoint and
`PAYMENTS_API_KEY` to its secret key. No test card numbers are reproduced
in this repo — use only the provider's own test cards.

**Webhook — `POST /payments/webhook` (unauthenticated, signature IS the
auth):** refuses everything with **503 `WEBHOOK_NOT_CONFIGURED`** while
`PAYMENTS_WEBHOOK_SECRET` is unset; **401 `INVALID_WEBHOOK_SIGNATURE`**
on a bad signature; a `paid` status for a known `provider_reference`
marks the digital payment `paid` and posts the ledger (replays are
acknowledged with `already_paid: true`). **Phase 7:** statuses are
classified into paid / failed / pending / refunded. A `failed` status
marks a pending payment `failed` (no ledger, audited as
`payment_failed_via_webhook`); a `pending` status changes nothing
(`still_pending: true`); a `refunded` status after paid posts a ledger
reversal in one transaction so the payment nets to zero (payer +amount
`refund`, driver −net, driver +commission), while a refunded status
while pending just marks it `refunded` with no ledger. Refunded/failed
payments are terminal — a late `paid` event never flips them back
(`already_refunded: true` / `already_failed: true`). A redirect to a
success URL is never proof of payment.

### Push notifications (`push.js`)

`sendPush(deviceToken, platform, { title, body, data })` — always resolves,
never throws. `PUSH_PROVIDER=log` (default: console only) or `fcm`
(Firebase HTTP v1: service-account JSON → RS256 JWT → OAuth2 token →
`messages:send`; sending is free) or `apns` (token-based auth: ES256 JWT
from the `.p8` key over HTTP/2 via `node:http2`). The legacy FCM server
key is **not** supported (Google shut it down in 2024) — setting only
`FCM_SERVER_KEY` returns `NOT_SUPPORTED`. `notify()` (in-app notification)
also attempts a push, deferred past the DB transaction; a dead token
(APNs 410 / FCM UNREGISTERED) is deleted from `push_devices`.

**Phase 7 — per-platform routing:** the provider is chosen per device
platform — `PUSH_PROVIDER_IOS` (default APNs) for iOS, `PUSH_PROVIDER_ANDROID`
(default FCM) for Android, falling back to the legacy `PUSH_PROVIDER`;
unknown values fall back to `log` for that platform. Transient failures
(network, timeout, HTTP 429/5xx) are retried with exponential backoff
(`PUSH_RETRY_MAX_ATTEMPTS`, default 3; `PUSH_RETRY_BASE_DELAY_MS`,
default 200); permanent failures are never retried. A successful delivery
bumps `push_devices.updated_at` (`markDeviceSeen`), which
`POST /admin/push-devices/cleanup` (requires `config.edit`,
`max_age_days` default 180) uses to delete stale tokens. Clients
deregister on logout via `DELETE /notifications/devices` (server-side
only — client calls are a follow-up). `GET /health` reports per-platform
providers under `providers.push.ios` / `.android`.

### Maps (`maps.js`)

`routeDistance(origin, destination)` (sync) and `routeDistanceAsync()`.
Default `haversine`: straight-line distance, duration at 22 km/h.
`google` (Directions API) / `mapbox` (Directions v5) need `MAPS_API_KEY`.
**Phase 7: the fare handlers are async and call `routeDistanceForFare()`**,
so a live provider now takes effect on fares (estimate, ride/parcel
creation, goods deliveries); any provider failure falls back to haversine
with a logged warning and never blocks a booking. Negotiation re-offers,
offline intake/accept and driver distance display still use the sync
path and are untouched.

### Object storage (`storage.js`)

**Phase 7.** Driver documents are stored as objects, not `local://`
placeholders. `POST /drivers/documents` with a real multipart file
validates the upload (allowed MIME: JPEG/PNG/WebP/PDF, magic-byte sniff
must match the declared Content-Type, max `STORAGE_MAX_FILE_BYTES`),
builds a namespaced key `documents/<driverId>/<type>/<uuid>.<ext>`
(extension from sniffed content, never the raw filename) and `PUT`s it
via the configured provider: `local` (files under `STORAGE_LOCAL_DIR`)
or `s3` (S3-compatible, SigV4-signed requests). The document row stores
`storage_key`, `content_type`, `size_bytes`, `storage_provider`; reads
return a **fresh** short-lived presigned `download_url` (900 s) via
`GET /drivers/documents`, `GET /admin/drivers/:id/documents` and the
upload response (`download_expires_in: 900`). Re-upload best-effort
deletes the previous object. The JSON-body `file_url` (https?://) path
is kept — the smoke tests and both mobile clients depend on it. Legacy
`local://` / `seed://` rows return `download_url: null`.

`GET /documents/file/<key>?exp=&sig=` serves a download with no bearer
token — the HMAC signature IS the authentication
(`verifyLocalPresignedUrl`; expired/tampered signatures are rejected,
keys are shape-validated first so arbitrary keys are never served).
Local provider serves the raw bytes (`Content-Type` sniffed from
content, `Content-Disposition: inline`); S3 302-redirects to a presigned
URL. Missing storage config is a hard error: `503 STORAGE_NOT_CONFIGURED`
(`requireStorage()`); validation → 400, missing object → 404, upstream
failure → 502. `GET /health` reports `storage` status (never secrets).
Idempotent replays of a document upload re-issue a fresh presigned URL
(only the storage key is stored in the idempotency record). **Live cloud
verification is BLOCKED pending user credentials: no real S3 account
exists** — the client is verified against a local stub S3 endpoint in
`test-storage.js` (51/51).

### Tests (Phase 5)

- `node test-providers.js` — 37 checks, no server needed: SMS generic/
  Twilio/Vonage (incl. NOT_CONFIGURED), payment intent + webhook
  signatures, push log/FCM/APNs unconfigured paths, maps haversine +
  Google/Mapbox parsing against a local fake server. **37/37 PASS.**
- `node test-smoke.js` — 145 checks (140 + 5 new Phase 5 checks: health
  provider status, manual digital payment still 201 pending with
  `checkout_url: null`, webhook 503 without secret, offline intake via
  the SMS interface, estimate via the maps interface). **145/145 PASS**
  on a copy DB.
- `node test-security.js` — **121/121 PASS** (unchanged).
- Webhook end-to-end (scratch server + `PAYMENTS_WEBHOOK_SECRET`, test
  setup only): bad signature → 401, good signature → 200 `received:
  true`, payment `paid`, replay → `already_paid: true`. **ALL PASS.**

## What is still a placeholder

- **SMS gateway (inbound)** — outbound OTP/offline SMS go through the
  provider interface (`sms.js`); inbound SMS (passengers texting the
  BUBU number) still needs a receiving number + inbound webhook.
  Outbound delivery is fire-and-forget: the OTP endpoint cannot confirm
  an async HTTP delivery synchronously.
- **Maps / ETA** — distance is straight-line (haversine) by default;
  live routing (Google/Mapbox) now takes effect on the async fare path
  when `MAPS_PROVIDER` + `MAPS_API_KEY` are set (see "Maps" above), with
  haversine fallback on any provider failure. No real key exists yet, so
  live routing is unverified against the real APIs.
- **Digital payments** — `method: digital` is recorded as `pending`
  with `provider_reference: null` under the default manual provider;
  **no real charge happens**. A digital payment completes via manual admin
  confirmation (`POST /admin/payments/:id/confirm`) or, with
  `PAYMENTS_PROVIDER=http`, via the signed webhook. Cash is the working
  method. Wire a licensed Algerian provider (SATIM direct or an
  aggregator such as Chargily Pay) before offering digital payments.
- **Push notifications** — device tokens are stored; no APNs/FCM push is
  sent until `PUSH_PROVIDER` + credentials are configured. In-app
  notifications work.
- **Document files** — uploads are stored in object storage (`local`
  provider by default; S3 when configured) with signed download URLs.
  Live S3 verification is still blocked (no real S3 account).

## Files

| File | What it is |
|---|---|
| `server.js` | HTTP server + all routes (auth, users, rides/offers, trips, drivers, parcels, goods, payments, ratings, notifications, support, admin, sync, offline, legal, BUBU) |
| `bubu.js` | BUBU AI agent — rule-based, offline reply engine (language detection, intents, real DB reads, support handoff) |
| `db.js` | SQLite schema (all tables, incl. `bubu_chats`), seed data, helpers |
| `legal.js` | Privacy policy + terms text (AR/FR/EN) |
| `sms.js` | **Phase 5.** SMS provider interface (`sendSms`): `log` + generic/Twilio/Vonage HTTP providers |
| `payments.js` | **Phase 5.** Digital-payments provider interface: `manual` + generic HTTP checkout, webhook HMAC verification |
| `push.js` | **Phase 5.** Push provider interface (`sendPush`): `log` + FCM HTTP v1 + APNs (ES256/.p8 over HTTP/2) |
| `storage.js` | **Phase 7.** Object-storage client (`local` + S3 SigV4): validation, namespaced keys, presigned URLs, HMAC-signed local downloads |
| `maps.js` | **Phase 5.** Distance/ETA provider interface: `haversine` + Google/Mapbox live routing (async) |
| `test-storage.js` | **Phase 7.** Storage tests (51 checks: stub S3 + local provider, validation, presigned URLs) |
| `test-push.js` | **Phase 7.** Push tests (43 checks: per-platform routing, retry, dead tokens, lifecycle, E2E) |
| `test-wallet.js` | **Wallet V3.** 139 checks: flat deduction exactly once, idempotent retry / concurrent completions, 31.25 allowed / 31.24 blocked, cancel never charges, top-up flow + review + authz, per-km rates never leaked, migration |
| `test-pricing.js` | **Phase 7.** Pricing / maps-fare tests (55 checks: server-authoritative fares, live-routing probe) |
| `test-payments.js` | **Phase 7.** Payment-webhook tests (24 checks: paid/failed/pending/refunded, idempotency, signatures) |
| `.env.example` | **Phase 5.** Every env var, all values EMPTY, with where-to-get-each-one comments |
| `test-providers.js` | **Phase 5.** Provider unit tests (37 checks, fake local HTTP server, no real keys) |
| `test-smoke.js` | Smoke + regression suite (145 checks, incl. 5 Phase 5 checks) |
| `test-security.js` | Security battery (121 checks) |
| `gemini.js`, `sched.js`, `ai.js` | **BUBU AI.** Gemini client interface (real REST client NOT VERIFIED + deterministic double), scheduled rides / routines / night dispatch / proactive notifications, AI conversations + function registry. Contract: `design/AI_CONTRACT_V1.md`. Env: `GEMINI_API_KEY`, `GEMINI_MODEL` (default `gemini-2.5-flash`, NOT VERIFIED), `AI_DAILY_CALL_CAP`, `AI_MSG_PER_MIN`, `AI_RETENTION_DAYS`, `AI_NIGHT_DISPATCH_HOUR`, `AI_URGENT_HOURS`, `AI_PROACTIVE_DAILY_CAP`; test-only `AI_PROVIDER=double` (refused in production), `AI_DOUBLE_SCRIPT`, `AI_TEST_CLOCK` |
| `test-ai-{conversation,booking,routine,night,notifications,security}.js` | **BUBU AI.** 209 checks, each suite starts its own server + scratch DB with the Gemini double (no real network): `node test-ai-booking.js` |
| `package.json` | No dependencies; `npm start` / `npm test` |
| `kherja.db` | SQLite database file (created on first run; do not commit secrets in it) |

## Driver wallet V3 (2026-12-15) - prepaid balance, flat commission per ride

Owner decisions: `design/WALLET_V3.md`. Code: `wallet.js` (pure functions over the db handle), routes in `server.js`
("Driver wallet V3"), tests `test-wallet.js`, migration `db.js` (`walletV3Pricing`, schema_migrations marker `wallet-v3-per-km-2026-12-15`).

- **Rules.** Passengers pay the driver in cash. A COMPLETED ride deducts the flat commission (`platform_config.commission_flat_dzd`, default 31.25 DA, car and
  motorcycle) from the driver's prepaid balance **in the same transaction that completes the ride** (`POST /trips/:id/status` -> `completed`). One deduction per ride id, ever
  (`driver_wallet_ledger.idempotency_key = 'ride_fee:<ride id>'` is UNIQUE, so a retry, a double completion or concurrent completions cannot charge twice). A cancelled ride is never charged.
  The percentage `commission_rate`, `commission_accruals` and the weekly settlement are NOT used for rides any more (tables and data are kept; the legacy engine still guards the switched-off parcel/goods/food paths and couriers).
- **Money** is stored as integer hundredths of a dinar (`amount_cents`), so 31.25 DA is exact. Balance = `SUM(driver_wallet_ledger.amount_cents)`. Kinds: `topup`, `ride_fee`, `refund`, `adjustment`.
- **Block rule (computed on every read, never a stored flag).** Balance below the flat commission => the driver cannot go online (`POST /drivers/online`), cannot counter-offer / open a negotiation thread / accept a request, gets an empty
  `GET /drivers/requests` (`commission_blocked: true, blocked_reason: "wallet_low"`) and no night-dispatch proposals. Balance exactly 31.25 is allowed, 31.24 is blocked. The error is the EXISTING blocked shape so the apps' handling keeps working:
  `403 {"code":"COMMISSION_OVERDUE","details":{"reason":"wallet_low","overdue_dzd":0,"oldest_due_date":null,"balance_dzd":12.5,"rides_left":0}}` (`details.reason = "wallet_low"` is the new machine sub-code; no new top-level code).
  When accepting / confirming a ride the fee of rides the driver is ALREADY carrying (active trips) is reserved first, so overlapping trips can never drive the balance negative. A driver already mid-trip can always finish it.
  After the deduction, a driver who can no longer cover a ride is taken offline. Approving a top-up unblocks automatically. Tester accounts (`is_tester`) are exempt, like they are from accruals.
- **The flat amount is never a field** of any driver/passenger response. The wallet returns `balance_dzd` and `rides_left = floor(balance / flat)`.
- **Per-km fares.** `per_km_car_dzd = 100.75`, `per_km_motorcycle_dzd = 85.75` (new installs; an existing DB is migrated once, only a value still equal to the old default 40, with `pricing_history` rows). They are edited with
  `PATCH /admin/config` (permission `pricing.edit`, audited) and are NEVER returned by a passenger/driver endpoint (`test-wallet.js` scans estimate, ride, offers, queue, profile, capabilities, wallet, notifications and both assistants).
  Formula unchanged: `max(min_fare, base_fare + per_km * km) + service_fee`; negotiation unchanged. `base_fare`, `min_fare`, `service_fee` are untouched (open question for the owner).
- **Top-ups** (BaridiMob RIP / Flexy number from the SAME admin payment-info as the commission V2 flow, `PATCH /admin/commissions/payment-info`): multipart proof file (same storage validation, SHA-256 duplicate detection, receipt number, rate limit), staff review
  (approve / reject with reason code / needs_info). Approving writes the ledger credit exactly once (`topup:<id>` key + conditional status flip, one transaction).
- **Notifications** (proactive service, high priority): `wallet_topup_approved`, `wallet_topup_rejected`, `wallet_topup_needs_info`, `wallet_low` (fell below 3 rides), `wallet_empty` (cannot cover a ride). None states the per-ride amount.
- **Env (all optional):** `WALLET_TOPUP_MIN_DZD` (100), `WALLET_TOPUP_MAX_DZD` (100000), `WALLET_MAX_OPEN_TOPUPS` (3), `WALLET_SUBMIT_PER_HOUR` (10), `WALLET_ADJUST_MAX_DZD` (100000).

Driver routes (driver token; a driver only ever sees his own wallet): `GET /drivers/wallet`, `GET /drivers/wallet/ledger?cursor&limit`, `GET /drivers/wallet/packages`, `GET /drivers/wallet/topup-instructions`,
`POST /drivers/wallet/topups` (multipart or JSON, `Idempotency-Key`), `GET /drivers/wallet/topups`, `GET /drivers/wallet/topups/:id`, `POST /drivers/wallet/topups/:id/respond` (answer a needs_info question).
Staff routes: `GET /admin/wallet/topups` and `/:id` (`commissions.view`), `POST /admin/wallet/topups/:id/approve|reject|request-info` (`commissions.review`), `GET|PUT /admin/wallet/packages` (view / `commissions.manage`),
`GET /admin/wallet/drivers/:driverId` (`commissions.view`), `POST /admin/wallet/drivers/:driverId/adjustments` (`commissions.manage`, needs `Idempotency-Key`). Full contract: `design/CONTRACTS_V2.md` section 8 and `openapi.yaml`.
