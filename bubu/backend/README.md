# BUBU Backend — API Specification (V1)

Single source of truth for the BUBU backend. The iOS (SwiftUI) and
Android (Kotlin Compose) apps and the web admin dashboard all code
against this spec — no screen, flow, or state may invent an endpoint,
field, or status that is not defined here.

Files in this folder:

| File | What it is |
|---|---|
| `openapi.yaml` | OpenAPI 3.1 spec, base `/api/v1`, 73 paths / 88 operations |
| `server/` | **Real server implementation** (Node.js 24, zero dependencies, SQLite) — see `server/README.md` |
| `MODELS.md` | Data model / ER description: tables, fields, types, relationships, indexes, validation rules |

## Architecture overview

```
┌──────────────────┐   ┌──────────────────┐   ┌──────────────────┐
│  iOS app         │   │  Android app     │   │  Web admin       │
│  SwiftUI         │   │  Kotlin Compose  │   │  dashboard       │
└────────┬─────────┘   └────────┬─────────┘   └────────┬─────────┘
         │  HTTPS + JWT        │  HTTPS + JWT        │  HTTPS + JWT
         └──────────┬──────────┴──────────┬────────────┘
                    ▼                     ▼
            ┌─────────────────────────────────┐
            │  BUBU API  (/api/v1)          │
            │  Auth (phone+OTP) · Rides ·     │
            │  Parcels · Goods · Payments ·   │
            │  Drivers · Admin · Sync ·       │
            │  Offline SMS · Legal            │
            └──────────────┬──────────────────┘
                           │
              ┌────────────┼────────────┐
              ▼            ▼            ▼
        SQLite       Object storage   Push (APNs/FCM)
        (server/      (documents)      (placeholder)
        kherja.db)   (placeholder)
```

> **Implemented (2026-11-29):** the real server lives in `server/`
> (`node server.js`, port 8080, zero npm dependencies, SQLite).
> The spec recommends PostgreSQL for production; the local
> implementation uses SQLite with the same tables/fields from
> `MODELS.md` (plus `ride_offers`, `goods_deliveries`,
> `offline_requests`).

- **Stateless API.** Auth is JWT access tokens (15 min) + rotating opaque
  refresh tokens (30 days). Every request except OTP send/verify carries
  `Authorization: Bearer <access_token>`.
- **Roles.** `rider`, `driver`, `admin`. Admin endpoints require
  `role = admin` in addition to a valid token; driver endpoints require an
  approved `driver_profiles` row for anything beyond registration and
  document upload.
- **Money.** All amounts in Algerian Dinar (DZD), `numeric(12,2)`.
  The append-only `transactions` ledger is the source of truth for
  balances; nothing else stores a mutable balance.
- **Errors.** Every error is `{ code, message, details?, request_id }`
  (`ApiError`). Common codes: `VALIDATION_ERROR` (400), `UNAUTHORIZED`
  (401), `FORBIDDEN` (403), `NOT_FOUND` (404), `CONFLICT` (409),
  `RATE_LIMITED` (429).
- **Pagination.** `?page=1&page_size=20` (max 100), newest first unless
  stated otherwise (parcel tracking is oldest first).
- **Languages.** Clients send `Accept-Language: ar|fr|en`; error
  `message` strings and notification text are localised server-side.
  Arabic is RTL — clients handle layout; the API only carries the
  language code.

## How the API maps to the apps

### Rider (passenger) flows

| App screen / flow | API |
|---|---|
| Phone login / register, OTP | `POST /auth/phone/send-otp`, `POST /auth/phone/verify-otp`, `POST /auth/register`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout` |
| Profile, saved addresses | `GET/PATCH /users/me`, `/users/me/addresses` |
| Home — fare/ETA estimate | `POST /rides/estimate` (e.g. Hay Hydra → Grande Poste, car, 850 DA, ETA 4 min) |
| Book a ride (car / motorcycle) | `POST /rides` (with `Idempotency-Key`) |
| Finding a driver / live tracking | `GET /rides/{id}`, `GET /trips/active`, `GET /trips/{id}` |
| Cancel | `POST /rides/{id}/cancel` |
| Trip history ("My Rides") | `GET /rides?status=…` |
| Pay (cash / digital placeholder) | `POST /payments`, `GET /payments/{id}/receipt` |
| Rate the driver | `POST /ratings` |
| Parcel booking + tracking | `POST /parcels/estimate`, `POST /parcels`, `GET /parcels/{id}/tracking` (7 stages) |
| Notifications | `GET /notifications`, `POST /notifications/devices` |
| Support | `POST /support/tickets` |
| Delete account | `DELETE /auth/account` (= `DELETE /users/me`, OTP re-check) |
| Price negotiation | `POST /rides/{id}/offer`, `POST /rides/{id}/counter-offer`, `GET /rides/{id}/offers`, `POST /rides/{id}/offers/{offerId}/accept|decline` |
| Goods delivery (incl. food) | `POST /goods-deliveries`, `GET /goods-deliveries`, `GET /goods-deliveries/{id}` |
| BUBU Offline (SMS) | `POST /offline-requests`, `GET /offline-requests/{id}` |
| Privacy / terms | `GET /privacy`, `GET /terms` |

### Driver flows

| App screen / flow | API |
|---|---|
| Registration + documents | `POST /drivers/register`, `POST /drivers/documents`, `GET /drivers/approval-status` |
| Online / offline, location | `POST /drivers/online`, `POST /drivers/offline`, `POST /drivers/location` |
| Incoming requests | `GET /drivers/requests`, `POST /drivers/requests/{id}/accept`, `POST /drivers/requests/{id}/decline` |
| Trip execution | `POST /trips/{id}/status` (`driver_en_route → arrived → in_progress → completed`), `GET /trips/active` |
| Parcel pickup / delivery | `POST /parcels/{id}/events`, `POST /parcels/{id}/confirm-delivery` (4-digit PIN) |
| Earnings + withdrawals | `GET /drivers/earnings`, `POST /drivers/withdrawals` |
| Confirm cash received | `POST /payments/{id}/confirm-cash` |

### Admin dashboard flows

`GET /admin/stats`, `/admin/users`, `/admin/drivers` (+ approve/reject),
`/admin/rides`, `/admin/parcels`, `/admin/finance` (+ transactions),
`/admin/config`, `/admin/support-tickets` (+ reply).

## Auth / OTP — demo vs production

> **Demo mode is for local development only and must never ship.**

| Piece | Demo behaviour | Production requirement |
|---|---|---|
| OTP delivery | `POST /auth/phone/send-otp` may return `demo_otp` when `DEMO_OTP=true`; the apps must never rely on it | A real SMS provider (Twilio/Vonage, or a Djezzy/Mobilis/Ooredoo aggregator) sends the code via the `sms.js` provider interface (`SMS_PROVIDER=http`); the API **never** returns it |
| OTP storage | bcrypt hash, 5-minute expiry, 5 attempts, 5 sends/phone/hour | Same rules, plus provider delivery receipts logged |
| Tokens | JWT access 15 min, refresh 30 days, rotated | Same, with a real signing secret from the secret store (never committed) |
| Maps / ETA / geocoding | Straight-line + fixed per-km pricing from `platform_config` | A maps provider (Google Maps / Mapbox / OpenStreetMap) for routing, distance, and ETA; the `latitude/longitude` fields already exist for this. Live routing is available via `maps.routeDistanceAsync()` (Phase 5); the sync fare path still uses haversine |
| Digital payments | `method: digital` is accepted and recorded, but `provider_reference` stays `null` — **no real charge happens** | A payment provider licensed for Algeria (CIB/EDAHABIA via SATIM direct or an aggregator such as Chargily Pay) wired via the `payments.js` provider interface (`PAYMENTS_PROVIDER=http` + signed webhook) before `digital` is offered to users |
| Push notifications | `POST /notifications/devices` stores the token; no push is sent | APNs (iOS) and FCM (Android) credentials configured via the `push.js` provider interface (`PUSH_PROVIDER=fcm|apns`); in-app notifications work regardless |
| Document upload | `multipart/form-data` to local/object storage | Object storage (e.g. S3-compatible) with signed URLs and virus scanning |

**Phase 5 status — provider interfaces are built, no provider is live yet.**
SMS, payments, push and maps each have a real provider interface in
`server/` (`sms.js`, `payments.js`, `push.js`, `maps.js`) with env switches
and `NOT_CONFIGURED` behaviour, but every credential field is empty by
default: no account or key exists yet, so nothing is wired to a real third
party and nothing is claimed to work. Cash is the only fully working
payment method in V1. Full provider research + deployment guide:
`PRODUCTION.md`.

## Offline sync protocol

BUBU is offline-first. The rule that governs everything:

> **The server never confirms a booking, driver match, payment, or
> delivery it has not durably recorded online, and the client never
> displays such a confirmation while offline.**

### Honest states

| State | Meaning | When the client shows it |
|---|---|---|
| `available_offline` | Data was cached while online and is viewable offline (e.g. ride history, saved addresses) | Cached content, clearly badged |
| `pending_sync` | A mutation is queued on the device, not yet accepted by the server | Any offline-created ride/parcel/payment/rating |
| `confirmed_online` | The server durably recorded it and returned an id | Only after a 2xx response (or a confirmed replay) |
| `sync_failed` | The server rejected it, or replay repeatedly failed | After the server returns a terminal error, or retries are exhausted |

### Idempotency

- Every mutating request carries an `Idempotency-Key` header: a client
  generated UUID v4, unique per mutation, generated once and kept with
  the queued operation.
- The server stores the key + a hash of the request body
  (`idempotency_keys`, see `MODELS.md`).
- Replaying the same key with the same body returns the original
  response verbatim, with header `Idempotency-Replayed: true`, and no
  duplicate booking/charge is created.
- Replaying the same key with a different body returns `409 CONFLICT`.
- Keys are retained for at least 30 days.

### Retry and queue upload

1. While offline, the app appends operations to a local outbox:
   `{ client_mutation_id, method, path, body, queued_at }`.
2. On reconnect, the app calls `POST /sync/queue` with up to 100
   operations, in original order.
3. The response is always HTTP 200 with one `SyncResult` per operation:
   `confirmed` (with `resource_id`), `conflict` (with
   `conflict_reason` — e.g. "ride was already cancelled server-side"),
   or `failed` (with `error`). Individual failures never fail the
   whole batch.
4. The app marks each operation accordingly and surfaces conflicts to
   the user — it must not silently drop them or retry a `conflict`
   forever.
5. `GET /sync/status/{clientMutationId}` and `GET /sync/records` let
   the app re-check any operation later.

### Conflict resolution

- **Server wins** for state: if the server already cancelled, matched,
  or completed the entity, the queued operation is rejected as a
  conflict and the client refreshes from the server.
- **No silent merges.** Money, bookings, and delivery confirmations
  are never auto-merged; a conflict is shown to the user.
- **Ordering.** Operations replay in `queued_at` order per device;
  a later operation that depends on a failed earlier one is skipped
  and marked `failed` with a dependency error, not executed out of
  order.

### What is available offline

- Viewing cached ride/parcel history, saved addresses, profile, and
  past receipts.
- Drafting (not confirming) a ride or parcel request.
- Everything else — booking, matching, payment, delivery confirmation,
  rating submission — requires connectivity or stays `pending_sync`.

## Branding and content rules (for implementers)

- Official colours: Royal Blue `#075BFF`, Burgundy `#85003F`, White
  `#FFFFFF`, Light Gray `#F7F8FC`. Do not invent other brand colours.
- BUBU mascot: fully light-blue shy fluffy hooded blob (fur `#8EC5EE`,
  face/hands `#8FAFFF`, small black dot eyes, tiny smile, blush cheeks).
  No burgundy cap, no white face/belly.
- Currency is always DZD; examples: ride Hay Hydra → Grande Poste
  850 DA, parcel 450 DA.
- **Food is a goods-delivery category** — `POST /goods-deliveries`
  with `category: food` (alongside parcel, clothes, documents).
  There is no restaurant/menu/catalog feature.

## How to run the server

The server **is implemented** in `server/` — see `server/README.md`:

```bash
cd ~/workspace/kherja-native/backend/server
node server.js   # http://localhost:8080/api/v1, SQLite kherja.db, seeded
bash test-smoke.sh  # live curl test suite (server must be running)
```

## How to validate the spec

### What was checked (2026-11-29)

1. **YAML validity** — parsed with Python `yaml.safe_load`: OK.
2. **No duplicate keys** — parsed with a duplicate-detecting YAML
   loader: none.
3. **All `$ref`s resolve** — 61 component references checked against
   `components/`: 0 missing.
4. **Operation coverage** — 73 paths, 88 operations; every operation
   has `tags`, `operationId`, and responses, and every operation has
   at least one 4xx response.
5. **Required schemas present** — `User`, `DriverProfile`, `Vehicle`,
   `Document`, `RideRequest`, `Trip`, `Parcel`, `ParcelTrackingEvent`,
   `Payment`, `Transaction`, `Rating`, `Notification`, `SupportTicket`,
   `SyncRecord`, `AdminStats`, `ApiError`: all present.
6. **Food surface** — `food` exists only as a `goods-deliveries`
   category; there is no restaurant/menu/catalog surface.
7. **OpenAPI lint** — `@redocly/cli lint`: **valid, 0 errors**,
   1 remaining warning (the `http://localhost:8080` dev server URL,
   which is intentional).

### How to re-validate

```bash
cd ~/workspace/kherja-native/backend
python3 -c "import yaml; yaml.safe_load(open('openapi.yaml')); print('YAML OK')"
npx --yes @redocly/cli lint openapi.yaml
# or: npx --yes swagger-cli validate openapi.yaml   (3.0-style validator; may warn on 3.1-only syntax)
```

### What was validated live (2026-11-29)

The server in `server/` was started on this machine and exercised
with curl (`bash test-smoke.sh`): OTP send/verify for a new phone,
negotiated ride (propose 700 → counter 800 → accept), goods delivery
`category: food`, offline SMS request (`pending_sms`), account
deletion via `DELETE /users/me` with OTP, `GET /privacy`,
`GET /admin/stats` as admin (403 as rider), idempotency replay,
`POST /sync/queue`, and the seeded 7-stage parcel tracking.
Full results are in `server/README.md`.

- Before any production deployment: obtain real SMS, maps and digital
  payment provider accounts/keys (interfaces built in Phase 5 — see
  `PRODUCTION.md` for the provider table and checklist), put secrets in
  a secret store, and add rate limiting, request logging, and backups
  per `MODELS.md`.

## Endpoint inventory (88 operations)

### Auth (7)
`POST /auth/phone/send-otp` · `POST /auth/phone/verify-otp` ·
`POST /auth/register` · `POST /auth/login` · `POST /auth/refresh` ·
`POST /auth/logout` · `DELETE /auth/account`

### Users (7)
`GET /users/me` · `PATCH /users/me` · `DELETE /users/me` (OTP re-check) ·
`GET /users/me/addresses` · `POST /users/me/addresses` ·
`PATCH /users/me/addresses/{addressId}` ·
`DELETE /users/me/addresses/{addressId}`

### Rides (14)
`POST /rides/estimate` · `POST /rides` · `GET /rides` ·
`GET /rides/{rideId}` · `POST /rides/{rideId}/cancel` ·
`GET /trips/{tripId}` · `GET /trips/active` · `POST /trips/{tripId}/status` ·
`POST /rides/{rideId}/offer` · `POST /rides/{rideId}/counter-offer` ·
`GET /rides/{rideId}/offers` ·
`POST /rides/{rideId}/offers/{offerId}/accept` ·
`POST /rides/{rideId}/offers/{offerId}/decline`

### Goods delivery (3)
`POST /goods-deliveries` · `GET /goods-deliveries` ·
`GET /goods-deliveries/{id}`

### BUBU Offline (2)
`POST /offline-requests` · `GET /offline-requests/{id}`

### Legal (2)
`GET /privacy` · `GET /terms`

### Drivers (15)
`POST /drivers/register` · `GET /drivers/me` · `PATCH /drivers/me` ·
`POST /drivers/documents` · `GET /drivers/documents` ·
`GET /drivers/approval-status` · `POST /drivers/online` ·
`POST /drivers/offline` · `POST /drivers/location` ·
`GET /drivers/requests` · `POST /drivers/requests/{requestId}/accept` ·
`POST /drivers/requests/{requestId}/decline` · `GET /drivers/earnings` ·
`POST /drivers/withdrawals` · `GET /drivers/withdrawals`

### Parcels (9)
`POST /parcels/estimate` · `POST /parcels` · `GET /parcels` ·
`GET /parcels/{parcelId}` · `POST /parcels/{parcelId}/cancel` ·
`POST /parcels/{parcelId}/assign` · `GET /parcels/{parcelId}/tracking` ·
`POST /parcels/{parcelId}/events` ·
`POST /parcels/{parcelId}/confirm-delivery`

### Payments (6)
`POST /payments` · `GET /payments` · `GET /payments/{paymentId}` ·
`GET /payments/{paymentId}/receipt` ·
`POST /payments/{paymentId}/confirm-cash` ·
`POST /payments/webhook` (Phase 5: signed provider webhook)

### Ratings (2)
`POST /ratings` · `GET /ratings`

### Notifications (3)
`GET /notifications` · `POST /notifications/devices` ·
`POST /notifications/{notificationId}/read`

### Support (2)
`POST /support/tickets` · `GET /support/tickets`

### Admin (15)
`GET /admin/stats` · `GET /admin/users` · `GET /admin/users/{userId}` ·
`PATCH /admin/users/{userId}` · `GET /admin/drivers` ·
`POST /admin/drivers/{driverId}/approve` ·
`POST /admin/drivers/{driverId}/reject` · `GET /admin/rides` ·
`GET /admin/parcels` · `GET /admin/finance` ·
`GET /admin/finance/transactions` · `GET /admin/config` ·
`PATCH /admin/config` · `GET /admin/support-tickets` ·
`POST /admin/support-tickets/{ticketId}/reply`

### Sync (3)
`POST /sync/queue` · `GET /sync/status/{clientMutationId}` ·
`GET /sync/records`
