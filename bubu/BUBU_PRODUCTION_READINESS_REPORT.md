# BUBU — Production Readiness Report: Phase 7 (2026-11-29)

**Product:** BUBU (formerly KHERJA — rebrand completed 2026-11-29)
**Program:** Phase 7 — Production Readiness & Release Engineering, continuing from the completed 7-phase commercial-launch program (see `FINAL_REPORT.md` — a historical record, not rewritten).
**Date:** 2026-11-29. **Coordinator:** Phase 7 coordinator agent + 11 workstream agents.
**Code state at report time:** iOS 62 Swift files, Android 48 Kotlin files, backend OpenAPI **115 routes / 98 paths** (was 112 ops / 96 paths — 3 new routes added in Phase 7), spec ↔ server **0 diffs**.
**Dev server:** restarted on the final code at :8080 (`service: bubu-api`, `demo_otp: true` dev-only, storage `local` configured, per-platform push `ios:log/android:log`). It does NOT survive a VM restart — restart with `cd ~/workspace/kherja-native/backend/server && DEMO_OTP=true node server.js` (dev only; production uses `backend/deploy/`).

---

## 0. Final decision: **NO-GO** (for commercial launch today)

The code is in the best shape it has ever been: every locally executable test passes, the real blockers that could be fixed without the user's accounts, keys, devices or money are fixed, and a real Postgres migration + backup/restore cycle ran and verified. **But a commercial launch is still blocked on the user** — no build has ever run on a real machine, no external service is live, and there is no production environment. Launching now would mean shipping an app that cannot send a real SMS, take a real payment, deliver a real push, or route with real maps.

**What would flip this to GO:** the 10 items in §8 (in order) — first builds on a Mac + Android Studio, a deployed backend with real secrets, and the five provider accounts/keys verified end-to-end.

---

## 1. Resolved blockers (fixed in Phase 7, with evidence)

### 1.1 Brand identity — remaining customer-facing KHERJA → BUBU
- 46 files rebranded: legal text AR/FR/EN (`legal.js`, 0 `KHERJA` left), BUBU chat replies (`bubu.js`), admin console (`admin.html` title/header → BUBU), OpenAPI (title → `BUBU API`), all backend/deploy docs, iOS/Android docs + comments.
- `server.js` user-visible strings closed in integration: OTP SMS → `BUBU: …`, suspension errors → `contact BUBU support`, default name → `BUBU User`, driver approval → `…drive with BUBU.`, `/health` → `service: bubu-api`, `/` → `BUBU API`.
- Logos verified present, referenced and visually checked: BU launcher icon (17-slot AppIcon, 1024×1024), BUBU-driving-car logo byte-identical in iOS + Android (md5 `36cb5329…`), admin `bubu-logo.png`, splash video byte-identical in both apps (md5 `49658c3e…`). Nothing invented.
- Deliberately kept (documented): `kherja://` deep-link scheme, offline SMS wire format `"KHERJA …"` (both are contracts — changing them breaks existing links/intake), internal identifiers (`dz.kherja.app`, `KHERJAColor`, `KHERJA_DB`, `kherja.db`), placeholder domain `api.kherja.dz` (unregistered — must be replaced with the real BUBU domain; no domain was invented).

### 1.2 Security — parcel PIN hashing SHA-256 → scrypt
- `db.js`: `pinHash`/`pinVerify` rewritten to `node:crypto.scrypt` (`N=16384, r=8, p=1`, 32-byte key, 16-byte salt, ~60 ms/hash), format `scrypt$v1$…`. Dual-format verify keeps old salted-SHA-256 and legacy seed hashes working; lazy upgrade re-hashes on successful confirm (inside the delivery transaction); all comparisons `timingSafeEqual`; malformed hashes rejected (DoS guard on scrypt params).
- Gap found + fixed: PIN delivery confirmations wrote no audit trail — both handlers now audit (`parcel_delivered_pin` / `goods_delivered_pin`).
- Recheck: security suite **147/147 PASS** (144 baseline + 3 new prod-guard checks); no new auth/IDOR/rate-limit/audit gaps found.

### 1.3 Backend — Postgres migration (actually ran) + backups + fail-closed production config
- **Real migration ran:** PostgreSQL 16.15 installed on this VM; migration into clean DB `bubu_clean`: schema applied, **644 rows loaded, all 31 tables' counts match**; values round-trip (`850.00 NUMERIC`, `0.1500`, booleans, `TIMESTAMPTZ`); zero FK orphans; CHECK/UNIQUE rejections work; DDL re-run idempotent. Dry-run `validate` also passes (644/644). Scripts: `backend/migrations/postgres.sql`, `backend/scripts/migrate-sqlite-to-pg.js` (`check`/`dump`/`validate`/`migrate`/`verify-counts`), `backend/migrations/README.md`.
- **Backup → restore → verify PASSED on both engines:** SQLite `backup.sh` (integrity ok, manifest + SHA-256) → `restore-verify.sh` (all 31 tables, 644 rows) → scratch server in production mode served `/health` with `demo_otp:false` and send-otp returned no code. Postgres `pg_dump` (117,487 bytes) → restore into `bubu_clean2` → counts match. Schedule documented in `backend/deploy/BACKUP_SCHEDULE.md` (systemd timer 02:30 + cron alternative; timer NOT installed on this VM — no production data).
- **Fail-closed production config (P-H1…P-H4, all applied + verified):** production + `DEMO_OTP=true` → refuses to start (exit 1, `FATAL: DEMO_OTP=true and NODE_ENV=production`); production + `TOKEN_SECRET` < 32 chars → refuses; exactly 32 accepted; dev `DEMO_OTP=true` still works. 500s now return generic `INTERNAL_ERROR` (fault-injection 14/14: no `SQLITE_` text, table/column names, or stack traces leak; raw errors still logged server-side). Access logging added (one line per request, no secrets — probe with `?token=…&otp=…` left zero secrets in logs).

### 1.4 Storage — `local://` placeholders replaced
- New `backend/server/storage.js` (zero deps): S3-compatible client (SigV4 with `node:crypto`, PUT/GET/DELETE + presigned GETs), local dev provider (filesystem-backed, HMAC-signed download URLs — never raw paths, never `local://`), validation (MIME allowlist JPEG/PNG/WebP/PDF, 10 MiB default max, magic-byte sniffing, namespaced keys `documents/<userId>/<type>/<uuid>.<ext>`, traversal impossible).
- Wired end-to-end in `server.js`: multipart bytes captured, document upload validates → stores → returns storage key + fresh presigned URL; re-upload deletes the old object; idempotent replay re-issues a fresh URL; `GET /documents/file/…` serves raw bytes (local) or 302-redirects (S3); `db.js` `documents` gained `storage_key, content_type, size_bytes, storage_provider` (live `kherja.db` verified to have all 4 columns after the final restart).
- Tests: `test-storage.js` **51/51 PASS** against an in-test stub S3 (SigV4 header shape + expiry enforcement verified).

### 1.5 Notifications — per-platform APNs/FCM split
- `push.js`: `PUSH_PROVIDER_IOS` (APNs) / `PUSH_PROVIDER_ANDROID` (FCM), legacy `PUSH_PROVIDER` fallback; unknown values normalize to `log` (never a fake send). Bounded retry (default 3, exponential backoff) for transient failures only; permanent failures (APNs 410, FCM `UNREGISTERED`) never retried, logged on exhaustion.
- Token lifecycle verified end-to-end against the real server: dedup on re-register, dead tokens deleted by the server, `markDeviceSeen` + `cleanupStaleDevices` (180-day default) + new `POST /admin/push-devices/cleanup` route + new `DELETE /notifications/devices` endpoint (server-side; client calls are a follow-up).
- Tests: `test-push.js` **43/43 PASS** (incl. local fake FCM + fake APNs HTTP/2 servers).

### 1.6 Maps & pricing — server-authoritative fares + live routing wired
- Verified in code + live tests: no client-supplied fare is ever trusted (`fare_dzd: 1` → server estimate 370 DA; `999999` + `proposed_fare: 700` → 700); bounds [50%, 300%] enforced on proposals, counters, goods and offline fares; commission never client-supplied (800 DA ride → rider −800, driver +680, commission −120 at 0.15).
- **Fares never change mid-trip (proven):** the only `fare_dzd` writes are pre-accept (re-offer/accept, state-gated; post-accept attempts → 409); completion copies the stored fare; payments must equal the stored fare exactly.
- Async live-routing fare path wired: `dispatch` is now `async`; estimate + ride/parcel/goods create use `await maps.routeDistanceForFare()` (Google/Mapbox when configured, haversine fallback with logged warning, never throws, never blocks a booking). Hay Hydra → Grande Poste stays 3.00 km / car 370 DA on haversine.
- Tests: `test-pricing.js` **57/57 PASS** (0 skipped — the async probes now pass: fake Google 5.2 km → fare 458 DA).

### 1.7 Payments — webhook failed/refunded handling + idempotency proven
- Webhook handler now classifies paid/failed/pending/refunded: failed on pending → `failed` + audit, no ledger; refunded after paid → `refunded` + reversal in one transaction (ledger nets to **0.0**); refunded while pending → `refunded`, no ledger; refunded/failed are terminal (late paid cannot flip them back); unknown ref → 200 `received:false`; bad/missing signature → 401; no secret → 503.
- Tests: `test-payments.js` **24/24 PASS** (was 19/5 — the 5 failures were this exact gap, now fixed); paid ledger exactly-once verified (850 DA → driver +722.50, commission −127.50); duplicate/replay → `already_paid:true`, no double posting.

### 1.8 iOS project — 30 broken file references FIXED
- Workstream G found 30 of 68 Xcode file references resolving to nonexistent paths (missing `Views` group level; doubled `KHERJA` path). Coordinator fixed `project.pbxproj` (backup `project.pbxproj.bak-phase7`): added `Views` group (`02E2744DB74E4CC492AC8773`) and made group `2F5853FE` name-only. Re-verified with the same resolution check: **68/68 resolve, 0 missing**; braces 170/170, parens 29/29, 162 unique IDs. This contradicts `ios/RELEASE.md` §6 (which claimed every referenced file exists) — that check matched bare filenames, not resolved group paths.

### 1.9 Admin dashboard + 15-point UAT — all PASS
- Full report: `PHASE7_UAT_ADMIN_REPORT.md` (raw output `/tmp/uat-out.txt`, drivers `/tmp/uat.mjs` + `/tmp/uat-follow.mjs`). Scratch server only (:8099, copy DB, `DEMO_OTP=true`).
- Admin: all 13 list endpoints 200; super_admin full control; limited staff (`drivers.view, rides.view`) 200 on allowed / 403 on finance, users, audit, staff, pricing PATCH, payment confirm, driver approve; self-escalation 403; last-super-admin guard → 409; suspended staff login 403; pricing change 371.2 → 803 → restored; commission 0.15 → 0.20 ledger split verified → restored; finance reconciles to the DA (gross 8224 / commission 941.1 / net 7282.9 / cash 4724 / digital 3500 = scratch-DB sums); audit log 98 rows with actor + action + timestamp for every sensitive action tested.
- UAT 1–15 all PASS (14 and 15 with noted caveats — see §2.5): registration/auth, driver approval with storage-backed uploads, negotiation 700 → counter 800 → accept fare 800, live tracking, completion `final_fare_dzd 800`, fare formula + bounds, commission split, cash/digital/webhook payment confirmation, cancellation + refund to net 0.0, device register + push attempt logged + deregister, admin cancel + ticket resolve, staff restrictions, offline (created `pending_sms`, `ride_id null`, **never booked before acceptance**; dispatch → Karim accept → `matched` + confirmation SMS logged), localization (privacy/terms ar/fr/en 200, BUBU-branded; 359 iOS keys × 3 locales, 298 Android keys × 3 locales; all 4 sync states present in both apps in all 3 locales).

---

## 2. Remaining blockers (why the decision is NO-GO)

### 2.1 No native build has ever run
- **Android:** `gradlew` script + wrapper jar are absent (only `gradle-wrapper.properties` committed); no JVM, no Android SDK on this VM. `./gradlew tasks|bundleRelease|testDebugUnitTest` → exit 127 `./gradlew: No such file or directory`. Config/signing/R8/manifest/secret hygiene statically valid. First build needs Android Studio + SDK 34 + JDK 17 (wrapper generates on first open).
- **iOS:** no macOS/Xcode on this VM, so no build can run here. Project statically validated after the §1.8 fix (bundle ID `dz.kherja.app`, iOS 17.0, Swift 5.0, PrivacyInfo, ExportOptions, AppIcon 17 PNGs, splash video present). Still missing: real Apple Team ID (`DEVELOPMENT_TEAM` absent), Push capability/entitlements, production API URL (`KHERJA_API_BASE_URL` still `http://localhost:8080/api/v1`), `ExportOptions.plist` `signingStyle: manual` vs project `Automatic` (must be reconciled + filled in).

### 2.2 No external service is live (all need the user's accounts/keys/money)
| Service | Status | Needed from user |
|---|---|---|
| SMS / OTP | `log` provider only | Twilio account (fastest) or local operator/aggregator; gateway number for Offline inbound SMS |
| Payments | `manual` only; webhook verified vs stubs | Chargily Pay (or DzWallet) merchant account in test mode, then live; webhook secret |
| Push iOS | `log`; APNs code complete | Apple Developer membership + `.p8` key + Key ID + Team ID |
| Push Android | `log`; FCM code complete | Firebase project + service-account JSON + `google-services.json` in the app |
| Maps | `haversine` only; Google/Mapbox parsers tested vs fakes | Google Cloud API key (Directions/Routes + billing) or Mapbox token |
| Object storage | `local` dev provider only | S3-compatible bucket + access/secret keys (or another provider's credentials) |
| Hosting / domain / TLS | Nothing deployed | Hosting choice (Render recommended in `PRODUCTION.md`), a real BUBU domain (`api.kherja.dz` is an unregistered placeholder — do not ship it), TLS |
| Production DB | App does not run on Postgres yet | Managed Postgres + the driver swap (`db-pg.js` — designed, not implemented) + suite re-run on Postgres |
| Android signing | Config ready, no key | Release keystore created once via `keytool` (never in the repo) |
| iOS signing | See §2.1 | Apple Developer account ($99/yr) + certificates/provisioning |

### 2.3 Production deployment not done (prepared, not executed)
- Prepared and verified where possible: `backend/deploy/` (deploy.sh with pre-flight guards, systemd unit, PM2 ecosystem, nginx config + HTTPS/Let's Encrypt steps, `BACKUP_SCHEDULE.md`), `backend/PRODUCTION.md` (full checklist), `backend/migrations/` (Postgres path + runbook). Not done: no host chosen, no deployment run, no backup timer installed, no monitoring/alerts wired to a real endpoint, no production DB seed, no real super_admin account (seeded `+213555000000` / OTP 123456 is demo-only and must be replaced).

### 2.4 Not built / not implemented
- Inbound SMS for BUBU Offline (passengers texting the number) — outbound confirmations wired; inbound needs a receiving number + webhook parsing `KHERJA <pickup> > <dropoff> <fare> DA`.
- `db-pg.js` Postgres driver swap (data migrates; the app still runs on SQLite).
- BUBU chat is rule-based, not a hosted LLM (`BUBU_LLM_*` reserved, not wired).
- Splash sound files `moto-engine.mp3` / `moto-horn.mp3` missing (hooks exist; video plays silent until real recordings are supplied).
- Client follow-ups: iOS never requests notification permission at first launch; Android has no `google-services.json` (no FCM token can ever be issued); no deregister-on-logout client calls (server endpoint exists); `app_version` hardcoded `"1.0.0"` in both clients; string parity gap (171/359 iOS keys lack an exact Android twin, 110 Android keys lack an iOS twin — needs a parity audit); no native-speaker review of hand-written AR/FR strings; Phase 4 client nits (19 iOS + ~5 Android raw `DA` amounts, no locale date formatting).

### 2.5 UAT observations (not launch-blocking, recorded)
- D1: no API path writes `pending_sync` / `available_offline` / `sync_failed` onto a ride/parcel row — the 4 offline states exist as DB enum + client strings + `sync_records` lifecycle, but 4-state ride-row coverage is not exercisable server-side.
- D2: iOS/Android string-key parity gap (see §2.4).
- D3: no real SMS/payment/push/maps/S3 provider configured — webhook-paid testing required simulating `provider_reference` via a scratch-DB update; dead-token deletion untestable with the `log` push provider (covered by `test-push.js` 43/43 instead).
- Not re-tested: immediate rejection of a suspended staff member's pre-existing access token (login path verified 403).

---

## 3. Files changed in Phase 7 (complete)

**Backend server (`backend/server/`):** `server.js` (storage wiring, async dispatch + fares, webhook failed/refunded, per-platform push wiring, brand strings, P-H1–P-H4 guards, generic 500s, access logging), `db.js` (scrypt PINs, `documents` storage columns, seeded admin → BUBU Admin), `legal.js`, `bubu.js`, `sms.js`, `maps.js` (`routeDistanceForFare` + failure logging), `push.js` (per-platform routing, retry, lifecycle helpers), `payments.js` (unchanged — no gap found), `storage.js` (**new**), `test-storage.js` (**new**), `test-push.js` (**new**), `test-pricing.js` (**new**), `test-payments.js` (**new**), `test-security.js` (§11 PIN checks + P-H1 boot checks), `.env.example`, `package.json`, `README.md`.
**Backend (other):** `openapi.yaml` (115 routes / 98 paths), `PRODUCTION.md`, `README.md`, `MODELS.md`, `RELEASE_CHECKLIST.md`, `admin/admin.html`, `admin/README.md`, `deploy/deploy.sh`, `deploy/ecosystem.config.js`, `deploy/kherja.service`, `deploy/nginx/kherja.conf`, `deploy/BACKUP_SCHEDULE.md` (**new**), `deploy/README.md`, `migrations/postgres.sql` (**new**), `migrations/README.md` (**new**), `migrations/PATCH_SPEC.md` (**new**), `scripts/migrate-sqlite-to-pg.js` (**new**), `scripts/backup.sh` (**new**), `scripts/restore-verify.sh` (**new**).
**iOS:** `KHERJA.xcodeproj/project.pbxproj` (Views group fix), `README.md`, `RELEASE.md`, `KHERJA/KHERJAApp.swift`, `KHERJA/Models/Negotiation.swift`, `KHERJA/Services/APIClient.swift`, `KHERJA/ViewModels/OfflineRequestViewModel.swift`, `KHERJA/Views/Passenger/OfflineRequestView.swift`, `KHERJA/Views/Shared/BUBUCompanionView.swift` (brand comments/text only).
**Android:** `README.md`, `RELEASE.md`, `build.gradle.kts`, `gradle.properties`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/network_security_config.xml`, `app/src/debug/res/xml/network_security_config.xml`, `KherjaApp.kt`, `MainActivity.kt`, `ApiService.kt`, `Entities.kt`, `Models.kt`, `RideRepository.kt`, `OfflineScreens.kt`, `BubuCompanion.kt`, `Common.kt`, `OfflineViewModel.kt` (brand comments only).
**Reports:** `PHASE7_WORKSTREAM_H.md`, `PHASE7_UAT_ADMIN_REPORT.md`, this file. `FINAL_REPORT.md` and PHASE1–5 reports intentionally untouched (historical records).

## 4. Database changes
- SQLite (`kherja.db`, via `db.js` migrations): `documents` + `storage_key TEXT, content_type TEXT, size_bytes INTEGER, storage_provider TEXT` (migration step 7; verified present in the live DB after the final restart). No other schema changes. PIN hashes migrate lazily to scrypt on next successful confirm (no bulk migration, no downtime); legacy hashes remain verifiable until then.
- Postgres: full DDL in `backend/migrations/postgres.sql` — 31 tables + `schema_migrations`, all PKs/UNIQUEs/CHECKs/FKs, 30 indexes; money `NUMERIC(12,2)`, timestamps `TIMESTAMPTZ`, flags `BOOLEAN`. Migration verified into clean DBs `bubu_clean` (644 rows, all counts match) and `bubu_patch_verify` (fresh copy, incl. step-7 columns).
- Scratch Postgres artefacts left on this VM (throwaway credentials, safe to drop): DBs `bubu_clean`, `bubu_clean2`, `bubu_patch_verify`; roles `bubu_migrator`, `bubu_patch`; password in `/tmp/h-work/pg-migrator.pw`. VM Postgres cluster 16 main on :5432 (stop with `pg_ctlcluster 16 main stop`).

## 5. Test commands and actual outputs (all run on this VM, scratch DBs/ports unless noted)

| Suite / check | Command (from `backend/server/`) | Result |
|---|---|---|
| Smoke | `KHERJA_BASE=http://localhost:18081/api/v1 node test-smoke.js` | **145/145 PASS** (coordinator re-ran) |
| Security | `node test-security.js` | **147/147 PASS** (coordinator re-ran; 144 + 3 P-H1 checks) |
| Providers | `node test-providers.js` | **37/37 PASS** |
| Storage | `node test-storage.js` | **51/51 PASS** |
| Push | `node test-push.js` | **43/43 PASS** |
| Pricing | `node test-pricing.js` | **57/57 PASS** (0 skipped) |
| Payments | `node test-payments.js` | **24/24 PASS** (was 19/5 pre-fix) |
| Spec ↔ server | `python3 verify-spec.py` | **0 diffs** (115 routes / 98 paths; coordinator re-ran) |
| Postgres migration | `node backend/scripts/migrate-sqlite-to-pg.js migrate/validate` + `psql` checks | **644 rows, 31 tables, counts match** (×2 clean DBs) |
| Backup/restore | `backend/scripts/backup.sh` + `restore-verify.sh` | **PASS** (SQLite + Postgres; prod-mode scratch server `/health demo_otp:false`, send-otp returned no code) |
| Prod-guard boot matrix | 5 combinations (prod ± DEMO_OTP ± secret length) | **PASS** (fail-closed in all unsafe combos) |
| Fault injection (P-H2) | broken-DB scratch servers | **14/14 PASS** (generic 500s, no leaks) |
| Admin + UAT | `/tmp/uat.mjs` + `/tmp/uat-follow.mjs` vs scratch :8099 | **Part 1 PASS; UAT 1–15 PASS** (see §1.9) |
| Android build | `./gradlew tasks/bundleRelease/testDebugUnitTest` | **NOT RUN** — `./gradlew` missing, no JVM/SDK (exit 127) |
| iOS build | — | **NOT RUN** — no macOS/Xcode on this VM |
| Live-provider checks | — | **NOT RUN** — no accounts/keys exist (see §2.2) |

**Coordinator verification (independent):** smoke 145/145, security 147/147, spec 0 diffs re-run by the coordinator on a scratch DB; pbxproj 68/68 resolution re-run; Postgres cluster online + `kherja.db` untouched (mtime 19:00) + live DB has the 4 storage columns; :8080 restarted on final code and `/health` + `/privacy` verified live. Scratch servers all stopped afterwards (only :8080 remains).

## 6. Build results
- **Android:** config valid, build **not attemptable here** (no `gradlew`, no JVM, no SDK). Next: on Android Studio + SDK 34 + JDK 17, open `android/` (wrapper generates), `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, then release with a real keystore + production URL + `google-services.json` + Maps key.
- **iOS:** project **now build-ready statically** (30 broken references fixed, 68/68 resolve) but **never built**. Next: on a Mac with Xcode 15+, set the Team, set production API URL, add Push capability + APNs key, reconcile ExportOptions, then Product → Build → Archive → TestFlight.

## 7. Deployment readiness
Prepared (files exist and are documented; nothing deployed): `backend/deploy/` (deploy.sh pre-flight incl. DEMO_OTP guard, systemd unit, PM2 ecosystem, nginx + Let's Encrypt steps), `backend/PRODUCTION.md` (hosting comparison, env checklist, Postgres path, backup/monitoring/recovery procedures), `backend/migrations/` (migration + staging runbook), `backend/deploy/BACKUP_SCHEDULE.md` (02:30 systemd timer + cron alternative, off-host copy rule, monthly restore test). **Not done:** no host, no domain, no TLS cert, no production DB, no monitoring endpoint, no backup timer installed, no runbook rehearsal against real infrastructure.

## 8. Required user actions (in order)
1. **First builds:** Xcode on a Mac (fix whatever the first build surfaces; set Team; TestFlight) and Android Studio (`bundleRelease` + unit tests; create the release keystore once with `keytool`).
2. **Domain + hosting:** buy/register a real BUBU domain, pick hosting from `PRODUCTION.md`, deploy via `backend/deploy/deploy.sh` with real secrets (`TOKEN_SECRET` ≥ 32 chars, `DEMO_OTP=false`, `CORS_ORIGINS`), TLS on, PM2/systemd, backups + restore test.
3. **SMS:** Twilio (fastest) or local operator account + gateway number; verify a real OTP end-to-end; then build inbound SMS for Offline.
4. **Payments:** Chargily Pay (or DzWallet) merchant account in test mode; verify a real payment + webhook + refund; then go live.
5. **Push:** Firebase project + service-account JSON + `google-services.json`; Apple Developer + APNs `.p8` + Key ID + Team ID; verify a real push on both platforms.
6. **Maps:** Google Cloud key (Directions/Routes + billing) or Mapbox token; verify a real route changes the fare path.
7. **Storage:** S3-compatible bucket + keys; verify a real upload/download/delete.
8. **Accounts/data:** fresh production DB seed (dev `kherja.db` has test pollution); real super_admin account; replace seed admin credentials; set the production API URL in both apps.
9. **Files to supply:** real `moto-engine.mp3` + `moto-horn.mp3` for the splash intro (hooks exist; currently silent).
10. **Human checks:** native-speaker review of hand-written AR/FR strings + string parity audit (D2); device passes (small phones, large text, RTL Arabic, VoiceOver/TalkBack, offline flows, deep links); then the Postgres driver swap (`db-pg.js`) + suite re-run before switching the production DB off SQLite.

## 9. Incidents and honest notes
- During concurrent editing, the async-dispatch change briefly 500'd every `/api/v1` route (`Invalid status code: undefined`); fixed minutes later and all suites re-run green. This failure mode is invisible to `/health` — final verification re-ran the full suites after the last edit.
- The :8080 dev server died at some point before the final restart (port found free); it was restarted on the final code and verified (`bubu-api`, storage configured, `/privacy` BUBU-branded). The repo `kherja.db` was never written by any test run (all tests used copies); its migration step 7 was applied by the final restart's own `migrate()`.
- `ios/RELEASE.md` §6's claim that every referenced file exists was wrong (bare-filename check, not resolved paths) — corrected by the §1.8 fix; the doc's claim should be re-read as superseded by this report's verification.
- Nothing in this report claims a build, a live payment, a live SMS, a live push, or live routing ran. Every number above comes from a command that was actually executed on this VM, on scratch data, except where explicitly marked NOT RUN / BLOCKED.
