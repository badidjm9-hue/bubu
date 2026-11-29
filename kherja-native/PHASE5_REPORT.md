# KHERJA — Phase 5 Report: External Services (backend) (2026-11-29)

Phase 1 report: [PHASE1_AUDIT_REPORT.md](sandbox://workspace/kherja-native/PHASE1_AUDIT_REPORT.md)
Phase 2 report: [PHASE2_REPORT.md](sandbox://workspace/kherja-native/PHASE2_REPORT.md)
Phase 3 report: [PHASE3_REPORT.md](sandbox://workspace/kherja-native/PHASE3_REPORT.md)
Phase 4 report: [PHASE4_REPORT.md](sandbox://workspace/kherja-native/PHASE4_REPORT.md)

Scope was backend only (`backend/server/`, `backend/openapi.yaml`,
`backend/README.md`, `backend/PRODUCTION.md`). `ios/`, `android/` and
`backend/admin/` were NOT touched. No files deleted, no QR/scan code added.
Zero new npm dependencies — the server is still Node built-ins only.
No real account or key exists for any provider: **no external service is
live and none is claimed to work.**

## 1. Research (Algeria-specific, 2026-11-29)

Full tables with signup URLs and pricing notes are in
`backend/PRODUCTION.md` §1. Headline findings:

| Area | Realistic options | Verdict |
|---|---|---|
| SMS/OTP | Twilio (~$0.2575/SMS to Algeria, verified on Twilio's own pricing page), Vonage Verify ($0.06084/successful verification + channel rates, verified), Mobilis B-SMS / Djezzy / Ooredoo business SMS (local, ~5–8 DZD/SMS per third-party comparisons — **unverified**, no public self-serve API docs found), local aggregators (eliteSMS, NOTIF+, Africala, D7, SMS.to — pricing **unverified**) | Start with Twilio (fastest working OTP), switch to a local operator/aggregator at volume (10x cheaper per SMS). |
| Payments | SATIM direct via bank + CIBWEB (50,000 DA joining, 10 DA/≤5,000 DA then 0.7% capped 300 DA, yearly fee — from bank-published schedules via third-party guides), Chargily Pay (no setup/monthly fee, test mode free, secret key + HMAC webhook), DzWallet, SofizPay/Slick-Pay/PayPart/Guiddini (**unverified** pricing) | Fastest real route is Chargily Pay (or DzWallet) on SATIM; direct SATIM is cheapest at volume but needs RC + CNRC e-commerce code + certification. Law 18-05 requires a `.com.dz` site hosted in Algeria. |
| Push | FCM HTTP v1 (free sending; service-account JSON; legacy server key shut down 2024 — not supported), APNs token auth (.p8 key, Key ID + Team ID + bundle ID; APNs itself free, Apple Developer membership is the cost) | Both implemented for real (RS256 JWT/OAuth for FCM, ES256 JWT over HTTP/2 for APNs). |
| Maps | Google Maps Directions/Routes ($5/1,000 after 10k free/mo, verified), Mapbox Directions ($2/1,000 after 100k free/mo, verified), OSRM self-hosted (free software; Algeria routing quality **unverified**) | Both Google and Mapbox parsers implemented (async only — see §3). |
| Hosting + Postgres | Render (web $7/mo + Postgres ~$6/mo), Fly.io (machine ~$2–4/mo + managed Postgres $4/mo dev / $38/mo basic), Railway (Hobby $5 / Pro $20 + metered compute/DB; Oct 2026 env-var incident — rotate any secret ever stored there), VPS ≈ €4/mo flat | Recommend Render for the simplest predictable bill. |

## 2. Code — provider interfaces (`backend/server/`)

New files (all zero-dep, config read from env on every call, no secrets
ever logged):

- **`sms.js`** — `sendSms(phone, text, { sensitive })` + `getSmsConfig()`.
  Providers: `log` (default; sensitive text such as OTP codes is logged as
  "content redacted", never with the code) and `http` with kinds
  `generic` (JSON POST, Bearer), `twilio` (form POST, Basic, SID/token/
  From number), `vonage` (form POST, api_key/api_secret/from). HTTP
  delivery is fire-and-forget (dispatch is synchronous): returns
  `{ status: "queued" }` immediately, logs success/failure after. Missing
  credentials → `{ code: "NOT_CONFIGURED" }`, never a send attempt.
- **`payments.js`** — `createPaymentIntent()` / `confirmPayment()` /
  `verifyWebhookSignature()` (constant-time HMAC-SHA256; accepts raw hex,
  `sha256=<hex>`, or `t=<unix>,v1=<hex>`). Providers: `manual` (default)
  and `http` (generic checkout POST, expects `checkout_url` +
  `provider_reference`). SATIM has no direct public REST key — the
  generic provider fits an aggregator (Chargily/DzWallet); the SATIM
  direct steps are documented in the README, with no test cards
  reproduced (use only the provider's own certification pack).
- **`push.js`** — `sendPush(token, platform, { title, body, data })`,
  always resolves, never throws. Providers: `log` (default), `fcm`
  (HTTP v1: RS256 JWT → OAuth2 token → `messages:send`, implemented with
  `node:crypto`), `apns` (ES256 JWT from the `.p8` key over `node:http2`;
  DER→JOSE conversion implemented by hand). Legacy FCM server key returns
  `NOT_SUPPORTED` (Google shut that API down in 2024).
- **`maps.js`** — `haversineKm()`, `routeDistance()` (sync),
  `routeDistanceAsync()`. Providers: `haversine` (default) and
  `google` / `mapbox` (live routing, async only — the sync fare path
  falls back to haversine with one warning; any provider failure falls
  back to haversine, never throws).

Wiring in `server.js` (defaults = pre-Phase-5 behaviour):
- OTP delivery via `sms.sendSms` (sensitive → redacted log). With
  `SMS_PROVIDER=http` but unconfigured, `send-otp` now fails loudly
  with **503 `SMS_NOT_CONFIGURED`** instead of storing an undeliverable
  code (verified live, §5). `DEMO_OTP=true` still logs/returns the demo
  code exactly as before.
- Offline confirmation SMS (intake + driver-accept) via `sms.sendSms`,
  best-effort (NOT_CONFIGURED is logged, never fatal; status stays
  `pending_sms`).
- `notify()` also attempts a push, deferred with `setImmediate` so it
  only runs after the surrounding DB transaction commits/rolls back; a
  dead token (APNs 410 / FCM UNREGISTERED) is deleted from `push_devices`.
- Rides/parcels/goods estimate + create distance via
  `maps.routeDistance()` (haversine values, unchanged numbers — the
  Hay Hydra → Grande Poste estimate is still 3.0 km).
- `POST /payments` (digital): fire-and-forget `createPaymentIntent`;
  on success the row gets `provider_reference` + `checkout_url` (new
  `payments.checkout_url` column, added by a safe `ALTER TABLE`
  migration in `db.js`; `paymentOut` + OpenAPI `Payment` schema updated).
  The client polls `GET /payments/:id` for the checkout URL.
- **New route `POST /payments/webhook`** (auth `none` — the signature IS
  the auth): 503 `WEBHOOK_NOT_CONFIGURED` while
  `PAYMENTS_WEBHOOK_SECRET` is unset; 401 on a bad signature; a `paid`
  status for a known `provider_reference` marks the digital payment
  `paid` + posts the ledger + audits it; replays return
  `already_paid: true`. Raw body is preserved in `ctx.rawBody` for the
  HMAC. Spec updated (112 ops / 96 paths, `verify-spec.py` 0 diffs).
- `GET /health` now also returns `providers: { sms, payments, push,
  maps }` (names + `configured` flags, never secrets); startup logs a
  one-line provider summary.

Env vars: all added to `backend/server/.env.example` (every value EMPTY,
with where-to-get-each-one comments) and documented in
`backend/server/README.md` (SMS/Payments/Push/Maps sections + webhook +
test results). No fake keys, no invented credentials anywhere.

## 3. Production (`backend/PRODUCTION.md`, new)

Exact deployment steps (Node 24, env incl. `TOKEN_SECRET` /
`DEMO_OTP=false` / `CORS_ORIGINS`, nginx + HTTPS/Let's Encrypt, PM2 or
systemd to survive restarts, `/admin` behind VPN/IP allow-list/basic
auth), SQLite → managed Postgres migration path (driver swap to `pg`,
`?` → `$1` placeholders, `withTransaction` on a pool client, schema
deltas, data-copy + row-count verification, keep SQLite for dev), backups
(SQLite `.backup` nightly + restore test; managed backups + `pg_dump`
after migration), log handling, `/health` monitoring, and a pre-launch
checklist of accounts/keys the user must obtain (domain, hosting, TLS,
SMS, SATIM/Chargily, FCM/APNs, maps, three generated secrets,
super_admin account, backups + restore test).

## 4. Verification (all run, none claimed without running)

- **`node test-providers.js` (new): 37/37 PASS** — SMS generic/Twilio/
  Vonage incl. NOT_CONFIGURED, payment intent + 6 webhook-signature
  cases, push log/FCM/APNs unconfigured + legacy-key NOT_SUPPORTED,
  maps haversine + Google/Mapbox parsing against a local fake server.
- **`node test-smoke.js`: 145/145 PASS — ALL PASS** on a copy DB
  (`/tmp/kherja-p5-smoke.db`, server on :8082, DEMO_OTP=true). 140
  pre-existing + 5 new Phase 5 checks (health provider status, manual
  digital payment still 201 pending with `checkout_url: null`, webhook
  503 without secret, offline intake via the SMS interface, estimate
  via the maps interface ~3.0 km).
- **`node test-security.js`: 121/121 PASS — ALL PASS** (self-contained,
  own server on :8091, copy DB).
- **Webhook end-to-end** (scratch server :8083 with
  `PAYMENTS_WEBHOOK_SECRET`, provider_reference set by hand in the copy
  DB as test setup): bad signature → 401, good signature → 200
  `received: true`, payment `paid`, replay → `already_paid: true`.
  **ALL PASS.**
- **SMS NOT_CONFIGURED end-to-end** (scratch server :8084,
  `SMS_PROVIDER=http`, no URL/key): `send-otp` → 503
  `SMS_NOT_CONFIGURED` with a clear message; `/health` reports
  `sms.configured: false`.
- **Spec check:** `python3 verify-spec.py` → 112 ops / 96 paths,
  **0 diffs**.
- All scratch servers stopped afterwards. The live server on :8080 was
  **not** restarted by this phase (still Phase 4 code — its `/health`
  has no `providers` field); the coordinator must restart it to load
  Phase 5. The live DB was never tested against; the
  `payments.checkout_url` migration runs automatically on first start.

## Files changed

- `backend/server/sms.js` — new (SMS provider interface)
- `backend/server/payments.js` — new (payments provider interface + webhook verification)
- `backend/server/push.js` — new (FCM HTTP v1 + APNs provider interface)
- `backend/server/maps.js` — new (haversine + Google/Mapbox routing interface)
- `backend/server/server.js` — provider wiring (OTP, offline SMS, notify→push, maps in estimate/create, payments intent, webhook route, health providers, startup log)
- `backend/server/db.js` — `payments.checkout_url` migration
- `backend/server/.env.example` — new (all provider vars, all values empty)
- `backend/server/test-providers.js` — new (37 checks)
- `backend/server/test-smoke.js` — +5 Phase 5 checks (140 → 145)
- `backend/openapi.yaml` — `POST /payments/webhook`, `Payment.checkout_url`, updated `createPayment` summary (95 → 96 paths, 111 → 112 ops)
- `backend/server/README.md` — env table + Phase 5 provider sections + updated placeholder/tests/files sections
- `backend/README.md` — Auth/OTP table + Payments list updated to Phase 5 status
- `backend/PRODUCTION.md` — new (provider research, deployment, Postgres path, checklist)

## Not done / caveats

- **No provider is live.** Every credential field is empty; SMS, payments,
  push and maps all run on safe defaults until the user obtains the
  accounts in `PRODUCTION.md` §4. Nothing here claims an external service
  works.
- **Inbound SMS for KHERJA Offline** (passengers texting the KHERJA
  number) is not built: needs a receiving number/short code + an inbound
  webhook parsing `KHERJA <pickup> > <dropoff> <fare> DA`. Outbound
  confirmations are wired; inbound submission today is via logged-in
  user or `SMS_GATEWAY_SECRET`.
- **Live routing does not change fares yet.** `MAPS_PROVIDER=google|
  mapbox` only takes effect through `routeDistanceAsync()`; the sync
  fare path deliberately still uses haversine (handlers are synchronous).
  Making fares use live routing needs an async handler change — a
  follow-up, not a silent one.
- **One `PUSH_PROVIDER` serves both platforms.** If iOS must use APNs
  while Android uses FCM, the choice needs to move per device platform.
- **OTP HTTP delivery is fire-and-forget.** `sendSms` returns `queued`
  before the provider answers; a delivery failure is logged, not
  surfaced to the OTP caller. A delivery-status/retry path is future work.
- **Postgres migration is designed, not implemented** (`PRODUCTION.md`
  §2.4). **BUBU stays rule-based** (`BUBU_LLM_*` still reserved, not
  wired). **Document storage** is still `local://` placeholders.
- Local operator SMS prices (5–8 DZD) and several aggregator prices are
  **unverified** third-party figures — confirm with each provider before
  budgeting (marked as such in `PRODUCTION.md`).

## Coordinator addendum — Client integrations (parallel workstream)

Full client report: [PHASE5_CLIENT_REPORT.md](sandbox://workspace/kherja-native/PHASE5_CLIENT_REPORT.md).

- **BUBU 429 (both platforms)**: 429 + `details.retry_after_seconds` now handled — localised "slow down" message, send disabled with a countdown, re-enabled at zero; refused messages never marked Pending. New AR/FR/EN strings (hand-written AR/FR need native-speaker review, same as Phase 4 R2).
- **Maps**: iOS LiveMapView verified on Home/Active Trip/Driver Requests; MapPlaceholder has zero usages (documented fallback only). Android Maps meta-data present and still commented out (no key invented); KherjaMap falls back cleanly; Google Cloud steps documented.
- **Push**: iOS APNs path verified complete; .p8/Key ID/Team ID steps documented. Android: `firebase-messaging` BoM 33.1.2 + `KherjaMessagingService` added; `google-services` plugin deliberately NOT applied (fails without `google-services.json`, verified absent); Firebase steps documented.
- **Deep links `kherja://`**: iOS CFBundleURLTypes + DeepLink parser + deferred-until-sign-in routing; Android intent-filter + `onNewIntent` routing; ride/parcel/bubu targets. No production domain invented; App Links/Universal Links documented as later.
- **Phase 4 leftovers fixed**: Android rating trip-id resolution (R1), iOS online-toggle confirmation (R3), iOS accept keeps request on failure (R4), unused demo-hint key deleted (R10), Android step-by-step trip completion (R7).
- Verification structural only (no Xcode/Gradle on this VM): strings parse (iOS 359, Android 298 keys), manifests parse, bracket check 0 problems, no fake keys, colours unchanged.

## Coordinator verification (independently run, after restarting the live server to Phase 5 code)
- Live server restarted (old server stopped; new server on :8080 with Phase 5 code). `/health` now reports the providers block (sms=log, payments=manual, push=log, maps=haversine).
- Smoke suite: **145/145 ALL PASS**. Security suite: **121/121 ALL PASS**. Provider suite: **37/37 ALL PASS**.
