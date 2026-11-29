# KHERJA — Phase 1 Audit Report (2026-11-29)

Full audit of iOS (54 Swift files), Android (43 Kotlin files), backend Node.js + SQLite (75 paths / 90 operations), admin console, BUBU AI agent, assets and strings. Five parallel read-only audit workstreams; key claims spot-verified by the coordinator (parcel-events PIN bypass, DEMO_OTP/TOKEN_SECRET defaults, iOS `home.hello` bug, Android client-side parcel PIN, iOS refresh-token dead code, zero `BEGIN` transactions in server, no goods confirm endpoint).

No files were changed in Phase 1. No builds were run or claimed (no Xcode/Swift or Android SDK/Gradle on this Linux VM).

## Headline verdict

The product is a well-structured, largely complete prototype — but **not launch-ready**. The backend has 11 security blockers (incl. a parcel PIN bypass, IDOR cluster, demo OTP defeating auth, forgeable default token secret). iOS sessions die every 15 minutes (refresh never called) and trips can never complete server-side. Android cannot reach the API at all on device (cleartext blocked) and its parcel PIN is generated client-side and rejected by the server. The admin console cannot approve drivers or see goods/offline requests. There is no KJ logo or app icon anywhere in the repo.

## BLOCKERS (must fix before any launch)

### Backend (server.js unless noted)
- **B1** Parcel PIN bypass: `POST /parcels/:id/events` lets any authenticated user mark any parcel `delivered` without the PIN (server.js:907-923).
- **B2** Counter-offer driver impersonation: `driver_id` trusted from request body (server.js:563-581).
- **B3** IDOR cluster: no ownership checks on parcel/trip/payment reads, parcel cancel/assign/events/confirm, ride offers list (server.js:878-924, 629, 1017-1022, 582).
- **B4** Any authenticated user can cancel any ride (server.js:532-544).
- **B5** Parcel assignment unauthorised and state-blind; no driver-approval check (server.js:890-899).
- **B6** Demo OTP fixed `123456`, returned in the API response and logged; `DEMO_OTP` defaults true (server.js:15, 203-216).
- **B7** Default `TOKEN_SECRET` in source — tokens forgeable (server.js:16).
- **B8** Malformed bearer token → 500, not 401 (timingSafeEqual length, server.js:182).
- **B9** Driver-request accept race; no approval/online/vehicle checks; non-atomic (server.js:781-796).
- **B10** No DB transaction anywhere in server.js/db.js.
- **B11** Negotiated rides never get a trip; unapproved drivers can accept offers; admin accepting an offer leaves driver NULL (server.js:588-608).

### iOS
- **I1** `refreshAccessToken()` never called — session dies every 15 min (APIClient.swift:131).
- **I2** Offline queue in-memory only, never auto-syncs, lost on restart (OfflineSyncService.swift:25).
- **I3** Accept/decline/set-online/cancel/rating enqueued AND sent live → duplicate replay → 409 FAILED (DriverRepository/RideRepository/PassengerViewModel).
- **I4** Replayed createRide/createParcel/createRating generate fresh Idempotency-Key → duplicates (OfflineSyncService.swift:75,84).
- **I5** `completeTrip()` never calls the server — trips can never complete (DriverViewModel.swift:56).
- **I6** No driver sign-up path — `registerDriver` never called, verifyOTP never passes role (APIClient.swift:251).
- **I7** Pickup/destination fields display-only, fixed to Hay Hydra → Grande Poste (BookRideView.swift:76).
- **I8** Phone never normalised — server requires `+213[567]xxxxxxxx` (AuthService.swift:26,33).
- **I9** DEBUG fallback accepts `123456` with any phone, signs in with no token (AuthService.swift:38,55).
- **I10** Earnings screen shows invented demo rows when offline (EarningsView.swift:38).
- **I11** LaunchScreen referenced but absent; AppIcon has no image files.
- **I12** Server history never fetched — fresh install shows no history (MyRidesView.swift:8).

### Android
- **A1** No cleartext/network-security config; base URL `http://10.0.2.2:8080` → every API call fails on device/emulator (targetSdk 34).
- **A2** `@mipmap/ic_launcher` has no resource.
- **A3** Parcel PIN generated client-side, server PIN dropped (`Parcel` has no `delivery_pin`) — confirm will fail (ParcelRepository.kt:70-78).
- **A4** Profile setup unreachable; `register` always 409s; new users stuck as "KHERJA User" (AuthViewModel.kt:56-66).
- **A5** Enqueue-then-call-live uses two different idempotency keys → 409 + FAILED records (RideRepository/DriverRepository).
- **A6** `getFinanceSummary(): Map<String,Double>` but server returns `currency:"DZD"` → decode crash (ApiService.kt:334).
- **A7** `refreshTokens()` never called — session dies every 15 min (ApiClient.kt:140-148).

### Admin console
- **D1** Goods tab always empty — no admin goods endpoint (admin.html:133).
- **D2** No approve/reject UI; no admin documents endpoint (admin.html:127-129).
- **D3** Offline tab has no list API (admin.html:134).
- **D4** Drivers table name/phone blank (reads top-level fields, server nests under `user`).
- **D5** Finance "net" always 0 — endpoint returns no `net_dzd` (admin.html:135).

### Cross-platform / assets
- **X1** No KJ logo or app icon anywhere (no logo PNG/SVG in ios/android/bubu; empty AppIcon slots; empty mipmap dirs; admin uses text "KJ" badge). Needs the user's original logo file — cannot be invented.
- **X2** iOS `home.hello` builds key `"home.hello Samira"` — greeting renders literally (PassengerHomeView.swift:42).
- **X3** iOS cannot call password login `POST /auth/login` (exists server + Android).
- **X4** Goods-delivery PIN can never be verified — no confirm endpoint anywhere (server generates PIN at creation).

## Major bugs & gaps (summary)
- **Backend:** admin finance filter always 500s (double-WHERE); OTP purpose never verified; logout no-op; receipt numbers collide; digital payments can never complete; ratings unvalidated; goods have no lifecycle (no assign/status/PIN/payment); support tickets: no user reply/close/get-one; no staff roles; rate limiting OTP-only; no CORS/security headers; OTP codes never purged; `admin_actions` never written; `online_hours` always 0; idempotency keys global+body-only; sync queue fragile/leaky; offline requests unauthenticated, never dispatched, unbounded; BUBU handoff fires on mere mention of "support"; BUBU price advice hardcoded to Hydra→Grande Poste.
- **iOS:** home greeting bug; driver dashboard shows demo figures then 0; profile setup unreachable; rating uses ride id as trip id; offers never poll; sign-out local-only; offline intake fabricates UUIDs; parcel PIN vanishes on refresh; tokens in UserDefaults; no APNs; no live map (placeholder everywhere); no driver parcel flow; cash never confirmed; BUBU never gets ride/parcel context; saved places hardcoded on Home.
- **Android:** query enums serialize UPPERCASE (server filters lowercase → empty lists); OTP button enables at 4 digits (server needs 6); offers load once, never poll; payments entirely unwired (5 endpoints unused); sign-out never hits API; driver live location never sent; no location-permission request; no SEND_SMS permission and SMS action has no recipient; notifications manual-refresh only; no tests at all.
- **BUBU:** `negotiate_agreed` unreachable in natural chat; tracking falls back to own data on wrong IDs; book intent swallows payment/goods/privacy questions; no rate limit; Latin Darija never detected; clients always send ar/fr/en so `dz` detection is dead; idempotency asymmetry (iOS fresh UUID per call, Android no header).
- **Strings:** 296 iOS keys vs 348 Android keys; only 193 normalised matches; 40 shared keys differ in English text; 63 dead Android strings, ~9 dead iOS strings; fare constants disagree three ways (server car 250+40/km, iOS hardcoded 200, OpenAPI example 200/60); goods suggested fare differs per platform (iOS 500/450/450/400, Android flat 450, server ≈456).

## Verified correct (no action)
- OpenAPI 75 paths / 90 operations match the server's 90 routes exactly; all `$ref`s resolve.
- Parameterised SQL throughout (low injection surface); refresh tokens hashed + rotated.
- Server-side 403 on all 12 admin endpoints; 5-document approval lock enforced server-side.
- iOS strings: 296 keys × AR/FR/EN complete; Android strings: 348 keys × 3 locales complete.
- BUBU image byte-identical across iOS/Android/workspace; brand colours correct everywhere.
- No QR/barcode scan code anywhere; parcel confirmation PIN-only in intent.
- No Soft Glass / soft-realism leftovers in app code (admin files verified clean after revert).
- Seed data verified: admin +213555000000, Samira, Karim B. approved with 5 docs, 850 DA ride, 450 DA parcel PIN 4821, 15% commission ledger correct.

## Test coverage (existing)
- `test-smoke.js` covers 8 checks only (health, OTP, login, profile, ride create, privacy, admin stats 200/403, offline pending_sms). It does NOT cover offers/trip lifecycle, parcels/PIN, goods, payments, ratings, notifications, tickets, BUBU, refresh/logout, deletion, sync, idempotency, or any negative/IDOR test. No iOS/Android tests exist at all.

## What Phase 1 did not do
- No files edited. No builds run (impossible on this VM). LaunchScreen/AppIcon impact needs Xcode to confirm. Logo/app-icon supply needs the user's original logo file.
