# BUBU Phase 8 — Workstream P4: Client Application Completion

**Date:** 2026-11-29. **Scope:** `ios/` (62 Swift files) + `android/` (48 Kotlin files).
**Starting state:** Phase 7 report (`BUBU_PRODUCTION_READINESS_REPORT.md`): UAT 1–15 PASS;
known client follow-ups — iOS permission prompt + `google-services.json` + logout
deregistration, string parity audit, native-speaker review; splash sound files missing.
**Rule honoured:** no Xcode/Gradle build can run on this Linux VM — none is claimed.
All verification below is static (string/key counts, grep checks, code review).
No BUBU logo/branding or splash video was modified. No spending, no accounts.

## 1. What was done

### 1.1 iOS — notifications
- **Permission trigger (documented in code + `ios/README.md`):** permission is now
  requested exactly **once, from `AppState.signIn(_:)`** via
  `PushNotifications.requestPermissionAfterOnboarding()` — i.e. AFTER onboarding /
  profile setup, once the user has reached the home screen and seen the app's value.
  Never on a cold launch, never before sign-in. A `UserDefaults` flag
  (`kherja.notificationPermissionAsked`) guarantees once-only. The Settings toggle
  remains a second, user-initiated path.
- `PushNotifications.configure()` (called on launch from `RootView`) now only sets
  the notification-centre delegate — it **no longer calls
  `registerForRemoteNotifications()`**. Registration happens only after the user
  grants permission (post-onboarding flow or Settings toggle), on the main thread.
- **Logout deregistration:** `AppState.signOut()` and `AuthService.signOut()` call
  `PushNotifications.deregisterCurrentToken()` first (best-effort, needs the auth
  token) → `APIClient.deregisterPushDevice(token:)` → `DELETE /notifications/devices`
  (body `{token}`; endpoint already existed server-side + in OpenAPI as
  `deregisterPushDevice`, no spec change needed), then `POST /auth/logout`, then
  local tokens clear. The cached token is cleared regardless.

### 1.2 Android — FCM
- `PushRegistrar.fetchAndRegisterToken()` (new): fetches the current FCM token from
  `FirebaseMessaging` and registers it. No-op (`false`) when Firebase is not
  configured (Firebase throws with no `google-services.json`), so sign-in never
  fails for lack of Firebase. Called on every successful sign-in (`AuthService`,
  replacing `registerIfTokenAvailable()` at both call sites) and on cold start
  (`KherjaApp.onCreate`).
- **Logout deregistration:** `AuthService.signOut()` calls
  `PushRegistrar.deregister()` first (best-effort) → new
  `DELETE /notifications/devices` endpoint in `ApiService` (via `@HTTP`, since
  Retrofit `@DELETE` forbids `@Body`) → `POST /auth/logout` → token clear.
  Cached FCM token cleared regardless.
- **`google-services.json` without inventing credentials:** new
  `android/app/google-services.json.example` — exact shape, `REPLACE_ME_*`
  placeholders only, never real keys. No real `google-services.json` was created
  (verified absent). **Build-time guard** in `app/build.gradle.kts`: release
  assemble/bundle tasks now fail fast with instructions while the real file is
  missing or still the template; debug builds are unaffected (in-app
  notifications only). Documented in `android/README.md`.

### 1.3 Both — dynamic app version
- iOS: new `AppVersion.current` reads `CFBundleShortVersionString` from the bundle
  (`Theme.swift`); shown in Settings → About (`settings.version` key); used as
  `app_version` in `registerPushDevice` (was hardcoded `"1.0.0"`); new
  `User-Agent: BUBU-iOS/<version>` header on every API request.
- Android: `RegisterPushDeviceRequest.appVersion` defaults to
  `BuildConfig.VERSION_NAME`; shown in Settings → About; new
  `User-Agent: BUBU-Android/<version>` header in the OkHttp auth interceptor.
- Remaining `"1.0.0"` occurrences are only the single sources of truth
  (`Info.plist` `CFBundleShortVersionString`, `build.gradle.kts` `versionName`)
  plus a fallback literal in `AppVersion` and comments.

### 1.4 Currency + dates (locale-aware)
- **iOS:** 17 display sites changed from raw `"\(x) DA"` to `formatDZD(x)`
  (`MyRidesView` ×4, `ParcelBookingView` ×2, `GoodsDeliveryView`, `DriverRequestsView`
  ×4, `EarningsView` ×2, `WithdrawalView` ×2, `ReceiptView`). SMS wire-format
  strings (`BUBU <pickup> > <dropoff> <fare> DA`) deliberately untouched — they are
  a machine-readable contract, not display text. New `formatDate(_:)` and
  `formatServerDateString(_:)` (`Theme.swift`, `DateFormatter` with
  `.current` locale, no hardcoded `dd/MM/yyyy`); earnings trip dates
  (`yyyy-MM-dd` wire strings) now render locale-aware. `MyRidesView` /
  `ReceiptView` already used locale-aware `Text(date, style: .date)`.
- **Android:** 11 display sites changed from raw `"${x.toInt()} DA"` to
  `formatDzd(x)` (`PassengerFlow` ×2, `ParcelScreens`, `NegotiationScreens` ×2,
  `GoodsDeliveryScreens` ×3, `DriverFlow` ×2). SMS wire format untouched, same
  reason. New `formatIsoDate()` (`Common.kt`, `DateTimeFormatter.ofLocalizedDate(Time)`
  in the device locale); parcel tracking-event timestamps now render locale-aware
  instead of raw ISO strings.

### 1.5 Localised status labels (were raw server/enum strings on screen)
- **Android:** Activity ride rows showed raw `RideStatus` names (`"SEARCHING"`).
  New `rideStatusLabelRes()` + 11 `ride_status_*` keys (values copied verbatim
  from the iOS `ride.status.*` strings in all 3 locales). Parcel rows showed raw
  stage names — now `parcelStageLabelRes()` (existing `parcel_stage_*` keys).
  Goods rows showed raw status strings — now `localizedGoodsStatus()` (+1 new
  key `goods_status_failed`). Support tickets showed raw category + status —
  now `supportCategoryLabelRes()` / `supportStatusLabelRes()` (+4 new keys).
- **iOS:** withdrawal rows showed raw status (`requested|processing|paid|rejected`)
  and the request confirmation message embedded it — now `Withdrawal.statusLabel`
  (+4 `withdrawal.status.*` keys). Support tickets showed raw status — now
  `SupportTicket.statusLabel` (+4 `support.status.*` keys). Unknown future server
  values fall back to the raw string (never silently hidden) on both platforms.

### 1.6 Touch targets + accessibility
- **iOS:** new `kherjaMinTouchTarget()` (min 44×44pt) applied to the small
  `.controlSize(.small)` buttons in `BookRideView` (saved-places menu, GPS button)
  and `BubuChatView` (quick chips, action chips). Splash **Skip** is now localised
  (`common.skip`), 44pt, with a real accessibility label (was hardcoded `"Skip"` /
  `"Skip intro"`). BUBU chat send button gained an accessibility label + hint.
- **Android:** all 8 Settings-screen buttons now `heightIn(min = 48.dp)`
  (Material3 default is 40dp). Driver online toggle's hardcoded English
  contentDescription (`"Go offline"`/`"Go online"`) is now localised
  (`driver_go_online` / `driver_go_offline` keys). `IconButton`s (BUBU companion,
  chat close) already meet 48dp via Material3 defaults — verified, unchanged.
  Splash **Skip** is now localised (`common_skip`).

### 1.7 RTL
- **iOS:** app already applies `.environment(\.layoutDirection, ...)` from the
  language setting; audit found no hardcoded left/right geometry except
  `.trailing`-aligned chat bubbles, which flip automatically with the layout
  direction, and SF Symbol icons (no directional chevrons in use). No change needed.
- **Android:** `android:supportsRtl="true"` already set; audit found no hardcoded
  `left`/`right` padding — all directional padding uses `start`/`end`. No change
  needed. Both still need a real device pass (see §4).

### 1.8 Session refresh + logout (verified, not redesigned)
- iOS `APIClient`: on 401, refreshes once and retries the original call; the
  refresh call itself never recurses. A failed refresh surfaces `.unauthorized`
  without clearing tokens (user sees "Session expired…" and must sign out/in
  manually — see §4 observation). Logout clears Keychain tokens in all paths.
- Android `TokenAuthenticator`: refreshes once per request, reuses a token another
  thread already refreshed, and clears tokens only when the refresh itself fails
  (dead session → clean sign-out). Logout clears the encrypted token store.
- Both: logout order is now deregister → server logout → local clear.

### 1.9 Error messages must never falsely report success — audit + 2 fixes
- Grepped every `catch` block and success-state assignment in both apps'
  ViewModels/Repositories. No catch block sets a success state. Offline flows
  already label items Pending Sync / not booked (verified in code).
- **Fix 1 (real bug): Android `NegotiationViewModel.declineOffer`** set
  `_message = "declined"` unconditionally, so the UI showed "Offer declined."
  even when the decline failed or the phone was offline (offer still pending;
  the decline is only queued for sync). Now the message is `"declined"` only
  when the repository returns a non-null ride, else `"failed"` (renders as the
  generic error — mirroring `acceptOffer`, which already gated its message).
- **Fix 2 (latent): Android `GoodsViewModel.book`** called `onDone()` even when
  `create()` returned null (failure). Now gated on a non-null created delivery.
  (No caller passes `onDone` today — the UI reads `_created` — but the callback
  can no longer claim a failed creation succeeded.)
- Checked and **not** bugs: `ParcelViewModel.book` / `PassengerViewModel.bookRide`
  navigate after booking, but their repositories always return a (local,
  Pending-Sync-labelled) object — the destination screens show the honest sync
  state, including `SYNC_FAILED` with retry. iOS `acceptOffer`/`declineOffer`
  set success/error only on confirmed results.

### 1.10 Translation parity + string review
- **Per-locale parity (before and after): 0 missing keys on both platforms.**
  iOS: 359 → **370 keys** (ar/fr/en all complete). Android: 298 → **318 keys**
  per locale (en/ar/fr identical sets, 0 diffs).
- **Cross-platform name parity:** iOS-only names 171 → **165**; Android-only names
  110 → **113**. The remaining gap is almost entirely *naming divergence for the
  same concepts* (e.g. iOS `driver.documents.*` vs Android `driver_doc_*`,
  iOS `places.*` vs Android `saved_places_*`) with identical/near-identical
  values in all 3 locales — not missing translations. Genuinely missing concepts
  found and fixed by adding keys (values copied from the other platform's existing
  translations, no invented copy): Android `ride_status_*` ×11,
  `support_status_*` ×4; both platforms `common_skip`/`settings_version`;
  iOS `withdrawal.status.*` ×4. New keys added in this pass: iOS +11, Android +20.
- **String review (obvious errors only; native-speaker review still outstanding):**
  - iOS + Android FR used informal `tu` in 4 / 2 keys while the rest of the app
    uses `vous` (27 iOS keys) — fixed to `vous` (`bubu.chat.*`, `driver.online.*`).
  - Android AR `driver_online_blocked` said "you can't connect to the internet"
    (wrong nuance — the block is approval, not connectivity) — fixed to the iOS
    AR wording.
  - FR `Notifications`/`Documents`/`Commission`/`Net`/`Destination`/`Admin`/`CCP`/
    `EDAHABIA`/`SOS` identical to EN are correct French borrowings/proper nouns,
    not untranslated strings. No AR key is identical to its EN value except
    proper nouns (`BUBU`, `DA`, `PIN`, `CCP`, `SMS`, `OTP`, `GPS`).

## 2. Files changed / added

**iOS (21 files, no new Swift files — no `project.pbxproj` change needed):**
`KHERJA/Utilities/Theme.swift`, `KHERJA/Services/APIClient.swift`,
`KHERJA/Services/PushNotifications.swift`, `KHERJA/KHERJAApp.swift`,
`KHERJA/Services/AuthService.swift`, `KHERJA/ViewModels/SettingsViewModel.swift`,
`KHERJA/Views/Shared/SettingsView.swift`, `KHERJA/Views/Shared/SplashIntroView.swift`,
`KHERJA/Views/Passenger/BookRideView.swift`, `KHERJA/Views/Shared/BubuChatView.swift`,
`KHERJA/Views/Passenger/MyRidesView.swift`, `KHERJA/Views/Passenger/ParcelBookingView.swift`,
`KHERJA/Views/Passenger/GoodsDeliveryView.swift`,
`KHERJA/Views/Driver/DriverRequestsView.swift`, `KHERJA/Views/Driver/EarningsView.swift`,
`KHERJA/Views/Driver/WithdrawalView.swift`, `KHERJA/Views/Shared/ReceiptView.swift`,
`KHERJA/Models/Negotiation.swift`, `KHERJA/Views/Shared/SupportViews.swift`,
`KHERJA/Localizable.xcstrings`, `ios/README.md` (push section).

**Android (20 files, 1 new):**
`ui/shared/Common.kt`, `data/model/Models.kt`, `data/api/ApiService.kt`,
`data/api/PushRegistrar.kt`, `data/api/AuthService.kt`, `data/api/ApiClient.kt`,
`KherjaApp.kt`, `ui/screens/passenger/PassengerFlow.kt`,
`ui/screens/passenger/ParcelScreens.kt`, `ui/screens/passenger/NegotiationScreens.kt`,
`ui/screens/passenger/GoodsDeliveryScreens.kt`, `ui/screens/driver/DriverFlow.kt`,
`ui/shared/SettingsScreens.kt`, `ui/screens/shared/SplashIntroScreen.kt`,
`ui/viewmodel/NegotiationViewModel.kt`, `ui/viewmodel/GoodsViewModel.kt`,
`app/build.gradle.kts`, `app/src/main/res/values/strings.xml`,
`app/src/main/res/values-ar/strings.xml`, `app/src/main/res/values-fr/strings.xml`,
`android/README.md` (push section).
**New:** `android/app/google-services.json.example` (placeholders only).

## 3. Verification commands and actual outputs (all run on this VM)

- Parity recount (final): iOS **370 keys, 0 missing** in ar/fr/en; Android
  **318 keys** in each of en/ar/fr, 0 set diffs; cross-platform name-only
  iOS-only 165 / Android-only 113. Sync states confirmed present in both apps in
  all 3 locales (iOS `sync.available_offline/pending/confirmed/failed`;
  Android `sync_available_offline/pending/confirmed/failed`).
- Residual raw-DA grep (`toInt()} DA`, `) DA"`): only hit is inside `formatDZD`
  itself (the single legitimate formatter). No raw `DA` display sites remain
  (SMS wire format intentionally kept, see §1.4).
- Residual raw-status grep: **0 hits** (no `statusRaw`/`.status` shown raw).
- Hardcoded `"1.0.0"`: only `Info.plist`, `build.gradle.kts versionName`, the
  `AppVersion` fallback literal, and comments. No hardcoded `"Skip"` /
  `"Go online"` / `"Go offline"` remain.
- Brace balance: **0 unbalanced of 36 edited files** (braces/parens/brackets).
- File validity: `Localizable.xcstrings` parses as JSON; all three `strings.xml`
  parse as XML; `google-services.json.example` parses as JSON and contains
  `REPLACE_ME`; real `app/google-services.json` confirmed absent
  (`ls: cannot access 'android/app/google-services.json': No such file or directory`).
- Endpoint check: `DELETE /notifications/devices` exists in `backend/server/server.js`
  (line 1981) and `backend/openapi.yaml` (`deregisterPushDevice`).
- Duplicate-definition sweep after edits: no duplicated functions/imports remain
  (see incident note below).

## 4. What could NOT be verified and why

- **No Xcode/Gradle build:** no macOS/Xcode, no JVM/Android SDK on this VM, and
  the Android `gradlew` wrapper is absent — same as Phase 7. Static checks only
  (brace balance, duplicate sweep, key counts). The Gradle release guard and all
  Kotlin/Swift changes are **uncompiled**; first build will surface any typo.
- **No runtime behaviour:** notification-permission prompt timing, APNs/FCM token
  round-trip, `DELETE /notifications/devices` over HTTP, FCM `fetchAndRegisterToken`
  with a real Firebase project, locale date/currency rendering on device, RTL
  layout on a real Arabic device, VoiceOver/TalkBack, 44pt/48dp touch targets
  under a finger — all need a device/simulator.
- **No native-speaker review:** the FR `tu`→`vous` and AR nuance fixes above are
  the obvious errors found by inspection; a native speaker should still review
  all AR/FR strings (Phase 7 §2.4 item, still open).
- **Splash sound files** (`moto-engine.mp3` / `moto-horn.mp3`) still missing —
  out of scope for this workstream, still needs real recordings from the user.

## 5. Incidents / honest notes

- **Script re-runs duplicated blocks (caught by verification, fixed):** the
  Android edit script was re-run 3 times after two early failures; pairs whose
  new text contains the old text re-applied and duplicated blocks
  (`Common.kt` helpers ×4, `ApiService` deregister ×4, `PushRegistrar.currentToken`
  ×3, `KherjaApp` cold-start ×2, `DriverFlow` toggle label ×2, plus duplicated
  import lines). All were found by the duplicate sweep, removed, and re-verified
  (exactly one copy of each remains). The iOS script ran once and was unaffected.
- **XML comments stripped, then regenerated:** the `ElementTree` rewrite of the
  three Android `strings.xml` files dropped all `<!-- ios: … -->` cross-reference
  comments. They were regenerated textually from the exact-name parity map
  (143 per file — every Android key whose dotted name exists in iOS). They are
  functionally equivalent cross-references, but may not be byte-identical to the
  originals (e.g. any non-`ios:` section comments are not restored). String
  *values* were never affected (verified by re-parsing and recounting).
- **Session asymmetry (observation, not changed):** on refresh-token failure,
  Android clears tokens and signs the user out, while iOS keeps the stale tokens
  and surfaces "Session expired…" on every call until the user manually signs
  out/in. Both match their documented designs; unifying them (iOS clearing
  tokens + routing to auth on refresh failure, mirroring Android) is a small
  follow-up for the coordinator to approve.

## 6. Remaining blockers (carried from Phase 7, unchanged)

No native build ever ran; no external service is live (SMS, Chargily/SATIM, FCM,
APNs, maps, S3); no production deployment/host/domain/TLS; app not yet running
on Postgres; inbound SMS + BUBU LLM + splash sound files still missing. New
follow-ups from this workstream: first-build verification of all changes above
(especially the Gradle release guard and the FCM fetch path), a real-device RTL /
VoiceOver / TalkBack pass, native-speaker review of AR/FR strings, and the iOS
refresh-failure session handling noted in §5.
