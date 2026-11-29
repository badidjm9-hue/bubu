# BUBU — Phase 8 Engineering Report: Final Engineering & Build Verification

**Product:** BUBU (formerly KHERJA — rebrand completed 2026-11-29)
**Program:** Phase 8 — Final Engineering & Build Verification, continuing from the exact state in `BUBU_PRODUCTION_READINESS_REPORT.md` (2026-11-29, final decision NO-GO). Previous phases are complete and were not repeated.
**Date:** 2026-11-29. **Coordinator:** Phase 8 coordinator agent + 7 workstream agents (P1–P7).
**Code state at report time:** iOS **62 Swift files**, Android **48 Kotlin files**, backend OpenAPI **115 routes / 98 paths**, spec ↔ server **0 diffs**. Backend server files: 20 JS in `backend/server/`. Workflows: 3 (`.github/workflows/`).
**Dev server:** restarted by the coordinator on the final code at `:8080` (`service: bubu-api`, `demo_otp: true` dev-only). It does NOT survive a VM restart — restart with `cd ~/workspace/kherja-native/backend/server && DEMO_OTP=true node server.js` (dev only; production uses `backend/deploy/`).

> **How to read this report.** Every number in §2 marked **[coordinator-verified]** was re-run by the coordinator personally on this VM, on independent scratch databases, after all workstreams finished. Numbers marked **[workstream-reported]** come from that workstream's own runs and were spot-checked (files exist, key code present, key commands re-run) but not exhaustively re-executed. Nothing in this report claims a native build that did not run.

---

## 0. Headline outcome

**Phase 8's core code-level goal is achieved: the application itself now runs on PostgreSQL, and the entire backend test suite passes against Postgres.** The SQLite dev environment is preserved and also fully green. The Android wrapper is committed and the toolchain installed; the iOS project is structurally sound with signing/export fixed and Push entitlements wired. Client completion, CI workflows, and a final security audit (8 real fixes) are done.

**What Phase 8 did NOT achieve (and could not, on this VM): no native build has ever run.** Android Gradle tasks are blocked by the sandbox denying Java loopback TCP to the Gradle daemon; iOS needs macOS/Xcode. That — plus the still-missing user accounts/keys/devices — is why there is still no GO for commercial launch. See §7 for the full remaining-blocker list and §8 for the exact manual actions required from the user.

---

## 1. Priority 1 — PostgreSQL production driver [DONE, coordinator-verified]

### What was built (workstream P1, full detail in `PHASE8_WORKSTREAM_P1.md`)

- **Zero-dependency Postgres wire-protocol driver** — no npm dependency added (`package.json` still `"dependencies": {}`).
  - `backend/server/pgwire.js` (new): pure-Node client — TCP/TLS, MD5 + full SCRAM-SHA-256 auth, extended query protocol, `?`→`$1…` rewriting, `rowid`→`ctid`, `LIKE`→`ILIKE`, boolean literal normalisation, `BEGIN IMMEDIATE`→`BEGIN`, `PRAGMA`→no-op, results normalised to SQLite semantics (NUMERIC→Number, BOOLEAN→1/0, TIMESTAMPTZ→ISO `Z`, session timezone forced UTC), Postgres errors reworded SQLite-style (`UNIQUE constraint failed: …`, SQLSTATE kept on `err.code`), per-statement SAVEPOINTs inside transactions to restore SQLite's per-statement atomicity.
  - `backend/server/pg-worker.js` (new): worker-thread bridge; connects at startup so `openDb()` fails synchronously/loudly on unreachable Postgres. Async Postgres client driven synchronously via SharedArrayBuffers + `Atomics.wait` — one connection, serialised, same as SQLite.
  - `backend/server/db.js`: `DB_DRIVER=postgres|sqlite` (default sqlite). **Fail-closed:** `NODE_ENV=production` + anything but `DB_DRIVER=postgres` → refuse to start; `DB_DRIVER=postgres` + unreachable/misconfigured → FATAL, never a silent SQLite fallback. `pgMigrate()` applies `migrations/postgres.sql` on every boot (fresh + existing DBs). SQLite path untouched. The synchronous DB API is unchanged, so **no `server.js`/`bubu.js`/`push.js` call site changed** (~380 calls untouched).
  - `backend/server/pg-testutil.js`, `backend/server/test-pg-driver.js` (new): test support + 48-check driver verification.
- **Schema drift fixed:** concurrent P6 work added `revoked_access_tokens` + `users.token_version` to SQLite but not `postgres.sql` (first symptom: smoke logout 500 on PG). Both added to `postgres.sql`, `pgMigrate`, and `migrate-sqlite-to-pg.js` (which now also tolerates source DBs predating a table).
- **`test-security.js` deliberate behaviour change:** the prod-seed block now boots production on a fresh **PG** DB and verifies the seed gate in PG mode, and verifies the production-on-SQLite *refusal* in SQLite mode. The old "boot production on SQLite and expect success" check contradicted the fail-closed rule. Seed-gate behaviour itself unchanged.
- **`scripts/restore-verify.sh` finished:** step 3 now requires `--pg-target` (exit 2 without it), resets + migrates the SQLite backup into Postgres, boots production with `DB_DRIVER=postgres` — never silently verifies production on SQLite.
- **Docs:** `.env.example` (`DB_DRIVER`/`DATABASE_URL`/`PG*`), `server/README.md` (new Postgres driver section), `migrations/README.md` (Phase 8 note), `deploy/ecosystem.config.js` (comment), `PRODUCTION.md` §2.4 rewritten from "designed, not implemented" to implemented.

### Coordinator verification — all re-run personally, independent scratch DB/role (`bubu_verify`)

PostgreSQL 16 was installed and online on this VM when verification ran (`DB_DRIVER=postgres DATABASE_URL=postgresql://bubu_verify:…@127.0.0.1:5432/bubu_verify`):

| Suite | Postgres result | SQLite result |
|---|---|---|
| `test-pg-driver.js` | **48/48 PASS** | n/a |
| `test-security.js` | **174/174 PASS** | **171/171 PASS** |
| `test-payments.js` | **24/24 PASS** | 24/24 PASS |
| `test-pricing.js` | **57/57 PASS, 0 skipped** | 57/57 PASS |
| `test-push.js` | **43/43 PASS** | 43/43 PASS |
| `test-storage.js` | **51/51 PASS** | 51/51 PASS |
| `test-providers.js` | **37/37 PASS** | 37/37 PASS |
| `verify-spec.py` | **0 diffs (115 routes / 98 paths)** | 0 diffs |
| Smoke vs booted server | **145/145 PASS** (`:18082`, `/health` → `service: bubu-api`, `demo_otp: true`) | **145/145 PASS** (`:18083`, scratch copy of `kherja.db` via `KHERJA_DB`) |

Notes on the two numbers that need explaining:
- **Security 174 (PG) vs 171 (SQLite):** the prod-seed block counts differently per driver by design (PG boots production and checks the seed gate; SQLite checks the refusal). Both are ALL PASS.
- **Push on PG first crashed** in the coordinator's run: `PUSH TESTS CRASHED: Error: must be owner of database bubu_push_e2e_db (SQLSTATE 42501)` after 30 PASS / 0 FAIL — the scratch DB `bubu_push_e2e_db` was owned by P1's role `bubu_phase8`, not the coordinator's role. After dropping that stale scratch DB (as superuser), the re-run passed **43/43**. This is a scratch-ownership artifact, not a product bug — recorded here so the crash is not mistaken for a failure.
- **Earlier discrepancy resolved:** during the workstreams, the coordinator re-ran `test-security.js` while P1 was mid-edit and got 168/170 with 2 `prod seed` failures. Cause identified at the time (P1's new fail-closed rule vs P6's old prod-seed test expecting a production SQLite boot). P1 then updated the test; the final runs above (174/174 PG, 171/171 SQLite) confirm it is resolved.

### What P1 could NOT verify / P1 limits
- **TLS (`sslmode=require`) implemented but not live-tested** — no TLS Postgres endpoint on this VM; verify against the real managed endpoint at deploy time.
- **True concurrent claim race across two connections** not tested at driver level (single synchronous handle); verified sequentially (`changes` 1 then 0) and end-to-end via HTTP suites.
- **Single connection, no pool** — same serialisation as SQLite; pooling is a later optimisation.
- No load test, no Postgres replication/PITR test.

### Environment change during verification (recorded honestly)
Midway through the coordinator's verification the runtime service restarted and the VM came back **without PostgreSQL installed** (no `psql`, no `/usr/lib/postgresql`, no data directory; `pg_isready`/`pg_lsclusters` not found). Workspace files, Node 24, and the Android SDK survived. **All Postgres results above were obtained before that restart and stand as evidence from that environment.** Re-running any Postgres check on this VM now requires reinstalling PostgreSQL 16 first. The coordinator's scratch DB/role (`bubu_verify`) disappeared with that Postgres instance; P1's scratch role `bubu_phase8` and Phase 7 DBs went with it too. The `:8080` dev server (SQLite) was restarted by the coordinator after the restart and is healthy.

---

## 2. Priority 2 — Android build infrastructure [PARTIAL — wrapper + toolchain done, no task ran]

Workstream P2, full detail in `PHASE8_P2_ANDROID_BUILD_REPORT.md`.

### Done and coordinator-verified
- **JDK 17 + Android SDK 34 installed** (free, no accounts): OpenJDK `17.0.21.1` via apt; SDK at `~/Android/Sdk` — cmdline-tools 11076708, platform android-34, build-tools 34.0.0 (`aapt2` 2.19), platform-tools 37.0.3 (`adb` 1.0.41), licences accepted. `sdkmanager` itself could not fetch through the VM's authenticated proxy (JDK `HttpURLConnection.doTunneling` bug, exit 1), so packages were downloaded with `curl` from `dl.google.com` using URLs from the official `repository2-1.xml`, with exact byte sizes checked.
- **Reproducible Gradle Wrapper committed:** `android/gradlew` + `gradlew.bat` (canonical scripts from the Gradle 8.7.0 tag) and `gradle/wrapper/gradle-wrapper.jar` (43,453 bytes, extracted from the official Gradle 8.7 distribution, sha256 `cb0da675…` — matches Gradle's published Wrapper JAR checksum for 8.7). `gradle-wrapper.properties` pins `distributionSha256Sum=544c35d6…` (official, verified). **Coordinator re-ran `./gradlew --version`: Gradle 8.7, JVM 17.0.21.1 — confirmed.**
- **Two real build errors found and fixed without Gradle** (via `aapt2`, which works): unescaped apostrophes in `values/strings.xml` (2 strings) and `values-fr/strings.xml` (2 strings). **Coordinator re-ran `aapt2 compile` of `app/src/main/res`: exit 0 — confirmed.** A missing XML theme parent (`themes.xml` uses `Theme.Material3.DayNight.NoActionBar`, which no declared dependency provides — Compose Material3 1.3.0 ships no XML theme) was fixed by adding `com.google.android.material:material:1.12.0` to `app/build.gradle.kts`.
- **Release config / R8 reviewed statically:** minify + shrinkResources + `proguard-rules.pro` (serialization/Retrofit/Room/WorkManager/FCM keeps) look complete; release fail-fast on missing production URL and unsigned-without-keystore behaviour are correct as designed.
- No keystores, passwords, or `google-services.json` created or committed; BUBU icons untouched (`bubu_logo.png` md5 still `36cb5329…`, matching Phase 7). `android/local.properties` added (gitignored, `sdk.dir=/home/hatch/Android/Sdk`).

### What could NOT be built — exact evidence [coordinator-confirmed]
Every real Gradle task fails identically on this VM. The coordinator re-ran it personally:
- `./gradlew tasks --no-daemon` → fails fast with an SSL error (the sandbox proxy intercepts Java's HTTPS), and per P2's isolated socket tests the deeper cause is the sandbox denying outbound TCP from Java processes (`other_tcp: Deny`) — a Java client connecting to the (healthy, listening) Gradle daemon receives the policy text `muse: Other TCP connections is turned off…` (first byte `m` = 109). Python/curl loopback works; Java→loopback is blocked. Gradle 8.7 has no in-process mode, so **no task can run here**. This is a permission to be flipped, not a project bug, and it was not circumvented.
- **Consequence: no `testDebugUnitTest`, no `assembleDebug` (no APK), no `bundleRelease` (no AAB). Unit tests remain unexecuted.**
- Remaining blockers / next commands: flip `other_tcp` Deny → Ask (Muse settings → Permissions → Direct network protocols) or build on a normal machine/Android Studio — then run `./gradlew testDebugUnitTest` and `./gradlew assembleDebug` from `~/workspace/kherja-native/android/`. Release AAB additionally needs a real production URL (`kherja.api.base.url.release`, fail-fast blocked by design — do not invent one) and a release keystore (never commit). Then `./gradlew bundleRelease`.
- Minor: VM RAM is tight (~700 MB free; `org.gradle.jvmargs=-Xmx2048m` may swap) and `/tmp` is a 512 MB tmpfs — set `TMPDIR` to the home disk if a build spills temp files.

---

## 3. Priority 3 — iOS build infrastructure [DONE statically — no build can run here]

Workstream P3. **No iOS build is claimed anywhere — none can run on this VM** (evidence: `which xcodebuild` → not found, exit 1; `which swift swiftc xcrun` → not found; `uname` = Linux).

### Files changed / added
- `ios/KHERJA.xcodeproj/project.pbxproj` — added `KHERJA.entitlements` file reference (new ID `E3902EA422EF4667A140307B`), added it to the KHERJA group, set `CODE_SIGN_ENTITLEMENTS = KHERJA/KHERJA.entitlements` in both target configs, added Push `SystemCapabilities`. Diffed vs `project.pbxproj.bak-phase7`: nothing else changed.
- `ios/ExportOptions.plist` — **signing/export mismatch FIXED**: project `CODE_SIGN_STYLE = Automatic` vs export `signingStyle: manual` + empty `provisioningProfiles`/`signingCertificate`. Aligned the export file to the project (safer direction — manual would need certs/profiles that don't exist): `signingStyle: automatic`, manual-only keys removed, `teamID` still an EMPTY placeholder (never invented), `method: app-store-connect`.
- `ios/KHERJA/Services/APIClient.swift` — **real fail-closed bug fixed**: old `baseURL` fell back to `http://localhost:8080/api/v1` unconditionally; the production fallback sat behind a `guard` that could never fail (dead code). Now: Debug uses the plist value (localhost OK); Release ignores a `localhost`/`127.0.0.1` plist value and any missing/invalid value, using `https://api.kherja.dz/api/v1` (`productionBaseURL` constant) instead. The placeholder host is still unregistered — this prevents a *silent localhost* Release build; it does not make Release shippable. `Info.plist` keeps the localhost value as the Debug default.
- `ios/KHERJA/KHERJA.entitlements` (new) — `aps-environment` = `development`, no secrets. **Push entitlements were missing** (APNs Swift wiring existed but no `.entitlements` file, no `CODE_SIGN_ENTITLEMENTS`, no Push capability — a device build would never get a token). All three now exist. Still needs: Apple Developer account, Push enabled on the App ID, APNs `.p8` + Key ID + Team ID for the server.
- `ios/BUILD.md` (new) — reproducible Xcode workflow: prerequisites → first open → signing → API URL → unsigned simulator build → device/push check → version bump → Archive → Export/TestFlight, exact `xcodebuild` commands, CI section, troubleshooting table.
- `ios/scripts/verify-project.py` (new) — durable structural checker. **Coordinator re-ran it: `RESULT: ALL CHECKS PASS`.**
- `ios/RELEASE.md` (Phase 8 addendum at top only), `ios/README.md` (two lines corrected).

### Verification results [coordinator-verified via the script re-run]
- **File references: 69/69 resolve** (+ 1 built product `KHERJA.app`, expected absent). Phase 7 reported 68/68; the +1 is the new entitlements file. Braces 174/174, parens 29/29, 163 unique object IDs, 0 duplicates, 67 build files with 0 dangling refs.
- **Swift: 62 on disk == 62 referenced == 62 in Sources phase.** Resources phase contains `Assets.xcassets`, `LaunchScreen.storyboard`, `PrivacyInfo.xcprivacy`, `Localizable.xcstrings`, splash video.
- **Bundle/signing:** `dz.kherja.app`, iOS 17.0, Swift 5.0, marketing `1.0.0`, build `1`, `CODE_SIGN_STYLE = Automatic` (both configs), no `DEVELOPMENT_TEAM` baked in.
- **Plists:** `Info.plist`, `PrivacyInfo.xcprivacy`, `ExportOptions.plist` all parse. Display name BUBU; all 3 usage descriptions present; PrivacyInfo tracking=false, UserDefaults CA92.1 declared.
- **Strings/assets:** `Localizable.xcstrings` 370 keys, locales ar/en/fr, every key in all 3 locales; AppIcon 17 slots, all PNGs present with correct dimensions incl. 1024×1024.
- **Production API:** `Info.plist` still `http://localhost:8080/api/v1` (DEBUG value, correct for Debug). No `DEMO_OTP`/demo-code path in the app. Only `http` URLs in Swift are the localhost default + comments.
- **Branding untouched** — md5s identical to Phase 7: `bubu-logo.png` `36cb5329…`, `icon-1024.png` `1e2c878e…`, splash video `49658c3e…`.
- **CI note:** `.github/workflows/ios.yml` was created by the concurrent P5 workstream during P3's task; P3 verified it, updated its stale header (it claimed "no Push capability/entitlements" — now fixed) and added a step running `ios/scripts/verify-project.py ios`. It correctly distinguishes unsigned simulator build from the optional signed archive job.

### What could NOT be verified
- No build, archive, or TestFlight run — no macOS/Xcode. Swift code was checked for brace/paren balance only, **not compiled** — first-build compiler errors are still unknown and expected to be small.
- No shared scheme exists (`xcshareddata/xcschemes/` absent); Xcode auto-creates it on first open — BUILD.md §2 step 3 covers sharing/committing it; all commands use `-target KHERJA` until then.
- No device/simulator testing (APNs token round-trip, MapKit, deep links, OTP vs production server), no App Store Connect checks.
- `UIRequiredDeviceCapabilities = armv7` in `Info.plist` looks outdated for an iOS 17 target but is the stock Xcode template value and harmless — left unchanged, not claimed as a fix.

---

## 4. Priority 4 — Client application completion [DONE in files — uncompiled]

Workstream P4, full detail in `PHASE8_P4_CLIENT_REPORT.md`. No Xcode/Gradle build can run on this VM, so **all P4 changes are uncompiled**; first build will surface any typo. No runtime behaviour (permission-prompt timing, APNs/FCM round-trip, on-device locale/RTL/VoiceOver/TalkBack, touch targets under a finger) could be verified.

### iOS
- **Notification permission:** now requested exactly once, from `AppState.signIn(_:)` via `PushNotifications.requestPermissionAfterOnboarding()` — *after* onboarding/profile setup, on the home screen, never on cold launch or before sign-in (guarded by a `UserDefaults` flag; documented in code + `ios/README.md`). `configure()` no longer calls `registerForRemoteNotifications()`; registration happens only after grant, on the main thread. Settings toggle remains a second path.
- **Logout deregistration:** `AppState.signOut()` + `AuthService.signOut()` deregister first (`DELETE /notifications/devices`, new `APIClient.deregisterPushDevice`, body `{token}` — endpoint already existed server-side/OpenAPI), then server logout, then Keychain clear.
- **Version:** `AppVersion.current` from `CFBundleShortVersionString`, shown in Settings → About, used as `app_version`, plus `User-Agent: BUBU-iOS/<version>` on every request.
- **Currency/dates:** 17 raw `"\(x) DA"` display sites → `formatDZD(x)` (locale-aware); new locale-aware `formatDate` / `formatServerDateString` (earnings dates). SMS wire format untouched (machine contract).
- **Statuses localised:** withdrawal + support-ticket raw statuses → `statusLabel` (+8 new keys, unknown values fall back to raw).
- **Touch/a11y:** `kherjaMinTouchTarget()` (44pt) on small buttons in BookRide/BUBU chat; Skip localised + 44pt + real label; chat send button label+hint.

### Android
- **FCM:** new `PushRegistrar.fetchAndRegisterToken()` (Firebase token fetch, no-op without Firebase so sign-in never fails), called on sign-in (both sites) and cold start; `deregister()` on logout → new `DELETE /notifications/devices` (`@HTTP`, since `@DELETE` forbids `@Body`).
- **`google-services.json`:** new `app/google-services.json.example` (exact shape, `REPLACE_ME_*` only — no real file created, verified absent). Release-build guard in `app/build.gradle.kts` fails fast with instructions if the real file is missing/still template; debug unaffected.
- **Version:** `BuildConfig.VERSION_NAME` as `app_version`, shown in Settings → About, `User-Agent: BUBU-Android/<version>` header.
- **Currency/dates:** 11 raw `"${x} DA"` sites → `formatDzd(x)`; new `formatIsoDate()` (device locale) for tracking-event timestamps.
- **Statuses localised:** Activity ride rows showed raw `"SEARCHING"` — new `rideStatusLabelRes()` + 11 `ride_status_*` keys (values copied from iOS); parcel stage, goods status, support category/status all localised now.
- **Touch/a11y:** all 8 Settings buttons → 48dp min height; driver online toggle's hardcoded English contentDescription localised; Splash Skip localised.

### Both — error honesty (2 real bugs fixed)
Audited every ViewModel `catch`/success path. **Fixed:** Android `NegotiationViewModel.declineOffer` reported "Offer declined." unconditionally even on failure/offline (now gated on a confirmed result, mirroring `acceptOffer`); Android `GoodsViewModel.book` called `onDone()` on failed creation (now gated). Parcel/ride booking navigations verified honest (repositories always return a Pending-Sync-labelled local object; `SYNC_FAILED` surfaces with retry). Offline 4-state sync verified present and identical in both apps, all 3 locales. Refresh/logout verified: iOS refresh-once-and-retry, Android refresh-once + clear-only-on-dead-refresh; logout clears tokens on both.

### Translation parity (before → after) [workstream-reported, spot-checked]
- **Per-locale missing keys: 0 → 0 on both platforms.** iOS 359 → **370 keys** (coordinator note: P3's verifier independently confirmed 370 keys, 0 missing per locale); Android 298 → **318 keys** per locale (en/ar/fr identical sets).
- Cross-platform name-only gap: iOS-only 171 → **165**, Android-only 110 → **113** — the remainder is mostly same-concept naming divergence with identical values, not missing translations. New keys added: iOS +11, Android +20 (values copied from the other platform's existing translations; no invented copy).
- String fixes: FR `tu` → `vous` in 4 iOS / 2 Android keys (rest of app uses `vous`); Android AR `driver_online_blocked` ("can't connect to the internet" — wrong nuance) fixed to the iOS AR wording. FR `Notifications`/`Documents`/etc. identical to EN are correct borrowings, not errors.

### Verification [workstream-reported]
- Parity recount: iOS 370 keys/0 missing; Android 318/locale/0 diffs; sync states confirmed both apps.
- Residual raw-DA grep: only hit is inside `formatDZD` itself; raw-status grep: **0 hits**; no hardcoded `"Skip"`/`"Go online"` remain; `"1.0.0"` only in `Info.plist`/`versionName`/fallback/comments.
- Brace balance: **0 unbalanced of 36 edited files**; `xcstrings` = valid JSON, all 3 `strings.xml` = valid XML, template = valid JSON with `REPLACE_ME`; real `google-services.json` confirmed absent; `DELETE /notifications/devices` confirmed in `server.js` + OpenAPI.
- **Incidents (fixed, disclosed):** P4's Android edit script re-ran 3× after early failures and duplicated blocks (Common helpers ×4, ApiService deregister ×4, PushRegistrar token ×3, KherjaApp block ×2, DriverFlow label ×2, duplicate imports). All found by the duplicate sweep, deduped, re-verified to exactly one copy each. The `ElementTree` rewrite stripped all `<!-- ios: … -->` comments from the 3 Android `strings.xml` files; regenerated textually from the exact-name parity map (143/file). Values were never affected.

### Remaining client items
- Phase 7 carry-overs (no build ever ran; no live SMS/payments/push/maps/S3/hosting; no Postgres runtime — now resolved at driver level, see §1; inbound SMS/BUBU LLM/splash sounds missing), plus: first-build verification of these changes, real-device RTL/a11y pass, native-speaker review, and an observed session asymmetry — on refresh-token failure Android signs the user out while iOS keeps stale tokens and shows "Session expired…" until manual sign-out (both match their documented designs; unifying them needs user/coordinator approval, so P4 left the behaviour unchanged).

---

## 5. Priority 5 — Automated CI [DONE, files only — not activated]

Workstream P5. All work is files-only; nothing was activated, pushed, or spent. Repo is NOT on GitHub yet.

### Workflow files created (`.github/workflows/`, new directory)
- `backend.yml` — Node 24, zero-deps verification, all 7 backend suites, `verify-spec.py`, security checks. No secrets used; `DEMO_OTP=true` only for the scratch smoke server; committed `kherja.db` never written (smoke runs on a `$RUNNER_TEMP` copy). Fails on any non-zero step; no `continue-on-error` (the only `|| true` occurrences are in `always()` cleanup steps that kill the scratch server).
- `android.yml` — JDK 17 + Android SDK 34, `testDebugUnitTest` + unsigned `assembleDebug`. Release AAB is a separate job gated on signing secrets (keystore base64 decoded only to `$RUNNER_TEMP`, deleted in an `always()` step) + production-URL secret. **Coordinator fix (Phase 8):** P5's version used a pinned system Gradle because the wrapper was missing at the time; P2 then committed the wrapper, so the coordinator updated `android.yml` to use `./gradlew` + `gradle/wrapper-validation-action@v2` (10 `./gradlew` references, 0 bare `gradle` invocations left) and re-validated the YAML. Key finding from P5 stands: the release job is blocked on a real keystore + production URL.
- `ios.yml` — macOS 15, unsigned simulator `build` with `CODE_SIGNING_ALLOWED=NO`. Uses `-target KHERJA`, not `-scheme`, because the repo has **no shared scheme and exactly one native target, no test target** (so `xcodebuild test` is impossible — stated in the file). Signed Archive + Export is a separate job gated on Apple secrets; it generates its export plist in `$RUNNER_TEMP` (the committed `ExportOptions.plist` is a template with empty values) and **fails closed while `Info.plist` `KHERJA_API_BASE_URL` is still `http://localhost:8080/api/v1`** (verified: that is its current value).

Each file's header states plainly that the repo is NOT on GitHub yet and nothing runs until it is pushed and Actions enabled. No BUBU branding/logo changes; no keystores, passwords, or real values committed anywhere.

### Validation [coordinator-verified]
- `python3 -c "import yaml; ..."` over all three files (yamllint is not installed on this VM): **ALL THREE WORKFLOWS: VALID YAML, STRUCTURE OK** — re-validated by the coordinator after the `android.yml` fix. (One quirk: PyYAML parses the `on:` key as boolean `True` — a loader artifact, not a workflow error; GitHub parses it as `on`.)
- Referenced-path check (P5): all 27 referenced files verified to exist (all 7 test suites, `server.js`/`db.js`/etc., `verify-spec.py`, `openapi.yaml`, `kherja.db`, Android Gradle files + both unit-test files `SyncBackoffTest.kt`/`ModelsWireFormatTest.kt`, iOS `project.pbxproj`/`Info.plist`/`ExportOptions.plist`). Zero missing.
- Action versions: `actions/checkout@v4`, `setup-node@v4`, `setup-python@v5`, `setup-java@v4`, `upload-artifact@v4`, `android-actions/setup-android@v3`, `gradle/actions/setup-gradle@v4`, `gradle/wrapper-validation-action@v2`.

### Local backend run [workstream-reported, consistent with coordinator's own runs in §1]
Exact `backend.yml` steps, same order (script `/tmp/p5-backend-ci.sh`, full log `/tmp/p5-backend-ci.log`, 570 lines, overall EXIT=0), Node v24.22.1: zero-deps + `node --check` OK; `verify-spec.py` **0 diffs**; security **147/147** (pre-P6 code — now 174/174 on PG / 171/171 on SQLite, see §1/§6); providers 37/37; storage 51/51; push 43/43; pricing 57/57; payments 24/24; smoke **145/145**. Total **554/554 checks pass**. Committed `kherja.db` verified untouched afterwards (md5 `a87b2d8a…`, mtime unchanged 2026-11-29 19:59:49); scratch server killed, port 18081 free.

### What CI can and cannot prove
- **Can prove (once on GitHub):** backend suites + spec sync on every push/PR, exactly as re-run locally.
- **Cannot prove without runners/secrets:** Android/iOS — no build of either has ever run. The workflows are written from verified repo facts (AGP 8.5.2 / Kotlin 2.0.21 / SDK 34 / JDK 17; Xcode project iOS 17.0 / Swift 5.0 / bundle `dz.kherja.app`), but the first real run on GitHub runners is untested and will likely surface issues (e.g. Gradle 8.7 download, `setup-android` package availability, Xcode version on `macos-15`).
- **Cannot prove at all in CI:** real SMS, payments, push, maps, S3, or production deployment — all need user accounts/keys and are stubbed/`log` in tests by design.

### Remaining CI blockers
1. **Repo not on GitHub** — workflows are inert files until the user pushes the repo and enables Actions (deferred by user decision; do not push without approval).
2. **Android:** release AAB blocked on real keystore + `KHERJA_KEYSTORE_*` + `KHERJA_API_BASE_URL_RELEASE` secrets + a deployed production backend. No `google-services.json` (no Firebase project) — FCM can't work yet.
3. **iOS:** signed archive blocked on Apple Developer account ($99/yr) + distribution cert + provisioning profile + Team ID + production API URL. Also: no test target exists (add one to enable `xcodebuild test`), no shared scheme (consider committing one), `DEVELOPMENT_TEAM` absent. Push capability/entitlements now exist (P3).
4. **No branch filter** in any workflow (`on: push/pull_request` unfiltered) — add `branches: [ main ]` once the repo's default branch is known.

---

## 6. Priority 6 — Final security audit [DONE — 8 fixes, suites green]

Workstream P6. **No BUBU logo/branding touched. No spending, accounts, deployment, or live data. The live `kherja.db` is untouched** (mtime 2026-11-29 19:59, 585,728 bytes — coordinator-confirmed). The Phase 7 `:8080` dev server was running pre-P6 code at P6's finish; the coordinator restarted it on the final code afterwards.

### Baselines (before any edit, all on scratch DBs/ports)
`node test-security.js` → **147/147 PASS** · `node test-payments.js` → **24/24 PASS** · smoke → **145/145 PASS**.

### Issues found and FIXED (all verified live against scratch servers; coordinator spot-checked `otpHash`, `safeEqualStr`, `revoked_access_tokens` present in the files)

**F1 — Logout was a server-side no-op (HIGH, confirmed live).** `POST /auth/logout` with an empty body (exactly what iOS sent) revoked nothing: after logout the access token still returned `200` and the refresh token still issued new access tokens (30-day validity). Root cause: revocation only happened when the client sent `refresh_token` in the body or `all_devices=true`.
- Fix in `server.js`: access tokens now carry `jti` (random id), `v` (user `token_version` generation), `rid` (paired refresh-token row id). `verifyAccessToken()` rejects denylisted `jti`s and stale generations; `logout` denylists the current access token, revokes the paired refresh token via `rid` (body-token path kept for old clients/tokens), and `all_devices` revokes all refresh tokens **and** bumps `token_version`, killing every access token at once. `db.js`: new `revoked_access_tokens` table (SCHEMA) + `users.token_version` migration step 8; expired denylist rows purged by `purgeExpiredOtps()`. Pre-P6 tokens (no `jti`/`v`/`rid`) keep working (`v` defaults to 0). iOS `APIClient.swift` `logout()`: now also sends `refresh_token`. `openapi.yaml`: logout summary + `refresh_token` property updated to match.
- Live re-probe: plain logout → `GET /users/me` **401**, refresh → **401** (was 200/200).

**F2 — OTP codes stored as fast SHA-256 (MEDIUM).** `sha256(code + '|kherja-otp-salt')`: a leaked `otp_codes` table lets anyone brute-force every live 6-digit code offline in seconds.
- Fix in `db.js`: new `otpHash()`/`otpVerify()` using the existing scrypt (`pinHash`/`pinVerify`, ~60 ms); dual-format verify keeps legacy rows working. `server.js` now uses them; the old direct `!==` string comparison is gone (constant-time compare via `safeEqualHex`).

**F3 — Fresh production DBs were seeded with demo accounts (MEDIUM, confirmed live).** Starting a prod server on an empty DB created super_admin `+213555000000`, Samira `+213555123456`, Karim `+213555987654` plus a completed ride/parcel — reachable by phone number once a real SMS provider is wired, and test pollution in prod.
- Fix in `db.js` `seed()`: when `NODE_ENV=production`, only the `platform_config` row is created (0 users, 0 rides, 0 parcels); dev seeding is unchanged. `server.js` `getConfig()` also got a null-guard returning documented defaults if the config row is ever missing.
- Live re-probe (fresh DB, prod, 32-char secret): `users: 0 | config: 1 | rides: 0`, log `production database: platform_config only, no demo accounts seeded`.

**F4 — Offline-request IDOR (MEDIUM, confirmed live).** `GET /offline-requests/:id` called `offlineAuth()` but discarded the result — any logged-in user could read anyone's request (phone + pickup/dropoff). Stranger GET returned **200**.
- Fix in `server.js`: owner (phone match) or admin may read; the trusted SMS gateway (shared-secret intake) may read any, as before. Live re-probe: stranger → **403** `Not your offline request`, owner → 200, admin → 200.

**F5 — SMS gateway secret compared with `===` (LOW).** Timing side-channel on an unauthenticated endpoint. Fix: new `safeEqualStr()` (length check + `timingSafeEqual`) used for the comparison.

**F6 — Webhook / admin-confirm ledger not atomic with the status flip (LOW).** Both did `UPDATE payments SET status='paid'` then `postPaymentLedger()` outside any transaction — a ledger failure left a payment marked paid with no ledger rows. Fix: split `postPaymentLedger()` into wrapper + `postPaymentLedgerTx()` (no own transaction); webhook paid path and `POST /admin/payments/:id/confirm` now run status flip + ledger in one `withTransaction`.

**F7 — Upload size caps contradicted storage (LOW, confirmed live).** Server `readBody` capped everything at 5 MiB and nginx `client_max_body_size 1m`, while storage allows 10 MiB — legitimate 1–10 MiB document uploads would fail in production. A 6 MiB PNG upload returned 400 before the fix. Fix: `server.js` `readBody(req, maxBytes)` — multipart uploads get `STORAGE_MAX_FILE_BYTES + 1 MiB`, JSON stays 5 MiB; `backend/deploy/nginx/kherja.conf` gains a `/api/v1/drivers/documents` location with `client_max_body_size 11m`. Live re-probe: 6 MiB PNG → **201**; 12 MiB → rejected (transport reset, see O4), server stays up.

**F8 — Device-token prefix in logs (LOW).** `push.js` logged the first 12 chars of push device tokens. Fix: log line now records platform + title/body only.

**Hardening (same diff):** `Strict-Transport-Security: max-age=63072000; includeSubDomains` added to Node `securityHeaders()` (nginx already sends it; direct-to-Node deployments must not silently lose it — verified present in `curl -I`); `readBody` O(n²) chunk re-sum replaced with an incremental total; `backend/admin/admin.html` stale comment claiming `GET /offline-requests/{id}` is "without authentication" corrected.

### Verified OK, no change needed
- **PIN hashing**: scrypt `N=16384,r=8,p=1`, 32-byte key, 16-byte salt, DoS guard on params, `timingSafeEqual`, dual-format verify + lazy upgrade — code re-read, untouched.
- **Rate limits, tested live**: OTP sends 5/hr → 6th **429**; OTP verify 5 wrong attempts → correct code then **401**; BUBU chat 20/min (suite); offline intake 5/hr (suite).
- **Suspension**: pre-existing access token of a suspended staff member → **401** immediately (`verifyAccessToken` checks status on every request); refresh → 401.
- **Admin permission matrix, tested live** with a limited staff user (`drivers.view`, `rides.view`): `/admin/drivers` 200, `/admin/rides` 200, `/admin/finance` 403, `/admin/users` 403, `/admin/audit` 403, pricing PATCH 403, staff create 403, payment confirm 403. Role changes / staff suspension still super_admin-only in code.
- **SQL injection**: grep over all server SQL — every query uses `?` placeholders; dynamic WHERE clauses interpolate only fixed column fragments, values are bound. `PRAGMA table_info(${name})` / `ALTER TABLE … ADD COLUMN` in `db.js` use hardcoded internal names only. Suite §5 SQLi checks pass.
- **Secrets/logs**: no hardcoded secrets anywhere (only the documented insecure dev-default `TOKEN_SECRET` + `DEMO_OTP` code `123456`, both fail-closed in prod); `.env.example` values all empty; no `.env`, `.p8`, keystore, or `google-services.json` in the repo; no secrets in logs — probe requests carrying `?token=SECRET_TOKEN_XYZ&otp=123456` and `Bearer SECRET_BEARER_XYZ` left **0** matches in the server log (access log is path-only, no query/body/headers).
- **Documents**: keys are `documents/<uuid>/<type>/<uuid>.<ext>` (unpredictable, traversal rejected by `validateObjectKey`); valid signed URL → 200, tampered sig → 400, unsigned → 400, traversal attempt → 400, stranger listing via API → 404; MIME allowlist + magic-byte sniffing + 10 MiB cap intact. Signed URLs are bearer capabilities for 15 min by design. `storage_key` is exposed in `documentOut` — kept deliberately: the idempotency replay path re-issues fresh URLs from it, and it is useless without a signed URL.
- **Payments webhook**: signature verification (hex / `sha256=` / Chargily `t,v1`) is constant-time; re-ran `test-payments.js` → **24/24** (incl. replay/terminal-state cases).
- **Clients**: iOS tokens in Keychain, Android in `EncryptedSharedPreferences` (with a legacy plain-DataStore migration); Android release builds fail fast on non-HTTPS / unset prod URL; iOS `UserDefaults` holds only queued offline requests + legal cache, no tokens. Admin console escapes all user data via `esc()`; the one unescaped interpolation is server-computed numbers only. CI workflows use GitHub secrets only (no secrets in `backend.yml`).

### Tests / probes run (P6, actual outputs)
- `node test-security.js` → **174/174 PASS** (147 baseline + 27 new §12) — **coordinator note:** this 174/174 was on the pre-P1-final code; after P1's prod-seed test rewrite the coordinator re-ran it: **174/174 on Postgres, 171/171 on SQLite** (see §1). All green either way.
- `node test-payments.js` → **24/24 PASS** · smoke → **145/145 PASS** · `test-pricing.js` → **57/57** · `test-providers.js` → **37/37** · `test-push.js` → **43/43** · `test-storage.js` → **51/51** · `python3 verify-spec.py` → **0 diffs (115 routes / 98 paths)**.
- Prod-guard matrix re-run on the new code: prod+`DEMO_OTP=true` → exit 1; prod+short secret → exit 1; prod+missing secret → exit 1; prod+32-char secret → starts, `/health demo_otp:false`, send-otp returns `{"expires_in_seconds":300}` with no code; dev `DEMO_OTP=true` still works.
- Live probes (scripts `/tmp/p6-probes.py`, `/tmp/p6-probes2.py`, scratch `:18081` on a copy DB): logout, offline IDOR, staff matrix, document download, OTP rate limit, log-leak (0 secrets), 6 MiB upload 201.

### Remaining security open items
- **O1 — No native build ever ran:** the iOS logout change is syntactically idiomatic but **uncompiled** (no Xcode on this VM); the nginx config change could not be syntax-checked (`nginx -t` — no nginx binary here), though it mirrors existing location blocks.
- **O2 — No per-IP/global rate limiting.** Only per-phone/per-user caps exist in Node (OTP 5/hr, verify 5/code, BUBU 20/min, offline 5/hr). An attacker can spray OTP sends across many phones (SMS-cost / harassment vector once a real SMS provider is live). Nginx's `10r/s` auth zone is the second layer in prod; direct-to-Node deployments have no equivalent. Recommend an IP limiter behind the trusted proxy, or rely on the nginx zone.
- **O3 — Webhook signatures have no timestamp-freshness check.** Deliberate: provider retries legitimately arrive late; replay defence is idempotency + terminal-state guards (verified 24/24).
- **O4 — Oversize bodies get a connection reset, not a clean 413.** Pre-existing behaviour (`req.destroy()`), unchanged by this work; the server is unaffected.
- **O5 — Per-request cost of revocation:** one extra PK lookup on `revoked_access_tokens` per authenticated request (negligible).
- **O6 — Phase 7 carry-overs, still open:** no live SMS / payments / push / maps / S3, no production deployment/host/domain/TLS, inbound SMS, BUBU LLM, and splash sound files still missing. (Postgres driver swap is now DONE — see §1.)

---

## 7. Priority 7 — Export & portability

Workstream P7 (verification + documentation only, no source code modified). Full detail in `EXPORT.md`. Summary:

- **Backup verification — hash MATCH, but the backup is STALE.** File `~/workspace/backups/bubu-phase8-backup-2026-11-29.tar.gz` (101,513,811 bytes), SHA-256 measured `c9ec40cf691ae892f7540424732b46bb296f911a724c458da10d98aa66f77b7f` — exact match; `gzip -t` OK. Entries: **381 total = 299 files + 82 directories** (kherja-native 237 files, bubu 52, kherja-summary 10). Confirmed present: `kherja.db` (585,728 bytes), `postgres.sql`, `BUBU_PRODUCTION_READINESS_REPORT.md`, `FINAL_REPORT.md`, all Phase 1–5/7 reports, BU icon, BUBU-driving-car logo, splash videos. **Missing: 18 files in the live tree but NOT in the backup**, because it was taken at 20:06, before Phase 8 finished (reports landed 20:17–20:32): the Postgres driver (`pgwire.js`, `pg-worker.js`, `pg-testutil.js`, `test-pg-driver.js`), Gradle wrapper (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`), all 3 GitHub Actions workflows, `ios/BUILD.md`, `KHERJA.entitlements`, `ios/scripts/verify-project.py`, `google-services.json.example`, and the three Phase 8 reports (P1, P2, P4). The old backup is a Phase 8 *start* snapshot, not a final one.
- **New export archive (created by P7 — quick and safe, old backup untouched):** `~/workspace/backups/bubu-phase8-export-2026-11-29-2140.tar.gz`, 101,397,724 bytes, SHA-256 `c9c209ece04a2f11511e20fc974a4425d1f84dc658fecdfdd45baf475966a4a7` (coordinator re-verified the first 16 hex chars `c9c209ece04a2f11` via `sha256sum`). Verified: **396 entries = 311 files + 85 dirs**, gzip OK, all spot-check files present, `local.properties` and `kherja.db.bak-*` correctly absent (0 hits), `gradlew` executable bit preserved, extracted splash video md5 matches the live tree.
- **Live inventory (measured):** `kherja-native/`: **255 files** (27 MB) — iOS 98 files (**62 Swift**), Android 89 files (**48 Kotlin** + 3 `.kts`), backend 51 files (**20 JS** in `server/`), 3 workflows, 14 root `.md` docs. `bubu/`: 52 files (76 MB). `kherja-summary/`: 10 files.
- **Branding verified:** splash video md5 `49658c3e06a0e9e20de84ec0b4329230` identical in `bubu/`, iOS, and Android; BUBU logo md5 `36cb5329…` referenced from both apps + admin; AppIcon 17/17 PNGs present. No branding modified.
- **Exclusions:** only one `.gitignore` existed in the repo: `android/.gitignore`. Its exclusions are all correct (local.properties, build/, `.gradle/`, `*.jks`/`*.keystore`, `google-services.json`, IDE noise). Verified NOT ignored: wrapper jar, icons, splash mp4, migrations. **Gap found: no root/iOS/backend `.gitignore`** (a future `git add .` would sweep up `kherja.db`, `.bak-*` snapshots, and any future `.env`/DerivedData).
  - **Coordinator fix:** added root `.gitignore` (`~/workspace/kherja-native/.gitignore`) covering `.env`, keystores, `.p8`, `google-services.json`, `kherja.db` + `.bak-*`, `storage-data/`, build outputs, DerivedData, OS/editor noise. Verified with real git semantics in a scratch repo: `kherja.db`, `.env`, `DerivedData/`, `android/app/build/` are ignored; wrapper jar, `gradlew`, icons, splash mp4, migrations, `.env.example`, workflows are NOT ignored.
- **`.env.example` is clean** (all values empty; no secret-like patterns). No real `.env`, keystore, `google-services.json`, or `.p8` exists in the repo. One warning recorded: `server.js`/`test-security.js` contain a hardcoded **insecure dev-default TOKEN_SECRET** (server prints a warning; production refuses short secrets) — never run outside localhost without a real secret.
- **Deliverable:** `EXPORT.md` — full export procedure (exact tar/zip commands, exclusions), verification procedure (checksums, entry list, 23 spot checks), how to continue development outside Muse (prereqs + first commands per platform, report locations, the 10 user account/key/device dependencies), and honest limitations.

---

## 8. Files changed in Phase 8 (complete list)

### Backend (`backend/server/`)
- **Added:** `pgwire.js`, `pg-worker.js`, `pg-testutil.js`, `test-pg-driver.js`
- **Edited:** `db.js` (Postgres driver, fail-closed guards, `revoked_access_tokens`, `users.token_version` migration step 8, `otpHash`/`otpVerify`, production seed gate), `server.js` (token `jti`/`v`/`rid`, revocation, logout rewrite, OTP scrypt, denylist purge, `getConfig` null-guard, `safeEqualStr`, offline GET ownership, `postPaymentLedgerTx` + atomic webhook/admin-confirm, `readBody` limits + O(n²) fix, HSTS, BUBU strings from Phase 7 untouched), `push.js` (token prefix removed from log), `test-security.js` (new §12, 27 checks; prod-seed block rewritten for PG), `openapi.yaml` (logout description + `refresh_token` field)
- **Edited (docs):** `server/README.md` (Postgres driver section), `.env.example` (`DB_DRIVER`/`DATABASE_URL`/`PG*`)

### Backend (migrations, scripts, deploy)
- **Edited:** `migrations/postgres.sql` (`revoked_access_tokens`, `users.token_version`), `migrations/README.md` (Phase 8 note), `scripts/migrate-sqlite-to-pg.js` (tolerates source DBs predating a table), `scripts/restore-verify.sh` (step 3 requires `--pg-target`), `deploy/ecosystem.config.js` (comment), `deploy/nginx/kherja.conf` (documents-upload location, `client_max_body_size 11m`), `PRODUCTION.md` (§2.4 rewritten), `backend/admin/admin.html` (stale offline-auth comment)

### iOS
- **Added:** `KHERJA/KHERJA.entitlements`, `BUILD.md`, `scripts/verify-project.py`
- **Edited:** `KHERJA.xcodeproj/project.pbxproj` (entitlements ref + capability), `ExportOptions.plist` (signingStyle automatic), `KHERJA/Services/APIClient.swift` (fail-closed Release base URL; logout sends `refresh_token`), `RELEASE.md` (Phase 8 addendum), `README.md` (Push lines corrected)
- **Edited (P4, uncompiled):** notification-permission flow, `AppState`/`AuthService` logout deregistration, `AppVersion`, `formatDZD`/`formatDate` (17 sites), status labels, touch targets, a11y labels — see `PHASE8_P4_CLIENT_REPORT.md` for the per-file list (36 files edited across both clients, 0 unbalanced braces)

### Android
- **Added:** `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `local.properties` (gitignored), `app/google-services.json.example`
- **Edited:** `gradle/wrapper/gradle-wrapper.properties` (distribution SHA-256 pin), `app/build.gradle.kts` (MDC dep; FCM release guard), `app/src/main/res/values/strings.xml`, `app/src/main/res/values-fr/strings.xml` (apostrophe fixes), `README.md` (Phase 8 section)
- **Edited (P4, uncompiled):** `PushRegistrar`, FCM registration/deregistration, version/User-Agent, `formatDzd`/`formatIsoDate` (11 sites), status labels, 48dp touch targets, a11y — see `PHASE8_P4_CLIENT_REPORT.md`

### Repo root / CI
- **Added:** `.github/workflows/backend.yml`, `.github/workflows/android.yml`, `.github/workflows/ios.yml`, `.gitignore` (coordinator)
- **Edited (coordinator):** `.github/workflows/android.yml` (wrapper committed → `./gradlew` + `wrapper-validation-action@v2`; re-validated YAML OK)

### Reports (new, this phase)
- `BUBU_PHASE8_ENGINEERING_REPORT.md` (this file), `BUBU_MUSE_EXPORT_READINESS.md`, `EXPORT.md`, `PHASE8_WORKSTREAM_P1.md`, `PHASE8_P2_ANDROID_BUILD_REPORT.md`, `PHASE8_P4_CLIENT_REPORT.md`
- **Unchanged by Phase 8:** BUBU logo / launcher icon / splash video (md5s verified identical to Phase 7); `FINAL_REPORT.md` and `BUBU_PRODUCTION_READINESS_REPORT.md` (historical records, not rewritten).

---

## 9. Remaining blockers (why there is still no GO)

1. **No native build has ever run.** Android: Gradle tasks blocked by the sandbox denying Java loopback TCP (flip `other_tcp` Deny → Ask, or build on a normal machine). iOS: no macOS/Xcode on this VM. First builds on real machines remain the single biggest technical unknown.
2. **No external service live** — SMS, Chargily/SATIM, FCM service account, APNs `.p8`/Key/Team, maps key, S3 bucket: all in log/manual/haversine fallback by design.
3. **No production deployment** — no host, domain, TLS, production DB; the app has never run on a managed Postgres (local PG 16 only; `sslmode=require` untested); no `db-pg.js` driver swap was needed (the P1 driver is in `db.js`/`pgwire.js`) but production wiring (managed DB URL, secrets) is still to be done.
4. **No GitHub repo yet** — CI workflows are inert files; `android.yml` is now `./gradlew`-correct (coordinator fix) but untested on runners.
5. **Postgres driver limits:** single connection, no pool; no load test; no replication/PITR test; TLS untested.
6. **Security open items:** no per-IP/global rate limiting (O2); oversize bodies get a connection reset, not a clean 413 (O4); webhook signatures have no timestamp-freshness check by design (O3).
7. **Client:** all P4 changes uncompiled; no real-device RTL/a11y pass; no native-speaker string review; session refresh-failure asymmetry (Android signs out, iOS keeps stale tokens); splash sound files (`moto-engine.mp3`/`moto-horn.mp3`) still missing; inbound SMS + BUBU LLM still not built.
8. **Data:** dev `kherja.db` contains test pollution — production needs a fresh seed + a real super_admin account (and with P6's fix, production seeding now creates zero demo accounts, so the first super_admin must be created deliberately).
9. **Environment note:** the runtime service restarted mid-verification and came back without PostgreSQL installed. Any future Postgres verification on this VM needs PostgreSQL 16 reinstalled first.

---

## 10. Exact manual actions required from the user (in order)

1. **First builds (biggest unknown):** on a Mac with Xcode 15+: `python3 ios/scripts/verify-project.py .`, then `ios/BUILD.md` §4 unsigned simulator build; fix only what the compiler reports; share + commit the Xcode scheme. On Android Studio (or after flipping `other_tcp` Deny → Ask in Muse settings): `./gradlew testDebugUnitTest`, then `./gradlew assembleDebug` from `~/workspace/kherja-native/android/`.
2. **Apple Developer account ($99/yr)** → set Team (bundle ID stays `dz.kherja.app`); enable Push on the App ID; share the Xcode scheme; create distribution cert + provisioning profile; fill `teamID` in `ExportOptions.plist` locally only.
3. **Domain + hosting:** register a real BUBU domain (replace the unregistered `api.kherja.dz` placeholder everywhere), provision a host, TLS, and a managed PostgreSQL 16 instance; set `DATABASE_URL` (with `sslmode=require`) + `DB_DRIVER=postgres` + a 32+-char `TOKEN_SECRET` in production env; deploy with `backend/deploy/` (systemd/PM2 + nginx + backup timer); run `scripts/restore-verify.sh <backup> --pg-target …` and confirm `/health` shows `demo_otp:false`.
4. **SMS:** obtain a provider account + sender number; set the SMS env vars; verify a real OTP end-to-end. (Inbound SMS for KHERJA Offline is still not built — separate work.)
5. **Payments:** obtain a Chargily Pay or direct SATIM account; set provider env + webhook secret; verify a real payment + refund + webhook delivery.
6. **Push:** Firebase project → real `google-services.json` (Android) + service-account JSON for the server; Apple `.p8` + Key ID + Team ID for APNs; verify a real device token round-trip on iOS and Android.
7. **Maps:** obtain a Google Maps (or Mapbox) API key; verify live routing changes a fare (haversine fallback stays as the safety net).
8. **Storage:** obtain an S3-compatible bucket + credentials; set `STORAGE_*` env vars; verify a real document upload/download.
9. **Accounts/data:** create the real super_admin on the production DB (production seeding creates zero demo accounts by design); seed fresh production data; run the 15-point UAT (`PHASE7_UAT_ADMIN_REPORT.md`) against production.
10. **Sound files:** supply real `moto-engine.mp3` and `moto-horn.mp3` for the splash intro (hooks exist, files don't).
11. **Human checks:** native-speaker review of AR/FR strings; device passes (small phones, large text, RTL Arabic, VoiceOver/TalkBack, offline flows, deep links); decide on unifying the session refresh-failure behaviour (P4 note).
12. **GitHub (when ready):** push the repo, enable Actions, add `branches: [ main ]` to the workflows, add the signing/production secrets, and watch the first CI runs (backend should pass; Android/iOS first runs are untested).

---

## 11. Test-command index (so any result above can be reproduced)

All commands run from `~/workspace/kherja-native/backend/server/` unless noted. SQLite = no `DB_DRIVER`/`DATABASE_URL` set. Postgres = `DB_DRIVER=postgres DATABASE_URL=postgresql://<role>:<password>@127.0.0.1:5432/<db>` (coordinator used a scratch role `bubu_verify` with CREATEDB; P1 used `bubu_phase8`).

```sh
node test-pg-driver.js            # PG only — 48/48
node test-security.js             # PG 174/174 · SQLite 171/171
node test-payments.js             # 24/24
node test-pricing.js              # 57/57, 0 skipped
node test-push.js                 # 43/43
node test-storage.js              # 51/51
node test-providers.js            # 37/37
python3 verify-spec.py            # 0 diffs (115 routes / 98 paths)
# Smoke (boot a server first, scratch DB only):
DEMO_OTP=true PORT=18082 node server.js   # + DB_DRIVER/DATABASE_URL for PG
KHERJA_BASE=http://localhost:18082/api/v1 node test-smoke.js   # 145/145
# iOS structure:
python3 ios/scripts/verify-project.py ios   # ALL CHECKS PASS (69/69 refs)
# Android:
./gradlew --version                 # Gradle 8.7 / JVM 17 (works)
./gradlew testDebugUnitTest         # BLOCKED on this VM (Java loopback TCP denied)
~/Android/Sdk/build-tools/34.0.0/aapt2 compile --dir app/src/main/res -o /tmp/x.zip  # exit 0
# CI YAML:
python3 -c "import yaml; [yaml.safe_load(open(f)) for f in [...]]"  # VALID YAML x3
```
