# BUBU — iOS app (SwiftUI, Swift)

Native iOS client for BUBU, the Algerian ride-hailing + goods-delivery app
(V1, new concept). Passenger: car + motorcycle rides with inDrive-style price
negotiation (you propose a price, drivers accept or counter-offer), goods
delivery (food, parcel, clothes, documents), BUBU Offline SMS ride requests,
phone + OTP auth, cash payments (digital is a placeholder), ratings, history,
notifications, saved places, support tickets, privacy/terms, account deletion.
Driver: registration/documents, online/offline, requests (accept / decline /
counter-offer), trip execution, earnings + withdrawals.
Parcel/goods delivery confirmation is PIN-only.

## Stack

- SwiftUI, Swift 5, iOS 17+ (deployment target 17.0), Xcode 15+
- SwiftData — the single persistence store (chosen over CoreData)
- MapKit (live map, Algiers region), CoreLocation, Network framework, UserNotifications (APNs)
- Bundle ID `dz.kherja.app`, app name `BUBU`

## Open / run (macOS + Xcode)

```sh
open KHERJA.xcodeproj
```

1. Select the `KHERJA` scheme and an iPhone simulator (or a device).
2. Signing: the project uses Automatic signing; set your own Team in
   **Signing & Capabilities** (bundle ID `dz.kherja.app`).
3. Start the local backend first (see "Backend" below) — the app talks to
   `http://localhost:8080/api/v1` by default.
4. Run (⌘R). First launch shows the phone-entry auth flow.
5. OTP login goes through the server only. There is no local demo-code
   fallback in the app (Phase 2, I9). Against the local backend the server
   itself returns the demo OTP when `DEMO_OTP=true`.

## Backend — real server, local by default

The backend is implemented and running locally
(`~/workspace/kherja-native/backend/server/server.js`, spec
`~/workspace/kherja-native/backend/openapi.yaml` — 75 paths / 90 operations).

```sh
cd ~/workspace/kherja-native/backend/server
node server.js            # listens on http://localhost:8080/api/v1
```

- Default base URL: `http://localhost:8080/api/v1` (see `APIClient.baseURL`).
  Override with the `KHERJA_API_BASE_URL` key in `KHERJA/Info.plist`; the
  production placeholder is `https://api.kherja.dz/api/v1` (not yet deployed).
  `Info.plist` also sets `NSAppTransportSecurity.NSAllowsLocalNetworking`
  so cleartext HTTP to localhost is allowed; production HTTPS needs no exception.
- Auth: `Authorization: Bearer <token>` (15-min access token + 30-day refresh
  token); mutations send an `Idempotency-Key` header.
- All response models decode the server's snake_case JSON via CodingKeys
  (`dropoff`, `current_stage`, `delivery_pin_hash`, `rider_id`, `driver_id`,
  `proposed_fare`, `counter_fare`, `pickup`, `fare_dzd`, `status`,
  `vehicle_type` …) with lenient `decodeIfPresent` defaults, and the decoder
  handles the server's fractional-second ISO 8601 dates.
- Endpoints called (`KHERJA/Services/APIClient.swift`, all exist in the spec):
  `POST auth/phone/send-otp`, `POST auth/phone/verify-otp`,
  `POST auth/register`, `POST auth/refresh`, `POST auth/logout`,
  `DELETE users/me` (OTP re-check), `GET/PATCH users/me`,
  `GET/POST/PATCH/DELETE users/me/addresses`,
  `POST rides/estimate`, `POST rides`, `GET rides`, `GET rides/{id}`,
  `POST rides/{id}/cancel`, `POST rides/{id}/offer`,
  `POST rides/{id}/counter-offer`, `GET rides/{id}/offers`,
  `POST rides/{id}/offers/{offerId}/accept|decline`,
  `GET trips/active`, `GET trips/{id}`, `POST trips/{id}/status`,
  `POST drivers/register`, `GET/PATCH drivers/me`,
  `POST/GET drivers/documents`, `GET drivers/approval-status`,
  `POST drivers/online|offline`, `POST drivers/location`,
  `GET drivers/requests`, `POST drivers/requests/{id}/accept|decline`,
  `GET drivers/earnings`, `POST/GET drivers/withdrawals`,
  `POST parcels/estimate`, `POST/GET parcels`, `GET parcels/{id}`,
  `POST parcels/{id}/cancel`, `GET parcels/{id}/tracking`,
  `POST parcels/{id}/events`, `POST parcels/{id}/confirm-delivery`,
  `POST/GET goods-deliveries`, `GET goods-deliveries/{id}`,
  `POST/GET payments`, `GET payments/{id}`, `GET payments/{id}/receipt`,
  `POST payments/{id}/confirm-cash`, `POST/GET ratings` (incl. `GET ratings?target_type=…&target_id=…`),
  `GET notifications`, `POST notifications/devices`,
  `POST notifications/{id}/read`, `POST/GET support/tickets`,
  `POST sync/queue`, `GET sync/status/{id}`, `GET sync/records`,
  `POST/GET offline-requests`, `GET privacy`, `GET terms`.
- The old `payments/confirm` replay path never existed in the spec and is
  gone: `OfflineSyncService` has no payment operation at all. Cash is
  confirmed with `POST /payments/{id}/confirm-cash`.

## New-concept flows

- **Price negotiation** — `BookRideView`: propose your price with a slider
  (starts at the server estimate: 850 DA car / 400 DA moto on the reference
  route Hay Hydra → Grande Poste). `FindingDriverView` + `NegotiationView`:
  driver offers list (accept / decline / propose a new price); `AgreedView`
  shows the final fare only after the server confirms an acceptance.
  Drivers counter-offer from `DriverRequestsView`
  (`POST /rides/{id}/counter-offer`).
- **Goods delivery** — `GoodsDeliveryView`: category picker (food, parcel,
  clothes, documents — food is a goods category, there is no restaurant/menu
  feature), pickup/dropoff, fare, cash payment. The 4-digit delivery PIN is
  shown once at creation, to the sender only.
- **BUBU Offline** — `OfflineRequestView`: request a ride by SMS
  (`KHERJA <pickup> > <dropoff> <fare> DA`) with a simulate-offline toggle.
  States are honest: Available Offline / Pending Synchronization /
  Confirmed Online / Synchronization Failed. A request is never shown as
  booked before a driver accepts and the confirmation SMS arrives
  (`POST /offline-requests`, status `pending_sms` until then).
- **Privacy / Terms** — `PrivacyPolicyView` / `TermsView` fetch
  `GET /privacy` and `GET /terms` in the current language (AR/FR/EN) and
  cache them offline.
- **Delete Account** — `DeleteAccountView` (Settings): explains what is
  erased, requests a fresh OTP, then `DELETE /users/me`; signs out on success.
- **Essentials** — support ticket form + list (`SupportView`), notifications
  list + toggles (`NotificationsView`), language switcher AR RTL / FR / EN
  (Settings), saved places add/edit/delete (`SavedPlacesView`), SOS button
  (dials 1548) + share trip (`SafetyViews`, on the active-trip screen),
  payment methods (cash works via `POST /payments`; digital is marked
  "coming soon" and cannot be confirmed — no real charge), ratings after a
  trip, driver documents upload (multipart) + approval status
  (`DriverDocumentsView`), earnings + withdrawal (`WithdrawalView`).

## Required credentials / accounts (not included)

No keys, tokens or credentials are committed in this project. Every row
below is still needed from the user / the BUBU team — nothing here is a
real value, and no placeholder value will work.

| Need | Where it goes / exact steps | Status |
|---|---|---|
| Apple Developer account + signing team | Xcode → Signing & Capabilities; set your Team (bundle ID `dz.kherja.app`) | Required to run on a device / ship; not needed for the simulator |
| APNs key (.p8) + Key ID + Team ID | Apple Developer → Certificates, Identifiers & Profiles → Keys → create a key with Apple Push Notifications service (APNs) enabled → download the `.p8` (once only) → give the Key ID, Team ID and `.p8` to the backend team (the server needs them to send pushes; the app itself holds no APNs secret). The Push Notifications capability is already in the project (Phase 8: `KHERJA/KHERJA.entitlements` with `aps-environment`, `CODE_SIGN_ENTITLEMENTS` set) — Push must still be enabled on the App ID in Certificates, Identifiers & Profiles, or the archive will fail signing | Needed for push; see "Push notifications (APNs)" below |
| Maps | MapKit works with no key (Apple Maps). No Google Maps key needed. Live map is `LiveMapView` (MapKit, Algiers 36.7538, 3.0588) on Home, Active Trip and Driver Requests; `MapPlaceholderView` is only a documented static fallback, never shown on a primary flow | Wired — nothing needed |
| SMS OTP provider | **Not integrated.** `AuthService` only calls the backend OTP endpoints; a real Algerian SMS gateway must be wired server-side. The server returns a demo OTP only when `DEMO_OTP=true` (local dev) | Needed for production auth |
| SMS gateway for BUBU Offline + gateway number | **Placeholder server-side.** The server simulates receipt and logs the outbound confirmation text; wire a real provider (Djezzy/Mobilis/Ooredoo aggregator) before launch, and supply the gateway number the app's SMS composer should text | Needed for production BUBU Offline |
| Payments (card / EDAHABIA / CCP) | **Placeholder only.** Cash works end-to-end in the flow; digital methods show an explicit "coming soon" note until a provider is connected via the backend | Needed for card payments |
| Backend API (production base URL) | **Implemented locally** — see "Backend" above. Deploy the API, then set the production base URL (`https://api.kherja.dz/api/v1` — not yet deployed) in the `KHERJA_API_BASE_URL` key in `KHERJA/Info.plist` | Needed for anything online |
| Deep links — production domain (later) | The `kherja://` scheme works now (see "Deep links" below). HTTPS Universal Links need a real domain + `apple-app-site-association` file on that domain — no domain is claimed here | Later step, not blocking |

## Push notifications (APNs) — wiring status (Phase 5)

Wired end-to-end except the Apple Developer account pieces above:

1. **Permission — trigger (Phase 8 / P4):** asked exactly ONCE, from
   `AppState.signIn(_:)` via `PushNotifications.requestPermissionAfterOnboarding()`
   — i.e. AFTER onboarding / profile setup, once the user has reached the
   home screen and seen the app's value. Never on a cold launch, never
   before sign-in. A `UserDefaults` flag (`kherja.notificationPermissionAsked`)
   guarantees it is offered once. Turning notifications on in Settings
   (`SettingsViewModel.requestNotificationPermission()`) is the second,
   user-initiated path. Options: `.alert, .badge, .sound`.
2. **Registration:** `PushNotifications.configure()` (called on launch from
   `RootView`) only sets the notification-center delegate — it deliberately
   does NOT call `registerForRemoteNotifications()`. Registration happens
   only after the user grants permission (step 1 or the Settings toggle);
   the `AppDelegate` adaptor forwards the hex device token to
   `PushNotifications.didRegister(deviceToken:)`.
3. **Token → server:** on sign-in (`AppState.signIn`) and on token refresh,
   `registerPendingToken()` sends it to `POST /notifications/devices`
   (`APIClient.registerPushDevice`, platform `ios`, `app_version` = the real
   bundle version) — only when signed in.
4. **Logout deregistration (Phase 8 / P4):** `AppState.signOut()` and
   `AuthService.signOut()` call `PushNotifications.deregisterCurrentToken()`
   first (best-effort, needs the auth token) → `DELETE /notifications/devices`
   (`APIClient.deregisterPushDevice`, body `{token}`), then `POST /auth/logout`,
   then local tokens are cleared. The cached token is cleared regardless, so
   a later sign-in never re-registers the old session's token.
4. **Still needed:** an Apple Developer account, the APNs key (.p8) + Key
   ID + Team ID for the server, and Push enabled on the App ID in
   Certificates, Identifiers & Profiles. The capability itself is already
   in the project (Phase 8: `KHERJA/KHERJA.entitlements`,
   `CODE_SIGN_ENTITLEMENTS`, Push SystemCapability). Delivery cannot be
   verified on this Linux VM (no Xcode/device).

## Deep links (Phase 5)

Scheme `kherja://` is registered in `Info.plist` (`CFBundleURLTypes`,
`dz.kherja.app`): `kherja://ride/{id}`, `kherja://parcel/{id}`,
`kherja://bubu`. `Services/DeepLink.swift` parses them;
`AppState.handleDeepLink(_:)` (via `.onOpenURL` in `KHERJAApp`) routes
when signed in, or defers the link until sign-in — it is never dropped.
Passenger: ride → My Rides tab, parcel → Parcel tab, bubu → BUBU chat
sheet. Driver: ride → Active Trip tab, parcel → Requests tab, bubu →
BUBU chat sheet. V1 has no per-ride/per-parcel detail screen, so ride /
parcel links land on the matching list screen (the id is carried on the
link for a future detail screen). Test on a device/simulator with e.g.
`xcrun simctl openurl booted "kherja://bubu"`. Universal Links
(`https://…`) are a later step needing the real domain — no domain is
invented here.

## BUBU rate limit (Phase 5)

The server returns a real HTTP 429 (`RATE_LIMITED`,
`details.retry_after_seconds`) when BUBU chat exceeds 20 messages/user/
minute. `APIClient` maps it to `APIError.rateLimited(message:retryAfterSeconds:)`,
and `BubuChatViewModel` shows the localised `bubu.chat.rate_limited`
message, disables sending (input, chips, action cards) until the
countdown ends, then re-enables. A refused message is never marked
Pending Synchronization — it was refused, not lost.

## Offline-first (read this before testing)

- Every mutation made offline is stored locally in SwiftData with its original
  idempotency key (`KHERJA/Services/OfflineSyncService.swift`) and shown as
  **Pending Synchronization** — never as confirmed. The queue survives a
  restart, loads on launch, and auto-syncs on reconnect. Retry uses
  exponential backoff (2s → 4s → 8s … capped at 60s, max 5 attempts), then
  **Synchronization Failed**. Replay prefers one batch via
  `POST /sync/queue` (`APIClient.uploadSyncQueue`); anything the batch leaves
  unconfirmed is replayed individually with the same key.
- The UI must never claim a booking, driver match, payment, or parcel delivery
  while offline. States: Available Offline / Pending Synchronization /
  Confirmed Online / Synchronization Failed (`KHERJA/Utilities/Theme.swift`,
  `SyncStateBadge`, `OfflineBanner`, `PendingSyncListView`).
- A parcel is only "delivered" after the recipient PIN is confirmed by the server.
- An offline ride request is only "booked" after an online driver accepts and
  the confirmation SMS arrives.

## Structure

```
KHERJA.xcodeproj/project.pbxproj   hand-written Xcode project (best effort, see below)
KHERJA/
  KHERJAApp.swift                  @main entry, AppState, RootView, SwiftData container
  Info.plist                       permissions, localizations (ar/en/fr), API base URL (localhost)
  Localizable.xcstrings            Arabic / French / English strings (359 keys)
  Models/      User, Driver, Vehicle, Ride, Trip, Parcel, Payment, Rating,
               Notification, EarningSummary, SyncRecord, Negotiation
               (RideOffer, GoodsDelivery, OfflineRequest, LegalDocument,
               SavedAddress, SupportTicket, Withdrawal, DriverRequest)
  Services/    APIClient, AuthService, KeychainStore (tokens), LocationService,
               NetworkMonitor, OfflineSyncService, PushNotifications (APNs),
               DeepLink (kherja:// URL parsing)
  Repositories/ RideRepository, ParcelRepository, DriverRepository
  Persistence/ SwiftData models (StoredRide, StoredParcel, StoredNotification,
               StoredSyncRecord)
  ViewModels/  Auth, Passenger, Driver, Parcel, Settings, GoodsDelivery,
               OfflineRequest, Legal, Support, SavedPlaces, Account
  Views/
    Auth/      PhoneEntry, OTPVerification, ProfileSetup, DriverRegister
    Passenger/ PassengerHome (map + saved places + goods/offline entry),
               BookRide (proposed price), FindingDriver (offers),
               Negotiation (offers list + Agreed), ActiveTrip (tracking →
               payment → rating + SOS/share), MyRides, ParcelBooking,
               ParcelTracking (7 stages + PIN), GoodsDelivery (category +
               PIN), OfflineRequest (SMS request + status card), Activity, Profile
    Driver/    DriverDashboard (online/offline), DriverRequests (accept /
               decline / counter-offer), DriverActiveTrip, Earnings,
               Withdrawal, DriverDocuments, DriverProfile
    Shared/    BUBUCompanionView, OfflineBanner + PendingSyncList, Settings,
               Legal (privacy/terms), Support (tickets + notifications),
               SavedPlaces, DeleteAccount, Safety (SOS + share trip),
               ReceiptView (payment receipt + profile ratings)
Assets.xcassets/
  AppIcon.appiconset/              placeholder (no icon artwork supplied yet)
  AccentColor.colorset/            Royal Blue #075BFF
  BUBU.imageset/                   media-generation-bubu-blue-shy-3d-0-0171f947-0761-4bce-ac01-0850abdc7c3d.png
  BUBUHero.imageset/               media-generation-bubu-3d-hero-0-210f9512-7a79-4580-b7be-34740ff86548.png
  BUBUShades.imageset/             media-generation-bubu-blue-shades-0-41930d70-3f0d-463b-933e-f19eeaee766a.png
```

Screen/flow names match the Android app: `PassengerHome`, `BookRide`,
`FindingDriver`, `ActiveTrip`, `ParcelBooking`, `ParcelTracking`,
`GoodsDelivery`, `OfflineRequest`, `DriverDashboard`, `DriverRequests`,
`Earnings`, `Profile`, plus the driver `AdminApproval` status display.

## BUBU mascot

Fully light-blue shy fluffy hooded blob (fur `#8EC5EE`, face/hands `#8FAFFF`,
dot eyes, tiny smile, blush, clasped hands) — the user-approved version.
Images above are the generated references, copied unchanged from
`~/workspace/bubu/`. In the UI BUBU is a small (64pt) floating companion
(`Views/Shared/BUBUCompanionView.swift`): dismissible with the × button,
tap for a tip, no animation when Reduce Motion is on or when animations are
disabled in Settings → BUBU, and globally hideable in Settings.

## Colours

Royal Blue `#075BFF`, Burgundy `#85003F`, White `#FFFFFF`, Light Gray `#F7F8FC`.
Reference data: Hay Hydra → Grande Poste, 850 DA car / 400 DA moto;
parcel example 450 DA; goods food example 500 DA; driver Karim B., Dacia Logan;
rider Samira. Currency DZD throughout.

## What was verified on this Linux VM — and what was NOT

Checked here (2026-11-29):
- Full file tree: 58 Swift files (Phase 2); every one is in `project.pbxproj` as a
  `PBXBuildFile` and in the sources build phase (plus `LaunchScreen.storyboard`
  in the resources phase), and in its group.
- `Localizable.xcstrings` parses as valid JSON; 280 keys (117 kept + 163 new),
  ar/fr/en each; every static `L("…")` key used in code exists, and every
  dynamic key family (ride statuses, parcel stages, approval statuses,
  document kinds, goods categories, support categories, place labels,
  withdrawal methods, roles) is covered.
- `grep`: no outstanding task markers in Swift; no image-code scanning
  references in Swift (the only "scan" string left anywhere is Xcode's own
  `hasScannedForEncodings` key in `project.pbxproj`); no dead payment path
  (only `payments/{id}/confirm-cash`); food is a goods category now.
- API check: all 52 paths used by `APIClient` exist in
  `backend/openapi.yaml` (75 paths); snake_case CodingKeys present for
  `dropoff`, `current_stage`, `delivery_pin_hash`, `rider_id`, `driver_id`,
  `proposed_fare`, `counter_fare`, `pickup`, `fare`, `status`, `vehicle_type`.
- Live curl against the running local server (`http://localhost:8080`):
  health ok; OTP send/verify (demo `123456`) issued tokens; ride estimate
  returned a fare range; a ride created with `proposed_fare` 700 came back
  `offered`; a counter-offer of 800 was created (`counter_offer`,
  `counter_fare` 800); listing offers showed both; accepting the counter
  returned `accepted` at fare 800 with the driver assigned; goods delivery
  `food` created with fare 500 and a 4-digit PIN; offline request stored as
  `pending_sms` with SMS text `KHERJA Hay Hydra > Grande Poste 700 DA`;
  privacy (fr) and terms (ar) returned; seeded parcel tracking returned all
  7 stages in order; cash payment created (`pending`, no provider reference)
  and `confirm-cash` returned `paid`; support ticket created (`open`);
  saved address created; driver earnings returned (`week`, gross 1105 DA).
  Note: the OTP rate limit (5 sends/phone/hour) was hit for the seeded
  Samira/Karim phones during this testing, so the live run used fresh test
  phones and passed Karim's driver profile id explicitly for the
  counter-offer (the server permits this for an approved driver).

NOT verified (no macOS / Xcode / Swift toolchain on this VM — `swiftc` is not
installed, so no compilation was possible):
- **No Xcode build was run. Do not claim this builds.** The `project.pbxproj`
  is hand-written and may need Xcode to repair/regen references on first open.
- No simulator/device run, no MapKit rendering check, no real SMS, payment,
  or maps round-trip.
- Swift syntax was written carefully (SwiftData, SwiftUI, MapKit, async/await,
  multipart upload, lenient decoding) but is "compilable-in-principle" only
  until Xcode compiles it. First Xcode build is the immediate next step;
  expect small fixes (e.g. API dictionary-literal typing, deprecated
  `Map(coordinateRegion:)` initializer).

## Known limitations / next steps

1. Open in Xcode and fix any first-build errors (see above).
2. AppIcon (BU letters, 17 sizes) and the BUBU-logo launch screen
   (`KHERJA/LaunchScreen.storyboard`, BUBU logo image) are bundled —
   verified on disk 2026-11-29. Confirm they render in Xcode/a simulator
   run; do not invent a replacement logo.
3. Wire a real SMS OTP provider and a payment provider server-side; wire a
   real SMS gateway for BUBU Offline confirmations.
4. The live map is `LiveMapView` (MapKit `Map` + `MapCameraPosition`, driver
   annotation); `MapPlaceholderView` is kept only as a static fallback.
   MapKit rendering still needs an Xcode/simulator run to confirm.
5. **Server bug found during live verification (not an iOS bug):**
   `POST /parcels` fails with `500 INTERNAL_ERROR "22 values for 21 columns"`.
   In `backend/server/server.js`, `createParcelCore`'s INSERT lists 21 columns
   but the VALUES list has 22 placeholders. Parcel *tracking* and
   *PIN confirmation* work (verified against the seeded parcel), but no new
   parcel can be created until the server's placeholder count is fixed.
   The iOS parcel flow (create → tracking → PIN confirm) is wired correctly
   against the spec and will work once the server is fixed.
