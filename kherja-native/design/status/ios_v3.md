# iOS v3 — Aqua splash, language/IBM Plex Arabic, women-driver option, privacy consent, capabilities, offline v3 wire

Branch `redesign/bubu-premium`, project `ios/KHERJA.xcodeproj`, two targets (BUBU / BUBU Driver). Date 2026-12-06.
Brings the iOS apps toward parity with the Android v3 work (`status/passenger_android.md`, `driver_android.md`,
`offline_passenger.md`, `offline_driver.md`). **No Xcode / iOS SDK on this machine**: everything here is
syntax (`swiftc -parse`) + pure-logic (Linux) + structural (Python) only. No git commands were run; `android/`,
`backend/`, `admin-site/` were not modified (Android font TTFs were COPIED into iOS, android/ left untouched).

## What was proven here (exact evidence)

| Check | Command | Result |
|---|---|---|
| Swift syntax, every file | `swiftc -parse` on each of 108 files under `ios/KHERJA` (Swift 6.0.3, Linux) | 108 files, 0 diagnostics. SYNTAX ONLY — no type-check, no SDK |
| Pure logic compiled + run | `ios/LinuxTests/run.sh` (both flavors) | passenger 173 passed / 0 failed; driver 173 passed / 0 failed (+27 new v3 checks) |
| Project structure | `python3 ios/scripts/verify-project.py` | `RESULT: ALL CHECKS PASS` — 108/108 Swift in both targets' Sources, 20 TTFs, UIAppFonts identical |
| Icons + strings | `python3 design/tools/check_ios_assets.py` | 108 Swift, 373 imagesets, `RESULT: PASS` — every `L("key")` has en/ar/fr |
| Strings file | `Localizable.xcstrings` | 1036 keys (+20 this pass), all 3 locales complete |

New pure file compiled + type-checked for real on Linux (Foundation only): `Models/BubuV3.swift`
(capabilities decode + gating, gender/women rules, consent policy, outbox rules). Added to `run.sh`; `run.sh`
still refuses it if it ever imports UIKit/SwiftUI/CryptoKit/CoreBluetooth/SwiftData.

## Tasks

### 1. Animated Aqua splash (`Views/Shared/SplashIntroView.swift`)
Reworked the existing intro to be fully vector-drawn: logo tile + aqua ripples (existing), wordmark rise, and a
new **vector route card** (`SplashRouteCard` / `SplashRoutePath`) — pickup dot, dashed curved route that draws
itself in via `.trim(0…progress)`, and a destination pin that fades/scales in — replacing the TEMPORARY
`photo_car_road` panel. Added a **curved aqua header** (`SplashCurvedHeader`) that matches the language/welcome
header for a continuous hand-off. Durations pinned: first launch ≤ 2.2 s, returning ≈ 0.8 s (Reduce Motion
0.9 / 0.5 s). Skippable (tap), Reduce-Motion-safe (no ripple/trim/dot pulse; static frame). The legacy
`SplashVideoPlayer` + `bubu-splash-scare-final.mp4` remain only because verify-project.py still requires the mp4;
nothing plays it.

### 2. Language AR/FR/EN + premium Arabic font
- **IBM Plex Sans Arabic** bundled (4 weights 400/500/600/700, copied from the Android `res/font`), registered in
  both `Info.plist` UIAppFonts, added to both targets' Resources phases. `Design/BubuTheme.swift` now returns
  `IBMPlexSansArabic-<weight>` for Arabic (clamped to 700, no ExtraBold), paired with the Latin families
  (Instrument Sans / Plus Jakarta / Red Hat Mono). Cairo TTFs kept bundled but unused.
- In-app switch applied immediately app-wide + persisted: already wired (`SettingsViewModel.language` →
  `@AppStorage` → root `.environment(\.locale)` + `.layoutDirection`); RTL for Arabic already handled.
- **First-run chooser** `Views/Auth/LanguageChooserView.swift`, shown once (`bubu.hasChosenLanguage`) as a RootView
  gate after the splash. Settings keeps the segmented AR/FR/EN switch.
- xcstrings audited by `check_ios_assets.py` (every literal `L("key")` present in en/ar/fr).

### 3. Women-driver option
- `Gender` enum + `User.gender` + `Driver.gender/genderVerified/womenDriverEligible` (own-profile only, decoded
  leniently; absent = nil/false).
- Gender card (`GenderPickerCard`, `Views/Shared/WomenDriverUI.swift`) in passenger Edit Profile
  (`PATCH /users/me {gender}`) and driver Profile (`PATCH /drivers/me {gender}`, with the staff-verified
  eligibility truth note), both gated by the `women_driver_option` capability.
- `WomenPreferenceCard` toggle on **ride confirm** and **parcel confirm**, shown only via
  `WomenDriver.showPreferenceToggle` (female profile + capability on); honest "wait may be longer" note.
- `prefer_female_driver` sent on `POST /rides` and `POST /parcels` only when the toggle is on AND the profile is
  female (never for a non-female profile). Echoed field decoded on Ride/Parcel/GoodsDelivery.
- Badges: `WomanDriverBadge` on the passenger waiting/offers screen and on driver ride-request + delivery-queue
  cards; driver profile header shows the badge when `womenDriverEligible`.
- 403 handling: `WOMEN_DRIVER_NOT_ALLOWED` / `WOMEN_ONLY_REQUEST` (+ draft `FEMALE_PREFERENCE_NOT_ALLOWED`)
  recognised; the refused ride is NOT written to history or queued, the option is switched off, and a women-specific
  message tells the user a plain retry sends a normal request.

### 4. Privacy consent (`Views/Shared/PrivacyConsentView.swift`)
EN/AR/FR screen loading `GET /legal/privacy`; honest DRAFT note; Accept stores the version locally
(`CapabilitiesStore.acceptedPrivacyVersion`, UserDefaults) and calls `POST /users/me/consents` when signed in.
Shown as a first-run gate when `ConsentPolicy.needsConsent` (server `privacy_policy_version` ≠ stored). Linked
read-only from Settings (both apps) in place of the old PrivacyPolicyView. `POST /users/me/data-requests` helper added.

### 5. Capabilities (`Services/CapabilitiesStore.swift`, `Models/BubuV3.swift`)
`GET /config/capabilities` loaded once at launch (public, no auth); until then / offline, nothing is hidden.
`AppCapabilities.isAvailable(_)` hides a feature only when the flag is present AND falsey (string values like
`request_only`/`rule_based` count as available). Gated so far: BUBU assistant companion (`bubu_assistant`/`bubu_ai`),
driver Withdraw, driver + (capability-aware) mesh entry, and the women-driver gender card + toggle. `testerMode`
exposed on the model. **Tester login shortcut NOT wired** (see gaps).

### 6. Offline + v3 contract wire
- `client_event_id` (8–64) now sent on `POST /rides|/parcels|/goods-deliveries` (= the idempotency key), so a replay
  returns the same object.
- `OutboxRules` (pure, tested): ride stale > 10 min, parcel/goods > 60 min; replay only on transport error / 5xx,
  never on a 4xx; `client_event_id` validity. A refused (4xx) ride create is no longer written to history.
- v3 fields wired: `pin_length` now actually decoded on Parcel/Goods/Food (latent bug: it was declared but never
  set); earnings `total_*`/`cash_*`/`ledger_*` (fall back to the ledger figures on old servers); driver offer
  `eta_minutes` + `distance_to_pickup_km`; `DriverRequest.eta_minutes` + women-only derivation; endpoints added:
  `GET /drivers/jobs/active`, `GET /requests/active`, `POST /goods-deliveries/estimate` (+`GoodsEstimate` model),
  `GET /drivers/nearby-count`. 6-digit PIN + Secure-Enclave signed offline confirmation were already done in v2.

### 7. Buttons / accessibility
New components keep ≥44/48 pt targets, use `BubuPressStyle` press feedback, `BubuMotionKit.state` transitions, and
read Reduce Motion; RTL via the existing root `layoutDirection`. Broad accessibility was already established in v2.

### 8. Dead-UI / honesty
Capability-gated entries are removed (not greyed) when a deployment reports them off; women refusal never fakes a
booking; consent screen is marked DRAFT; splash no longer uses a placeholder photo. (Business/invented prices were
already removed in v2.)

## Files
New: `Models/BubuV3.swift`, `Services/CapabilitiesStore.swift`, `Views/Shared/WomenDriverUI.swift`,
`Views/Shared/PrivacyConsentView.swift`, `Views/Auth/LanguageChooserView.swift`,
`Resources/Fonts/IBMPlexSansArabic_{400Regular,500Medium,600SemiBold,700Bold}.ttf`.
Edited: `KHERJAApp.swift`, `Services/APIClient.swift`, `Design/BubuTheme.swift`, `Info.plist`, `Info-Driver.plist`,
`Models/{User,Ride,Parcel,Negotiation,Notification,DriverOffer}.swift`,
`ViewModels/{Passenger,Parcel}ViewModel.swift`, `Repositories/{Ride,Parcel}Repository.swift`,
`Views/Passenger/{BookRideView,ParcelBookingView,FindingDriverView,AccountViews}.swift`,
`Views/Driver/{DriverProfileViews,DriverRequestsView}.swift`, `Views/Shared/SettingsView.swift`,
`Views/Shared/SplashIntroView.swift`, `Localizable.xcstrings`, `project.pbxproj`, `ios/LinuxTests/{run.sh,main.swift}`.

## NOT VERIFIED
- No Xcode / Simulator / device / `xcodebuild` / IPA. Nothing was type-checked against the SDK; `swiftc -parse`
  cannot see cross-file type errors, so a real first build may surface some.
- CryptoKit / Secure Enclave signing is faked in the Linux tests (ECDSA injected), as in v2.
- Rendering, layout vs the reference PNGs, RTL at runtime, Dynamic Type clipping, the new splash timings/animation,
  the curved-header hand-off, and the IBM Plex Arabic glyph shaping are all unchecked (need macOS).
- Every network call (capabilities, consent, gender PATCH, prefer_female_driver, jobs/active, requests/active,
  goods estimate, nearby-count) is unverified against a live backend.
- `GET /config/capabilities` feature-name assumptions: the app treats both `bubu_assistant` and `bubu_ai` as the
  assistant flag; if the deployment uses a different key the gate silently leaves the card visible (fail-open).

## Known gaps (not done this pass)
- Tester-mode login shortcut on the auth screen (capability `tester_mode` is read but not surfaced in the UI).
- `POST /goods-deliveries/estimate` + `GET /drivers/jobs/active` + `GET /requests/active` have client methods but
  are not yet consumed by the goods screen / driver restore / passenger resume (same state as Android goods estimate).
- SMS-intake, food, and mesh (passenger) entry points are not all capability-gated yet (driver mesh/withdraw are).
- The passenger offline outbox still replays through the existing `OfflineSyncService`; the new `OutboxRules`
  (stale/4xx) are unit-tested but not yet applied inside that replay loop.
- Pre-existing fake default `ParcelViewModel.estimatedPriceDZD = 450` left untouched (v2 open item).
- Driver-offer / earnings screens decode the new eta/total_* fields but were not re-laid-out to display them.
