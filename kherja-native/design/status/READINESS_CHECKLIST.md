# BUBU production-readiness checklist (2026-12-06, branch `redesign/bubu-premium`)

Status vocabulary: **VERIFIED-here** = an automated check ran in a sandbox (cited; counts are the last known results, re-run subset on 2026-12-06 is marked `[re-run]`) | **CODE-ONLY** = implemented, compiled/parsed or unit-tested, never run end to end | **NOT-TESTED** = no evidence at all | **BLOCKED-external** = needs something only the owner/third party can provide.
Owner: **coordinator** = can be done in this workspace; **user** = needs your accounts, devices or decisions.
"VERIFIED-here" never means "verified on real Supabase / Render / a phone / Apple / Google / an SMS gateway".

## 1. Backend (Node API, zero dependencies)
| Item | Evidence | Status | Owner |
|---|---|---|---|
| Core API regression (auth, rides, parcels, goods, food, payments, admin) | `test-smoke.js` 153/153 SQLite and 153/153 Postgres 16 `[re-run]` | VERIFIED-here | coordinator |
| API spec = server | `verify-spec.py`: 243 operations / 205 paths, 0 diffs `[re-run]` | VERIFIED-here | coordinator |
| Security regression round 1 | `test-security.js` 171/171 (FINAL_REPORT; SQLite harness) | VERIFIED-here (not re-run) | coordinator |
| Security round 2 (rate limits in DB, OTP spreading, PIN_ENC_KEY guard, sweep of every operation, headers, IDOR, mass assignment) | `test-security-v3.js` 52/52 SQLite, 54/54 Postgres `[re-run]`; `security_backend_v3.md` | VERIFIED-here (not an external pentest) | coordinator (pentest: user) |
| Negotiation (multi-driver, passenger-only confirm, race) | `test-negotiation.js` 33/33 | VERIFIED-here (not re-run) | coordinator |
| 6-digit delivery PIN (hash, expiry, lockout, single use, offline signed sync) | `test-pin.js` 47/47 | VERIFIED-here (not re-run) | coordinator |
| Commission engine, weekly settlement, overdue block, proofs | `test-commission-engine.js` 46/46, `test-commission.js` 65/65 | VERIFIED-here (not re-run) | coordinator |
| Commission manual payment flow V2 (instructions + reference code, partial pay, duplicate detection, needs_info loop + expiry, reminders, CSV, consistency report, receipts) | `test-commission-payments-v2.js` 160/160 on SQLite and on Postgres; contract `design/COMMISSION_PAYMENTS_V2.md`; security addendum `security_backend_v3.md` section 6 | VERIFIED-here (backend only; no real Flexy/BaridiMob account, no device, production `proof_url` refusal not HTTP-tested) | coordinator |
| Pricing 90/60 DZD/km server-side, regions | `test-pricing.js` 57/57, `test-pricing-v2.js` 42/42 | VERIFIED-here (not re-run) | coordinator |
| SOS + emergency contacts (SMS honestly `not_configured`) | `test-sos.js` 37/37 | VERIFIED-here (not re-run) | coordinator |
| Mesh sync endpoint (signature, replay, TTL, consent) | `test-mesh.js` 34/34 | VERIFIED-here (server side only) | coordinator |
| Women-driver rules, privacy/consent, capabilities, offline, requests-v3, tester | `test-gender.js`, `test-legal.js`, `test-capabilities.js`, `test-offline.js`, `test-requests-v3.js`, `test-tester.js` (46) per `supabase_setup.md` evidence | VERIFIED-here (not re-run) | coordinator |
| BUBU AI backend (consent, chat, booking, routines, night dispatch, notifications, security) with a deterministic Gemini double | `test-ai-*.js`: 37 / 39 / 34 / 36 / 29 / 34 on SQLite and Postgres; `test-ai-booking.js` 39/39 both `[re-run]` | VERIFIED-here (double only) | coordinator |
| Migration keeps old data / survives mid-migration crash | `test-migration-preservation.js` 164/164, `test-migration-crash.js` 274/274 | VERIFIED-here (not re-run) | coordinator |
| Load behaviour | `load_test.md` (single node SQLite, 4 vCPU, loopback) | VERIFIED-here for SQLite only; Postgres/Supabase/Render load NOT-TESTED | coordinator + user |
| Runs on the required Node | every suite ran on **Node 22.23.5**; `engines` says `>=24` | NOT-TESTED on Node 24 | coordinator / user (Render version) |
| Postgres schema generated from `db.js`, zero drift, idempotent boot, SQLite->PG data move | `test-pg-schema.js` 33/33 `[re-run]`, `test-pg-driver.js` 49/49 (last known) | VERIFIED-here (local PG 16) | coordinator |
| Postgres preflight tool + RLS lockdown SQL | `backend/scripts/supabase-preflight.js`, `supabase-rls-lockdown.sql`: run on local PG 16 incl. local-CA TLS, foreign-schema refusal, RLS twice + new-table trigger | VERIFIED-here (local); Supabase NOT-TESTED | coordinator / user |
| HTTP staging smoke (36-39 checks) | `backend/scripts/staging-smoke.js`: SQLite demo 39/0 fail/2 skipped, SQLite tester 36/0/5, PG demo 39/0/2, PG tester+AI double 37/0/4, production-mode rehearsal of the Render start command 36/0/5 | VERIFIED-here (local) | coordinator |
| Backend on real Supabase (pooler, TLS verify, CA, RLS, latency) | `supabase_integration_plan.md` | NOT-TESTED / BLOCKED-external (sandbox has no outbound Postgres) | user |
| Backend on Render staging | `render-staging.yaml`, `render_staging_plan.md` | NOT-TESTED (not applied) | user |
| `TRUST_PROXY` correct behind Render's proxy (client IP = last XFF hop) | `env_matrix.md` | NOT-TESTED | user |
| Background jobs (scheduler tick 60 s, commission roll 1 h, purges) need an always-on instance | in-process `setInterval`; free plan sleeps | CODE-ONLY on Render; needs paid plan to run reliably | user |
| Real SMS OTP provider | `sms.js`, `test-providers.js` 37/37 against a local fake; no account | BLOCKED-external | user |
| Real payments (Chargily/SATIM) | `test-payments.js` 24/24 local fake; manual provider only | BLOCKED-external | user |
| Real push (FCM/APNs) | `test-push.js` 43/43 local fake; no Firebase project/keys | BLOCKED-external | user |
| Durable document storage (S3) | `test-storage.js` 51/51 local; no bucket; `local` provider is wiped on Render restart | BLOCKED-external | user |
| Live routing/maps provider | haversine only; Google/Mapbox wiring unverified live | BLOCKED-external | user |
| Real Gemini | double only; no key; model id unverified | BLOCKED-external | user |
| Backup/restore on Postgres | no Postgres backup script; Supabase backups not configured | NOT-TESTED | user (+ coordinator for script) |

## 2. Data and database
| Item | Evidence | Status | Owner |
|---|---|---|---|
| Staging DB is a NEW Supabase project (never `kherja-test`) | preflight refuses non-BUBU databases (FAIL) | CODE-ONLY guard, verified locally | user |
| RLS deny-all + revoked anon/authenticated grants | `supabase-rls-lockdown.sql` run twice locally; anon read denied | VERIFIED-here (local roles); Supabase NOT-TESTED | user |
| Data API / `public` schema exposure disabled | dashboard setting | NOT-TESTED | user |
| TLS verify-full with Supabase CA | local self-signed CA only | VERIFIED-here (local CA); NOT-TESTED vs Supabase | user |
| Transaction pooler (6543) incompat | analysed: unnamed statements OK, `SET TIME ZONE` lost; preflight detects | CODE-ONLY | user (use 5432 session) |
| Backups, PITR, restore drill | none configured | NOT-TESTED | user |
| Old SQLite data on production Render | free disk is ephemeral; old code | BLOCKED-external (decide what to migrate: `sqlite-to-postgres.js` exists, rehearsed locally) | user |
| Retention/purge jobs | `RETENTION_DAYS`, AI retention in `sched.js`; tested in suites | VERIFIED-here | coordinator |
| Privacy policy text | `backend/legal/*.md`, served at `/privacy`, marked DRAFT | CODE-ONLY; **legal review pending** | user (lawyer; Law 18-07) |

## 3. Security and secrets
| Item | Evidence | Status | Owner |
|---|---|---|---|
| **Production `DEMO_OTP` value** (anyone logs in with 1234 if true) | cannot be read from here | **NOT-TESTED, CRITICAL TO CHECK NOW** | user |
| **`main` autoDeploy hazard**: merging the branch deploys code that refuses to boot without env | Render service config as reported | BLOCKED (set Auto-Deploy Off before any merge) | user |
| Fail-closed production guards (TOKEN_SECRET, PIN_ENC_KEY, Postgres only, TLS, DEMO_OTP, tester OTP) | `test-security-v3.js`; rehearsal of Render start command | VERIFIED-here | coordinator |
| Secrets only in Render env, never GitHub | `env_matrix.md` rule, `.env.example` empty | CODE-ONLY (process) | user |
| Tester mode off on production | `TESTER_MODE` default off; tests | VERIFIED-here (code); NOT-TESTED on Render | user |
| Android signing keys / keystore outside repo | `RELEASE.md`, FINAL_REPORT section 3 | VERIFIED-here (apksigner) ; backup of keystore = user | user |
| External penetration test / OWASP review of the apps | none | NOT-TESTED | user |
| Dependency supply chain | backend has zero npm deps; Android/iOS deps not audited here | NOT-TESTED | coordinator |
| Rate limits behind the real proxy | durable limits tested; proxy IP semantics unknown | NOT-TESTED on Render | user |

## 4. Android passenger and driver
| Item | Evidence | Status | Owner |
|---|---|---|---|
| Builds (debug + signed release APK/AAB, both flavors) | FINAL_REPORT section 3 (apksigner verified, cert fingerprints) | VERIFIED-here (earlier build) | coordinator |
| Release API URL | release build carries dummy `https://api.bubu.invalid/api/v1` | BLOCKED: rebuild with the real staging/production URL | user (or coordinator with the URL) |
| Unit/JVM tests, string parity en/ar/fr | `passenger_android.md`, `driver_android.md`, `check_strings.py` clean (1408 / 1406 keys) | VERIFIED-here (last known; FINAL_REPORT noted 21 older screenshot-test failures per flavor, later docs say green: not re-run now) | coordinator |
| Paparazzi screenshots vs Stitch designs | status docs (subset compared line by line) | VERIFIED-here (partial) | coordinator |
| Real-device install and login | `android_device_test_plan.md`, `android_device_smoke.sh` | NOT-TESTED (no device) | user |
| Ride/negotiation/confirm flows on device | backend verified; app wiring unit-tested | CODE-ONLY on device | user |
| Delivery PIN online/offline on device | `offline_*.md`; JVM tests | CODE-ONLY on device | user |
| SOS (SMS to contacts honestly not sent without provider) | backend verified; UI wording | CODE-ONLY | user |
| Offline outbox + replay | `offline_passenger.md` / `offline_driver.md` JVM tests | CODE-ONLY on device | user |
| BLE mesh between phones | `mesh_android.md`: "NOT production-ready", radio unverified | NOT-TESTED | user |
| BUBU AI chat/consent/voice/pending actions | `ai_android.md` JVM tests; voice uses system engines; no real Gemini | CODE-ONLY | user |
| Scheduled rides/routines UI, driver night-dispatch UI | `ai_android.md`, `ai_driver_android.md` | CODE-ONLY on device | user |
| Women-driver toggle, language switch AR/FR/EN, RTL | Paparazzi AR/RTL renders; backend rules verified | CODE-ONLY on device | user |
| Animation smoothness / jank | `motion_android.md`: "on-device timing NOT VERIFIED" | NOT-TESTED | user |
| Accessibility (TalkBack, 48 dp, font 1.3) | design rules + some render checks | CODE-ONLY | user |
| Push notifications | no `google-services.json`; beta built with `-Pbubu.allowMissingFirebase=true` | BLOCKED-external (Firebase) | user |
| Google Maps live map | no Maps API key (drawn placeholder) | BLOCKED-external | user |
| Play Console: foreground-service declaration, Play App Signing, data safety form | RELEASE.md | BLOCKED-external | user |
| Final art (Aqua 3D/photo panels, Algiers map) | FINAL_REPORT: temporary crops | BLOCKED-external (re-export) | user |

## 5. iOS (passenger + driver)
| Item | Evidence | Status | Owner |
|---|---|---|---|
| Swift syntax of every file | `ios_v3.md`: `swiftc -parse` 108 files, 0 diagnostics (Linux) | VERIFIED-here (syntax only) | coordinator |
| Pure-logic tests (Linux) | `ios/LinuxTests/run.sh`: 173 + 173 passed | VERIFIED-here | coordinator |
| Type-check/compile with the iOS SDK | no Xcode | NOT-TESTED | user (Mac / Bitrise) |
| Simulator or device run, IPA, TestFlight | none | BLOCKED-external (Apple account, Mac) | user |
| APNs push | no key | BLOCKED-external | user |
| iOS AI voice (SFSpeechRecognizer) | not built | NOT-TESTED | user |

## 6. Admin console (`admin-site`, served at `/admin`)
| Item | Evidence | Status | Owner |
|---|---|---|---|
| E2E in real Chromium against a real local API | `design/evidence/admin/e2e_report.txt`, `admin_e2e.js`, `admin_v3_e2e.js` (see `admin.md`) | VERIFIED-here (local, SQLite) | coordinator |
| Commission lifecycle, pricing history, staff permissions | `admin_commission_lifecycle.js` | VERIFIED-here (local) | coordinator |
| Admin sign-in on staging/production | needs a real SMS OTP + a super_admin row | BLOCKED-external (SMS provider) | user |
| Screens compared to Stitch frames | subset only (`admin.md`) | VERIFIED-here (partial) | coordinator |
| Admin console over the internet (CSP, CORS same-origin) | not tested on Render | NOT-TESTED | user |

## 7. BUBU AI
| Item | Evidence | Status | Owner |
|---|---|---|---|
| Server-side only key; capability gate; consent; per-user caps | `test-ai-*.js`, `staging-smoke.js` | VERIFIED-here (double) | coordinator |
| Real Gemini behaviour (quality, tool-calling, Arabic/French/Darija, latency, cost) | none | BLOCKED-external (key) | user |
| Prompt-injection / data-leak review with a real model | `test-ai-security.js` 34 on the double | NOT-TESTED with a real model | coordinator + user |
| AI cost control | `AI_DAILY_CALL_CAP`, `AI_MSG_PER_MIN` | CODE-ONLY (budget alert on the Google side: user) | user |
| Disclosure/consent wording | privacy section marked DRAFT | **legal review pending** | user |

## 8. Operations
| Item | Evidence | Status | Owner |
|---|---|---|---|
| Render staging service (Blueprint) | `render-staging.yaml` (parsed; not applied) | NOT-TESTED | user |
| Deploy/rollback procedure | `render_staging_plan.md`, `supabase_integration_plan.md` rollback table | CODE-ONLY (paper) | user |
| Monitoring, alerting, uptime check, log retention | none configured (health endpoint exists) | NOT-TESTED | user |
| Error tracking (Sentry/Expo etc.) | none | NOT-TESTED | user |
| On-call / incident runbook, support process for SOS | none | NOT-TESTED | user |
| Domain + TLS for the API | default `onrender.com` | BLOCKED-external | user |
| Cost model (Render paid plan for timers, Supabase Pro, Gemini, SMS) | `render_staging_plan.md` section 4 | CODE-ONLY (estimates not made) | user |
| Legal: company/licences for ride-hailing in Algeria, privacy policy, terms | drafts only | BLOCKED-external | user |
