# BUBU — Android Release Checklist (Phase 6, 2026-11-29)

How to produce the first production release (version **1.0.0**,
`versionCode` **1**, package `dz.kherja.app`) and upload it to Google
Play. **No Gradle build has ever run on the Linux VM where this code
was written** — there is no Android SDK, Gradle, or Java there — so
every step below happens in **Android Studio on a machine with the
Android SDK**. Nothing here claims a build succeeded.

> **Status of this release configuration:** the release build type is
> fully wired (R8 minification + resource shrinking + ProGuard rules,
> per-build-type API URLs, signing config that reads the keystore from
> properties/env). It is **not yet shippable**: two things are still
> missing from the user/team and are called out explicitly below —
> (1) the **production API base URL** (no backend deployed yet),
> (2) the **release keystore** (must be created once, by the user).
> Maps API key and `google-services.json` are also still missing, but
> they only disable live maps / push — the app still builds and runs
> without them (drawn map placeholder, in-app notifications only).

## 0. What is already configured (Phase 6)

- `app/build.gradle.kts` — `release` build type: `isMinifyEnabled =
  true`, `isShrinkResources = true`, ProGuard/R8 rules
  (`proguard-rules.pro`: Retrofit/OkHttp, kotlinx-serialization, Room,
  Firebase Messaging, Play services/Maps, security-crypto, WorkManager).
  `debug` build type keeps the local-dev URL.
- `versionCode = 1`, `versionName = "1.0.0"` in `defaultConfig` — the
  first public release. Bump `versionCode` by **+1 for every Play
  upload** (Play rejects re-uploading the same code); bump
  `versionName` for each user-visible release (`1.0.1`, `1.1.0`, …).
- API base URL is **per build type** (BuildConfig field
  `KHERJA_API_BASE_URL`):
  - debug → `kherja.api.base.url`, default
    `http://10.0.2.2:8080/api/v1` (emulator → host backend);
  - release → `kherja.api.base.url.release`, **currently EMPTY on
    purpose** — no production URL is invented. A release
    assemble/bundle task **fails fast** with a clear error while it
    is blank, instead of silently shipping a build pointed at the
    local dev backend.
- Release signing config reads the keystore path/passwords from
  `gradle.properties` / `local.properties` properties
  (`kherja.release.keystore.*`) or the `KHERJA_KEYSTORE_*` env vars.
  All are empty here — no keystore and no password were invented.
  The signing config is only attached when the keystore file exists;
  otherwise the bundle is unsigned and Android Studio's signed-bundle
  flow supplies signing (step 6).
- Cleartext: the **main** network security config forbids cleartext
  (`cleartextTrafficPermitted="false"`); the debug overlay that
  permits plain HTTP to `10.0.2.2`/`localhost` lives under `src/debug/`
  only and is never merged into release builds. A release build
  pointed at an `http://` URL cannot connect, by design.
- HTTP logging (`HttpLoggingInterceptor` BODY) is enabled only when
  `BuildConfig.DEBUG` — release builds log nothing.
- `.gitignore` (new): `local.properties`, `*.jks` / `*.keystore`,
  `keystore.properties`, `app/google-services.json` are never committed.
- The bundle artefact for Play is an **AAB**, produced by
  `./gradlew bundleRelease` (or Build > Generate Signed Bundle / APK >
  Android App Bundle). No extra bundle configuration is needed.

## 1. Before you start — things to obtain first

| # | Thing | Status |
|---|-------|--------|
| 1 | **"BU" letters icon** | **Done — in place.** `mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_round.xml` and `mipmap-*/ic_launcher.png` / `ic_launcher_round.png` generated from the user-supplied BU icon. See step 2. |
| 2 | **Production backend deployed + HTTPS URL** | **Not done.** No backend is deployed yet. Needed before any release build (the build fails fast without it). |
| 3 | **Release keystore** | **Not done.** Must be created once by the user (step 5). No keystore or password exists or was invented. |
| 4 | Google Maps API key | Needed for live maps; app builds/runs without it (drawn placeholder). Steps in `README.md` → "Maps". |
| 5 | Firebase project + `google-services.json` | Needed for push; app builds/runs without it (in-app notifications only). Steps in `README.md` → "Push notifications (FCM)". |
| 6 | Google Play Console account + app listing | Needed for upload (step 7). |

## 2. Launcher icon — done ("BU" letters icon)

The launcher icon set is already generated from the user-supplied "BU"
icon (bold rounded B in Royal Blue `#075BFF` + U in burgundy `#85003F`
on a clean white rounded square): `mipmap-anydpi-v26/ic_launcher.xml` +
`ic_launcher_round.xml` (foreground = the BU letters only, background =
solid white) and `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` +
`ic_launcher_round.png`. `android:icon="@mipmap/ic_launcher"` is already
set in the manifest — no manifest change needed. Verify the icon renders
on the launcher and in the app switcher on a real device.

## 3. Open the project and sync Gradle

1. Install **Android Studio** (Hedgehog or newer) with **Android SDK
   34** (compileSdk/targetSdk 34, minSdk 26, AGP 8.5.2, Kotlin 2.0.21).
2. Open this `android/` folder as the project.
3. Let Gradle sync finish. If sync fails, fix the SDK / JDK 17 setup
   first — do not edit the Gradle files to work around a missing SDK.
4. Run the unit tests once, before touching release settings:
   `./gradlew testDebugUnitTest` (wire format + sync backoff tests in
   `app/src/test/` — written but never run on the Linux VM).

## 4. Add `google-services.json` (push — optional for the build, required for FCM)

Follow `README.md` → "Push notifications (FCM)":

1. Firebase Console → add project → **Add app → Android**, package
   name `dz.kherja.app` → download **`google-services.json`**.
2. Place it in `android/app/` (next to `app/build.gradle.kts`). It is
   git-ignored — never commit it to a public repo.
3. In the **root** `build.gradle.kts`, add the Google Services plugin:
   `id("com.google.gms.google-services") version "4.4.2" apply false`.
4. In `app/build.gradle.kts`, add `id("com.google.gms.google-services")`
   to the `plugins` block.
5. Rebuild. Until then there is no FCM token and
   `KherjaMessagingService` never fires (notifications stay in-app
   only). The plugin is deliberately not applied yet: it fails the
   build without `google-services.json`.

## 5. Add the Google Maps API key (live maps — optional for the build)

Follow `README.md` → "Maps":

1. Google Cloud Console → enable **Maps SDK for Android** → create an
   API key, restricted to package `dz.kherja.app` + the release SHA-1
   fingerprint, API-restricted to Maps SDK for Android. Billing must
   be enabled on the Cloud project.
2. In `app/src/main/AndroidManifest.xml`, uncomment the
   `com.google.android.geo.API_KEY` `<meta-data>` and replace
   `YOUR_GOOGLE_MAPS_API_KEY` with the real key. Do not commit a
   production key in a public repo — prefer a `local.properties` /
   build-config injection for release builds.
3. Rebuild. Without a key `KherjaMap` renders the drawn Algiers
   placeholder — never a blank or error map.

## 6. Create the release keystore (once) and fill in signing properties

Do this **once**, on the release machine, and back the keystore up
privately outside the repo. **If the keystore is lost, the app can
never be updated on Play under the same signing key** — store the file
and its passwords somewhere safe (password manager + an offline copy).

1. Create the keystore with `keytool` (JDK 17, ships with Android
   Studio). Run it from a terminal — replace the placeholder values
   with real ones you choose and record:
   ```bash
   keytool -genkeypair -v \
     -keystore /absolute/path/to/kherja-release.keystore \
     -alias kherja -keyalg RSA -keysize 2048 -validity 10000
   ```
   `keytool` prompts for the keystore password and the key password
   and for the certificate details (name / organisation / city /
   country — use the real publisher details). **Never put these
   passwords in a committed file.**
2. Fill in the signing properties — **in `local.properties`
   (preferred; git-ignored)**, not in the committed
   `gradle.properties`:
   ```properties
   kherja.release.keystore.path=/absolute/path/to/kherja-release.keystore
   kherja.release.keystore.password=<keystore password>
   kherja.release.key.alias=kherja
   kherja.release.key.password=<key password>
   ```
   (CI alternative: the `KHERJA_KEYSTORE_PATH`,
   `KHERJA_KEYSTORE_PASSWORD`, `KHERJA_KEY_ALIAS`,
   `KHERJA_KEY_PASSWORD` environment variables.)
3. A debug keystore needs nothing: Android Studio auto-generates it
   (`~/.android/debug.keystore`) for debug builds.

## 7. Set the production API base URL

1. Deploy the backend first (see `../backend/PRODUCTION.md` — Node 24,
   env incl. `TOKEN_SECRET` / `DEMO_OTP=false` / `CORS_ORIGINS`, HTTPS
   via nginx + Let's Encrypt). The production host must serve HTTPS.
2. In `local.properties` (preferred) or `gradle.properties`, set:
   ```properties
   kherja.api.base.url.release=https://api.kherja.dz/api/v1
   ```
   Use the real deployed host — `api.kherja.dz` above is the planned
   host named in the project README, not a verified deployment.
   The value **must be HTTPS**: release builds forbid cleartext, so
   an `http://` URL cannot connect.
3. Sanity-check the deployed backend before building:
   `curl https://<your-host>/health` should return ok.

## 8. Build the signed bundle (AAB)

1. In Android Studio: **Build → Generate Signed Bundle / APK →
   Android App Bundle → release**.
   - Key store path / passwords: pick the keystore created in step 6
     (Android Studio remembers it for the machine). If the Gradle
     signing properties are already filled in, the dialog is
     pre-filled from them.
   - This produces `app/build/outputs/bundle/release/app-release.aab`.
   - Command-line equivalent (after steps 6–7):
     `./gradlew bundleRelease`
2. Also build a release APK for device testing if needed:
   **Build → Generate Signed Bundle / APK → APK → release**, or
   `./gradlew assembleRelease` →
   `app/build/outputs/apk/release/app-release.apk`.

## 9. Verify before upload

Run through this list on the **release** build (install the signed
release APK on a real device or emulator first — do not upload blind):

- [ ] **Version:** `versionCode` 1, `versionName` 1.0.0 (first upload).
      For any later upload, bump `versionCode` by +1.
- [ ] **Launcher icon:** the "BU" letters icon renders on the launcher
      and in the app switcher (step 2).
- [ ] **Backend:** the app signs in against the **production** URL
      (not `10.0.2.2`): phone + OTP works end-to-end with the real
      SMS provider (server `DEMO_OTP=false`).
- [ ] **No demo paths:** OTP comes from the server only — the app has
      no demo-OTP bypass (the only `demo_otp` reference is the
      nullable server-response field in `Models.kt`, absent in
      production). No `TODO`/`FIXME` added by Phase 6 (verified).
- [ ] **Permissions:** only `INTERNET`, `ACCESS_NETWORK_STATE`,
      `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`,
      `POST_NOTIFICATIONS`, `READ_MEDIA_IMAGES` (manifest). Location
      permission is requested at runtime in the driver flow.
- [ ] **Maps:** live map renders with the Maps key (step 5), or the
      drawn placeholder renders without one — never blank/error.
- [ ] **Push:** if `google-services.json` was added, an FCM token is
      registered on sign-in (`POST /notifications/devices`); otherwise
      notifications are in-app only (expected).
- [ ] **Offline honesty:** book offline → Pending Synchronization
      (never shown as booked); reconnect → syncs or shows
      Synchronization Failed. BUBU Offline SMS states unchanged.
- [ ] **R8 check:** open every main flow on the release build
      (auth, passenger ride + negotiation, parcel + PIN, goods, driver
      requests/earnings, BUBU chat, settings/privacy/delete account) —
      minification can strip a reflected class, and the first release
      build is where that shows up. If a screen crashes, add a
      `-keep` rule to `proguard-rules.pro` and rebuild.
- [ ] **No QR/scan:** parcel confirmation is PIN-only; no scan button
      exists anywhere in the app (unchanged).
- [ ] **Design/colours unchanged:** Royal Blue `#075BFF`, Burgundy
      `#85003F`, White, Light Gray `#F7F8FC`; original BUBU identity
      kept — no redesign in this phase.

## 10. Upload to Play Console (internal testing track first)

1. Go to [Google Play Console](https://play.google.com/console) →
   create the app (or open it) → **Release → Testing → Internal
   testing → Create new release** → upload the `.aab` from step 8.
2. Fill in the release notes (what changed in 1.0.0).
3. Add internal testers (email list) → **Save → Review release →
   Start rollout to Internal testing**.
4. Install from the internal-testing link on a real device and repeat
   the step-9 checks on the Play-delivered build.
5. Only after internal testing passes: promote the same release to
   **Closed testing**, then **Production** (staged rollout).
6. Complete the Play listing first if this is the very first upload:
   store listing (description, screenshots, **feature graphic +
   app icon from the original logo**), content rating questionnaire,
   privacy policy URL (the app's `GET /privacy` document must be
   hosted), app category, and the data-safety form (location,
   phone number, etc.).

## 11. After the first release

- Keep the keystore + passwords backed up (step 6). Never commit them.
- Every later release: bump `versionCode` +1 (and `versionName` as
  appropriate), rebuild the AAB, upload to the same track.
- If the Maps key, Firebase project, or backend host ever changes,
  update steps 4/5/7 and rebuild — never hot-patch a shipped AAB.

## v1.1.0-beta1 — two apps (2026-12-04)
* Flavors: `passenger` → `dz.bubu.passenger` "BUBU", `driver` → `dz.bubu.driver` "BUBU Driver". Same code, same API layer and the SAME `kherja.api.base.url(.release)` property (FlavorConfigTest asserts it in both flavors). Header `X-Bubu-App: passenger|driver`.
* versionCode 2 / versionName 1.1.0-beta1 (both).
* Build: `./gradlew bundlePassengerRelease bundleDriverRelease assemblePassengerRelease assembleDriverRelease -Pkherja.api.base.url.release=https://… -PbubuKeystoreProps=/abs/path/keystore.properties [-Pbubu.allowMissingFirebase=true]`.
  `keystore.properties` (never committed; `.gitignore` covers it): `storeFile`, `storePassword`, `keyAlias`, `keyPassword`; optional per-app overrides `passenger.keyAlias=…`, `driver.storeFile=…`. Without `-PbubuKeystoreProps` the release is unsigned. The release-URL fail-fast is unchanged. `-Pbubu.allowMissingFirebase=true` builds without google-services.json (push disabled) — beta/QA only.
* **Existing users:** the old app id `dz.kherja.app` cannot hand its local data to the new ids (Android app sandbox). Users of the old build must install BUBU / BUBU Driver and **sign in again**; everything server-side (account, trips, parcels, earnings, commission) is unaffected. Local-only data that is lost: the Room cache and any offline queue not yet synced — sync before switching. Room itself migrates 1→2→3 without data loss inside one app id (RoomMigrationTest).
