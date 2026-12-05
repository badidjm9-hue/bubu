# BUBU backend — security round 2 ("v3"), 2026-12-05

Scope: `backend/server` (server.js, db.js, sms.js, maps.js, pgwire.js, tester.js, legal.js), `backend/openapi.yaml`, `deploy/nginx`. Follows `security_backend.md` (round 1).
Method: code review + an automated sweep (`test-security-v3.js`) over **every one of the 205 operations in openapi.yaml**. This is **not** a penetration test, not an external audit, and nothing here proves the system "secure". "Fixed" means: a test fails without the change and passes with it. Severity: H/M/L/I.

## 1. Round-1 open items

| # | Status | What changed | Evidence |
|---|---|---|---|
| N1 rate limits in memory | **Fixed** | `rate_limits` table (fixed window, atomic upsert, keys SHA-256 hashed so no phone/IP at rest, purge after 25 h). Used by every limiter (OTP, PIN view, device key, offline sync, mesh, SOS, bubu chat, export, data requests, gateway auth). Shared by all instances on one Postgres. | security-v3: limit survives a server restart; stored keys contain no phone/IP; also on Postgres |
| N2 no per-IP / spread limits | **Fixed** | Send: 5/phone/h, 15/IP/h, 3/IP+phone/10 min. Verify: 10/phone and 30/IP per 10 min. `DEMO_OTP=true` relaxes 1000x (dev only); every value is env-overridable. IP = socket address; `TRUST_PROXY=true` (nginx only) uses the LAST X-Forwarded-For hop. nginx: new global `limit_req` 30 r/s/IP. | security-v3: spread across phones blocked at 4, rotating left XFF entries gives no escape, XFF ignored without TRUST_PROXY, verify brute force capped at 3 |
| N3 any driver can decline any passenger offer | **Fixed** | Only the ride's rider/admin may decline offers on a ride; a driver only his own counter-offer. | 5 checks (stranger rider, unrelated driver, counter-offering driver on the passenger offer, driver on another's counter, positive controls) |
| N4 PIN_ENC_KEY falls back to TOKEN_SECRET | **Fixed for production** | `NODE_ENV=production` refuses to start unless `PIN_ENC_KEY` is set, >= 32 chars and != TOKEN_SECRET (checked before the DB opens). Dev still falls back (documented). | security-v3: missing / same / short -> exit 1 `FATAL: PIN_ENC_KEY`; valid key passes |
| N5 phones in logs | **Fixed** | `sms.maskPhone` (`+21355***789`) in every SMS log line incl. the DEMO line. | security-v3 log check |
| N6 stacks on 4xx | **Fixed** | 4xx = one short line, stacks for 5xx only. | security-v3 log check |
| N7 no retention | **Fixed** | Boot + every 10 min: `mesh_events`, `delivery_pin_events`, `offline_delivery_confirmations` older than `RETENTION_DAYS` (90) and stale `rate_limits` are deleted. | security-v3 (j) |
| N8 PIN expiry at sync time | Open (product decision) | Documented in `offline_matrix.md`. | |
| N9 mesh payload not E2E encrypted | Open (documented limitation) | | |
| N10 `file_url` accepted | **Fixed in production** | `NODE_ENV=production`: JSON `file_url` -> 400 `UPLOAD_REQUIRED` (multipart only). Dev/test unchanged. | Code only; **no automated test** (production sign-in needs a real SMS provider) |
| N11 legacy admins get new permissions | Open (by design of the legacy model) | | |
| N12 `synchronous=NORMAL` | N/A in production (Postgres) | | |

## 2. New findings and fixes (this round)

| # | Sev | Finding | Fix | Evidence |
|---|---|---|---|---|
| V1 | M | **The per-phone OTP cap was not effective**: it counted rows of `otp_codes`, which are purged when they expire (5 min), so the real cap was 5 per 5 minutes (unbounded per hour). | Durable counters (N1/N2). | security-v3 |
| V2 | M | `POST /auth/login` answered 404 for an unknown phone vs 401 for a wrong code: account enumeration. | Same 401 for both. | security-v3 |
| V3 | M | `GET /rides/{id}/driver-offers`: any driver (even without a thread) read the ride's status and fare. Also ride/offer state was revealed (409) before authorization on `counter` / legacy `accept`. | 403 without a thread; authorize first. | security-v3 sweep (f) |
| V4 | M | **Parameter injection into the maps URL**: pickup/dropoff coordinates were never type-checked and were concatenated into the Google/Mapbox URL. | `placeIn` accepts only finite numbers in range (400 otherwise); `maps.js` re-checks. | security-v3 (h) |
| V5 | M | `POST /food-orders` with a non-string `restaurant_id` -> 500 (found by the body fuzz). The class (object/array bound to a SQL parameter) could exist elsewhere. | Validation + a global rule: an unbindable parameter is the client's error (400), not 500. NUL bytes in query/body are 400 (Postgres would 500). | security-v3 (c)(d)(e) |
| V6 | M | `POST /sync/queue` could replay `/sync/queue` (amplification), `/auth/*` (logout), `DELETE /users/me`, `/admin/*`. | Those paths are refused (400 per op). | requests-v3, offline |
| V7 | L | Body > 5 MB: the socket was destroyed (clients saw a reset, not an error). | 413 `PAYLOAD_TOO_LARGE` + close. | security-v3 |
| V8 | L | SMS gateway shared secret: unlimited guesses. | 20 failures / IP / 10 min then 429 (constant-time compare was already there). | offline |
| V9 | L | `SMS_PROVIDER=log` made `send-otp` answer 200 while nothing was sent (users locked out, looks like success). Digital payments with an unconfigured provider returned a pending payment forever. | 503 `SMS_NOT_CONFIGURED` / 501 `PAYMENTS_NOT_CONFIGURED`; flags in `GET /config/capabilities`. | capabilities |
| V10 | L | Production would seed the **demo restaurant catalogue** (brand names, invented menus) -> orderable fake restaurants. | Not seeded in production (`SEED_DEMO_FOOD=true` overrides). | security-v3 (i) on Postgres |
| V11 | L | An offline delivery confirmation whose server crashed mid-way stayed `processing` forever (every retry = `duplicate`, delivery never completed). | Stale (>2 min) reservations are taken over by the resubmission (conditional update). | requests-v3 |
| V12 | L | Postgres in production could be reached without TLS. | Remote host needs `sslmode=require|verify-ca|verify-full`; `PGSSLROOTCERT` supported; `require` does not verify the certificate (documented). | test-pg-schema (TLS) |
| V13 | I | Spec said `GET /documents/file/...` and `POST /payments/webhook` need a bearer token; they authenticate by HMAC (presigned URL / webhook signature). | Marked `security: []` in openapi. | sweep (a) |

## 3. Systematic pass over openapi.yaml (`test-security-v3.js`)
- (a) **No token**: all 194 bearer-protected operations -> 401. (11 are public by spec: auth, config, legal, webhook, signed file.)
- (b) **Wrong role**: a plain rider gets 403 on all 73 staff operations (`/admin/*`, parcel/goods assign, offline dispatch/expire); a rider without a driver profile gets 403/404 on all 21 driver operations; an approved driver gets 403 on staff operations.
- (c) **Path-parameter injection** (SQL, traversal, NUL, 4000 chars, RTL char) on 92 parameterised operations x 6 payloads x 2 roles: never 5xx, never an engine message, tables intact afterwards.
- (d) **Query fuzz** on every GET x 7 payloads x 2 roles, (e) **body fuzz** (prototype pollution, wrong types, injection, oversize) on every mutating operation x 3 roles: never 5xx (503 "not configured" is allowed).
- (f) **IDOR**: 43 owner-only routes (rides, offers, trips, parcels, goods, food, payments, tickets, addresses, emergency contacts, SOS, offline requests, sync status, notifications, ratings) probed as another rider, a user with a driver profile and an unrelated approved driver: never 2xx/5xx, no owner data in the denial, denied mutations changed nothing; positive controls pass. Statuses other than 403/404: `409` (offer already closed) and `429` (PIN-view limiter runs before the lookup).
- Also: mass assignment (role/status/is_tester/permissions/rating/id/phone/token_version on `PATCH /users/me`; approval/verification/commission on `PATCH /drivers/me`; rider_id/driver_id/status/fare on `POST /rides`; role on verify-otp/register), idempotency (replay, different body = 409, cross-user keys independent), refresh-token rotation, tampered/alg-none tokens, security headers on JSON/HTML/404, CORS (only listed origins; preflight from others gets no ACAO), SSRF canary.

Other reviews (evidence is in the existing suites, not repeated):
- **Auth/session**: HMAC-SHA256 access tokens (15 min, `typ`, `jti`, `v` generation), refresh tokens hashed, rotated on use, 30 days; logout denylist, all-devices bump; suspended/banned/deleted users blocked at issue and at verify; tester sessions die with the mode. (security, security-v3)
- **Upload validation**: size cap, MIME allow-list + magic-byte sniffing, server-generated keys, presigned/HMAC download URLs. (test-storage, 51 checks)
- **Webhook**: HMAC-SHA256, constant-time compare, 503 when no secret, terminal states cannot flip, replays idempotent. (test-payments, 24 checks) **Gap**: the `t=...,v1=...` form has no timestamp tolerance (replay of an old signed body is harmless because of the idempotent state machine, but not rejected).
- **SSRF**: the only outbound `fetch` calls are SMS / payments / FCM / maps with env-configured hosts (+ `encodeURIComponent` on the one path value). A canary listener proves `avatar_url`, document `file_url` and push tokens are stored and never fetched.
- **SQL injection**: every statement uses bound parameters; the only dynamic SQL builds column/table names from constants or validated lists. The sweep above found no engine message leak.
- **Log redaction**: no bodies, headers, tokens, OTP/PIN; phones masked.
- **Tester-mode leak**: see `tester_accounts.md` (default off, per-phone, seeded-only, isolated, excluded from money/reports).
- **Gender privacy**: gender is serialised only to its owner and staff (`GET /users/me`, `/drivers/me`, admin views). Nested rider/driver objects never include it; every change is audit-logged (`gender_changed`, `driver_gender_review`); a driver's gender change drops the staff verification, and **self-declaration alone never unlocks women-only requests** (needs `gender_verified` set by staff after `national_id` + `profile_photo` are approved).

## 4. What remains / not verified (read this before launch)
- **Not a pen test.** No fuzzing of the wire protocol, no dependency audit (zero npm deps), no review of the Android/iOS apps.
- **Per-IP limits and CGNAT**: mobile carriers share IPs; the default 15 OTP sends/IP/hour may block legitimate users on a shared address. Tune `OTP_IP_HOURLY_LIMIT` with real traffic. Behind nginx you **must** set `TRUST_PROXY=true`, otherwise every user shares the proxy's IP and the per-IP limits hit everyone; with a CDN in front the "last hop" is the CDN.
- Fixed-window limiter: up to 2x the limit can pass across a window boundary.
- Admin sign-in is phone OTP only (no 2FA, no IP allow-list); a single HMAC secret with no key-id rotation scheme; access tokens cannot be listed or revoked individually except by logout/all-devices.
- Webhook has no replay window (above). Uploads are not malware-scanned. `/admin` CSP allows inline styles.
- `sslmode=require` does not verify the certificate; use `verify-full` + CA (`supabase_setup.md`). Gender and other personal data are not encrypted at column level (rely on provider disk encryption).
- N8, N9, N11 open as above. Production `file_url` fence (N10) has no automated test.
- `test-security.js` (round 1) and the migration/app-split suites are SQLite-file harnesses; on Postgres the equivalent evidence is `test-security-v3.js`.
- The SMS gateway, push providers, payment provider and Supabase were not exercised against real services.
