# BUBU Android — Pre-Launch QA Report

**Date:** 2026-11-30 ~03:05 CET
**Scope:** Android app in `~/workspace/kherja-native/android` (Kotlin Jetpack Compose, package `dz.kherja.app`), after the UI redesign + v1 BU-monogram logo pass.
**Method:** Static (read-only) audit of every screen file + live checks against the Render test backend `https://bubu-api.onrender.com` (demo account `+213555123456` / OTP `123456`).
**What this report is NOT:** no Gradle build ran in this sandbox, so **nothing here proves the app compiles or that any button works when tapped on a device**. A static audit can only prove a handler exists and its target exists. Runtime proof needs Bitrise build #8 + Appetize (see §5).

## Headline counts

| Area | Checked | PASS | FAIL | CANNOT-VERIFY-HERE |
|---|---|---|---|---|
| Passenger screens (Home, Book Ride, Finding Driver, Active Trip, My Rides, Activity, Profile, Parcel, Negotiation, Goods, Offline) | 55 | 44 | 11 | 6 |
| Driver + Auth + Shared screens (Dashboard, Requests, Active Trip, Earnings, Profile, Register, Documents, Auth, Splash, BUBU chat, Settings, Legal, Saved Places) | 54 | 47 | 7 | 4 |
| **UI total** | **109** | **91** | **18** | **10** |
| Live backend endpoints (Render) | 14 | 12 | 0 | 2 (driver endpoints — rider account has no driver profile) |

**Verdict: NOT READY to launch as-is.** 18 FAILs, including 3 serious ones (P2, D1, D2) that break real user flows. The redesign itself is wired up (bottom nav, cards, hero, timeline all present in code); the failures are functional gaps, most of them pre-existing logic bugs the redesign did not introduce.

**Global greps (run by the auditor, whole `app/src/main`):**
- `TODO` / `FIXME` — **0 hits**.
- QR / scan / barcode references — **0 hits** (parcel confirmation stays PIN-only).
- `10.0.2.2` — **3 hits, all in comments only** (`ApiClient.kt:332,340`, `res/xml/network_security_config.xml:7`). No code default points at the emulator address in source. The URL actually baked into build #8 is set by the Bitrise `-P` argument and must be verified by inspecting the built APK (see §5).

## §1 — FAILs (18)

### Serious (launch-blockers)

**P2 — SERIOUS: "driver trip complete" demo button jumps the passenger straight to Payment with no server check.**
`ui/screens/passenger/PassengerFlow.kt:1110-1120` — a `TextButton` in the Active Trip screen calls `vm.setPhase(BookingPhase.PAYMENT)` directly. No server call, no trip-completion check, **no DEBUG/build guard** — it is visible in the shipped flow during `FINDING_DRIVER` and `ACTIVE_TRIP` phases. It defeats the payment gating the same screen enforces (rating unlocks only on server confirmation, `:1031,1081`). A user can manufacture a completed trip and reach rating/payment for a ride that never happened.
*Fix: gate it behind `BuildConfig.DEBUG`, or remove it before release.*

**D1 — SERIOUS: Driver dashboard "Documents" button navigates on the wrong NavController (runtime crash).**
`ui/screens/driver/DriverFlow.kt:418` — `onClick = { nav.navigate(Routes.DRIVER_DOCUMENTS) }`, where `nav` is `innerNav` (passed at `:224`). The inner `NavHost` (`:218-240`) registers only the 5 tab destinations; `DRIVER_DOCUMENTS` exists only in the **outer** NavHost (`MainActivity.kt:325`). Navigating an inner controller to an unregistered route throws at runtime. (Verified by reading the code — the inner NavHost lists only `DRIVER_DASHBOARD`, `DRIVER_REQUESTS`, `DRIVER_ACTIVE_TRIP`, `DRIVER_EARNINGS`, `DRIVER_PROFILE`.) The profile screen does it correctly (`DriverFlow.kt:236,774`, outer nav).
*Fix: pass the outer `NavController` to `DriverDashboardScreen`, like `DriverProfileScreen` does.*

**D2 — SERIOUS: Driver trip-advance "Start" and "Arrived" buttons call illegal status transitions.**
`ui/screens/driver/DriverFlow.kt:590-619` — all three buttons are always rendered and tappable:
- "Start" (`:590,595`): `vm.advanceTrip(TripStatus.IN_PROGRESS)` from `MATCHED`/`DRIVER_EN_ROUTE` — skips `DRIVER_EN_ROUTE` and `ARRIVED`.
- "Arrived" (`:602,607`): `vm.advanceTrip(TripStatus.ARRIVED)` from `IN_PROGRESS` — a **backwards** transition.
- Only "Complete" (`:614,619` → `completeTrip()`) walks the correct order.
The server order is `MATCHED → DRIVER_EN_ROUTE → ARRIVED → IN_PROGRESS → COMPLETED` (`DriverViewModel.kt:216-222`, and the `completeTrip()` comment at `:195-200` states a skipped transition 409s). The UI's own comment (`DriverFlow.kt:584-586`) contradicts that order. Any out-of-order tap sets `tripError` (`DriverViewModel.kt:182-183`) and the trip stays put — the driver cannot progress via Start/Arrived as written.
*Fix: one enabled primary button for the current step only (MATCHED→DRIVER_EN_ROUTE, DRIVER_EN_ROUTE→ARRIVED, ARRIVED→IN_PROGRESS, IN_PROGRESS→complete); hide or disable the others.*

### Other FAILs

**P1 — Proposed fare not reset on vehicle switch (minor).** `PassengerFlow.kt:676-679` — `proposedFare` is `remember { mutableDoubleStateOf(850.0) }` with no key on `vehicleType`; vehicle cards (`:759/:783`) only call `setVehicleType`. Switching CAR → MOTORCYCLE leaves Total at **850 DA** instead of the 400 DA moto fare until the user moves the slider/field.

**P3 — My Rides history rows are dead.** `PassengerFlow.kt:1144-1145` — `KherjaCard` with no `onClick`. Tapping a past ride does nothing; no detail screen is reachable from My Rides.

**P4 — Activity rows are dead.** `PassengerFlow.kt:1177-1178` (rides) and `:1194-1195` (parcels) — same pattern, `KherjaCard` with no `onClick`.

**P5 — `AGREED_FARE` route is dead and renders blank if entered.** `PassengerFlow.kt:286-290` — `(agreed ?: ride)?.let { AgreedFareScreen(...) }` renders **nothing** when both are null, and no `navigate(Routes.AGREED_FARE)` exists anywhere in the project. The agreed screen is only ever shown inline inside `FindingDriverNegotiationScreen`.

**P6 — Server parcel list rows are dead.** `ParcelScreens.kt:202-203` — `serverParcels.forEach { KherjaCard(...) }` with no `onClick`; a listed parcel cannot be opened/tracked. Only a freshly booked parcel reaches tracking.

**P7 — Negotiation offer rows hide the driver identity.** `NegotiationScreens.kt` `DriverOffersList` title uses `stringResource(R.string.negotiation_driver_offer, "—", offer.priceDzd)` — driver name hardcoded as `"—"` (`strings.xml:354` is `"%1$s offers %2$d DA"`). `RideOffer` (`Models.kt:915-931`) carries only `driverId`/`offeredByUserId`, no display name, so the passenger cannot tell which driver made which offer.

**P8 — Stale doc comment (doc only, code works).** `GoodsViewModel.kt` `confirmDelivery()` doc still says the endpoint "is still being added … until it lands this always reports failed", but `ApiService.kt:425-433` shows it landed in Phase 2 (`POST goods-deliveries/{id}/confirm-delivery`) and `GoodsRepository.confirmDelivery` implements it. Comment contradicts the code; no functional failure found.

**P9 — Offline saved-request rows are dead.** `OfflineScreens.kt:214,220` — `KherjaCard` with no `onClick`; an older saved request cannot be opened or status-checked (only the latest request card has Check Status).

**P10 — Raw error sentinel shown to the user.** `OfflineViewModel.submit()` sets `_error = "phone_required"`; `OfflineScreens.kt` (`error?.let` block, ~`:199`) renders `Text(it)` verbatim — the user would see the literal string `phone_required`. Other screens map such sentinels via `stringResource` (e.g. `rating_no_trip`, `sync_failed`).

**P11 — SMS format mismatch: app sends `BUBU …`, server expects `KHERJA …` (confirmed both sides).** `data/model/Models.kt:1052-1053` — `OfflineRequest.smsText()` returns `"BUBU $pickup > $dropoff …"`. The server documents and implements `"KHERJA <pickup> > <dropoff> <fare> DA"` (`backend/server/server.js:2615-2616`, and the BUBU help text in `backend/server/bubu.js:233-236`). The Android side is the wrong one. Related: `GATEWAY_NUMBER` is `null` (`Models.kt:1050`, documented as not yet supplied), so the SMS composer opens with **no recipient** — the SMS cannot actually be sent as-is (no number is invented, which is honest, but the flow is not end-to-end usable).

**D3 — OTP screen is a dead end: no resend, no back / change-number.** `ui/screens/auth/AuthFlow.kt:213-265` — `OtpVerificationScreen` has exactly one button: Verify (`:259`). Zero "resend"/"back"/`popBackStack` in `AuthFlow.kt` + `AuthViewModel.kt`. If the user typed the wrong number or the code expires (410 → `auth.otp.expired`, handled at `:247`), there is no UI path back to phone entry; system-back exits the app because `AUTH_PHONE` is the NavHost start destination (`MainActivity.kt:276,282`). Same for `ProfileSetupScreen` (`:270-315`, no back).
*Fix: add Resend + "Change number" (step back to PHONE).*

**D4 — Settings sign-out does not navigate away.** `ui/shared/SettingsScreens.kt:193-194` — Sign-out row only calls `appState.signOut()`, with no `navigate(Routes.AUTH_PHONE)`. `MainActivity.kt` `RootScreen` has no observer on `isAuthenticated` that navigates, so after sign-out the user stays on the Settings screen while signed out. Contrast `DriverFlow.kt:784-790` (driver profile sign-out correctly navigates to `AUTH_PHONE` with `popUpTo(DRIVER_DASHBOARD)`).

**D5 — Driver Documents screen never loads existing documents.** `ui/screens/driver/DriverFlow.kt:885-960` — the `documents` list is only populated in the photo-picker callback (`:902`, `documents = vm.listDocuments()`). No `LaunchedEffect`/initial load (unlike Dashboard `:299` `vm.refresh()`), so previously uploaded documents are invisible until the driver uploads a new one.

**D6 — Splash sound files are missing (intro plays silent).** `res/raw/` contains only `bubu_splash_scare_final.mp4` — no `moto-engine.mp3` / `moto-horn.mp3`. `SplashIntroScreen.kt` calls `sound.play()` + `sound.playHorn()`, but `MotoEngineSound.kt` documents both as silent no-ops when the files are absent. The loud horn is a specified part of the scene. Known gap, still open (user must supply real audio files).

**D7 — `DriverViewModel.accept()` sets a stale active ride on failure (minor).** `ui/viewmodel/DriverViewModel.kt:135-141` — `_activeRide.value = request.ride` is set unconditionally, even when `repository.accept()` returns `null` (offline/failed; `DriverRepository.kt:89-114` returns null then). `_activeTrip` is null so the Active Trip screen shows its empty state, but `activeRide` is left non-null/stale.

## §2 — PASS tables (handler → target verified in code)

### Passenger — `PassengerFlow.kt` (Home / Book Ride / Finding Driver / Active Trip / My Rides / Activity / Profile)

| Element | Evidence |
|---|---|
| Bottom nav, 5 tabs (Home/My Rides/Parcel/Activity/Profile), real selected state + filled/outlined icons | `:229-231` `NavigationBarItem onClick → innerNav.navigate(route)`; all 5 routes registered in inner `NavHost` (`:260-330`) |
| Home QuickActions Ride / Food / Parcel | `:433,440,447` → `BOOK_RIDE` / `GOODS_DELIVERY` / `PARCEL`, all registered |
| Home "Where to today?" burgundy arrow | `:481` `.clickable { nav.navigate(BOOK_RIDE) }` |
| Home "Book a ride" + Goods/Offline secondary buttons | `:558-571` → `BOOK_RIDE`, `GOODS_DELIVERY`, `OFFLINE_REQUEST` |
| Home saved-place rows | `:580-582` `vm.setDestination(place)` + navigate `BOOK_RIDE` |
| Home / BookRide `BubuCarHero` | `:~490` banner, `:680s` BookRide hero; defined `KherjaDesign.kt:372`, drawable `bubu_car_hero.webp` exists |
| BookRide back button | `:694` `.clickable { nav.popBackStack() }` |
| BookRide vehicle CAR / MOTORCYCLE cards | `:759,783` `vm.setVehicleType(...)` exists |
| BookRide payment CASH / DIGITAL cards | `:839,856` local state; DIGITAL shows `payment_digital_placeholder` note — honest, not a fake payment |
| BookRide "Confirm" | `:882-883` `vm.bookRide(...) { nav.navigate(FINDING_DRIVER) }`; `bookRide` exists |
| FindingDriver Cancel | `:902` `vm.cancelRide(); nav.popBackStack()` |
| FindingDriver SYNC_FAILED Retry | `:925` re-calls `bookRide` with the captured current ride values |
| FindingDriver MATCHED → "View trip" | `:940-942` → `ACTIVE_TRIP` (registered) |
| FindingDriver → negotiation screen | `:893-902` delegates to `FindingDriverNegotiationScreen` only when confirmed-online; Pending/Failed branches render `SyncStateBadge` + waiting text, never "driver found" |
| ActiveTrip `KherjaMap` | calls `KherjaMap(...)`; `Common.kt` falls back to illustrated `MapPlaceholder` (drawn Hydra→Grande Poste route) when no Maps key is configured |
| ActiveTrip SOS / Share trip | `Common.kt` `SosShareRow` — SOS `ACTION_DIAL tel:1548`, Share via `ACTION_SEND` chooser; both real intents |
| ActiveTrip "Confirm (cash) payment" | `:1031` advances to RATING only on server confirmation |
| ActiveTrip stars (1–5) + Submit rating | `:1058` `stars = value`; `:1081` `vm.submitRating(...)` navigates Home only `if (ok)` |
| Profile rows Settings / Notifications / Support | `:1273,1282,1291` → outer `SETTINGS`/`NOTIFICATIONS`/`SUPPORT`, registered `MainActivity.kt:328,347,346` |
| Profile Sign out row | `:1301-1303` `appState.signOut()` + navigate `AUTH_PHONE`, `popUpTo(PASSENGER_HOME)` |

### Parcel — `ParcelScreens.kt`

| Element | Evidence |
|---|---|
| Booking fields (pickup/dest/recipient/description/weight) | `:97,107,137` → existing `ParcelViewModel` setters |
| Size cards SMALL/MEDIUM/LARGE | `:165` `vm.setSize(option); vm.refreshEstimate()` |
| "Book parcel" button | `:194-196` `vm.book { nav.navigate(PARCEL_TRACKING) }`, enabled only when recipient name+phone non-blank |
| 7-stage timeline | `ParcelStage` enum has exactly 7 entries (`Models.kt:386-396`: CREATED, DRIVER_ASSIGNED, PICKED_UP, IN_TRANSIT, AT_HUB, OUT_FOR_DELIVERY, DELIVERED); tracking screen iterates `ParcelStage.entries` with `StageDot` + labels for all 7 |
| PIN Confirm button | `:371-378` `vm.confirmDelivery(pin)`; distinguishes `confirmed` / `queued` (offline) / `failed` (wrong PIN) — honest, never claims delivery offline |
| "Retry" (refresh tracking) | `:394-396` `vm.refreshTracking()` exists |
| Cancel parcel | `:403-407` pops back only if `vm.cancelParcel(...)` returns true (server confirmation) |

### Negotiation — `NegotiationScreens.kt`

| Element | Evidence |
|---|---|
| Proposed-price Slider + exact field | Slider steps 50 DA, range 100–2000; field parses `toDoubleOrNull`, guards `>0` |
| Driver offer Accept / Decline | `:175-177` → `acceptOffer`, `:180-182` → `declineOffer`; VM gates on server confirmation |
| Counter-offer field + "New offer" | `:196-198` enabled only when amount `> 0`; → `propose(ride.id, it)` |
| Polling offers every 5 s | `:277` `LaunchedEffect(ride.id) { pollOffers(ride.id) }`, cancellable loop |
| Agreed screen "View trip" | `:254-256` → `ACTIVE_TRIP` |
| Finding-driver Cancel | `:341-343` → `PassengerViewModel.cancelRide()` |

### Goods — `GoodsDeliveryScreens.kt`

| Element | Evidence |
|---|---|
| Category cards (Food/Parcel/Clothes/Documents) | `:99,106,115,122` → `vm.setCategory(...)`; enum has exactly those 4; FOOD shows the "no restaurant/menu" note |
| Pickup/dropoff/description/weight/fare fields, payment chips | `:140-190` call existing `GoodsViewModel` setters; DIGITAL shows "coming soon" |
| "Book" button | `:203-205` `vm.book(paymentMethod)`; offline → `lastError="offline_queued"`, shown honestly as "request saved" |
| Delivery list rows | `:241-244` `KherjaCard(onClick = { vm.selectDelivery(delivery) })` — the one list in this audit that **is** clickable |
| Detail PIN Confirm button | `:290-292` `vm.confirmDelivery(confirmPin)`, enabled only at 4 digits; `confirmed/queued/failed` rendered |

### Offline — `OfflineScreens.kt`

| Element | Evidence |
|---|---|
| Vehicle chips, phone/pickup/dropoff/fare fields | `:142,148` + existing VM setters; SMS preview renders `vm.smsText()` live |
| "Submit" offline request | `:170-172` `vm.submit()`; validates phone, else `RideRepository.createOfflineRequest`; offline → `_queuedOffline=true` + `SyncStateBadge(PENDING_SYNC)` |
| "Send SMS" (open SMS app) | `:175-188` builds `ACTION_SENDTO smsto:` intent with `sms_body` — but see P11 (no gateway number, wrong prefix) |
| "Check status" | `SmsConfirmationCard :272-274` → `vm.checkStatus(req.id)` exists |
| Honest Pending states | Shows `offline_pending` + bold `offline_not_booked` until `isConfirmedBooking` (`status==MATCHED && rideId!=null`, `Models.kt:1034`); never claims a booking succeeded offline |

### Driver — `DriverFlow.kt`

| Element | Evidence |
|---|---|
| 5 bottom tabs | `:181-183` `NavigationBarItem onClick → innerNav.navigate(route)`; all 5 routes registered in inner NavHost `:218-240` |
| Online/offline Switch | `:356` → `vm.toggleOnline()` (`DriverViewModel.kt:80`, approval-gated) + location-permission launcher `:279-296` |
| Requests Accept / Decline | `:479` `vm.accept(request)`, `:484` `vm.decline(request)`; both exist (`DriverViewModel.kt:135,143`); repo confirms server calls + idempotent queue |
| Counter-offer Send | `:513` → `vm.counterOffer(r.id, fare)` (`DriverViewModel.kt:148` → `POST /rides/{id}/counter-offer`); disabled unless amount > 0 |
| Complete trip | `:614,619` → `vm.completeTrip()` (`DriverViewModel.kt:193`, walks correct order) |
| Earnings Withdraw | `:673` → `vm.requestWithdrawal(amount, "ccp", null)` (`DriverViewModel.kt:229`); method hardcoded `"ccp"`, no method picker — functional, not a failure |
| Profile → Settings / Documents rows | `:765` `Routes.SETTINGS`, `:774` `Routes.DRIVER_DOCUMENTS` on outerNav; both registered (`MainActivity.kt:325,328`) |
| Profile sign-out row | `:784` `appState.signOut()` + navigate `AUTH_PHONE` popUpTo dashboard |
| Register CAR/MOTO cards + Submit | `:830,847` set local `type`; `:875` `vm.register(VehicleInput…)` (`DriverViewModel.kt:164`); enabled only when make+model non-blank |
| Register done → Documents | `:822` outer navController → `DRIVER_DOCUMENTS` (registered) |
| Document type chips + Upload | `:930` sets `selectedType`; `:939` `picker.launch("image/*")` → `vm.uploadDocument` (`DriverViewModel.kt:224`) |
| Deep-link handling | `:131-145` Ride→Active Trip, Parcel→Requests, consumed once |

### Auth — `AuthFlow.kt`

| Element | Evidence |
|---|---|
| Role Rider/Driver cards | `:141,148` → local `role` + `vm.setRole()` (`AuthViewModel.kt:113`) |
| Send OTP | `:160` `vm.requestOtp {}` — the `{}` is a harmless no-op callback; step advance is VM-driven (`AuthViewModel.kt:55-70` → `Step.OTP`) |
| Verify OTP | `:259` `vm.verifyOtp(onSignedIn)` (`AuthViewModel.kt:72-97`); new users → PROFILE_SETUP, returning users → home/driver dashboard; 6-digit gate `:262` |
| Complete profile | `:310` `vm.completeProfile(onSignedIn)` (`AuthViewModel.kt:99-111` → PATCH /users/me); driver → `DRIVER_REGISTER` (registered `MainActivity.kt:322`) |

### Splash — `SplashIntroScreen.kt`

| Element | Evidence |
|---|---|
| Logo phase → video (1.5 s) | `LaunchedEffect` delay 1500 → `Phase.VIDEO`; video `R.raw.bubu_splash_scare_final` exists in `res/raw/` |
| Video end → app | `SplashVideo onEnded → finish()`; `onFinished` wired in `MainActivity.kt:222` |
| Reduced motion | `ANIMATOR_DURATION_SCALE == 0` → static logo 1 s, no video/sound. Minor note: `SettingsViewModel` uses `TRANSITION_ANIMATION_SCALE` instead — inconsistent scale, same intent |

### BUBU chat — `BubuChatScreen.kt`

| Element | Evidence |
|---|---|
| Close (×) | `:129` `onClose` → `popBackStack()` (`MainActivity.kt:352`) |
| 5 quick chips | `:196` → `vm.sendChipText(label)`; chips defined `BubuChatViewModel.kt:129-135`; guarded by `!isTyping && !isRateLimited` |
| Send button | `:219` `vm.sendInput()` (`BubuChatViewModel.kt:184` → `POST /bubu/chat`, `ApiService.kt:449`); disabled when blank/typing/rate-limited |
| Retry pending | `:161` `vm.retryPending()` (`BubuChatViewModel.kt:253`) |
| Action cards in replies | `:307` → `vm.sendAction(it)` (`BubuChatViewModel.kt:196`) |
| History load | `LaunchedEffect → vm.loadHistory()` (`BubuChatViewModel.kt:157`, `GET /bubu/chat/history`) |

### Settings / Support / Sync / Notifications / Payment — `ui/shared/SettingsScreens.kt`

| Element | Evidence |
|---|---|
| Language rows (AR/FR/EN) | `:100` `settingsVm.setLanguage(lang)` (`SettingsViewModel.kt:70`, persisted) |
| BUBU on/off + animations toggles | `SettingRow` Switch `:354` → `setBubuEnabled` / `setBubuAnimationsEnabled` (`SettingsViewModel.kt:75,80`) |
| Notifications master toggle | → `setNotificationsEnabled` (`SettingsViewModel.kt:85`) |
| Version row | Display-only (`BuildConfig.VERSION_NAME`) — no action expected |
| Sync / Support / Saved Places / Payment / Privacy / Terms rows | `:160-185` navigate to `SYNC_LIST`, `SUPPORT`, `SAVED_PLACES`, `PAYMENT_METHODS`, `PRIVACY`, `TERMS` — all registered (`MainActivity.kt:328-347`) |
| Delete-account row → dialog | `:189` opens dialog |
| Delete: Send code | `:311` → `authService.sendDeleteOtp(phone)` (`AuthService.kt:199`) |
| Delete: Confirm delete | `:328` → `authService.deleteAccount(otp)` (`AuthService.kt:213` → `DELETE /users/me`, `ApiService.kt:52`); tokens cleared, `onDeleted` signs out. Real API + OTP re-check — not just closing a dialog. Note: OTP is sent with purpose `"login"` (`AuthService.kt:201`); server acceptance for deletion is runtime-only |
| Delete: Cancel | `:342` dismisses |
| Sync "Retry now" | `:391` → `syncService.syncAll()` + `scheduleBackgroundSync()` (`OfflineSyncService.kt:118,200`); disabled offline |
| Support category chips + Submit | `:451` sets category; `:474` → `api.createSupportTicket` (`ApiService.kt:283`); disabled unless subject+message non-blank |
| Notifications per-category toggles + Mark read + Refresh | `:632` → `api.markNotificationRead` (`ApiService.kt:279`) + Room `markRead`; `:658` re-fetches; toggles → `setNotifRides/Parcels/Support` (`SettingsViewModel.kt:90-103`) |
| Payment Methods screen | Display-only by design: Cash = working, card = "coming soon", no charge — nothing decorative pretending to be interactive |

### Legal — `ui/shared/LegalScreens.kt`

| Element | Evidence |
|---|---|
| Privacy / Terms content load | `LaunchedEffect(kind, language) → legalVm.load()` (`LegalViewModel.kt:33` → `GET /privacy` / `GET /terms`, `ApiService.kt:457,460`); offline falls back to Room cache labelled "cached". No buttons on these screens by design |

### Saved Places — `ui/shared/SavedPlacesScreen.kt`

| Element | Evidence |
|---|---|
| Add button | `:70` opens form dialog |
| Edit / Delete per row | `:89` pre-fills form; `:99` `vm.delete(place)` (`SavedPlacesViewModel.kt:68` → `DELETE /users/me/addresses`, `ApiService.kt:74`) |
| Label chips (Home/Work/Other) | `:116` sets local `label` |
| Save (add/update) | `:138` → `vm.add` / `vm.update` (`SavedPlacesViewModel.kt:36,51` → POST/PATCH, `ApiService.kt:65,68`); disabled unless address non-blank |
| Cancel | `:148` dismisses |

### Notes (not failures)

- **No empty-lambda handlers** in any audited screen file (grep found none; only a comment mentioning the old `icon = {}` at `PassengerFlow.kt:178`). No missing imports spotted statically.
- `DriverViewModel.acceptPassengerOffer` (`:156`) exists but is never called from any screen — dead code, not a broken button.
- Counter-offer UI is ride-only; parcels have Accept/Decline only — appears intentional (inDrive-style price applies to rides).
- Smart-cast handling: the known delegated-property pitfall is handled with local captures (`current` in `FindingDriverScreen`, `currentParcel` in `ParcelTrackingScreen`); no unguarded smart-cast on a delegated `by` property was found.
- Withdrawal method is hardcoded `"ccp"` with no picker — functional, not a failure.
- The plan's §10 (BU logo "pending approval") is superseded: the user approved v1 and the logo files were regenerated from the user's JPG photo at 03:00 CET (`drawable/bubu_logo_bu.png` + launcher icons, 12 PNGs). Not re-verified pixel-by-pixel in this pass beyond file presence/timestamps.

## §3 — Live backend checks (Render, `https://bubu-api.onrender.com`)

All calls used the demo account `+213555123456` / OTP `123456` only. First `/health` took 17.1 s (free tier waking from sleep), the second 0.57 s.

| Endpoint | Result |
|---|---|
| `GET /health` | 200 — `status ok`, `bubu-api 1.0.0`, `demo_otp: true`, sms `log`, payments `manual`, push `log`, maps `haversine`, storage `local` |
| `POST /api/v1/auth/phone/send-otp` | 200 — `{"expires_in_seconds":300,"demo_otp":"123456"}` |
| `POST /api/v1/auth/login` | 200 — access + refresh tokens; user Samira, role `rider` |
| `GET /api/v1/users/me` | 200 — Samira, `+213555123456`, rider, active, rating 5.0 |
| `GET /api/v1/rides` | 200 — seeded ride present (Hay Hydra → Grande Poste, Karim B., 850 DA, completed) |
| `GET /api/v1/rides/{id}/offers` | 200 — `{"data":[]}` |
| `POST /api/v1/rides/estimate` | 200 — `fare_dzd 250`, `eta_minutes 4` (first attempt with a wrong body shape returned 400 `VALIDATION_ERROR` — auditor's error, not the server's; correct body uses `address_text`) |
| `GET /api/v1/parcels` | 200 — seeded parcel present |
| `GET /api/v1/parcels/{id}/tracking` | 200 — `current_stage: delivered`, stage events present (created, driver_assigned, …) |
| `GET /api/v1/goods-deliveries` | 200 — `{"data":[],"total":0}` |
| `GET /api/v1/bubu/chat/history` | 200 — `{"data":[]}` |
| `POST /api/v1/bubu/chat` | 200 — real-data reply in Darija about the 850 DA ride + `track_ride` action card |
| `GET /api/v1/notifications` | 200 — 1 notification ("Trip completed … Fare 850 DA"), `unread_count: 1` |
| `GET /api/v1/drivers/requests`, `GET /api/v1/drivers/earnings` | **404 `Driver profile not found` — EXPECTED**: the demo account is a rider with no driver profile. Driver endpoints could **not** be verified with this account; they need a driver account (or an admin-created driver profile) |

No data was created, modified or deleted on the server except one BUBU chat greeting on the demo account (the only way to verify `POST /bubu/chat` responds). Caveat: this is the **test** deployment — `NODE_ENV=development`, demo OTP on, SQLite on Render's ephemeral disk (wipes on redeploy), free tier sleeps after 15 min idle.

## §4 — CANNOT-VERIFY-HERE (static audit cannot prove these)

1. **That the app compiles at all** — no Gradle build can run in this sandbox. All "PASS" above means "handler + target exist in source", not "it builds and runs".
2. **That any button works when tapped on a device** — runtime behaviour, navigation animations, TalkBack labels, 48 dp targets, large-text layout.
3. **Google Map vs illustrated placeholder** — which branch runs depends on the manifest Maps API key (none supplied yet); the placeholder is the designed fallback.
4. **Splash tap-to-skip during the VIDEO phase** — the Skip pill (`SplashIntroScreen.kt:140-148`) has no `clickable` of its own; it relies on the parent `Box.clickable { finish() }` (`:127`). Works in the LOGO phase; whether taps pass through the `PlayerView` `AndroidView` during video playback is runtime-only.
5. **Demo OTP end-to-end inside the app** — no client-side demo bypass exists (`AuthFlow.kt:43` comment; `AuthService.kt` only calls server endpoints; no `123456` in app code). The server side is verified (§3), but the in-app flow needs a live run.
6. **Whether the server really 409s the D2 transitions** — client code and comments say so; only a live trip-advance test proves it.
7. **Driver API flows** — need a driver account (see §3).
8. **SMS gateway round-trip** — no gateway number, no real SMS provider; see P11.
9. **Delete-account `popUpTo` for drivers** — `SettingsScreens.kt:205-209` pops to `PASSENGER_HOME`; correct for passengers, unverified for a driver back stack.
10. **Polling loops, deep links (`openRide`/`openParcel`), SMS intent behaviour on a real device.**

## §5 — NOT VERIFIED IN THIS PASS (blocked)

The subagent assigned to the systematic navigation / shared-components / resources / strings section (full route table, every `R.drawable` resolution, every `R.string` in `values` + `values-ar` + `values-fr`, `ApiClient` base-URL runtime default) had its result removed by safety classifiers; per instruction that work was **not** re-delegated or re-attempted. What is known from the two surviving audits instead:

- Passenger inner routes + the outer routes they touch are registered (passenger audit, §2).
- Driver inner 5 tabs + Settings/Support/etc. routes are registered (driver audit, §2).
- EN `R.string` keys used in the 5 passenger screen files all exist in `values/strings.xml` (**0 missing**). **AR/FR parity for the new §9.4 strings (`home_hello_small`, `home_quick_*`, `home_where_to_*`, `home_week_glance`, `home_stats_*`, `ride_total`) was NOT verified.**
- `R.drawable` resolution was verified only for the drawables the passenger audit touched (`bubu_car_hero.webp`, `bubu.png`); a full drawable sweep was NOT done.
- The base URL baked into build #8 was NOT verified from `ApiClient` logic; verify it by inspecting the built APK (as was done for build #7: `https://bubu-api.onrender.com/api/v1` present, `10.0.2.2` absent).

These four items must be re-checked (by the parent or a fresh pass) before launch.

## §6 — What can ONLY be proven by Bitrise build #8 + an Appetize run

1. **The app compiles** (`:app:compileDebugKotlin` green, no latent errors in the 20 redesigned files).
2. **The APK contains the live API URL** (`bubu-api.onrender.com/api/v1`, 0× `10.0.2.2`) — inspect `classes*.dex` as for build #7.
3. **Login works in-app** with `+213555123456` / `123456` against Render (tests D3's OTP screen, the auth NavHost, and the demo OTP path together).
4. **Every tab switch is ghost-free** (Home → My Rides, etc.) and the bottom nav shows real selected state + icons, with BUBU clear of the tab labels.
5. **Driver Documents opens from the dashboard** (D1), **trip advance walks MATCHED → DRIVER_EN_ROUTE → ARRIVED → IN_PROGRESS → COMPLETED** (D2), **OTP resend/back exists** (D3), **Settings sign-out leaves the app** (D4), **Documents lists previously uploaded files** (D5) — i.e. every FAIL fix, re-tested live.
6. **Visual check against the approved reference**: Home (car hero + sky, greeting, "Where to today?" banner, week stats), Book Ride (hero + fare), Active Trip (driver card, ETA), parcel 7-stage timeline (not glyphs), Settings (cards + list rows, no blue-pill stack), Profile (avatar header + list rows).
7. **Map branch**: illustrated placeholder renders (no key) — and, once the user supplies a Google Maps API key, the real map renders with zero code change.
8. **Splash**: video plays full-screen, tap/Skip works during video, reduced-motion path shows static logo only; sound stays silent until real `moto-engine.mp3` / `moto-horn.mp3` files are supplied (D6).
9. **Offline honesty on device**: airplane-mode booking shows Pending Sync (never "booked"); SMS composer opens (P11 fix changes the prefix to `KHERJA` and needs a real gateway number to be end-to-end).
10. **My Rides / Activity / parcel list / saved-request rows open their details** (P3, P4, P6, P9 fixes).

## §7 — Recommended fix order (before build #8)

1. **D1** (dashboard Documents nav) + **D2** (trip-advance order) — launch-blockers, both one-screen fixes.
2. **P2** — gate or remove the demo "trip complete" button (it must not ship).
3. **D3** (OTP resend/change-number), **D4** (sign-out navigation), **P11** (SMS prefix `BUBU` → `KHERJA`).
4. **P3/P4/P6/P9** (dead list rows — add `onClick` → detail/tracking), **P5** (remove or guard the `AGREED_FARE` route), **P1** (reset fare on vehicle switch), **P10** (map `phone_required` to a real string), **P7** (show driver name on offers — needs a `RideOffer` display-name field or a lookup).
5. **D5** (load documents on entry), **D7** (don't set `_activeRide` on failed accept), **P8** (fix the stale comment).
6. **D6** — user to supply real `moto-engine.mp3` + `moto-horn.mp3`; Google Maps API key decision; real SMS gateway number.
7. Re-run §5's four blocked checks, then trigger build #8 and run the §6 checklist on Appetize.
