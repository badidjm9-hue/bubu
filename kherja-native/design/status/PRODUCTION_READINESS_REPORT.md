# BUBU: Production Readiness & Real Supabase Integration. Report (2026-12-06)

**Verdict: NOT production ready, and no claim is made otherwise.** The backend is well covered by automated suites on SQLite and a local PostgreSQL 16; everything that touches the outside world (Supabase, Render, SMS, push, payments, Gemini, a phone, Apple) is untested because it is blocked on accounts/devices only the owner has. Branch `redesign/bubu-premium`; no git command, push, deploy or cloud call was made; no secret is in any file.

## 1. Deliverables of this phase
| File | What |
|---|---|
| `design/status/READINESS_CHECKLIST.md` | per-area checklist (item / evidence / status / owner) |
| `design/status/supabase_integration_plan.md` | safe Supabase procedure, pooler analysis, TLS, RLS, rotation, backups, rollback |
| `backend/scripts/supabase-preflight.js` | read-only DB preflight; `--apply` builds the schema like a server boot |
| `backend/scripts/supabase-rls-lockdown.sql` | idempotent RLS deny-all + grant revoke + auto-RLS event trigger |
| `backend/scripts/staging-smoke.js` | HTTP end-to-end smoke (PASS/FAIL/SKIPPED table, exit code) |
| `design/status/env_matrix.md` (+ comments appended to `backend/server/.env.example`) | every env var, secret handling |
| `/home/user/bubu/render-staging.yaml` + `design/status/render_staging_plan.md` | separate staging service Blueprint (NOT applied) and click-by-click plan |
| `design/status/android_device_test_plan.md` + `design/tools/android_device_smoke.sh` | real-phone checklist + install/launch/log/crash/jank helper |

## 2. What was actually run here (real results)
Environment: Node **v22.23.5** (project `engines` says >= 24), scratch PostgreSQL **16.15** that I started myself on port 55433 (the one announced at 55432 was not running in this sandbox; none was stopped). TLS exercised only against a local self-signed CA. All commands from `kherja-native/backend` (suites from `backend/server`).

| Check | Command (abridged) | Result |
|---|---|---|
| Core regression, SQLite | `KHERJA_BASE=... node test-smoke.js` (own server, DEMO_OTP) | **153/153** |
| Core regression, Postgres 16 | same with `DB_DRIVER=postgres DATABASE_URL=...` | **153/153** |
| BUBU AI booking, SQLite | `node test-ai-booking.js` | **39/39** |
| BUBU AI booking, Postgres 16 | `BUBU_TEST_PG_URL=... node test-ai-booking.js` | **39/39** |
| Postgres schema drift / migration | `BUBU_TEST_PG_URL=... node test-pg-schema.js` | **33/33** |
| Security v3 | `node test-security-v3.js` SQLite / with `BUBU_TEST_PG_URL` | **52/52** / **54/54** |
| API spec parity | `python3 verify-spec.py` | **243 operations (205 paths), 0 diffs** |
| Preflight vs empty DB | `DATABASE_URL=... node scripts/supabase-preflight.js` | PASS 12, WARN 2 (loopback sslmode, dry-run lists 67 tables/76 indexes to create), 0 FAIL |
| Preflight `--apply` | same `--apply` on fresh DB | schema created, drift `[]`; RLS WARN (no lockdown yet) |
| Preflight vs non-BUBU DB (stand-in for `kherja-test`) | DB with a foreign `users` table | **FAIL**, `--apply` refused, exit 1 |
| Preflight unreachable DB | port 1 | FAIL "cannot connect", exit 1 |
| Preflight TLS | local PG with self-signed CA: `require` / `verify-full`+CA / `verify-full` without CA / `require` without CA | WARN unverified / PASS verified / FAIL unable to verify / WARN chain does not verify |
| RLS lockdown | stand-in `anon`/`authenticated` roles with ALL grants, script run twice, then `CREATE TABLE`, then `SET ROLE anon; SELECT` | both verification SELECTs 0 rows, 2nd run 0 errors, new table got RLS from the event trigger, anon read = permission denied, preflight RLS PASS |
| Staging smoke, SQLite DEMO mode (+ commission block via `SMOKE_DB`) | `node scripts/staging-smoke.js http://localhost:PORT` | **39 PASS / 0 FAIL / 2 SKIPPED** |
| Staging smoke, SQLite TESTER mode (run twice, idempotent) | seeded testers, `TESTER_MODE=true` | **36 / 0 / 5** both runs |
| Staging smoke, Postgres DEMO | `SMOKE_DB=<pg url>` | **39 / 0 / 2** |
| Staging smoke, Postgres TESTER + AI double | `AI_PROVIDER=double` | **37 / 0 / 4** (AI consent -> conversation -> message round trip PASS) |
| **Rehearsal of the Render staging config** | `NODE_ENV=production DB_DRIVER=postgres TOKEN_SECRET PIN_ENC_KEY TRUST_PROXY TESTER_MODE TESTER_OTP` with the exact start command `node seed-testers.js && node server.js` on local PG | boots; smoke **36 / 0 / 5** |
| Device script | `bash -n`, `shellcheck` (installed via pip: clean), run with a stub `adb` | syntax OK, control flow and crash detection exercised with the stub; **never run against a phone** |
| Blueprint | `yaml.safe_load` | parses; one service, `autoDeployTrigger: off` |

The smoke skips (stated in its output): pending/suspended-driver checks need admin (DEMO mode only), commission-overdue needs a local DB handle, the AI chat needs a model (double or key), AI booking is covered by `test-ai-booking.js`.
Not changed: no SQL, no production code. One driver quirk noted, not fixed (unused by the server): `PgClient.exec('ROLLBACK TO SAVEPOINT x')` marks the connection as no longer in a transaction.

## 3. What was NOT tested
Real Supabase (Supavisor session/transaction behaviour, CA + hostname verification, anon/authenticated roles, Data API toggle, latency from Render, connection limits, backups/PITR); Render (build, Node 24, secret files, `TRUST_PROXY` semantics, cold start); push notifications (FCM/APNs); iOS build/IPA/simulator; any Android device (install, login, flows, jank, battery, TalkBack); BLE mesh radio; real Gemini; real SMS OTP; real payments; S3 storage; admin sign-in on a deployed server; load on Postgres; external pentest; Node 24.

## 4. BLOCKERS TO LAUNCH (ranked)
1. **CHECK TODAY: production `DEMO_OTP`.** Render > `bubu-api` > Environment. If `true`, anyone can sign in as anyone (OTP `1234`, including the admin phone). Set `false` / delete. Not verifiable from here.
2. **`main` autoDeploy hazard.** `bubu-api` redeploys on every push to `main`. The new code refuses to boot without `DB_DRIVER=postgres`, `DATABASE_URL` (TLS), `PIN_ENC_KEY` (>= 32, != `TOKEN_SECRET`) and a >= 32-char `TOKEN_SECRET`: a merge takes the live API down. Turn Auto-Deploy **Off** first; deploy production only deliberately, with its own Supabase project and env.
3. **Data durability.** Free Render disk is ephemeral: current SQLite data is lost on any redeploy/restart/sleep. Supabase Postgres is mandatory; decide what to migrate (`scripts/sqlite-to-postgres.js`, rehearsed locally).
4. **Required env (`PIN_ENC_KEY`, `TRUST_PROXY`, `TOKEN_SECRET`, `DATABASE_URL`+`PGSSLROOTCERT`)**, and `TRUST_PROXY` correctness behind Render unverified (if wrong, OTP IP limits are shared by all users, or spoofable).
5. **No way to sign in for real users**: no SMS provider (OTP answers 503 `SMS_NOT_CONFIGURED`). Needs an SMS contract (Algerian aggregator or Twilio/Vonage). Admin console likewise unreachable until then (staging has testers only).
6. **Always-on host.** Scheduler (night dispatch, routines), weekly commission rolling and purges are in-process timers: a sleeping free instance does not run them. Production needs a paid plan (or an external cron hitting the API).
7. **Real-device pass on Android** (both apps) using `android_device_test_plan.md`: nothing has ever run on a phone.
8. **Legal review** of the privacy policy/terms (marked DRAFT, Law 18-07 data handling, AI section, consent flows) and operating licences for ride-hailing.
9. **Firebase/FCM** (`google-services.json`, service-account secret): without it no push; time-critical flows (offers, PIN, SOS acknowledgements) rely on in-app polling only.
10. **Gemini key + cost/abuse budget** and a real-model pass (prompts, Arabic/French, injection) if BUBU AI is to ship; otherwise it stays hidden by the capability gate.
11. **Release builds with the real API URL** (current release artifacts carry `https://api.bubu.invalid/api/v1`), Maps key (placeholder map otherwise), Play Console declarations, final art.
12. **iOS**: Mac/Xcode/Bitrise build, type-check, TestFlight, APNs key. Only syntax + Linux logic tests exist.
13. Storage (S3) for driver documents; backups + restore drill; monitoring/alerting; incident/SOS support process; payments only if digital payment is in scope.

## 5. Exactly what you must do (in order)
1. Render > `bubu-api` > Environment: read `DEMO_OTP`; if not `false`/absent, fix it. Then Settings > Build & Deploy > **Auto-Deploy: Off**.
2. `git push -u origin redesign/bubu-premium` from your machine (check no secrets are staged). Do not merge to `main`.
3. Create the **new** Supabase project `bubu-staging` (Frankfurt/eu-central), strong alphanumeric password in a password manager, Data API off, SSL enforced, download the CA. Follow `supabase_integration_plan.md` sections 1-5: preflight, `--apply`, run `supabase-rls-lockdown.sql`, preflight again (RLS PASS). Send the developer the preflight table (it prints no password).
4. Render > New > Blueprint > repo/branch `redesign/bubu-premium` > (default path `render.yaml`, now present at the repo root; or `render-staging.yaml`) > enter `DATABASE_URL` (session pooler, `?sslmode=verify-full`) and a 4-digit `TESTER_OTP` > Apply > add Secret File `supabase-ca.crt` > Manual Deploy. Confirm the plan lists only `bubu-api-staging`.
5. Run `SMOKE_TESTER_OTP=<your TESTER_OTP> node backend/scripts/staging-smoke.js https://<staging>.onrender.com`; send the table.
6. Build debug/release APKs pointing at the staging URL (command in `android_device_test_plan.md`), run `android_device_smoke.sh` and the checklist on at least two phones; send results/logs.
7. Decide and obtain: SMS provider, Firebase project, Gemini key (+budget), S3 bucket, Maps key, lawyer review, Apple/Play accounts. Each is a separate step; none was started.
8. Only after 1-7: create the production Supabase project (Pro), production service env per `env_matrix.md` section H (`TESTER_MODE`/`DEMO_OTP` absent, `STORAGE_PROVIDER=s3`, paid always-on plan), run preflight + smoke against it, and then, deliberately, deploy.

## 6. Honesty line
All "VERIFIED-here" statements refer to a Linux sandbox, Node 22.23, SQLite and a local PostgreSQL 16 with a self-made CA. They do not extend to Supabase, Render, any phone, Apple, Google, an SMS gateway, a payment provider, push, or a real language model.
