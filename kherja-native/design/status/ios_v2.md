# iOS v2 — two targets · 6-digit PIN + signed offline confirmation · SOS · BLE mesh · motion · Aqua re-skin

Branch `redesign/bubu-premium`, project `ios/KHERJA.xcodeproj`. Date 2026-12-04.
**Everything in this file is NOT VERIFIED on Xcode / a simulator / a device.** This machine is Linux: no Xcode, no iOS SDK,
no SwiftUI, no CoreBluetooth, no CryptoKit. Only the properties listed under "What was proven here" are proven.
No git command was run; nothing was pushed or deployed. `android/`, `backend/`, `admin-site/` were not modified
(Android mesh sources were READ to make the iOS wire format compatible).

## What was proven here (exact evidence)

| Check | Command | Result |
|---|---|---|
| Swift syntax, all files | `swiftc -parse` on each of the 103 files under `ios/KHERJA` (Swift 6.0.3, Linux) | 103 files, 0 diagnostics. SYNTAX ONLY: no type-check, no SDK |
| Pure logic compiled + run | `ios/LinuxTests/run.sh` (swiftc `-swift-version 5 -O`, built twice: no flag and `-D APP_DRIVER`) | passenger build 146 passed / 0 failed; driver build 146 passed / 0 failed |
| Project structure | `python3 ios/scripts/verify-project.py` (extended for two targets) | 98 PASS, 0 FAIL, `RESULT: ALL CHECKS PASS` |
| Icons + strings | `python3 design/tools/check_ios_assets.py` | 103 Swift files, 373 imagesets, `RESULT: PASS` (every icon resolves, every literal `L("key")` has en/ar/fr) |
| Strings file | json load of `Localizable.xcstrings` | 1016 keys (+185 this pass), all 3 locales |

What the Linux test executable compiles for real (full type-check + link, Foundation only): `Mesh/MeshEnvelope.swift`,
`Mesh/MeshSHA256.swift`, `Mesh/MeshRelayLogic.swift`, `Security/OfflineDeliveryConfirmation.swift`,
`Safety/SOSModels.swift`, `App/AppFlavor.swift` (run.sh refuses to build if any of them imports UIKit / SwiftUI /
CryptoKit / CoreBluetooth / SwiftData). Every other file is parse-only.

NOT verified: type-checking of UIKit/SwiftUI/CryptoKit/CoreBluetooth/SwiftData/MessageUI code, any rendering, layout vs the
design-reference PNGs, RTL, Dynamic Type, Reduce Motion at runtime, haptics, Secure Enclave, Keychain, BLE radio,
SMS composer, SwiftData schema, every network call against a live backend, `xcodebuild` (not available).

## 1. Two targets (contract §5)

| Item | State |
|---|---|
| Targets | `BUBU` (renamed from `KHERJA`, same object id, bundle `dz.bubu.passenger`, product `BUBU.app`) and new `BUBU Driver` (bundle `dz.bubu.driver`, product `BUBUDriver.app`) |
| Shared sources | Both Sources phases hold all 103 Swift files (own PBXBuildFile objects, same file refs) — one APIClient, one base URL, same models, same negotiation / commission / pricing / PIN code. Checked by verify-project.py per target |
| Role selection | `SWIFT_ACTIVE_COMPILATION_CONDITIONS`: Debug `DEBUG APP_PASSENGER` / `DEBUG APP_DRIVER`, Release `APP_PASSENGER` / `APP_DRIVER`. `App/AppFlavor.swift` (`AppFlavor.current`). Root flow: `KHERJAApp.RootView` shows only `PassengerTabView` (BUBU) or `DriverTabView` (Driver) |
| Wrong-app screen | `App/WrongAppView.swift`: an account of the other role signs in → `AppState.flow = .wrongApp`, no other-role UI, sign-out only (no store link invented). Auth role switch replaced by a fixed "which app" label; `AuthViewModel.selectedRole` = flavor role |
| Header | `X-Bubu-App: passenger|driver` on every request (`APIClient.perform` + both multipart uploads) |
| Info.plist | `KHERJA/Info.plist` (BUBU) + new `KHERJA/Info-Driver.plist` (display name "BUBU Driver", URL scheme `bubudriver`; passenger keeps `kherja` — two apps must not share a scheme; `DeepLink.parse` accepts both). Both: `NSBluetoothAlwaysUsageDescription`, `UIBackgroundModes` bluetooth-central + bluetooth-peripheral, location strings (mention SOS + mesh) |
| Entitlements | `KHERJA/KHERJA.entitlements` (unchanged) + new `KHERJA/KHERJADriver.entitlements` (aps-environment development). No team id |
| Export options | `ExportOptions.plist` (BUBU) + new `ExportOptions-Driver.plist`; `teamID` empty placeholder in both |
| Schemes | `xcshareddata/xcschemes/BUBU.xcscheme`, `BUBU Driver.xcscheme` (KHERJA.xcscheme removed); `bitrise-ios.yml` scheme `KHERJA` → `BUBU` |
| App icon | Owner change: NEW icon = `design-reference/images/bubu_logo_aqua.jpg` for both targets (replaces the B/U monogram brief). Rendered with Chromium/Playwright (canvas crop of the aqua tile, 3.5 % inset past the glossy rim, opaque fill) to 12 sizes; written as **RGB PNG without alpha** by an own PNG encoder; `AppIcon` + new `AppIconDriver` sets (17 slots each, sizes from the existing Contents.json). verify-project.py checks slot count, pixel size and colour type. Script: scratchpad `icons/render_icons.js`. Same artwork in both sets (owner: "both targets") |
| Backups | `/tmp/claude-0/-home-user-Neon/99c7ded6-8ce9-5822-be14-091fc5bf49d9/scratchpad/backup_v2/` (pbxproj, Info.plist, xcstrings, scheme, ExportOptions, verify-project.py, bitrise, old AppIcon PNGs) |

Behaviour change to note: before this pass **no** configuration defined `DEBUG`, so every `#if DEBUG` branch (e.g. the
localhost base URL in `APIClient.baseURL`) was dead even in Debug. Debug now defines `DEBUG`.

## 2. 6-digit PIN + offline signed confirmation (contract §1)

| Piece | Where | State |
|---|---|---|
| PIN policy (6 new / 4 legacy via `pin_length`, digits-only, paste-safe) | `Security/OfflineDeliveryConfirmation.swift` `DeliveryPinPolicy` | compiled + tested on Linux |
| `pin_length` decode | `Parcel`, `GoodsDelivery`, `FoodOrder` (`pinLength`, nil → 6) | parse only |
| PIN entry | `BubuPinEntry(length:)` flexible boxes; all driver/courier/passenger call sites use `DeliveryPinPolicy.isComplete` (no `count == 4` left for PINs) | parse only |
| Device key | `Security/DeviceKeyStore.swift`: CryptoKit P-256, **Secure Enclave when `SecureEnclave.isAvailable`**, else software key; Keychain `AfterFirstUnlockThisDeviceOnly`; SPKI DER base64; DER ECDSA signature; device id in Keychain. Behind `#if canImport(CryptoKit)` | NOT VERIFIED |
| Key registration | `POST /devices/keys {device_id, public_key_spki_b64}` once per key (`DeliveryConfirmationService.ensureDeviceKeyRegistered`) | NOT VERIFIED |
| Offline confirmation | `DeliveryConfirmationService.confirm`: online = existing `…/confirm-delivery`; offline or connectivity error = signed event over `event_id|order_type|order_id|pin|confirmed_at_device`, stored in a JSON file (`.completeFileProtectionUntilFirstUserAuthentication`), UI "Confirmed offline — waiting for sync" | store + canonical message tested on Linux; rest NOT VERIFIED |
| Sync on reconnect | NetworkMonitor online → register key → `POST /sync/delivery-confirmations`; per-event `verified/rejected_pin/rejected_signature/duplicate/expired/locked` applied; PIN wiped from disk once final | NOT VERIFIED |
| Error mapping | 400 format · 401 wrong · 409 locked/already · 410 expired → localized messages | NOT VERIFIED (APIClient maps 401 to `.unauthorized` after a refresh attempt; treated as wrong PIN here) |
| Owner re-show | `GET /parcels/:id/pin` in `ParcelViewModel.refreshTracking` (API helper also for goods/food) | NOT VERIFIED |
| p45 PIN card | `PINCard` re-skinned to design-reference p45 (PIN-only badge, aqua digit boxes, Copy delivery PIN + haptic). New `MS_ContentCopy` imageset (Material Icons path, iOS only) | NOT VERIFIED visually |

## 3. SOS + emergency contacts (contract §2, m07/m08)

| Piece | Where | State |
|---|---|---|
| Models / wire names / honest channel labels (`not_configured` never "sent") | `Safety/SOSModels.swift` | tested on Linux |
| Contacts CRUD (max 5), offline cache for SMS | `SOSViewModel` + `APIClientV2` (`GET/POST /users/me/emergency-contacts`; DELETE assumed as `/users/me/emergency-contacts/:id` — **contract does not spell the delete path**) | NOT VERIFIED |
| Send | confirm dialog → one-shot GPS fix → `POST /sos` (idempotent `client_event_id`) → per-channel status; offline → stored + replayed on reconnect | NOT VERIFIED |
| SMS fallback | `Safety/MessageComposer.swift` (MFMessageComposeViewController). UI says "iOS never sends a text by itself… YOU must tap Send"; result `.sent` shown as "Handed to Messages (delivery not confirmed)" | NOT VERIFIED (Simulator cannot send SMS) |
| Mesh fallback | SOS_ALERT envelope, only with mesh consent | NOT VERIFIED |
| Disclaimer + calls | "does NOT replace 14 / 17 / 1548" + tel: buttons 14, 17, 1548 | NOT VERIFIED |
| Entry points | SafetyRow (passenger active trip + driver active ride) now opens m07 (old direct `tel:1548` button removed); passenger profile + driver profile rows (SOS, contacts, mesh) | NOT VERIFIED |

## 4. Mesh (contract §3, m01–m06) — NOT COMPLETE, by rule

Wire format is **ported 1:1 from the existing Android implementation** (`android/.../mesh/core/*.kt`, `ble/MeshBle.kt`,
`ble/MeshGatt.kt`): same service `830a8f4e-…`, INBOX (write) / OUTBOX (notify) UUIDs, 13-byte chunk header (magic 0xB1,
Int32 transfer id, UInt16 index/count, CRC32 of the whole payload), frames HELLO/ENVELOPE/DONE, HELLO `{v,eph,dt,driver,relay,platform}`,
envelope JSON incl. optional `origin_public_key_spki_b64`, canonical signing input (hop_count excluded), validator limits
(ids `[A-Za-z0-9_-]{1,64}`, max_hops ≤ 5, lifetime ≤ 30 min, clock skew 2 min, payload b64 ≤ 2048), payload JSON names,
relay policy, state machine. Files: `Mesh/MeshEnvelope.swift`, `MeshSHA256.swift` (SHA-256, device tag, CRC32),
`MeshRelayLogic.swift` (dedup LRU, rate limit, chunker/reassembler, frames, relay engine, state machine) — pure;
`MeshCrypto.swift`, `MeshOutbox.swift` (SwiftData `StoredMeshEnvelope`), `MeshBluetoothManager.swift`,
`MeshCoordinator.swift`, `MeshViews.swift`.

| SIMULATED (swiftc-compiled logic tests, Linux) | OS-RESTRICTION ANALYSIS (what iOS allows) | PHYSICAL-DEVICE |
|---|---|---|
| Envelope JSON round trip; every contract key present; nil key omitted; an Android-shaped envelope (extra key, other order) decodes; Android DRIVER_ACK payload decodes | Foreground: full central + peripheral roles work as written (`scanForPeripherals(withServices:)`, `startAdvertising`, GATT server). | **NOT TESTED** |
| Canonical signing input byte-exact vs Android layout; hop_count / signature / carried key not signed; payload signed | Background with `bluetooth-central`: scanning only with a service-UUID filter; `CBCentralManagerScanOptionAllowDuplicatesKey` is ignored and discoveries are coalesced (Apple, *Core Bluetooth Programming Guide → Core Bluetooth Background Processing for iOS Apps*). | NOT TESTED |
| Validator: version, ids with `|`, hop_count > max_hops, lifetime > 30 min, created > now + 2 min, payload > 2048, expiry, bad signature (signature check injected) | Background with `bluetooth-peripheral`: `CBAdvertisementDataLocalNameKey` is not advertised and service UUIDs move to the "overflow area", discoverable only by an iOS device scanning for that exact UUID; advertising frequency may drop (same guide; `CBPeripheralManager.startAdvertising` accepts only local name + service UUIDs at all). | NOT TESTED |
| SHA-256 FIPS vectors, device tag, CRC32 (`123456789` → CBF43926, fox → 414FA339 = java.util.zip.CRC32) | iOS cannot advertise **service data** in any state → Android's scan callback (`MeshAdvert.decode(...) ?: return`) ignores iOS peripherals. iOS-central → Android-peripheral should work; Android-central → iOS-peripheral will not until Android accepts peers without service data (ANDROID LEAD: needs a fallback). | NOT TESTED |
| Dedup LRU (capacity, recency, expiry, purge); rate limit 10/min/peer, sliding window | State preservation/restoration (`CBCentralManagerOptionRestoreIdentifierKey`, `CBPeripheralManagerOptionRestoreIdentifierKey`, `willRestoreState` implemented) relaunches the app for BLE events only after a **system** termination; a user force-quit app gets no BLE events until reopened (Apple, same guide, "Adding Support for State Preservation and Restoration"; App lifecycle docs). | NOT TESTED |
| Chunking: header bytes, CRC, 16 KB cap, MTU-too-small refusal, out-of-order, duplicate, per-sender, 30 s expiry, corrupt detection, max 16 pending, negative Int32 ids | No guaranteed duty cycle in background; the radio may be paused under memory/thermal pressure; Simulator has no Bluetooth at all. | NOT TESTED |
| Frames + HELLO (Android HELLO decodes, iOS HELLO encodes without `dt`) | SMS: `MFMessageComposeViewController` always requires the user's tap (class reference). | NOT TESTED |
| Relay policy (never back to sender / origin tag, once per peer, hop limit, expiry) and engine (consent off = not relayed, duplicates, own echo, forged rejected, flood limited, SOS first, hop+1 copies) | `NSBluetoothAlwaysUsageDescription` prompt: denial → `.unauthorized` shown in the UI. | NOT TESTED |
| State machine: created → waiting → relayed(n distinct) → driver ack (only for this request, fare taken from ack) → passenger confirm → waiting for sync → backend confirmed; no confirm without ack; expiry; terminal states; SOS ignores ack | UI states these limits on m01/m02/m03 (`MeshLimitationsCard`), and shows "BUBU is in the background now". | NOT TESTED |

Physical-device test plan (none executed): (1) 2× iPhone foreground, airplane mode + Bluetooth on: passenger m01 broadcast
→ driver m02 sees it → m05 accept → m04 "driver answered" → confirm → both reconnect → `POST /mesh/sync` accepted →
m06 "Confirmed by BUBU". (2) 3–4 hops with relays in between (consent on), verify hop_count and TTL on m02. (3) iPhone
central ↔ Android peripheral (expected to work) and Android central ↔ iPhone peripheral (expected to FAIL until the
Android filter fallback). (4) Background each role 5/15/30 min; record discovery latency. (5) Force-quit then
event (expect nothing). (6) System kill (memory pressure) then event (expect restoration). (7) Range drop mid-transfer
(reassembler timeout, no corrupt state). (8) Duplicate flood from a test device (>10/min) → rate-limited. (9) Expired
envelope replay → rejected. (10) Consent off → device does not carry others' envelopes. (11) SOS offline with consent
→ SOS_ALERT relayed → server incident created by the syncing phone. (12) Battery drain per hour foreground/background.

Mesh-specific honesty in UI: never "E2E/AES" (v1 is signed, not encrypted — says so on m01/m04); "Signature intact"
means integrity only, identity is verified by the server at sync (m05); a relay/ACK never "books"; only the backend
confirms. Peer list shows rotating anonymous ids + RSSI only. Ephemeral id rotates every 15 min.

## 5. Motion (owner change: built on `Utilities/BubuMotionSpec.swift`, registered in BOTH targets)

`Design/BubuMotionKit.swift`: animations from spec only (state 150, surface in 280 / out 180, pageIn 360, header 380,
enter 420 + 60 stagger, sheetUp 440, footer, popIn, press 0.96 / 220 ms, ripple, float/pulseSoft/aiBreathe/radar loops),
modifiers `bubuPageIn/HeaderIn/Enter/SheetUp/FooterIn/PopIn/Loop/PriceTransition/ListAnimation`, `BubuRipple`,
`BubuHaptics` (light tap, success/error/warning notification + impact), `BubuActionGate` + `BubuAsyncButton`
(loading-in-button, double-tap guard, success/error haptic). Every modifier reads `@Environment(\.accessibilityReduceMotion)`;
loops do not run and entrances are instant with Reduce Motion. `BubuMotion` legacy timings now derive from the spec.

| Item | Where |
|---|---|
| Press scale 0.96 + spec easing, Reduce Motion → opacity only | `BubuPressStyle` → `BubuPressBody` |
| BubuButton double-tap guard + tap haptic + spinner transition | `BubuGlass.swift` |
| Tab indicator `matchedGeometryEffect` + **centered** floating bar (full-width container, page-margin padding, max 520) | `BubuBottomBar` (both apps) |
| Segmented pill `matchedGeometryEffect` | `BubuSegmentedTabs` |
| Screen pageIn / header slideDown / footer rise | `BubuScreen`, `bubuFooter` (every screen) |
| Offer → trip: accepted fare `matchedGeometryEffect` from DriverThreadCard to the "Price agreed" card; phase change animated | `NegotiationView.swift`, `FindingDriverView.swift` |
| List transitions: driver offers (p22), driver ride requests, delivery queue, mesh lists, contacts | listed views |
| `contentTransition(.numericText())` prices | thread fares, proposed fare pill, `BubuAmountStepper`, mesh fares/counters |
| Sheets: in-stack counter stepper / add-contact use `BubuMotionKit.sheet` (sheetUp); system sheets unchanged | — |
| One-time intro vs normal splash | `SplashIntroView`: first launch = p01 Aqua intro (ripple, logo pop, wordmark rise, TEMPORARY photo panel, dot pulse, "Preparing your ride…"); later launches = short logo splash; `bubu.hasSeenIntro`. Legacy video no longer played (file kept, still in Resources) |

## 6. Aqua re-skin status (owner change: source of truth `design-reference/`)

Tokens (commit b5471a3) recolour every screen automatically. Re-laid-out against design-reference PNGs this pass:
p01 splash, p22 multi-driver offers (status badge above big fare, Decline · Counter · Accept row, matched outline, route
summary "accepting one closes others" — Accept only when the server allows the passenger to accept), p45 PIN card,
m01–m08 (new screens). **Not re-laid-out**: p04 onboarding, p25 driver approaching (SOS entry exists via SafetyRow, no
header SOS pill / photo panel), and all other screens beyond token recolouring — need a side-by-side on macOS.
Reference 3D images unavailable: photo panels are TEMPORARY (`photo_car_road` on the splash).

## Per screen / feature (all NOT VERIFIED visually or at runtime)

| ID | Screen | Implemented in | swiftc -parse | Linux-tested logic | NOT verified |
|---|---|---|---|---|---|
| p01 | Splash intro / normal | `Views/Shared/SplashIntroView.swift` | PASS | — | render, timings, Reduce Motion |
| p22 | Driver offers | `NegotiationView.swift` `DriverThreadCard`, `DriverThreadsContent` | PASS | — | layout vs PNG, matchedGeometry |
| p45 / d49 / P37 / P47 | PIN card + PIN entry (6/4) | `MyDeliveriesView.swift` `PINCard`, `BubuDriver.swift` `BubuPinEntry`, `DriverRequestsView.swift`, `ParcelBookingView.swift` | PASS | PIN policy | keyboard/autofill, layout at 6 digits |
| — | Offline signed PIN confirmation | `Security/*` | PASS | canonical msg, store | CryptoKit, Secure Enclave, sync |
| X-WA | Wrong-app screen | `App/WrongAppView.swift` | PASS | flavor | — |
| m01 | Passenger mesh hub | `MeshViews.swift` `PassengerMeshHubView` | PASS | envelope/state | GPS, radio |
| m02 | Driver mesh hub | `DriverMeshHubView`, `BubuNavyHeaderStats` | PASS | engine | radio |
| m03 | BLE discovery | `MeshDiscoveryView` | PASS | — | real peers |
| m04 | Multi-hop progress | `MeshRequestProgressView` | PASS | state machine | — |
| m05 | Offline offer (driver) | `MeshOfferResponseView` | PASS | ack payload | signature verify (CryptoKit) |
| m06 | Offline trip & sync | `MeshTripSyncView` | PASS | — | sync endpoints |
| m07 | SOS | `Safety/SOSViews.swift` `SOSView` | PASS | SOS models | GPS, composer, server |
| m08 | Emergency contacts | `EmergencyContactsView`, `EmergencyContactsScreen` | PASS | — | CRUD |

## Top compile risks (most likely first-build errors)

1. `MeshBluetoothManager`: `@MainActor` class with `nonisolated` CoreBluetooth delegate methods hopping via
   `MainActor.assumeIsolated` (iOS 17 API); closures stored in arrays and called later; `respond(to:withResult:)` called
   once for the first request after per-request error responses (Apple expects one response per write batch).
2. `MeshCoordinator`/`MeshLinkProvider` main-actor protocol conformance + Combine sinks; `guard case .accepted(_, let forMe)`
   against labelled associated values.
3. SwiftData: new `@Model StoredMeshEnvelope` (computed get/set `snapshot` inside a model) added to `.modelContainer(for:)`
   — store migration on existing installs; `#Predicate { $0.messageId == messageId }`.
4. CryptoKit: `SecureEnclave.P256.Signing.PrivateKey(dataRepresentation:)`, `signature(for:)` throwing on both key kinds,
   `SHA256.hash(data:).prefix(4)`.
5. `BubuMotionKit`: `matchedGeometryEffect` inside `.background { if … }`; `contentTransition(.numericText(value:))`
   applied to non-Text containers (`AmountPill`); Double→CGFloat implicit conversions from spec constants.
6. `ViewModifier` bodies using explicit `return` with locals (`BubuLoopModifier`); `@State` inside `BubuButton` with a
   custom init.
7. `#if APP_DRIVER` inside a `switch` inside a ViewBuilder (`RootView`).
8. `navigationDestination(item: Binding<String?>)` built from computed bindings (m01/m02); `fullScreenCover` +
   `NavigationStack` for SOS; `.sheet` hosting `MessageComposer` with `ignoresSafeArea`.
9. `String(format:)` with `%d` + Swift `Int` and `%@` + `String` in the new strings (checked by eye).
10. `Data.WritingOptions.completeFileProtectionUntilFirstUserAuthentication`, `UIPasteboard` in `PINCard`
    (`import UIKit` added).

## Found / open items

- ANDROID LEAD: Android scan ignores advertisements without 4-byte service data → iOS peripherals invisible to Android
  centrals (iOS cannot advertise service data).
- BACKEND: confirm `DELETE /users/me/emergency-contacts/:id`; response envelopes of `/sync/delivery-confirmations`,
  `/mesh/sync` (decoded leniently: bare array or `{data|items|results|…}`, `result` or `status`); signature scope excludes
  `hop_count` (same as Android) — server must verify the same canonical string.
- Pre-existing fake default left untouched: `ParcelViewModel.estimatedPriceDZD = 450` / `?? 450` (should be nil until the
  server estimate arrives).
- `ios/BUILD.md` / `RELEASE.md` still mention the `KHERJA` scheme/target names (docs not rewritten this pass).
- `Info.plist` `UIRequiredDeviceCapabilities` still `armv7` (pre-existing).
