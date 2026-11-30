# KHERJA — Phase 5 Report: External Services (clients) + Phase 4 Leftovers (2026-11-29)

Phase 4 report: [PHASE4_REPORT.md](sandbox://workspace/kherja-native/PHASE4_REPORT.md)
Phase 2 report: [PHASE2_REPORT.md](sandbox://workspace/kherja-native/PHASE2_REPORT.md)
Backend Phase 5 report (parallel worker): [PHASE5_REPORT.md](sandbox://workspace/kherja-native/PHASE5_REPORT.md)

Scope was clients only (`ios/`, `android/`). `backend/` was NOT touched.
No files were deleted except one unused string key (R10, see below); no
visual redesign, no new logo, no QR/scan code added anywhere. Original
design and colours unchanged (`#075BFF` / `#85003F` verified in
`Theme.swift`, `Theme.kt`, `colors.xml`). No fake API keys, no invented
credentials anywhere: every external account/key still needed is listed
in §6 with EMPTY placeholders only.

## Verification status — read this first

**No build was run or claimed.** There is no Xcode/Swift and no Android
SDK/Gradle (and no JVM) on this Linux VM, so no iOS or Android build and
no unit-test run was possible. All verification here is static/scripted:

- `Localizable.xcstrings` parses as JSON (359 keys, every key has
  ar/en/fr); all three Android `strings.xml` parse as XML (298 strings
  each, identical sets).
- `Info.plist` parses (plistlib) and contains the `kherja` URL scheme;
  `AndroidManifest.xml` parses as XML.
- Proper-tokenizer bracket-balance check over all 24 changed Swift +
  Kotlin files: **0 problems** (a naive counter flagged
  `APIClient.swift` / Android `ApiClient.kt` as false positives — the
  same class of false positive Phase 4 documented — because it mishandles
  string literals; the tokenizer that strips comments/strings/`"""` raw
  strings first finds them balanced).
- Grep audits: every new symbol is defined and referenced; no
  real-looking key/secret in any touched file; `demo_hint` is gone;
  colours unchanged; no QR/scan (the only "scan" hit is
  `Task.isCancelled`).

## 1. BUBU HTTP 429 handling (Phase 4 contract change) — both platforms

Server contract (verified in `backend/server/server.js:1767` + `bubu.js`):
`POST /bubu/chat` returns a real HTTP 429, code `RATE_LIMITED`, with
`details.retry_after_seconds` (20 messages/user/minute). The 200-with-flag
form is gone.

**iOS**
- `APIClient.apiError(status:data:)` now extracts
  `details.retry_after_seconds` (Int or Double) into
  `APIError.rateLimited(message:retryAfterSeconds:)` (was message-only;
  `Equatable` in `BubuChatViewModel.swift` updated for the new payload).
- `BubuChatViewModel`: `rateLimitSecondsRemaining` (published) +
  `isRateLimited`; `canSend` is false while limited; `send()` /
  `retryPending()` refuse while limited; a 429 starts
  `startRateLimitCountdown(seconds:)` — the localised
  `bubu.chat.rate_limited` message ("BUBU needs a breather — too many
  messages. Try again in %d seconds.") ticks down once a second and
  sending re-enables at zero. A refused message is **never** marked
  Pending Synchronization (it was refused, not lost). `sendInput()` keeps
  the typed text while limited instead of discarding it. Quick chips and
  action cards are disabled while limited (`BubuChatView`).
- New string `bubu.chat.rate_limited` in AR/FR/EN (hand-written AR/FR —
  same native-speaker-check caveat as Phase 4 R2).

**Android**
- `ApiClient.kt`: new `RateLimitedException(retryAfterSeconds)` and
  `HttpException.rateLimitRetryAfterSeconds()` — parses
  `details.retry_after_seconds` from the 429 error body (kotlinx
  `Json.parseToJsonElement`), falling back to the `Retry-After` header;
  returns null when not a 429 / unparseable. This is the first place in
  the app that reads a Retrofit error body (previously only
  `e.code()` was used, e.g. OTP verify).
- `BubuChatViewModel`: `rateLimitSecondsRemaining` StateFlow +
  `startRateLimitCountdown()` (60 s fallback when the server sends no
  wait time); `_error` holds the sentinel `"bubu_rate_limited"` while
  limited — `BubuChatScreen` resolves it to the localised
  `bubu_chat_rate_limited` string with the live countdown. Send button
  and quick chips disabled while limited; typed text kept; 429 in
  `retryPending()` also starts the countdown and stops the loop.
- New strings `bubu_chat_rate_limited` (%1$d) and `rating_no_trip` in
  all three `strings.xml` (296 → 298 each).

## 2. Maps wiring (no key invented)

**iOS — MapKit, no key needed.** Verified: `LiveMapView` (MapKit, Algiers
36.7538, 3.0588) is the map on all three primary flows — Passenger Home,
Active Trip (with driver annotation), Driver Requests. `MapPlaceholderView`
is only a definition + doc comment: **zero usages** anywhere, so nothing
had to be removed; it stays as the documented static fallback only.

**Android — Google Maps, key still needed.** Verified: the
`com.google.android.geo.API_KEY` meta-data is present in
`AndroidManifest.xml` and **still commented out** (placeholder value
`YOUR_GOOGLE_MAPS_API_KEY`, never uncommented, no real key). `KherjaMap`
(`ui/shared/Common.kt`) checks the key at runtime via
`hasGoogleMapsApiKey()` — which also rejects the literal placeholder —
and renders the live map only with a real key, otherwise the drawn
Algiers placeholder (never a blank/error map). `android/README.md`
"Maps" now documents the exact Google Cloud Console steps (enable Maps
SDK for Android → create API key → restrict to package `dz.kherja.app` +
Maps SDK for Android → uncomment the meta-data → rebuild; billing note
included).

## 3. Push wiring (no credentials invented)

**iOS — APNs.** Verified complete except the Apple Developer pieces:
permission is requested when notifications are enabled in Settings
(`SettingsViewModel.requestNotificationPermission()` →
`PushNotifications.requestPermission()`, `.alert, .badge, .sound`);
`PushNotifications.configure()` (launch, `RootView`) calls
`registerForRemoteNotifications()`; the `AppDelegate` adaptor forwards
the hex device token to `didRegister(deviceToken:)`; on sign-in and token
refresh `registerPendingToken()` POSTs it to
`POST /notifications/devices` (`APIClient.registerPushDevice`, platform
`ios`) — only when signed in. `ios/README.md` now documents the exact
steps: create an APNs key (.p8) in Certificates, Identifiers & Profiles
(download once only), Key ID + Team ID go to the backend team (the app
holds no APNs secret), and add the Push Notifications capability in
Xcode (adds the `aps-environment` entitlement; no `.entitlements` file
is checked in yet). No code change was needed.

**Android — FCM.** The `firebase-messaging` dependency was **not**
present — added: Firebase BoM `33.1.2` + `firebase-messaging`
(`app/build.gradle.kts`). New `KherjaMessagingService`
(`data/api/KherjaMessagingService.kt`, registered in the manifest with
the `MESSAGING_EVENT` filter): `onNewToken` forwards the token to
`PushRegistrar` (`setFcmToken` + `registerDevice()` → POST
`/notifications/devices`, platform `android`). `PushRegistrar` gained a
`shared` holder bound once by `KherjaApp.onCreate` (the service is
system-instantiated, so it cannot take constructor dependencies);
`AuthService` already called `registerIfTokenAvailable()` on sign-in
(verified). The `com.google.gms.google-services` Gradle plugin is
**deliberately NOT applied**: it fails the build without
`google-services.json`, which does not exist yet — verified absent.
`android/README.md` "Push notifications (FCM)" documents the exact
Firebase Console steps (create project → add Android app
`dz.kherja.app` → download `google-services.json` into `app/` → apply
the plugin → rebuild). Until then there is no token and notifications
stay in-app only.

## 4. Deep links — `kherja://`

No production domain invented. HTTPS App Links / Universal Links
(domain + `assetlinks.json` / `apple-app-site-association`) are
documented as a later step in both READMEs.

**iOS:** `CFBundleURLTypes` (`kherja`, `dz.kherja.app`) added to
`Info.plist`. New `Services/DeepLink.swift` parses
`kherja://ride/{id}` / `kherja://parcel/{id}` / `kherja://bubu`
(UUID-validated ids). `AppState.handleDeepLink(_:)` (via `.onOpenURL`)
routes when signed in, otherwise defers the link until sign-in
(`deferredDeepLink` → promoted in `signIn(_:)`), never dropped.
`PassengerTabView` / `DriverTabView` gained a selection binding and
route: passenger ride → My Rides, parcel → Parcel tab, bubu → BUBU chat
sheet (via `AppState.openBubuChat`, observed by `BUBUCompanionView`);
driver ride → Active Trip, parcel → Requests, bubu → BUBU chat. V1 has
no per-ride/per-parcel detail screen, so ride/parcel links land on the
matching list screen; the id is carried on the link for a future detail
screen. Known edge: if the user disabled BUBU, the `openBubuChat` flag
is consumed the next time the companion appears.

**Android:** `kherja` scheme intent-filter (VIEW + DEFAULT +
BROWSABLE) added to `MainActivity` in the manifest. New `DeepLink`
sealed class + `parse(Uri)` in `KherjaNav.kt`; `AppState.pendingDeepLink`
/ `handleDeepLink()` / `consumeDeepLink()`. `MainActivity` hoisted
`appState` out of `setContent` so `onNewIntent` (link while running)
reaches the same instance; launch intent handled in `onCreate`.
`RootScreen` routes once signed in (bubu → `BUBU_CHAT` on the outer
NavHost; ride/parcel → the right home first, consumed by the flow).
`PassengerFlow`: ride links load the ride (`GET /rides/{id}` via new
`PassengerViewModel.openRide(id)`) and open Active Trip (or Finding
Driver when it has no trip yet); parcel links load the parcel (new
`ParcelViewModel.openParcel(id)` → `ParcelRepository.getParcel`) and
open Parcel Tracking; unknown/offline ids stay on the current screen.
`DriverFlow`: ride → Active Trip tab, parcel → Requests tab.

## 5. Phase 4 leftovers

| # | Fix |
|---|---|
| R1 | **Android `submitRating` — done.** New `PassengerViewModel.tripIdForRide(ride)` ports iOS `tripId(for:)`: embedded trip → `GET /trips/active` matching `ride_id` → `GET /rides/{id}`. Never the ride id. When no trip id resolves, the rating is **not** sent or queued, `errorMessage = "rating_no_trip"` (new localised string), `onDone(false)`, and `ActiveTripScreen` stays on the rating screen instead of navigating home with a false "done". |
| R3 | **iOS `toggleOnline` — done.** `DriverRepository.setOnline` now returns `Bool` (mirrors Android `setOnline`): true on server confirmation or offline queue; false on a live 403 (not approved) or 401 (session dead) — those are not queued, since replaying them cannot succeed; transient failures are queued and return true. `DriverViewModel.toggleOnline` flips `isOnline` only on true, and surfaces `onlineError` on the dashboard (`driver.online.not_approved` when unapproved, else `driver.online.failed`). |
| R4 | **iOS `DriverRepository.accept` — done.** The request is removed from the list **only on a confirmed accept**. A live failure (e.g. another driver took it, 409) keeps it listed with `acceptError` (`driver.requests.accept_failed`) shown in `DriverRequestsView` — tapping Accept again retries. Offline, the accept is queued (same idempotency key) and the request stays listed until a refresh confirms it. Deliberate difference from Android's enqueue-first order: this `OfflineSyncService` has no remove-by-key, so a queued entry could not be dropped after a live success and would replay a stale accept; live-first + keep-on-failure gives the same observable behaviour. `DriverViewModel.accept` now only sets `activeRide`/`activeTrip` on a confirmed trip. |
| R10 | **Done.** Deleted the unused `auth.otp.demo_hint` key from `Localizable.xcstrings` (grep: zero references remain in `ios/` or `android/`). The `123456` hits left in the tree are pre-existing sample phone numbers (`+213555123456`) and a comment noting the demo path is deleted — not a demo hint. |
| R7 | **Android `completeTrip` — done.** Walks the server step order like iOS (`MATCHED → DRIVER_EN_ROUTE → ARRIVED → IN_PROGRESS → COMPLETED`, new `nextTripStatus()` mirroring iOS), one `POST /trips/{id}/status` per step; the trip is cleared only after the server confirms every step, and the first rejected step sets `trip_advance_failed` with the trip left at its last confirmed status. No server-flow change was needed. |

New iOS strings for R3/R4 (`driver.online.failed`,
`driver.online.not_approved`, `driver.requests.accept_failed`) in
AR/FR/EN — hand-written AR/FR, same native-speaker-check caveat as
Phase 4 R2. iOS strings: 356 → 359 keys.

Not done from §7: R2 (native-speaker check of hand-written AR/FR —
needs a human), R5 (locale date/amount formatting remainder), R6
(copy drift), R8/R9 (touch targets / accessibility hints / device
VoiceOver-TalkBack pass), R11 (Android request-OTP/profile raw error
messages). All are out of this phase's scope; none was attempted.

## 6. Wired vs still needs the user's account/key

| Thing | Wired in this phase | Still needed from the user/team |
|---|---|---|
| BUBU 429 handling | ✅ Both platforms (server 429 + `retry_after_seconds` → countdown + send disabled) | Nothing — server already returns it |
| iOS Maps (MapKit) | ✅ Live map on all primary flows, no key | Nothing |
| Android Maps (Google) | ✅ `KherjaMap` + key guard + fallback; manifest meta-data present, commented out | Google Cloud project + Maps SDK for Android enabled + API key (restricted to `dz.kherja.app`) — exact steps in `android/README.md` |
| iOS Push (APNs) | ✅ Permission → register → token → `POST /notifications/devices` | Apple Developer account; APNs key (.p8) + Key ID + Team ID (for the server); Push Notifications capability in Xcode |
| Android Push (FCM) | ✅ `firebase-messaging` dep + `KherjaMessagingService` + manifest + sign-in registration | Firebase project + `google-services.json` in `app/` + apply the `google-services` Gradle plugin — exact steps in `android/README.md` |
| Deep links `kherja://` | ✅ Both platforms (scheme + parse + route, incl. deferred-until-sign-in) | Nothing for the scheme; production domain + `assetlinks.json` / `apple-app-site-association` only if HTTPS App Links are wanted later |
| SMS gateway / OTP provider | ❌ Not in scope for clients | Real Algerian SMS gateway wired server-side + gateway number |
| Digital payments (CIB/EDAHABIA) | ❌ Placeholder only, unchanged | Payment provider integration via the backend |
| Production API base URL | ❌ Placeholder only (`https://api.kherja.dz/api/v1` not deployed) | Deploy the backend; set `KHERJA_API_BASE_URL` (iOS) / `kherja.api.base.url` (Android) |
| Original KJ logo / launcher icon | ❌ Still blocked (unchanged from Phase 2) | Original logo files from the user |

## Files changed (iOS)

- `ios/KHERJA/Localizable.xcstrings` — +4 keys (`bubu.chat.rate_limited`,
  `driver.online.failed`, `driver.online.not_approved`,
  `driver.requests.accept_failed`), −1 key (`auth.otp.demo_hint`); 359 keys.
- `ios/KHERJA/Services/APIClient.swift` — `rateLimited` now carries
  `retryAfterSeconds` from `details.retry_after_seconds`.
- `ios/KHERJA/ViewModels/BubuChatViewModel.swift` — 429 countdown,
  send disabled while limited, `Equatable` updated.
- `ios/KHERJA/Views/Shared/BubuChatView.swift` — chips disabled while
  rate-limited.
- `ios/KHERJA/Repositories/DriverRepository.swift` — `accept` keeps the
  request on failure/queue; `setOnline` returns `Bool`.
- `ios/KHERJA/ViewModels/DriverViewModel.swift` — `toggleOnline` flips
  only on confirmation + `onlineError`; `accept` + `acceptError`.
- `ios/KHERJA/Views/Driver/DriverDashboardView.swift` — online error
  display; tab selection + deep-link routing.
- `ios/KHERJA/Views/Driver/DriverRequestsView.swift` — accept error display.
- `ios/KHERJA/Views/Passenger/PassengerHomeView.swift` — tab selection +
  deep-link routing (`PassengerTabView`).
- `ios/KHERJA/Views/Shared/BUBUCompanionView.swift` — opens chat on a
  `kherja://bubu` link.
- `ios/KHERJA/Services/DeepLink.swift` — **new**, `kherja://` parser.
- `ios/KHERJA/KHERJAApp.swift` — `pendingDeepLink` / `deferredDeepLink` /
  `openBubuChat`, `.onOpenURL`.
- `ios/KHERJA/Info.plist` — `CFBundleURLTypes` (`kherja`).
- `ios/README.md` — APNs steps, deep links, BUBU 429, expanded
  credentials table (all external accounts/keys still needed).

## Files changed (Android)

- `android/app/src/main/res/values{,-ar,-fr}/strings.xml` — +2 keys each
  (`bubu_chat_rate_limited`, `rating_no_trip`); 296 → 298 each.
- `android/app/src/main/java/dz/kherja/app/data/api/ApiClient.kt` —
  `RateLimitedException` + `HttpException.rateLimitRetryAfterSeconds()`.
- `android/app/src/main/java/dz/kherja/app/ui/viewmodel/BubuChatViewModel.kt` —
  429 countdown, send disabled while limited.
- `android/app/src/main/java/dz/kherja/app/ui/screens/shared/BubuChatScreen.kt` —
  sentinel → localised countdown string; send/chips disabled while limited.
- `android/app/src/main/java/dz/kherja/app/ui/viewmodel/PassengerViewModel.kt` —
  `tripIdForRide()` (R1), `submitRating` returns success via `onDone`,
  `openRide(id)` (deep link).
- `android/app/src/main/java/dz/kherja/app/ui/viewmodel/ParcelViewModel.kt` —
  `openParcel(id)` (deep link).
- `android/app/src/main/java/dz/kherja/app/ui/viewmodel/DriverViewModel.kt` —
  `completeTrip()` walks trip steps (R7) + `nextTripStatus()`.
- `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/PassengerFlow.kt` —
  rating navigates home only on success + `rating_no_trip` error; deep-link
  consumption for ride/parcel.
- `android/app/src/main/java/dz/kherja/app/ui/screens/driver/DriverFlow.kt` —
  deep-link consumption for ride/parcel.
- `android/app/src/main/java/dz/kherja/app/ui/navigation/KherjaNav.kt` —
  `DeepLink` parser + `AppState.pendingDeepLink`.
- `android/app/src/main/java/dz/kherja/app/MainActivity.kt` — hoisted
  `appState`, launch + `onNewIntent` deep-link handling, `RootScreen`
  routing effect.
- `android/app/src/main/AndroidManifest.xml` — `kherja` scheme
  intent-filter; `KherjaMessagingService` registration.
- `android/app/build.gradle.kts` — Firebase BoM + `firebase-messaging`.
- `android/app/src/main/java/dz/kherja/app/data/api/KherjaMessagingService.kt` —
  **new**, FCM `onNewToken` → `PushRegistrar`.
- `android/app/src/main/java/dz/kherja/app/data/api/PushRegistrar.kt` —
  `shared` holder + `bindShared()`; doc updated (only
  `google-services.json` still missing).
- `android/app/src/main/java/dz/kherja/app/KherjaApp.kt` — binds the
  shared `PushRegistrar`.
- `android/README.md` — Maps exact steps, FCM exact steps, deep links,
  BUBU 429, expanded credentials table.

## Still needs a real device / Xcode / Android Studio (unchanged)

- Xcode build + first run of the 429 countdown, deep-link routing
  (`xcrun simctl openurl booted "kherja://bubu"`), APNs token round-trip
  on a real device, and the online-toggle rejection path against the live
  server.
- Gradle build + unit tests (the new `RateLimitedException` /
  `rateLimitRetryAfterSeconds` parsing and the step-walk `completeTrip`
  are covered only statically here); FCM token round-trip once
  `google-services.json` exists; deep-link test via
  `adb shell am start -a android.intent.action.VIEW -d "kherja://bubu"`.
- End-to-end BUBU 429: send 21 messages in a minute and confirm the
  countdown message and send-disable on both clients.
