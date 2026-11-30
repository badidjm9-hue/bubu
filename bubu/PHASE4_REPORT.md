# KHERJA — Phase 4 Report: Quality Checks (iOS + Android clients) (2026-11-29)

Phase 1 report: [PHASE1_AUDIT_REPORT.md](sandbox://workspace/kherja-native/PHASE1_AUDIT_REPORT.md)
Phase 2 report: [PHASE2_REPORT.md](sandbox://workspace/kherja-native/PHASE2_REPORT.md)

Scope was clients only (`ios/`, `android/`). `backend/` was NOT touched by this
phase — backend files with 18:06–18:23 UTC mtimes during this window
(`kherja.db.bak-phase4`, `test-security.js`, …) are other parallel workers'
changes, not this phase's. No files were deleted, no visual redesign, no new
logo, no QR/scan code added anywhere. Original design and colours unchanged.

## Verification status — read this first

**No build was run or claimed.** There is no Xcode/Swift and no Android
SDK/Gradle on this Linux VM, and no JVM either (`java: command not found`,
no `/usr/lib/jvm`), so the Android JVM unit tests could NOT be run. All
verification here is static/scripted, and every check below says so:

- Strings parity re-run by script (key counts, locale completeness,
  placeholder contracts, EN wording diffs, usage grep).
- `Localizable.xcstrings` parses as JSON; all three Android `strings.xml`
  parse as XML; all locales complete (0 missing keys each side).
- Bracket-balance check over all 58 Swift + 43 Kotlin files: **0 mismatches**
  (tokenizer strips comments/strings first; a naive counter flagged 2
  untouched files as false positives).
- Grep audits for RTL, fixed sizes, `try?`/swallowing, accessibility labels,
  hardcoded English, `DA` interpolation, QR/scan.

## 1. Strings parity — re-check + fixes

Counts after this phase: **iOS 353 → 356 keys, Android 286 → 296 keys**
(× 3 locales each, 0 missing on either side).

What the raw gap really is: by normalised key name there are 169 iOS-only
and ~100 Android-only keys, but that overstates the gap — **42 iOS-only and
34 Android-only keys are the same English text under a different key name**
(renames, e.g. iOS `driver.documents.*` vs Android `driver_doc_*`,
`places.*` vs `saved_places_*`). True functional gaps are ~44 used iOS keys
and ~40 used Android keys with no close match on the other side; most are
platform-specific UI copy, not missing features. Usage: iOS 284/356 keys
referenced literally in Swift (the other 69 are dynamic keys, not dead:
`stage.labelKey`, `ride.status.*`, `payment.status.*`,
`driver.approval.*`, `places.label.*`, `withdrawal.method.*`, etc.);
Android 285/296 referenced (only `app_name` is unreferenced — it is the
manifest label).

Placeholder "mismatches" (10 by raw comparison): **9 are platform-correct
contracts, not bugs** — verified at the call sites. Android passes the value
(`stringResource(R.string.earnings_gross, amount)` etc.) while iOS keeps a
label-only key and renders the value separately (`EarningRow(label:amount:)`).
Same for `driver.trips`, `driver.approval.title`, `parcel.price`,
`legal.updated`, `home.hello` (`%@` vs `%1$s` is the correct format per
platform), `bubu.chat.ticket`, `earnings.net/commission`. **1 was a genuine
semantic split and was fixed:** `parcel.pin.prompt` means "enter the PIN" on
iOS but "your PIN is X — share it" on Android. Android now also has
`parcel_pin_enter_prompt` (copied from iOS) used as the helper text above
the PIN field; the display use keeps `parcel_pin_prompt`.

EN wording diffs for the same concept (matched pairs): **39**, mostly
label-vs-value phrasing and punctuation (`Driver registration` vs
`Register as a driver`, `In transit` vs `Parcel in transit`,
`Price agreed` vs `Price agreed!`, `SOS` vs `Emergency SOS`). No code
change: these are legitimate per-platform copy differences; unifying them
is a product/copy decision, not a QA fix.

Keys added (all wired into code, none left dead):

| Side | Key | Source of translations |
|---|---|---|
| iOS | `safety.share_text` | Android `safety_share_text` (AR/FR/EN copied, `%n$s/%n$d` → `%@/%d`) |
| iOS | `goods.food_note` | Android `goods_food_note` |
| iOS | `common.retry` | Android `common_retry` |
| Android | `auth_otp_invalid`, `auth_otp_expired` | iOS `auth.otp.invalid/expired` |
| Android | `bubu_chat_typing`, `bubu_chat_close`, `bubu_chat_open` | iOS `bubu.chat.*` |
| Android | `parcel_pin_enter_prompt`, `parcel_pin_failed` | iOS `parcel.pin.prompt/failed` |
| Android | `driver_trip_advance_failed` | iOS `driver.trip.advance_failed` |
| Android | `rating_rate_label`, `rating_rated_label` | **NEW phrases — no source translation existed. AR/FR hand-written by the agent; MUST be checked by a native Arabic/French speaker before launch** (see §7) |

No machine translation was used. Everything else was copied verbatim from
the other platform's existing translations.

## 2. RTL + languages — verified, 1 fix

- iOS: `KHERJAApp` sets `.environment(\.locale, settings.locale)` **and**
  `.environment(\.layoutDirection, settings.layoutDirection)` (AR → RTL).
  `Info.plist` declares `ar/en/fr` localizations, development region `ar`.
- Android: manifest `android:supportsRtl="true"`; `MainActivity` applies
  the chosen locale via `AppCompatDelegate.setApplicationLocales(...)`
  (activity recreates; AR = RTL).
- Both codebases use `.leading/.trailing` (SwiftUI) and `start/end`
  (Compose) throughout; grep found **no hardcoded LTR layout assumptions**
  (no `Alignment.Left/Right`, no `padding(left/right)`, no chevron/arrow
  icons that need mirroring). Chat bubbles use trailing/End for the user,
  which mirrors correctly in RTL.
- Deliberate LTR exceptions (correct): the offline SMS wire format
  (`KHERJA <pickup> > <dropoff> <fare> DA`) is parsed by the server and
  must stay LTR; phone numbers and OTP/PIN fields are LTR by nature.
- **Fix:** iOS `ShareTripButton` built its share sentence in English for
  every language; it now uses the localised `safety.share_text` format
  when a driver is known (no-driver case keeps the language-neutral
  `KHERJA — X → Y, <fare>` form).
- **Dates/numbers/currency — was broken, partially fixed:** both platforms
  rendered every amount as `"\(n) DA"` / `"${n} DA"` (Latin digits, no
  grouping, ignoring device locale). Added locale-aware formatters that
  keep the `DA` suffix the product uses: iOS `formatDZD(_:)` in
  `Utilities/Theme.swift` (NumberFormatter, device locale) and Android
  `formatDzd()` in `ui/shared/Common.kt` (NumberFormat, default locale).
  Wired on the primary fare displays: iOS BookRide proposed fare + FareCard
  (+ range), FindingDriver offered/agreed fares, Agreed fare, OfferRow,
  ActiveTrip fare, Dashboard total earnings, OfflineRequest status card;
  Android BookRide/ActiveTrip/history fares, negotiation proposed + counter
  fares, parcel price, driver earnings + trip rows, offline-request rows,
  estimate card. **Remaining:** 19 iOS sites and ~5 Android sites still use
  raw `DA` interpolation (MyRides history, ParcelBooking, Goods PIN card,
  DriverRequests, Earnings, Withdrawal, Receipt, SMS wire text — the SMS
  text must stay as-is). Dates: neither platform formats display dates
  with the device locale (ISO-8601 is parse-only); trip/event dates are
  shown raw (`DriverFlow` trip rows, parcel tracking events). Needs a
  `DateFormatter`/`java.time` pass in a later phase.

## 3. Phone-size layouts — fixes

iOS: most form screens were plain `VStack`s with no scroll container — on
iPhone SE (667 pt) and at large Dynamic Type the submit/confirm button was
clipped with no way to reach it. Wrapped in `ScrollView`: **BookRideView,
FindingDriverView, PassengerHomeView (map stays on top, content below
scrolls), OfflineRequestView, GoodsDeliveryView, ActiveTripView,
DriverDashboardView, DriverRegisterView, DeleteAccountView**. Fixed sizes
kept deliberately: map `height: 240`, BUBU `64`, PIN field `width: 110`,
driver-request label `width: 110` — all inside scrolling containers now.
Android: most screens already use `LazyColumn`; fixed the three plain
`Column` roots that could clip: **AuthFlow (phone/OTP/profile — all three
now `verticalScroll`), ParcelTrackingScreen (7 stages + PIN form),
DriverActiveTripScreen (map + buttons)**. Remaining for a real device
check: SE/small-Android rendering at the largest Dynamic Type/font scale,
landscape, and the 240 pt map + bottom-tab overlap on the smallest screens
(cannot be verified statically).

## 4. Offline / error handling — fixes (the biggest gap found)

Pattern before: both repositories swallowed every server error with
`try?` / `catch (e: Exception) {}` and returned `nil` / `[]` / `false`,
and ViewModels usually set no error — taps on primary flows silently did
nothing, and an online server rejection was mislabelled "Pending
Synchronization" (queued for a retry that could never succeed).

Fixed:

- **iOS ride booking:** `RideRepository.book` now distinguishes the
  failure: 4xx / unauthorised → ride returns `.syncFailed` with the server
  message in `lastBookError`, **not queued**; only offline/transient
  failures are queued as `.pendingSync`. `PassengerViewModel.bookRide`
  surfaces the message; `BookRideView` no longer opens FindingDriver on a
  rejected booking (it stays with the error); `FindingDriverView` shows
  the error plus a **Retry** button (re-books with the same proposed fare).
- **iOS negotiation/rating:** `proposePrice` / `acceptOffer` failures while
  online now set `errorMessage` (shown in FindingDriver); `submitRating`
  now returns `Bool` and `ActiveTripView` only advances to "Thank you!"
  when the rating was sent or queued — previously it showed thanks even
  when no trip id could be resolved and nothing was sent.
- **Parcel PIN, both platforms (was wrong on both):** a wrong PIN entered
  **online** was reported as "queued" (iOS `ParcelTrackingView`, Android
  `ParcelScreens`). Now the repositories distinguish: offline → queued
  (`lastPinConfirmQueued` / `pinConfirmQueued`, UI says "queued"); online
  rejection → "PIN not confirmed" (`parcel.pin.failed` /
  `parcel_pin_failed`). Android `ParcelRepository`/`GoodsRepository`
  additionally **no longer enqueue a wrong PIN at all** — they enqueued
  before the live call, so a wrong PIN would have been replayed forever.
  Goods delivery confirmation now reports `confirmed | queued | failed`
  instead of a generic error on failure.
- **Android ride booking:** `RideRepository.book` 4xx → queued entry
  dropped, ride returns `SYNC_FAILED`; `FindingDriverScreen` shows the
  error with a Retry that preserves the original proposed fare and payment
  method (previously the routing condition sent SYNC_FAILED rides into the
  negotiation screen, so the error branch was unreachable — fixed).
- **Android OTP:** `AuthService.verifyOtp` mapped every failure to the raw
  Retrofit message (`HTTP 400 …`); 410 → `auth.otp.expired`, 400/401 →
  `auth.otp.invalid` sentinels, localised in `AuthFlow`.
- **Android driver trips (real bug):** `DriverViewModel.completeTrip()` /
  `advanceTrip(COMPLETED)` cleared the local active ride/trip **even when
  the server rejected the transition**, so the trip vanished while still
  active server-side. Now the local state is cleared only on server
  confirmation, and a rejection surfaces `driver_trip_advance_failed` in
  `DriverActiveTripScreen`. (iOS already did this correctly.)

Still silent / remaining (see §7): iOS `DriverViewModel.toggleOnline`
flips `isOnline` unconditionally even if the server rejects (no error
shown); iOS `DriverRepository.accept` removes the request from the list
even when it only queued/failed; Android `PassengerViewModel.submitRating`
still falls back to the **ride id as trip id**
(`ride.trip?.id ?: ride.id`) — the Phase 2 iOS fix was never ported;
Android `confirmCashPaymentForRide` returns a bare `false` with no
distinction between network failure and server rejection (the ActiveTrip
screen does show a failure state, so it is visible, just undifferentiated).

## 5. Accessibility — fixes

- **Android primary buttons:** Material3's default button is 40 dp, below
  the 48 dp touch target. `KherjaButton` now enforces
  `heightIn(min = 48.dp)` — every screen at once.
- **Android icon-only controls:** BUBU chat close button (`×`, no label)
  now has `bubu_chat_close` semantics; the typing indicator has
  `bubu_chat_typing`; the BUBU companion button now announces
  `bubu_chat_open` (was hardcoded `"BUBU"`, image set decorative to avoid
  double announcement). Star ratings: 6 hardcoded English
  `contentDescription`s (`"Rate $value out of 5 stars"`, `"Rated …"`) now
  use the localised `rating_rate_label` / `rating_rated_label`.
- **Android OTP field:** label was only `••••••`; it now has a semantics
  `contentDescription` (`auth_otp_title`, "Verification code").
- **iOS:** already good in the checked spots — OTP field, star buttons
  (`"\(n) stars"`), maps (`map.accessibility`), BUBU dismiss/open/close
  and typing labels all present; no `accessibilityHint` anywhere (minor).
  No `DynamicType` clamping was found (SwiftUI scales by default); the
  ScrollView wraps in §3 are the Dynamic Type fix.
- Remaining: Android BUBU dismiss `IconButton` is `size(24.dp)` (below
  48 dp touch target); iOS `.controlSize(.small)` buttons (saved-places
  menu, GPS button) may fall below 44 pt; TalkBack/VoiceOver passes still
  need a real device.

## 6. Android unit tests

**Not run.** `java -version` → command not found; no `/usr/lib/jvm`; no
Gradle/Android SDK on this VM. The two existing tests
(`ModelsWireFormatTest`, `SyncBackoffTest`) were not executed and nothing
about them is claimed. Do not treat this phase as having test coverage.

## 7. Remaining issues (severity)

| # | Severity | Issue |
|---|---|---|
| R1 | High | Android `PassengerViewModel.submitRating` uses ride id as trip id when no trip is attached (`ride.trip?.id ?: ride.id`) — ratings can target the wrong object. Port the iOS `tripId(for:)` resolution. |
| R2 | High | `rating_rate_label` / `rating_rated_label` AR/FR were hand-written by the agent — needs a native Arabic/French speaker check before launch. |
| R3 | Medium | iOS `DriverViewModel.toggleOnline` flips `isOnline` unconditionally; a server 403 (unapproved driver) leaves the switch showing online. Needs the Android-style error path (`onlineError`). |
| R4 | Medium | iOS `DriverRepository.accept` removes the request from the list even when the accept only queued or failed — the driver loses the request with no retry affordance. |
| R5 | Medium | 19 iOS + ~5 Android amount displays still use raw `DA` interpolation (list in §2); no locale date formatting anywhere. |
| R6 | Medium | EN wording diffs (39 matched pairs) and the ~84 renamed-but-identical keys are unresolved copy drift; decide one canonical wording per concept or accept per-platform copy. |
| R7 | Medium | Android `completeTrip()` sends a single `COMPLETED` transition; the server enforces step order, so completing from an early state 409s and now (correctly) keeps the trip — but there is no step-by-step walk like iOS `completeTrip()`. |
| R8 | Low | Android BUBU dismiss button is 24 dp; iOS `.controlSize(.small)` buttons may be < 44 pt. |
| R9 | Low | No `accessibilityHint` on iOS; no TalkBack/VoiceOver pass done. |
| R10 | Low | iOS `auth.otp.demo_hint` ("Demo (DEBUG only): code 123456") still exists as a string key (unused in code, but the text references the removed demo code — delete the key). |
| R11 | Low | Android `AuthService.requestOtp` / profile-setup failures still surface raw server/Retrofit English messages; only OTP verify was localised. |

## 8. Still needs a real device / Xcode / Android Studio

- Xcode build + iPhone SE / large-Dynamic-Type / landscape layout check for
  every screen wrapped in §3; VoiceOver pass.
- Gradle build + Android unit tests (`ModelsWireFormatTest`,
  `SyncBackoffTest`) + small-phone / large-font layout check; TalkBack pass.
- RTL device check in Arabic on both platforms (layout mirroring was
  verified statically only).
- End-to-end: online 4xx booking rejection, wrong-PIN online vs offline,
  driver trip-step rejection, OTP expired vs invalid — all fixed in code
  but never executed against a live server from the clients.
- App icon / launcher icon: still blocked on the user's original KJ logo
  (unchanged from Phase 1–3).

## Files changed (iOS)

- `ios/KHERJA/Localizable.xcstrings` — +3 keys (`safety.share_text`, `goods.food_note`, `common.retry`), all locales, copied from Android.
- `ios/KHERJA/Utilities/Theme.swift` — locale-aware `formatDZD(_:)`.
- `ios/KHERJA/Repositories/RideRepository.swift` — booking 4xx → `.syncFailed` + `lastBookError`, not queued.
- `ios/KHERJA/ViewModels/PassengerViewModel.swift` — booking/negotiation/rating errors surfaced; `submitRating` returns `Bool`.
- `ios/KHERJA/ViewModels/ParcelViewModel.swift` — `lastPinConfirmQueued`.
- `ios/KHERJA/ViewModels/DriverViewModel.swift` — `lastPinConfirmQueued`.
- `ios/KHERJA/Views/Passenger/BookRideView.swift` — ScrollView, `formatDZD`, error display, sheet gating on rejection.
- `ios/KHERJA/Views/Passenger/FindingDriverView.swift` — ScrollView, `formatDZD`, sync-failed retry + error.
- `ios/KHERJA/Views/Passenger/NegotiationView.swift` — `formatDZD` on offer/agreed fares.
- `ios/KHERJA/Views/Passenger/ActiveTripView.swift` — ScrollView, `formatDZD`, rating advances only on success.
- `ios/KHERJA/Views/Passenger/PassengerHomeView.swift` — ScrollView (map fixed, content scrolls).
- `ios/KHERJA/Views/Passenger/OfflineRequestView.swift` — ScrollView, `formatDZD`.
- `ios/KHERJA/Views/Passenger/GoodsDeliveryView.swift` — ScrollView, food-category note.
- `ios/KHERJA/Views/Passenger/ParcelBookingView.swift` — PIN failed vs queued.
- `ios/KHERJA/Views/Driver/DriverDashboardView.swift` — ScrollView, `formatDZD` earnings.
- `ios/KHERJA/Views/Driver/DriverRequestsView.swift` — driver PIN failed vs queued.
- `ios/KHERJA/Views/Auth/DriverRegisterView.swift` — ScrollView.
- `ios/KHERJA/Views/Shared/DeleteAccountView.swift` — ScrollView.
- `ios/KHERJA/Views/Shared/SafetyViews.swift` — localised share-trip sentence.

## Files changed (Android)

- `android/app/src/main/res/values/strings.xml`, `values-ar/strings.xml`, `values-fr/strings.xml` — +10 keys each, all locales.
- `android/app/src/main/java/dz/kherja/app/ui/shared/Common.kt` — locale-aware `formatDzd()`, `KherjaButton` min 48 dp.
- `android/app/src/main/java/dz/kherja/app/data/repository/RideRepository.kt` — booking 4xx → `SYNC_FAILED`, queued entry dropped.
- `android/app/src/main/java/dz/kherja/app/data/repository/ParcelRepository.kt` — PIN confirm never queues a 4xx rejection; `lastConfirmQueued`.
- `android/app/src/main/java/dz/kherja/app/data/repository/GoodsRepository.kt` — same for goods PIN confirm.
- `android/app/src/main/java/dz/kherja/app/ui/viewmodel/PassengerViewModel.kt` — `SYNC_FAILED` error sentinel on booking.
- `android/app/src/main/java/dz/kherja/app/ui/viewmodel/ParcelViewModel.kt` — `pinConfirmQueued`.
- `android/app/src/main/java/dz/kherja/app/ui/viewmodel/GoodsViewModel.kt` — confirm result `confirmed | queued | failed`.
- `android/app/src/main/java/dz/kherja/app/ui/viewmodel/DriverViewModel.kt` — trip advance/complete only clears on server success; `tripError`.
- `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/PassengerFlow.kt` — SYNC_FAILED branch + fare-preserving retry, `formatDzd`, localised star labels.
- `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/ParcelScreens.kt` — scrollable tracking, `formatDzd`, PIN failed vs queued, enter prompt.
- `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/GoodsDeliveryScreens.kt` — PIN failed/queued text.
- `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/NegotiationScreens.kt` — `formatDzd`.
- `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/OfflineScreens.kt` — `formatDzd`.
- `android/app/src/main/java/dz/kherja/app/ui/screens/driver/DriverFlow.kt` — `formatDzd`, trip-error display, scrollable active trip, localised star labels.
- `android/app/src/main/java/dz/kherja/app/ui/screens/auth/AuthFlow.kt` — scrollable auth forms, localised OTP errors, OTP semantics label.
- `android/app/src/main/java/dz/kherja/app/data/api/AuthService.kt` — OTP 410/400/401 sentinels instead of raw Retrofit messages.
- `android/app/src/main/java/dz/kherja/app/ui/screens/shared/BubuChatScreen.kt` — close-button and typing-indicator labels.
- `android/app/src/main/java/dz/kherja/app/ui/shared/BubuCompanion.kt` — open-chat label, decorative image null.

## Coordinator addendum — Backend QA & security (parallel workstream)

Files changed (backend only): `server.js` (suspended-login fix, fare bounds, text caps, BUBU 429 gate, CORS + security headers, OTP cleanup job), `bubu.js` (rate-limit export), `legal.js` (privacy wording corrected in AR/FR/EN), `test-security.js` (new), `openapi.yaml`, server README.

- **Suspended-login gap fixed**: send-otp/verify-otp/login reject suspended/banned/deleted accounts with 403 + distinct codes, no token issued; suspending revokes all refresh tokens.
- **Security battery `test-security.js`: 121/121 PASSED** — auth bypass, IDOR re-test, price tampering (new 50%–300% fare bounds vs server estimate; fare/commission/status injections ignored), input validation (SQLi stored literally, XSS only in JSON), rate limits (OTP 6th → 429, BUBU 21st → 429, offline 6th → 429), 18 endpoints fuzzed — zero 500s, all errors JSON `{code,message}`.
- **Hardening**: CORS allow-list (default same-origin), security headers on every response, strict CSP on /admin, OTP cleanup job (startup + every 10 min).
- **Regression**: smoke suite 140/140 PASSED; spec↔server 0 diffs. Live server restarted with Phase 4 code.
- **Contract change flagged**: BUBU rate-limit is now a real HTTP 429 (was 200-with-flag) — clients must handle it (carried to Phase 5). Fare bounds are a policy choice (50%–300%); free below-50% negotiation is rejected by design unless the user wants it relaxed.

## Coordinator verification (independently re-run)
- Smoke suite: **PASSED 140/140 — ALL PASS**. Security suite: **PASSED 121/121 — ALL PASS**.
