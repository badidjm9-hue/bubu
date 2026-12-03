# BUBU — iOS Release Checklist (Phase 6, 2026-11-29)

> **Phase 8 addendum (2026-11-29, workstream P3) — read this first.**
> The Phase 6 text below is kept as a historical record; two of its
> statements are superseded by Phase 8 fixes, and the canonical
> build procedure is now **`ios/BUILD.md`** (reproducible Archive →
> TestFlight steps, exact commands) plus **`ios/scripts/verify-project.py`**
> (the structural check — run it before any build).
> - **§3.3 (Push) superseded:** the Push Notifications capability is now
>   IN the project — `KHERJA/KHERJA.entitlements` (`aps-environment` =
>   `development`), `CODE_SIGN_ENTITLEMENTS` set in both target configs,
>   Push `SystemCapabilities` on the target. What is still missing is the
>   Apple Developer account + Push enabled on the App ID + the APNs `.p8`
>   key for the server. Do not re-add the capability in Xcode; verify it
>   is listed and fix the App ID if Xcode reports an error.
> - **§3.6 / ExportOptions superseded:** the signing/export mismatch is
>   FIXED — `ExportOptions.plist` now says `signingStyle: automatic`
>   (matching the project's `CODE_SIGN_STYLE = Automatic`) and the
>   manual-only `provisioningProfiles` / `signingCertificate` keys are
>   removed. The only placeholder left is `teamID` (EMPTY until the user
>   fills it). Do not fill in profile/certificate values.
> - **§3.4 (API URL) — new fail-closed behaviour:** a Release build whose
>   `Info.plist` still says `localhost` no longer uses localhost — it
>   falls back to the production placeholder (Phase 8,
>   `Services/APIClient.swift`). The placeholder host is still
>   unregistered, so a Release build still must not ship until §3 of
>   `BUILD.md` is done; the CI signed-archive job still fails closed
>   while the plist says `localhost`.
> - **File references:** Phase 7's 68/68 is now **69/69** — the +1 is the
>   new entitlements file. Re-verify anytime with
>   `python3 ios/scripts/verify-project.py ios`.
>
> **Read first: no build or archive was run for this checklist.**
> There is no Xcode / Swift toolchain on this Linux VM, so no build,
> archive, or TestFlight upload was performed or is claimed here. Everything
> below was verified **structurally only**: files read, plists parsed as XML,
> every file referenced by the project confirmed on disk, and greps over the
> Swift sources. The first real build happens in Xcode on a Mac — see
> "Exact Xcode steps".

## 1. What Phase 6 changed (files)

| File | Change |
|---|---|
| `KHERJA.xcodeproj/project.pbxproj` | Archive-readiness fixes (details §2) |
| `KHERJA/Info.plist` | Marketing version `1.0` → `1.0.0`; added `UIApplicationSupportsIndirectInputEvents`; documented the production API URL as to-be-set (value stays `http://localhost:8080/api/v1`) |
| `KHERJA/PrivacyInfo.xcprivacy` | **New.** Privacy manifest (details §4) |
| `ExportOptions.plist` | **New.** App Store Connect export template — all signing values EMPTY placeholders |
| `RELEASE.md` | **New.** This checklist |

Nothing else was touched. No Swift file was edited, no feature added or
removed, no colour changed, no logo invented, no QR/scan code added.
Original design and colours unchanged (§5).

## 2. Project audit — what was wrong and what was fixed

Checked against the 59 Swift files on disk (`find BUBU -name '*.swift'`).

| # | Finding | Fix |
|---|---|---|
| 1 | **`Services/DeepLink.swift` was missing from the project.** 59 Swift files on disk, only 58 referenced in `project.pbxproj`. The file (Phase 5 `kherja://` parser, used by `KHERJAApp`) would not have compiled into the app. | Added `PBXFileReference` + `PBXBuildFile`, added it to the Services group and to the Sources build phase. Now 59/59. |
| 2 | **Duplicate object ID `7F1E55D22FD05713BDCBE54D`.** It was defined twice: once as the small group holding `KHERJAApp.swift` + `LaunchScreen.storyboard`, once as the outer `KHERJA` group — and the outer group listed **itself** as a child (a cycle). A plist parser keeps only one definition, so Xcode would have loaded a broken group tree. | The small group got a new unique ID (`2F5853FEACA146BF95E12366`); the outer group now references that ID as its child. No duplicate IDs remain (verified, §6). |
| 3 | **`GENERATE_INFOPLIST_FILE = YES` together with `INFOPLIST_FILE = KHERJA/Info.plist`** in both Debug and Release — the conflict flagged in Phase 1. With generation on, Xcode ignores the hand-written plist (which carries the custom keys: `KHERJA_API_BASE_URL`, `CFBundleURLTypes`, usage descriptions). | Resolved in favour of the hand-written plist: `GENERATE_INFOPLIST_FILE = NO` in both configs; `INFOPLIST_FILE = KHERJA/Info.plist` kept. The three `INFOPLIST_KEY_*` build settings were removed — two of their values already live in `Info.plist` (`UILaunchStoryboardName`, portrait orientations), and the third (`UIApplicationSupportsIndirectInputEvents`) was moved into `Info.plist` itself, so no behaviour was lost. |
| 4 | **Version was `1.0` / build `1`.** Task requires marketing version `1.0.0` / build `1`. | `MARKETING_VERSION = 1.0.0` in both configs; `CFBundleShortVersionString = 1.0.0` in `Info.plist`; `CURRENT_PROJECT_VERSION = 1` (build number) already correct, unchanged. |
| 5 | **Release config had no Swift optimisation.** Debug correctly has `SWIFT_OPTIMIZATION_LEVEL = "-Onone"`; Release had no optimisation setting at all. | Release now sets `SWIFT_OPTIMIZATION_LEVEL = "-O"`, `SWIFT_COMPILATION_MODE = wholemodule`, `DEBUG_INFORMATION_FORMAT = "dwarf-with-dsym"` (Xcode's Release defaults). No `DEBUG` compilation conditions or debug flags exist in either config (verified by grep — no `#if DEBUG` in the Swift sources either). |
| 6 | **`Localizable.xcstrings` was in the project but in no build phase** — the 359 localised strings (AR/FR/EN) risked not being bundled. | Added a `PBXBuildFile` and put it in the Resources (Copy Bundle Resources) phase. |
| 7 | **No privacy manifest.** | Created `KHERJA/PrivacyInfo.xcprivacy`, added it to the project and to the Resources phase (§4). |

Already correct, verified not changed: bundle identifier `dz.kherja.app`
(both configs), deployment target iOS 17.0, Swift 5.0, `CODE_SIGN_STYLE =
Automatic`, `ASSETCATALOG_COMPILER_APPICON_NAME = AppIcon`,
`LaunchScreen.storyboard` in the Resources phase, `Assets.xcassets` in the
Resources phase. Every file the project references exists on disk (§6) —
the only "miss" is `KHERJA.app`, which is the *built product*, not a source
file, and is expected to be absent before a build.

## 3. Exact Xcode steps (on a Mac)

Do these in order. Steps marked **BLOCKED** cannot be done until the named
thing exists — nothing here invents it.

### 3.1 Open and sign in

1. Copy the whole `kherja-native` folder (or at least `ios/`) to the Mac.
2. Open `ios/KHERJA.xcodeproj` in Xcode 15+.
3. Xcode may offer to repair/upgrade project settings — accept only
   repairs that do not change the bundle ID, deployment target, or colours;
   if it proposes a new "Generate Info.plist" setting, decline it (the
   project intentionally uses the hand-written `Info.plist`, §2.3).
4. Select the `KHERJA` scheme and the `KHERJA` target → **Signing &
   Capabilities**. Set **Team** to your Apple Developer team. Bundle ID
   must stay `dz.kherja.app`. (No Team ID is recorded anywhere in this
   repo — never invent one.)

### 3.2 App icon — **done ("BU" letters icon)**

The `AppIcon.appiconset` now contains all image files generated from the
user-supplied "BU" icon (bold rounded B in Royal Blue #075BFF + U in
burgundy #85003F on a clean white rounded square): all iPhone/iPad slots
plus the 1024×1024 App Store marketing icon. The BUBU-driving-the-car
wordmark logo lives in `Assets.xcassets/BUBULogo.imageset/` and is used
on the launch screen and login header.

### 3.3 Push Notifications capability + APNs key — **BLOCKED on Apple Developer account**

1. In **Signing & Capabilities**, click **+ Capability → Push
   Notifications**. This adds the `aps-environment` entitlement (there is
   deliberately no `.entitlements` file checked in yet — Xcode creates it).
2. In Apple Developer → Certificates, Identifiers & Profiles → Keys,
   create a key with **Apple Push Notifications service (APNs)** enabled.
   Download the `.p8` file — **it can be downloaded once only**.
3. Give the **Key ID, Team ID, and the `.p8` file to the backend team**:
   the server needs them to send pushes (see
   `backend/server/.env.example`: `APNS_*`). The app itself holds no APNs
   secret.
4. The app-side wiring is already done (Phase 5): permission prompt on
   enabling notifications in Settings → `registerForRemoteNotifications()`
   → device token POSTed to `POST /notifications/devices` on sign-in.
   Delivery can only be verified on a real device, not in the simulator.

### 3.4 Production API base URL — **live on Render**

1. The backend is already deployed on Render (see `backend/PRODUCTION.md`).
2. In `KHERJA/Info.plist`, change `KHERJA_API_BASE_URL` from
   `http://localhost:8080/api/v1` to `https://bubu-api.onrender.com/api/v1`.
   (The production host is **live** — verify it is reachable before
   shipping, and do not ship a build pointing at `localhost` to
   TestFlight/App Store.)
3. How the app picks the URL (verified in `Services/APIClient.swift`):
   `APIClient.baseURL` reads `KHERJA_API_BASE_URL` from the bundle's
   Info.plist; if the key is missing it falls back to
   `http://localhost:8080/api/v1`, then to `https://bubu-api.onrender.com/api/v1`.
   The fallback is only a safety net — the Info.plist value is the source
   of truth for a release build.
4. `NSAppTransportSecurity.NSAllowsLocalNetworking` in `Info.plist` allows
   cleartext HTTP to localhost for development. Production HTTPS needs no
   exception; leave the key as-is (it only permits *local* networking).

### 3.5 First build (expect small fixes)

1. Select **Any iOS Device (arm64)** as the run destination.
2. **Product → Build (⌘B).** This is the first-ever compile of this code:
   the `project.pbxproj` was hand-written and, per the Phase 2 notes,
   Xcode may need to repair references on first open. Expect small fixes
   (e.g. API dictionary-literal typing, the deprecated
   `Map(coordinateRegion:)` initializer noted in `ios/README.md`).
   Fix only what the compiler reports; do not redesign anything.
3. Run on a simulator (⌘R) and smoke-test: phone+OTP login against the
   deployed backend, book a ride, open BUBU chat, driver online toggle.
4. Run on a real device to verify the APNs token round-trip (§3.3) and
   MapKit rendering.

### 3.6 Archive and distribute

1. Bump the build number before each new upload: in Xcode, target →
   General → **Build** (`CURRENT_PROJECT_VERSION`, currently `1`) — or
   `MARKETING_VERSION` (`1.0.0`) for a new release version. App Store
   Connect rejects a re-upload with the same version + build.
2. Select **Any iOS Device (arm64)**. **Product → Archive.**
3. When the archive finishes, the Organizer opens: **Distribute App →
   App Store Connect → Upload** (or Export, using
   `ios/ExportOptions.plist` as the export-options file — fill in its
   placeholders first: Team ID, provisioning profile name for
   `dz.kherja.app`, distribution certificate name; all are EMPTY in the
   template on purpose).
   Equivalent command line:
   ```sh
   xcodebuild -exportArchive -archivePath KHERJA.xcarchive \
     -exportPath ./export -exportOptionsPlist ExportOptions.plist
   ```
4. In App Store Connect, the build appears under the BUBU app → add it
   to **TestFlight → Internal Testing** and invite internal testers.
   Internal testing needs no Beta App Review; external testing does.
5. Before any external TestFlight group or App Store submission, run the
   pre-submission checks in §5.

## 4. Privacy manifest — what is declared and why

File: `KHERJA/PrivacyInfo.xcprivacy` (in the app target's Resources phase,
so it is bundled). `NSPrivacyTracking = false`; no tracking domains; no
third-party SDKs; no advertising identifier anywhere in the code.

Declared data types (all **linked to the user**, purpose **App
Functionality** only, tracking **false**):

| Data type | Evidence in the code |
|---|---|
| Name | Registration collects the full name (`Models/User.swift`, `POST /auth/register`) |
| Phone Number | Phone + OTP auth (`Services/AuthService.swift`); the account identifier |
| Precise Location | `Services/LocationService.swift` — `CLLocationManager`, `kCLLocationAccuracyBest`, `requestWhenInUseAuthorization()`; pickup/trip tracking and driver location posts (`POST /drivers/location` every 30 s while online) |
| Photos or Videos | Driver documents via SwiftUI `PhotosPicker` (`Views/Driver/DriverDocumentsView.swift`, `import PhotosUI`), uploaded as multipart to `POST /drivers/documents` |
| Other User Content | Ride/parcel/goods details, saved places, support tickets, BUBU chat messages sent to `POST /bubu/chat` |
| Device ID | APNs device token POSTed to `POST /notifications/devices` on sign-in (`Services/PushNotifications.swift`, `APIClient.registerPushDevice`) |

Required-reason APIs — only one is used:

| API | Reason | Evidence |
|---|---|---|
| UserDefaults (`NSPrivacyAccessedAPICategoryUserDefaults`) | `CA92.1` — access info from the same app | `ViewModels/OfflineRequestViewModel.swift` (queued offline request), `ViewModels/LegalViewModel.swift` (cached privacy/terms documents) |

**Deliberately NOT declared** (verified absent from the code):

- **Contacts** — no `Contacts`/`CNContact` use; nothing reads the address book.
- **Email** — no email field anywhere in the Swift sources.
- **Camera / microphone** — no camera or audio capture; documents use
  PhotosPicker only (which needs no photo-library permission prompt).
- **Tracking / IDFA** — no `AppTrackingTransparency`, no
  `advertisingIdentifier`, no analytics SDK.
- **File Timestamp / System Boot Time / Disk Space / Active Keyboard**
  required-reason APIs — no use found (no `FileManager` timestamp calls,
  no `systemUptime`, no disk-capacity reads).

Usage-description strings in `Info.plist` (all present; wording unchanged
from earlier phases): `NSLocationWhenInUseUsageDescription`,
`NSLocationAlwaysAndWhenInUseUsageDescription` (string present, but the
code never requests "Always" — only WhenInUse is requested; the string is
kept, not removed, so nothing breaks if a future change requests it),
`NSPhotoLibraryUsageDescription` (kept for the document-upload flow even
though PhotosPicker itself does not trigger the prompt). No usage
description is needed for notifications (there is no such key).

If a future change adds a data type or a required-reason API, update
`PrivacyInfo.xcprivacy` **in the same change** — App Store Connect
rejects a build whose manifest does not match the binary, and the App
Store privacy "nutrition labels" are generated from this file.

## 5. Pre-submission checks (run before external TestFlight / App Store)

- [ ] **Version:** marketing version `1.0.0`, build number incremented
      from `1` for this upload (App Store Connect rejects duplicates).
- [ ] **App icon:** "BU" letters icon in all `AppIcon.appiconset` slots,
      including 1024×1024 (§3.2).
- [ ] **Permissions strings:** the three usage descriptions above are
      present in `Info.plist` (verified — they are).
- [ ] **Privacy manifest:** `PrivacyInfo.xcprivacy` is in the bundle
      (Resources phase — verified) and still matches the code (§4).
- [ ] **No demo OTP in the release path:** the app has no demo-code
      fallback. `AuthService` goes through the server only; the old
      DEBUG `123456` path was deleted in Phase 2. `APIClient` decodes an
      optional `demo_otp` field from the server response
      (`OtpSentResponse.demoOtp`) but **no code ever reads it** — nothing
      auto-fills or accepts a demo code (verified by grep). The server
      only sends that field when its own `DEMO_OTP=true`; set
      `DEMO_OTP=false` on the production server. The remaining `123456`
      hits in the tree are the sample phone `+213555123456` in model
      fixtures/comments, and the `demo` model fixtures
      (`User.demoPassenger`, `Ride.demo()`, …) are not referenced by any
      view — they are never shown in the UI (verified by grep).
- [ ] **Production API URL:** `KHERJA_API_BASE_URL` =
      `https://bubu-api.onrender.com/api/v1` and the backend is deployed and
      reachable (§3.4). Never submit a build pointing at `localhost`.
- [ ] **Push:** capability added in Xcode (§3.3); `.p8` + Key ID + Team ID
      with the backend team.
- [ ] **Colours / design:** Royal Blue `#075BFF`, Burgundy `#85003F`,
      White `#FFFFFF`, Light Gray `#F7F8FC` — verified unchanged in
      `Utilities/Theme.swift` and `AccentColor.colorset`. No redesign.
- [ ] **No QR/scan:** no barcode/QR scanning anywhere. The only "scan"
      hits are `Task.isCancelled` and a comment stating parcel
      confirmation is PIN-only, never a scan (verified by grep).
- [ ] **Privacy / Terms / Delete Account:** in-app flows fetch
      `GET /privacy`, `GET /terms` and offer `DELETE /users/me` with OTP
      re-check (implemented; verify against the production server).
- [ ] **App Store metadata (outside this repo):** screenshots, description
      in AR/FR/EN, support URL, privacy-policy URL (the in-app privacy
      text is fetched from the server; the store listing needs its own
      public URL).

## 6. Verification evidence (this VM — structural only, no Xcode)

Run 2026-11-29, all in `~/workspace/kherja-native/ios/`:

- **Swift files:** 59 on disk; 59 referenced in `project.pbxproj` after the
  fix (was 58 — `DeepLink.swift` missing); all 59 in the Sources build
  phase; 0 referenced files missing from disk.
- **Project file integrity:** brace/paren balance checked; object IDs
  unique after the duplicate-group fix (was 1 duplicate,
  `7F1E55D22FD05713BDCBE54D`); every ID referenced by a group or build
  phase resolves to a defined object; every `PBXBuildFile.fileRef`
  resolves to a `PBXFileReference`.
- **Plists parse:** `Info.plist`, `PrivacyInfo.xcprivacy`, and
  `ExportOptions.plist` all parse as valid XML plists (`plistlib`);
  `Localizable.xcstrings` parses as JSON (359 keys).
- **Config values after the fix:** `PRODUCT_BUNDLE_IDENTIFIER =
  dz.kherja.app`, `MARKETING_VERSION = 1.0.0`, `CURRENT_PROJECT_VERSION =
  1`, `IPHONEOS_DEPLOYMENT_TARGET = 17.0`, `GENERATE_INFOPLIST_FILE = NO`,
  `INFOPLIST_FILE = KHERJA/Info.plist`, Release
  `SWIFT_OPTIMIZATION_LEVEL = "-O"` + `wholemodule` + `dwarf-with-dsym`,
  Debug `"-Onone"` (unchanged).
- **Demo/OTP grep:** `demoOtp` decoded but never read; no `DEMO_OTP`
  handling in the app; no `#if DEBUG` in Swift sources.
- **Colours grep:** `#075BFF` / `#85003F` / `#F7F8FC` unchanged.
- **LaunchScreen.storyboard** and **Assets.xcassets** (AccentColor
  `#075BFF`, BUBU images) confirmed present and referenced.

## 7. What is still NOT done (needs a Mac / the user / accounts)

1. **No Xcode build has ever run.** The project file was hand-written;
   the fixes above make it structurally sound, but only Xcode can prove
   it compiles. First build is step 3.5 — expect small fixes.
2. **App icon** — done: "BU" letters icon (blue B + burgundy U on white)
   is in all `AppIcon.appiconset` slots, including 1024×1024.
3. **APNs** — blocked on an Apple Developer account + `.p8` key + Key ID +
   Team ID, and the Push Notifications capability in Xcode.
4. **Production API** — live on Render at
   `https://bubu-api.onrender.com/api/v1` (verify reachability before release).
5. **Signing** — no Team ID, provisioning profile, or certificate exists
   or is recorded anywhere; all are EMPTY placeholders by design.
6. **No device/simulator testing** of any kind was possible on this VM
   (maps rendering, APNs delivery, deep-link routing, OTP against the
   production server).
7. **AR/FR hand-written strings** still await a native-speaker check
   (Phase 4 R2, carried over — not an iOS-build blocker).

## 8. Pointers

- App overview, backend wiring, offline rules: `ios/README.md`.
- Backend deployment + the accounts/keys the user must obtain:
  `backend/PRODUCTION.md`, `backend/server/.env.example`.
- Phase 5 client report (APNs wiring, deep links, BUBU 429):
  `PHASE5_CLIENT_REPORT.md`.
