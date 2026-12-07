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

## 5. Addendum 2026-12-06 — BUBU AI (Gemini, scheduled rides, routines, night dispatch)
Scope: `gemini.js`, `ai.js`, `sched.js`, new routes (38 operations in openapi.yaml, all inside the sweep of section 3), `design/AI_CONTRACT_V1.md`, `design/status/ai_audit.md`. Evidence = the six `test-ai-*.js` suites (own server, scratch DB, deterministic Gemini double; nothing calls the real Gemini). Not a pen test.

| # | Area | Control | Evidence |
|---|---|---|---|
| A1 | Model cannot act outside the registry | Unknown function names (`run_sql`, `__proto__`, `constructor`) dropped + audited; unknown arguments (`fare`, `commission`, `driver_id`, `user_id`, `status`) stripped by the schema validator; types/enums/ranges enforced; max 3 calls per answer and 3 rounds | test-ai-security (INJECTION x4, PRICE x3) |
| A2 | Writes need the user | `book/schedule/modify/cancel/routine/pref` only create a 10-min `ai_pending_actions`; confirm is an atomic claim + idempotent (`client_event_id = ai-<id>`), replay returns the stored result; withdrawing consent blocks confirm | conversation, booking, security |
| A3 | Price integrity | The only price is `estimateFare`; client/model price fields are ignored on `/scheduled-rides`, PATCH, routines and in AI args; commission is not reachable | security (PRICE, MASS ASSIGNMENT) |
| A4 | Honest status | Confirmation texts are server templates built from the real result; a model sentence claiming a driver accepted/assigned is replaced unless the status was read from the backend in that turn (regex heuristic, EN/FR/AR); "assigned" exists only as `scheduled_rides.driver_id` set by an atomic conditional update | conversation, security, booking (RACE) |
| A5 | AuthN/Z, IDOR | All routes bearer-protected; staff routes need `rides.manage`; driver routes 403/404 for riders; every conversation / pending action / scheduled ride / routine / proposal is owner-checked and answers 404 to others | security (AUTHN 36 routes, AUTHZ, IDOR) |
| A6 | Secrets | `GEMINI_API_KEY` read from env per call, sent only in the `x-goog-api-key` header, never logged, never in `/config/capabilities`, `/health`, `/ai/status`, error text or the startup log; upstream error bodies are not echoed; the double is refused when `NODE_ENV=production` | security (client + sentinel-key server) |
| A7 | PII minimisation | Only message text (phone numbers / e-mails masked), the last 10 messages and function results of the caller's own data go to Gemini; no phone, name, user id, token or documents; driver proposals carry no passenger identity | conversation (PII x2), booking |
| A8 | Cost / abuse | 10 messages/min/user (`RATE_LIMITED`), 100 model calls/user/day (`AI_DAILY_CAP`), 1000-char messages, 50 conversations/user, proactive notifications 12/day/user for non-urgent types | security (RATE LIMIT, DAILY CAP) |
| A9 | Consent, memory, retention, deletion | Separate AI consent tied to the privacy version; memory off by default, allow-listed keys only (no health/religion/politics), viewable/editable/deletable, wiped when turned off; messages 30 days, call audit 90 days (hash + argument names, no text); account deletion purges AI data and cancels future rides; export includes AI data | notifications (memory, deletion), conversation |
| A10 | Concurrency | Pre-assignment and bundle accept are conditional updates inside one transaction (two or three drivers racing -> exactly one wins, no split bundle); routine generation claims `(routine, date)` first (UNIQUE) -> no duplicates under repeated or concurrent ticks; activation claims the ride (`activating`) before creating it | booking (RACE), night (RACE), routine |
| A11 | Time | UTC instants + stored IANA zone; offset-less ISO times refused; DST gap/overlap deterministic; the clock override (`now`) in the admin tick exists only with `AI_TEST_CLOCK=true` (403 otherwise; never set it in production) | routine, security |

Open / not verified: real Gemini behaviour (prompt-injection resistance of the real model is unknown; the registry + confirm step, not the prompt, are the safety boundary); the claim-guard is heuristic; there is no per-user cap on the number of pending actions or scheduled rides per day beyond the message rate limit (a user can still create many future rides: 1000/page export limit only); proposals reveal the pickup/dropoff text of future rides to up to 5 matching drivers before acceptance (no passenger identity, but the places are visible); proactive notification text is stored in `proactive_notifications` for 90 days; driver-side abuse (accept then cancel repeatedly) is audited (`scheduled_driver_cancelled`) but has no penalty; the new suites read the scratch DB through `node:sqlite`, so they are SQLite-only (the schema itself is generated for Postgres from `db.js`; re-run `test-pg-schema.js` on a real Postgres).

## 6. Addendum 2026-12-07 — commission payments V2 (manual Flexy / BaridiMob flow)
Scope: `commission-payments.js`, the commission block of `server.js`, additive columns/table in `db.js`, `design/COMMISSION_PAYMENTS_V2.md`; 14 new operations in `openapi.yaml` (inside the section 3 sweep). Chargily is out of scope and untouched. Nothing is charged by BUBU: the driver pays outside the app and staff verify a proof. Evidence = `test-commission-payments-v2.js` (160 checks, SQLite and Postgres).

| # | Area | Control | Evidence |
|---|---|---|---|
| C1 | AuthZ per route | Driver routes need a driver profile and filter on `driver_id`: another driver's settlement, instructions, payment, thread, respond, receipt = 404 (indistinguishable from missing). Staff: `commissions.view` reads (queue, detail, CSV, consistency), `commissions.review` decides (approve / reject / request-info / notes), `commissions.manage` runs jobs / edits payment info. Review-only staff cannot export; view-only cannot decide. Approve/reject permission is unchanged (never weaker). | v2 sections 6, 9, 11 |
| C2 | No IDOR on proofs | A proof is only reachable through its owner's own payment (driver) or a `commissions.view` staff payment (fresh 15-min presigned URL, never stored). Object keys are `documents/<profile>/commission_proof/<uuid>.<sniffed ext>`; the client filename is never used. | v2 sections 5, 11 |
| C3 | Upload validation | Storage layer: MIME allowlist (jpeg/png/webp/pdf), `STORAGE_MAX_FILE_BYTES`, magic-byte sniff must match the declared type. All business rules run BEFORE the blob is stored, so a refused payment leaves no orphan file. Production refuses `proof_url` links (same rule as driver documents); outside production a link is accepted but flagged `proof_url_unverified`. | v2 section 3 (production refusal: code path only, see below) |
| C4 | Duplicate / fraud signals | SHA-256 of every proof; receipt number normalised. Same driver reusing a live reference or proof = 409; a DB partial unique index (driver, method, reference) closes the race across instances. Another driver's reuse is accepted but flagged for staff and NOT disclosed to the driver (no oracle). A rejected payment frees its reference/proof. | v2 sections 3, 5 |
| C5 | Abuse limits | Amount > 0 and <= payable (no overpay, pending payments reserve), max 3 pending per settlement, 10 submissions/hour/driver (DB-backed `rate_limits`), `Idempotency-Key` on submit/respond/request-info, needs_info expiry. | v2 sections 3, 4, 7, 8 |
| C6 | CSV injection | Any text cell starting with `= + - @ TAB CR` is prefixed with `'`; quoting for `, " \n`. Exports are audited (`commission_export`) and carry no phone numbers. Range <= 366 days, <= 20 000 rows. | v2 section 13 |
| C7 | PII | Driver views drop `reviewed_by` (staff user id) and never carry flags, hashes, other drivers or staff notes; receipts carry the reviewer ROLE only and no name/phone/user id; notifications carry amounts, reference code and reason text only. | v2 sections 7, 10, 11 |
| C8 | Audit | submitted, info_requested, info_provided, expired (system actor), note_added, approved, rejected, export, reminders_run, payment_info_updated. | v2 section 15 |
| C9 | Shape validation | Flexy = Algerian mobile `0[567]XXXXXXXX`; RIP = 20 digits. SHAPE ONLY: no RIP checksum, no operator check, no proof that an account exists or belongs to BUBU. | v2 section 1 |

Not verified / open: no real Flexy or BaridiMob account was used, so whether a given receipt number or screenshot is genuine is a HUMAN decision (the system detects reuse, not forgery); the production `proof_url` refusal has no automated HTTP test (it needs a NODE_ENV=production server with Postgres and secrets; the code path mirrors the tested documents rule); proofs are not malware-scanned (as for documents); no device/UI evidence.
