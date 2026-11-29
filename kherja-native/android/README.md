# BUBU — Android (Kotlin / Jetpack Compose)

BUBU Android app — new concept (inDrive-style): the passenger proposes a
price and drivers accept or counter-offer, car or motorcycle rides, goods
delivery including food, parcels, clothes and documents, BUBU Offline
(SMS ride requests), parcel delivery confirmed by PIN only, phone + OTP
auth, offline-first sync, Arabic (RTL) / French / English, prices in
Algerian Dinar (DZD). Mirrors the iOS app in `../ios/`, the interactive
prototype `kherja-new-concept`, and the shared backend spec in
`../backend/openapi.yaml` (73 paths / 88 operations).

> **Status:** Phase 2 fixes applied on this Linux VM (see "Phase 2
> changes" below). **Not verified by a Gradle build or an emulator run**
> — no Android SDK, Gradle, Kotlin compiler or Java is installed here
> (see "What was verified" below). Open it in Android Studio on a machine
> with the Android SDK to build and run it. The backend server it talks
> to is real and running locally (`http://localhost:8080`, see
> "Local backend" below).

## What it is

- **Package:** `dz.kherja.app` · minSdk 26 · targetSdk / compileSdk 34 ·
  version 1.0.0 · Kotlin 2.0.21 · AGP 8.5.2 · Compose BOM 2024.09.00.
- **Architecture:** Compose UI + ViewModels, repositories, Retrofit API
  client, Room persistence, WorkManager background sync. Manual
  `AppContainer` (no DI framework).
- **API:** every call follows `../backend/openapi.yaml` exactly
  (snake_case JSON, same enum values, `Idempotency-Key` on mutations).
  **Base URL default is the local backend as seen from the emulator:
  `http://10.0.2.2:8080/api/v1`** (host `localhost:8080`). Override with
  `kherja.api.base.url` in `local.properties` for local/dev work. The
  **release** build uses a separate property,
  `kherja.api.base.url.release` (HTTPS production URL, currently empty —
  see `RELEASE.md` for the full release checklist: R8, signing,
  keystore, AAB, Play upload).
- **Price negotiation (inDrive-style):** BookRide has a proposed-price
  slider + exact field (default = the server estimate; Hay Hydra →
  Grande Poste car reference 850 DA, motorcycle 400 DA). Creating a ride
  with `proposed_fare` puts it in status `offered` server-side.
  FindingDriver polls `GET /rides/{id}/offers` and lists driver
  counter-offers — accept one (ride becomes `accepted` at the agreed
  fare, shown on the Agreed screen), decline it, or send a new price
  (`POST /rides/{id}/offer`). Drivers see the passenger's proposed price
  in Requests and can accept it as-is or counter
  (`POST /rides/{id}/counter-offer`).
- **Goods delivery:** category picker — food, parcel, clothes, documents
  (`POST /goods-deliveries`, `GET /goods-deliveries`). Food is a
  goods-delivery category; there is no restaurant/menu feature. The
  4-digit delivery PIN is returned only at creation and shown to the
  sender; confirmation is PIN-only.
- **BUBU Offline:** the passenger can request a ride without internet.
  The request goes by SMS (`POST /offline-requests`, no auth required),
  the driver must be online, and confirmation returns by SMS. The app
  **never shows the ride as booked before confirmation**: states are
  Pending Synchronization (saved on the phone) → Pending via SMS →
  Confirmed by SMS (only when status is `matched` with a `ride_id`).
  The SMS text follows the server format
  `KHERJA <pickup> > <dropoff> <fare> DA` and can also be sent from the
  phone's own SMS app. The SMS gateway itself is a server-side
  placeholder (logged, not sent) — see the backend README.
- **Offline-first, honest states:** rides/parcels/goods/offers booked
  offline are stored in Room and queued with a fresh UUID
  `Idempotency-Key`; the queue uploads to `POST /sync/queue` in creation
  order with exponential back-off (2s → 4s → 8s … capped at 60s, max 5
  attempts, then **Synchronization Failed**). Each queued operation's
  `body` is the original request JSON, replayed verbatim by the server.
  The UI distinguishes **Available Offline / Pending Synchronization /
  Confirmed Online / Synchronization Failed** and never claims a booking,
  driver match, payment or delivery happened while offline. There is no
  the sync service never replays a payment confirmation — cash is
  confirmed only through the live driver action
  `POST /payments/{paymentId}/confirm-cash`.
- **Auth:** phone (+213 5/6/7, E.164) + 6-digit OTP from the server.
  Returning users sign in via `POST /auth/login`; new users are created
  via `POST /auth/phone/verify-otp`. There is **no demo-OTP bypass** in
  the app — the code must come from the server in every build. New
  accounts are routed to profile setup (name still the server placeholder
  "KHERJA User") and saved with `PATCH /users/me`. Sessions refresh
  automatically: a 401 triggers one `POST /auth/refresh` + retry
  (`TokenAuthenticator` in `ApiClient.kt`); if the refresh fails the
  tokens are cleared and the user is signed out. Tokens live in
  EncryptedSharedPreferences (Android Keystore), never in plain storage.
  Sign-out always goes through `AuthService.signOut()` (server logout
  with the refresh token, then local clear).
- **Privacy, terms, account deletion:** Privacy Policy and Terms screens
  fetch `GET /privacy` and `GET /terms` in AR/FR/EN and cache them in
  Room (offline shows the cached copy, labelled as cached). Settings →
  Delete account explains exactly what is erased, sends a fresh OTP
  re-check, then calls `DELETE /users/me` with `{otp}` and signs out on
  success (the server anonymises the user and deletes addresses, devices
  and OTP codes).
- **Payments:** cash is fully implemented (driver confirms cash at trip
  end). Digital payment (CIB / EDAHABIA) is a **clearly marked
  placeholder** — no provider is integrated and no real charge is made.
  The rider flow creates the payment and confirms the cash handover
  server-side (`POST /payments`, then `POST /payments/{id}/confirm-cash`)
  before the rating step unlocks.
- **Parcel:** 7 tracking stages (server enum `created /
  driver_assigned / picked_up / in_transit / at_hub / out_for_delivery /
  delivered`, `at_hub` optional for direct deliveries) + 4-digit delivery
  PIN confirmed by the server only. The PIN is issued by the server at
  creation (`delivery_pin`) — the app never generates one. Parcel
  confirmation is PIN-only — confirmation never uses the camera, and no
  such button exists anywhere in the app. Parcel list / detail / cancel /
  assign all come from the server (`GET /parcels`, `GET /parcels/{id}`,
  `POST /parcels/{id}/cancel`, `POST /parcels/{id}/assign`).
- **Safety:** SOS button on the active trip opens the dialler for the
  police emergency number (1548); Share trip sends the route, driver,
  vehicle and fare as text with a maps link via the system share sheet.
- **BUBU:** the light-blue shy fluffy hooded blob (fur #8EC5EE,
  face/hands #8FAFFF, dot eyes, tiny smile, blush, clasped hands) —
  `res/drawable/bubu.png`, copied unchanged from the iOS asset
  (`ios/Assets.xcassets/BUBU.imageset/bubu.png`). Small 64dp dismissible
  companion, tap for a tip; respects system reduce-motion and the
  Settings → BUBU toggles (hide globally / disable animations).
- **Languages:** Arabic (RTL), French, English — 286 strings each
  (`res/values`, `values-ar`, `values-fr`), identical key sets (63 dead
  strings pruned in Phase 2, incl. the removed demo-OTP hint). Locale
  switching uses `AppCompatDelegate.setApplicationLocales`.
- **Colours:** Royal Blue #075BFF, Burgundy #85003F, White #FFFFFF,
  Light Gray #F7F8FC. Reference data: Samira (rider), Karim B. (driver,
  Dacia Logan), Hay Hydra → Grande Poste 850 DA car / 400 DA moto /
  450 DA parcel.

## Screens

- **Auth:** PhoneEntry → OTPVerification → ProfileSetup.
- **Passenger:** Home (map placeholder + saved places + goods/offline
  shortcuts), BookRide (car / motorcycle, fare estimate, **proposed
  price**, cash/digital), FindingDriver (**driver offers list, accept /
  counter**), Agreed fare, ActiveTrip (driver card, **SOS + share trip**,
  payment, rating), MyRides, ParcelBooking, ParcelTracking (7 stages +
  PIN), GoodsDelivery (category picker, fare, PIN), OfflineRequest
  (SMS request, honest states, SMS confirmation card), Activity, Profile.
- **Driver:** Dashboard (online/offline switch, approval status, today's
  earnings), Requests (**accept / decline / counter-offer**), ActiveTrip
  (start / arrived / complete-cash), Earnings (gross / 15% commission /
  net, withdrawal), Documents (upload national ID, driving licence,
  vehicle registration, insurance, profile photo + approval status),
  Profile, Register.
- **Shared:** Settings (language, BUBU, notifications, **privacy,
  terms, saved places, payment methods, delete account**), Pending Sync
  list, Support ticket form (**category picker + my tickets**),
  Notifications (**list + per-category toggles + mark as read**),
  Saved Places (add / edit / delete), Payment Methods (cash working,
  digital "coming soon"), Privacy Policy, Terms of Service.

## New endpoints used (all in `backend/openapi.yaml`, except where noted)

| Flow | Endpoint |
|---|---|
| Negotiation | `POST /rides/{id}/offer`, `POST /rides/{id}/counter-offer`, `GET /rides/{id}/offers`, `POST /rides/{id}/offers/{offerId}/accept`, `POST /rides/{id}/offers/{offerId}/decline` (+ `proposed_fare` on `POST /rides`) |
| Goods | `POST /goods-deliveries`, `GET /goods-deliveries`, `GET /goods-deliveries/{id}`, `POST /goods-deliveries/{id}/confirm-delivery` (landed by the backend worker in Phase 2) |
| Offline | `POST /offline-requests`, `GET /offline-requests/{id}` |
| Legal / account | `GET /privacy?lang=`, `GET /terms?lang=`, `DELETE /users/me` (OTP body; the old `DELETE /auth/account` alias was removed) |
| Essentials | `POST/GET /support/tickets`, `GET /notifications`, `POST /notifications/{id}/read`, `GET/POST/PATCH/DELETE /users/me/addresses`, `POST /ratings`, `GET /ratings`, `POST /drivers/documents`, `GET /drivers/approval-status`, `GET /drivers/earnings`, `POST /drivers/withdrawals`, `POST /payments`, `POST /payments/{id}/confirm-cash` |

## How to open / run

1. Install **Android Studio** (Hedgehog or newer) with Android SDK 34.
2. Open this `android/` folder as the project. The Gradle wrapper is
   committed (`gradlew`, `gradlew.bat`,
   `gradle/wrapper/gradle-wrapper.jar` + `gradle-wrapper.properties`,
   Gradle 8.7, distribution SHA-256 pinned in the properties file) —
   no generation step is needed. JDK 17 and Android SDK 34 are
   installed on this Linux VM (see "Phase 8 / P2" below); on a fresh
   machine install JDK 17 + SDK 34 (platform + build-tools 34.0.0)
   and point `local.properties` at the SDK (`sdk.dir=...`).
3. **Local backend (default):** the app already points at the emulator
   alias for the host backend (`http://10.0.2.2:8080/api/v1`). Start the
   real server first:
   ```bash
   cd ~/workspace/kherja-native/backend/server
   node server.js            # listens on http://localhost:8080/api/v1
   curl http://localhost:8080/health
   ```
   To point at production instead, set the **release** property in
   `local.properties` (see `RELEASE.md` — the release build fails fast
   while it is unset):
   ```properties
   kherja.api.base.url.release=https://api.kherja.dz/api/v1
   ```
   (10.0.2.2 is the emulator's alias for the host machine; on a physical
   device use the host's LAN IP instead.)
4. Run on an emulator or device (API 26+). Sign in with any valid Algerian
   number, e.g. `+213555123456`; enter the 6-digit code from the server
   (the local backend with `DEMO_OTP=true` returns it in the API response
   for development — the app itself has no demo bypass).
5. **First Android Studio build:** expect it to surface any remaining
   Compose/API mismatches — no Gradle build has ever run on the Linux VM
   where this code was written (see "What was NOT verified").

## Phase 8 / P2 — Android build infrastructure (2026-11-29)

Workstream P2 made the app buildable as far as this VM allows; the
full Gradle build is still blocked here, by the sandbox, not by the
project (details + exact evidence: `../PHASE8_P2_ANDROID_BUILD_REPORT.md`).

- **Installed on this VM:** OpenJDK 17.0.21.1 (`apt install
  openjdk-17-jdk-headless`); Android SDK at `~/Android/Sdk`
  (cmdline-tools 11076708, platform android-34 ext 12, build-tools
  34.0.0, platform-tools 37.0.3, SDK licences accepted).
- **Gradle wrapper (done + verified):** `gradlew` / `gradlew.bat` /
  `gradle/wrapper/gradle-wrapper.jar` committed. The jar was extracted
  from the official Gradle 8.7 distribution and matches Gradle's
  published Wrapper JAR checksum; the distribution SHA-256 is pinned in
  `gradle-wrapper.properties`. `./gradlew --version` runs on this VM
  (Gradle 8.7, JVM 17.0.21.1).
- **Build errors found and fixed with `aapt2` (no Gradle needed):**
  unescaped apostrophes in `values/strings.xml` (`driver_online_blocked`,
  `rating_no_trip`) and `values-fr/strings.xml` (`driver_online_blocked`,
  `bubu_chat_rate_limited`) — all escaped as `\'`; `aapt2 compile`
  of `app/src/main/res` now exits 0. Missing XML theme parent:
  `themes.xml` uses `Theme.Material3.DayNight.NoActionBar`, which no
  declared dependency provided (Compose Material3 ships no Android XML
  theme) — added `com.google.android.material:material:1.12.0` to
  `app/build.gradle.kts`; with it, that link error is gone.
- **Still blocked on this VM:** any real Gradle task (`tasks`,
  `testDebugUnitTest`, `assembleDebug`, `bundleRelease`) fails with
  `Could not receive a message from the daemon.` The sandbox denies
  outbound TCP from Java processes (`other_tcp: Deny` — Java loopback
  connections receive the text `muse: Other TCP connections is turned
  off...`, first byte `m` = the "Unexpected type tag 109" the Gradle
  client reports), so the Gradle client can never talk to its daemon
  (Gradle 8.7 has no in-process mode). Python/curl loopback works;
  only Java is blocked. **Fix:** in Muse settings → Permissions →
  Direct network protocols, switch `other_tcp` from Deny to Ask (or
  run the build on a normal machine / Android Studio).
- **Remaining commands (on a machine where the daemon can run):**
  ```bash
  cd ~/workspace/kherja-native/android
  ./gradlew testDebugUnitTest
  ./gradlew assembleDebug
  # Release AAB needs a production URL first (the build fails fast
  # without it, by design) + a release keystore — see RELEASE.md:
  # kherja.api.base.url.release=https://<real-bubu-domain>/api/v1
  ./gradlew bundleRelease
  ```
  Note: a release build is intentionally blocked while
  `kherja.api.base.url.release` is unset (fail-fast in
  `app/build.gradle.kts`); do not invent a production URL.

## Release build (Phase 6)

See **[RELEASE.md](RELEASE.md)** — the full release checklist: R8
minification + resource shrinking, per-build-type API URLs (debug
`kherja.api.base.url`, release `kherja.api.base.url.release` — HTTPS,
currently empty), release keystore creation with `keytool`, signing
properties, `bundleRelease` → AAB, pre-upload verification, and Play
Console internal-testing upload. **Not shippable yet:** the launcher
icon is now in place ("BU" letters icon), no production
backend is deployed, and no release keystore exists.

## Launcher icon — done ("BU" letters icon)

`AndroidManifest.xml` references `@mipmap/ic_launcher`, which resolves to
the adaptive icon (`mipmap-anydpi-v26/ic_launcher.xml` +
`ic_launcher_round.xml`) and the density PNGs
(`mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` and
`ic_launcher_round.png`) generated from the user-supplied "BU" icon
(bold rounded B in Royal Blue `#075BFF` + U in burgundy `#85003F` on a
clean white rounded square). The adaptive foreground is the BU letters
only (transparent PNG); the background is solid white. The
BUBU-driving-the-car wordmark logo is in `res/drawable/bubu_logo.png`
and is used on the login header. `android:icon="@mipmap/ic_launcher"`
is set in the manifest. Verify the icon renders on the launcher and in
the app switcher on a real device.

## Network security (cleartext)

- **Release:** cleartext is forbidden
  (`res/xml/network_security_config.xml`, `cleartextTrafficPermitted=false`).
  Production MUST use HTTPS (`https://api.kherja.dz/api/v1`); a release
  build pointed at an `http://` URL fails to connect by design.
- **Debug only:** `src/debug/res/xml/network_security_config.xml` permits
  plain HTTP solely to `10.0.2.2`, `localhost` and `127.0.0.1` (the local
  dev backend). Never add a production host there.

## Maps

Live maps are wired with Maps Compose (`KherjaMap` in
`ui/shared/Common.kt`): when a Google Maps API key is configured it shows
the real map with pickup / dropoff / driver markers; without a key it
falls back to the drawn Algiers placeholder. No key is committed in V1.

Exact steps to enable live maps (needs the user's Google Cloud account —
no fake key is used anywhere):

1. Go to [Google Cloud Console](https://console.cloud.google.com/) →
   create (or pick) a project → **APIs & Services → Library** → enable
   **Maps SDK for Android**.
2. **APIs & Services → Credentials → Create Credentials → API key** →
   copy the key. Restrict it (recommended): **Application restrictions →
   Android apps** → add the package name `dz.kherja.app` + the release
   SHA-1 fingerprint; **API restrictions → Restrict key → Maps SDK for
   Android**.
3. In `app/src/main/AndroidManifest.xml`, uncomment the
   `com.google.android.geo.API_KEY` `<meta-data>` (it is already there,
   commented out) and replace `YOUR_GOOGLE_MAPS_API_KEY` with the real key.
   Do not commit a production key in a public repo — prefer a
   `local.properties` / build-config injection for release builds.
4. Rebuild. `KherjaMap` checks the manifest key at runtime
   (`hasGoogleMapsApiKey()`, which also rejects the literal placeholder):
   with a real key the live map renders, without one the drawn placeholder
   renders — never a blank or error map. Billing must be enabled on the
   Google Cloud project for the Maps SDK (Google's requirement).

## Push notifications (FCM) — wiring status (Phase 5)

Wired except the Firebase project itself (nothing invented):

1. Go to [Firebase Console](https://console.firebase.google.com/) →
   **Add project** (or pick an existing one) → **Add app → Android** →
   package name `dz.kherja.app` (nickname `BUBU` is fine) → download
   **`google-services.json`** → place it in `android/app/`
   (`app/google-services.json`, next to `build.gradle.kts`). **This file
   must come from the user's Firebase project — it does not exist yet.**
   `app/google-services.json.example` (Phase 8 / P4) shows the exact shape
   with `REPLACE_ME_*` placeholders only — never real keys, and never copy
   the example over the real file. The file is git-ignored. A **release**
   build fails fast with instructions while the real file is missing or
   still the template (guard in `app/build.gradle.kts`); debug builds are
   unaffected and keep working with in-app notifications only.
2. In `android/build.gradle.kts` (root), add the Google Services plugin:
   `id("com.google.gms.google-services") version "4.4.2" apply false`.
   Then in `android/app/build.gradle.kts`, add
   `id("com.google.gms.google-services")` to the plugins block. The
   plugin is deliberately NOT applied yet: it fails the build without
   `google-services.json`.
3. The `firebase-messaging` dependency (via the Firebase BoM) is already
   in `app/build.gradle.kts`, and `KherjaMessagingService`
   (`data/api/KherjaMessagingService.kt`, registered in the manifest) is
   already implemented: on token issue/rotation it calls
   `PushRegistrar.setFcmToken()` + `registerDevice()`, which POSTs to
   `/notifications/devices` (platform `android`, `app_version` = the real
   `BuildConfig.VERSION_NAME`). `PushRegistrar` is also called on every
   successful sign-in (`AuthService` → `fetchAndRegisterToken()`, Phase 8 /
   P4: fetches the current FCM token from Firebase and registers it; a
   no-op when Firebase is not configured, so sign-in never fails for lack
   of Firebase) and on cold start (`KherjaApp.onCreate`), so a token issued
   before sign-in is still registered. No token exists until step 1 is done,
   so today notifications work in-app only (`GET /notifications`).
4. **Logout deregistration (Phase 8 / P4):** `AuthService.signOut()` calls
   `PushRegistrar.deregister()` first (best-effort, needs the auth token)
   → `DELETE /notifications/devices` (body `{token}`), then
   `POST /auth/logout`, then local tokens are cleared. The cached FCM token
   is cleared regardless.

## Deep links (Phase 5)

Scheme `kherja://` is registered in `AndroidManifest.xml` (VIEW +
DEFAULT + BROWSABLE intent-filter on `MainActivity`):
`kherja://ride/{id}`, `kherja://parcel/{id}`, `kherja://bubu`.
`MainActivity` (`onCreate` + `onNewIntent`) hands the URI to
`AppState.handleDeepLink()` (`ui/navigation/KherjaNav.kt`,
`DeepLink.parse`); `RootScreen` routes it once the user is signed in —
a link opened while signed out is kept, not dropped, and routed after
sign-in. Passenger: ride → the ride is loaded (`GET /rides/{id}`) and
opens the Active Trip screen (or Finding Driver if it has no trip yet);
parcel → the parcel is loaded and opens Parcel Tracking; bubu → BUBU
chat. Driver: ride → Active Trip tab, parcel → Requests tab, bubu →
BUBU chat. Test with e.g.
`adb shell am start -a android.intent.action.VIEW -d "kherja://bubu" dz.kherja.app`.
HTTPS App Links (`https://…` + `assetlinks.json`) are a later step
needing the real domain — no domain is invented here.

## BUBU rate limit (Phase 5)

The server returns a real HTTP 429 (`RATE_LIMITED`,
`details.retry_after_seconds`) when BUBU chat exceeds 20 messages/user/
minute. `ApiClient.rateLimitRetryAfterSeconds()` reads the wait time from
the 429 error body (falling back to the `Retry-After` header), and
`BubuChatViewModel` shows the localised `bubu_chat_rate_limited` message,
disables sending (input, chips) until the countdown ends, then
re-enables. A refused message is never marked Pending Synchronization.

## Credentials you still need (not included, not invented)

| Thing | Where it goes | Status |
|---|---|---|
| **"BU" letters icon** (for the launcher icon) | `mipmap-anydpi-v26/ic_launcher.xml` + density PNGs (see "Launcher icon" above) | **Done — in place** |
| Google Maps API key | `AndroidManifest.xml` — the commented `com.google.android.geo.API_KEY` meta-data (wired: `KherjaMap` shows the live map when a key is present, the drawn placeholder otherwise). Exact steps: see "Maps" above | Needed for live maps |
| SMS OTP provider + SMS gateway | Backend `DEMO_OTP` is a placeholder; wire a real provider (e.g. Djezzy/Mobilis/Ooredoo SMS gateway) on the server side — OTP delivery and offline-request SMS are logged, not sent | Needed for production auth + BUBU Offline |
| BUBU Offline SMS gateway number | `OfflineRequest.GATEWAY_NUMBER` in `data/model/Models.kt` (currently `null`) — the in-app SMS composer opens with no prefilled recipient until this is supplied | Needed for one-tap offline SMS |
| Digital payments | `PaymentMethod.DIGITAL` is a placeholder; integrate CIB / EDAHABIA via the backend | Needed for card payments |
| Firebase / FCM (`google-services.json`) | `android/app/google-services.json` — download from the user's Firebase project (package `dz.kherja.app`); then apply the `com.google.gms.google-services` plugin (see "Push notifications (FCM)" above). The `firebase-messaging` dependency and `KherjaMessagingService` are already wired; without the file there is no token and notifications stay in-app only | Needed for push |
| APNs (iOS only — server side) | Apple Developer APNs key (.p8) + Key ID + Team ID, given to the backend team so the server can send pushes to iOS devices (see `ios/README.md`) | Needed for iOS push |
| Backend deployment + production API base URL | Deploy the API from `../backend/` (or any server implementing `openapi.yaml`) at `https://api.kherja.dz`, then set `kherja.api.base.url` in `local.properties` (default is the emulator-local `http://10.0.2.2:8080/api/v1`) | Needed for anything online |
| Deep links — production domain (later) | The `kherja://` scheme works now; HTTPS App Links need a real domain + `assetlinks.json` — no domain is claimed here | Later step, not blocking |

No keys, tokens or credentials are committed in this project.

## Known differences from the iOS app (deliberate)

- **API paths:** the iOS API client used assumed pre-OpenAPI endpoints
  (`auth/phone`, `rides/estimate`, …). Android uses the real OpenAPI
  paths (`auth/phone/send-otp`, `auth/phone/verify-otp`, `rides/estimate`, …).
- **Enums:** iOS `RideStatus` / `ParcelStage` / `DriverApprovalStatus` /
  `PaymentMethod` / `DocumentType` differ from the spec in places
  (e.g. iOS `pickedUp` vs OpenAPI `picked_up`; iOS approval
  `pending` vs OpenAPI `pending_documents` / `under_review`). Android
  follows the OpenAPI wire format; the 7-stage display labels follow the
  V1 spec wording.
- **Strings:** iOS `home.hello` interpolated the name into the key; Android
  uses a plain `Hello, %1$s` format string. Ten Android-only label strings
  were given proper `%1$s` / `%1$d` placeholders (greeting, nearby-driver
  count, distance, approval status, trip count, earnings, price, PIN
  prompt) so the numbers actually appear.
- **Map:** live Maps Compose (`KherjaMap`, guarded by the API key) with
  the drawn placeholder as fallback; iOS uses a MapKit placeholder region.
  Android uses the same Algiers region (36.7538, 3.0588) until a Maps key
  is added.

## Phase 2 changes (2026-11-29)

All Phase 1 Android blockers/bugs/gaps fixed in the files (no Gradle build
was possible on the Linux VM — see "What was NOT verified"):

- **A1** Cleartext permit for local dev only: debug-only network security
  config (`src/debug/res/xml/`) allows `10.0.2.2`/`localhost` HTTP;
  release forbids cleartext; production must use HTTPS.
- **A2** Launcher icon: documented as blocked on the user's original logo
  (see "Launcher icon" above); no placeholder invented.
- **A3** Parcel PIN is the server-issued `delivery_pin` (creation only);
  client-side PIN generation deleted; dead `delivery_pin_hash` removed.
- **A4** Profile setup reachable (new accounts detected by the server
  placeholder name) and saved via `PATCH /users/me`, not `POST
  /auth/register`.
- **A5** One idempotency key per mutation, shared by the queue entry and
  the live call, deleted from the queue on live success.
- **A6** Typed `FinanceSummary` (incl. `currency: DZD`) instead of
  `Map<String, Double>`.
- **A7** Refresh-and-retry `TokenAuthenticator` (refresh on 401, retry
  once, clear tokens + sign out on refresh failure), wired in `ApiClient`.
- **Bugs:** `@Query` enums send lowercase `@SerialName` values
  (`EnumQueryConverterFactory`); OTP verify sends the selected language;
  OTP button enables at 6 digits; offers poll every 5s in a cancellable
  loop; offline cancel / PIN-confirm / go-online enqueue the real
  serialized request bodies; logout sends the refresh token; notification
  `data` is a nullable `JsonObject`; accept/decline remove a request only
  on success; cash payment is created + confirmed server-side before
  rating unlocks; all sign-outs route through `AuthService.signOut()`;
  BUBU gets the current ride/parcel ids; driver location updates run
  continuously (Fused Location Provider) with a runtime permission
  request in the driver flow.
- **Gaps:** parcel list/detail/cancel/assign from the server; trip screen
  polls `GET /trips/active`; ratings shown on driver + passenger profile
  screens; auto-sync on reconnect and app start; push registration wired
  on sign-in (FCM setup still needs `google-services.json` from the user);
  live Maps Compose wiring guarded by the API-key placeholder; goods
  detail + PIN confirm (endpoint now live in the backend); driver approval gate
  before go-online with the 403 surfaced; notifications fetched on screen
  open; unit tests in `app/src/test/` (wire format + sync backoff).
- **Minor:** real Room `Migration(1→2)` (destructive fallback removed);
  tokens in EncryptedSharedPreferences/Keystore; cached in-memory token
  for the interceptor (no `runBlocking` read); demo defaults/factories
  deleted (null/blank + loading/empty states); `AppCompatDelegate`
  locales; content descriptions on star ratings, the BUBU × dismiss and
  the online switch; offline SMS gateway number documented as a
  placeholder constant; demo-OTP bypass removed entirely; 63 dead strings
  pruned (286 keys × 3 locales, identical sets).
- **Mismatches:** `proposed_fare` added to `RideRequest`;
  `DELETE /auth/account` alias removed; dead `login()` wired as the
  returning-user path (falls back to verify-otp on 404).

## Project layout

```
settings.gradle.kts  gradle.properties  build.gradle.kts
app/
  build.gradle.kts  proguard-rules.pro
  src/main/
    AndroidManifest.xml
    java/dz/kherja/app/
      MainActivity.kt  KherjaApp.kt
      data/
        model/Models.kt            # all OpenAPI DTOs/enums (negotiation, goods, offline, legal)
        api/ApiService.kt          # full Retrofit interface (incl. negotiation/goods/offline/legal)
        api/ApiClient.kt           # OkHttp auth interceptor + refresh authenticator, enum @Query converter, TokenStore (EncryptedSharedPreferences/Keystore)
        api/AuthService.kt         # phone/OTP, returning-user login, PATCH profile setup, server logout
        api/NetworkMonitor.kt  api/LocationService.kt  api/PushRegistrar.kt
        api/KherjaMessagingService.kt  # FCM token service (needs google-services.json)
        local/Entities.kt  local/KherjaDatabase.kt   # Room, kherja.db v2 + Migration(1->2) (legal + offline-request tables)
        sync/OfflineSyncService.kt # idempotency queue + SyncWorker (real JSON bodies, single key per mutation)
        repository/RideRepository.kt  ParcelRepository.kt  DriverRepository.kt  GoodsRepository.kt
      ui/
        theme/Theme.kt  navigation/KherjaNav.kt
        viewmodel/AuthViewModel.kt  PassengerViewModel.kt  NegotiationViewModel.kt
                   ParcelViewModel.kt  GoodsViewModel.kt  OfflineViewModel.kt
                   LegalViewModel.kt  SavedPlacesViewModel.kt
                   DriverViewModel.kt  SettingsViewModel.kt
        screens/auth/AuthFlow.kt
        screens/passenger/PassengerFlow.kt  ParcelScreens.kt
                   NegotiationScreens.kt  GoodsDeliveryScreens.kt  OfflineScreens.kt
        screens/driver/DriverFlow.kt
        shared/Common.kt  BubuCompanion.kt  OfflineBanner.kt
               SettingsScreens.kt  LegalScreens.kt  SavedPlacesScreen.kt
    res/values{,-ar,-fr}/strings.xml   # 298 strings each
    res/xml/network_security_config.xml  # cleartext forbidden (all builds)
    res/drawable/bubu.png  bubu_hero.png  bubu_shades.png  bubu_light_blue.png
  src/
    debug/res/xml/network_security_config.xml  # DEBUG ONLY: cleartext to 10.0.2.2/localhost
    test/java/dz/kherja/app/  # pure-JVM unit tests (wire format, sync backoff)
```

## What was verified on this Linux VM (no Android SDK here)

Checked with Python / shell tools only — **no Gradle build, no kotlinc,
no emulator run was possible, and none is claimed**:

- Full file tree present; every directory/file listed above exists.
- `AndroidManifest.xml` and all three `strings.xml` parse as valid XML;
  string parity across ar/fr/en: **286 keys each**, identical key sets;
  every `R.string.*` referenced in Kotlin/XML exists; zero dead strings
  remain (63 pruned in Phase 2; `bubu_dismiss` is used again for the
  dismiss content description).
- Every `R.drawable.*` referenced exists in `res/drawable/`.
- Kotlin sanity: balanced delimiters per file, no unfinished-marker
  comments left, no camera-based code confirmation anywhere, and food
  is a goods-delivery category (not an exclusion).
- Every `ApiService` path + method checked against
  `../backend/openapi.yaml` — including `POST
  /goods-deliveries/{id}/confirm-delivery`, which the backend worker
  landed in Phase 2 (`confirmGoodsDelivery`, idempotent, body `{pin}`).
- `OfflineSyncService` verified: replays only queued paths, with the real
  request JSON as the body; it never replays a payment confirmation.
  Every enqueue-then-live mutation now shares ONE idempotency key and
  deletes the queue entry on live success (grep-verified call sites).
- Room database v2 with a real `Migration(1→2)` (legal + offline-request
  tables); `fallbackToDestructiveMigration` is gone (only mentioned in a
  comment explaining why it was removed).
- No demo-OTP bypass anywhere (`DEMO_OTP`, `123456`, demo factories,
  `demoRequests()`, client-side PIN generation all grep-verified absent);
  no `runBlocking` token read in the interceptor (only inside the
  authenticator, on the OkHttp thread).
- BUBU PNGs present; `bubu.png` md5-identical to the iOS asset.
- Unit tests added in `app/src/test/` (wire format, sync backoff) — NOT
  run here (no Java/Gradle on this VM); run `./gradlew
  testDebugUnitTest` in Android Studio.
- **Live check against the real local server** (running at
  `http://localhost:8080`): `GET /health` ok; OTP send/verify returned
  tokens (fresh test number `+213555000111` — Samira's seeded number hit
  the server's 5-sends-per-hour OTP limit during repeated checks, which
  is the server working as designed); `POST /rides` with `proposed_fare`
  700 returned status `offered`; `GET /rides/{id}/offers` returned the
  passenger offer; Karim's counter-offer of 800 was created and the rider
  accepting it returned status `accepted` at fare 800 DA; `POST
  /goods-deliveries` (food) returned 201 with a 4-digit PIN; `POST
  /offline-requests` returned 201 with status `pending_sms` and the
  `KHERJA Hay Hydra > Grande Poste 700 DA` SMS text; `GET
  /privacy?lang=en` and `GET /terms?lang=en` returned the documents;
  `DELETE /users/me` with a wrong OTP returned 401 and with the correct
  OTP returned `{"deleted":true}` (run against the throwaway test rider,
  which was deleted as cleanup — the seeded Samira/Karim accounts were
  left untouched). Exact curl transcript: `/tmp/live_check2.txt` on the
  VM (offline-request + legal checks: `/tmp/live_check.txt`).

## What was NOT verified

- Gradle build / Kotlin compilation (no Gradle build has ever run:
  see "Phase 8 / P2" above — JDK 17 + SDK 34 are installed and the
  wrapper works, but the sandbox blocks Java loopback TCP so the
  Gradle daemon cannot run on this VM; run `./gradlew
  testDebugUnitTest` + `assembleDebug` on a machine where it can).
  Expect the first real build to surface any remaining Compose/API
  mismatches; the checks above were structural, not a compiler pass.
  The unit tests were written but not run for the same reason.
- Runtime behaviour on a device/emulator, GPS, notifications, or any
  live API call from the app itself (the checks above used curl, not
  the app).
- Real SMS delivery (server-side placeholder), real digital payments
  (placeholder), live maps (needs a Maps API key; the placeholder
  fallback is what renders without one), FCM push (needs a Firebase
  project + `google-services.json`).
- The launcher icon: blocked until the user supplies the original logo
  (see "Launcher icon" above) — the manifest's `@mipmap/ic_launcher`
  reference currently has no resource.
