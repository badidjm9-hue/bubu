# Merge diff review: v5 (redesign/bubu-premium) vs remote `ca43c43`

Scope: complete diff `ca43c43476a3a0b58827c515b25952dab8b87148` -> working tree (184 files: 44 deleted, 140 modified; the remaining ~4,100 files of the diff are additions). Every deleted or modified file is listed in section 6. Frozen copies of everything removed or replaced are in `design/archive/legacy_ca43c43/` (README there explains restore; nothing in it is built). Staging-only Render files (`render.yaml`, `render-staging.yaml`, `validate_render_blueprint.py`, docs) were not touched.

Classes: **NONE** = no functional effect (additions, wording, wiring), **REPLACED-INTENTIONAL** = the owner asked for it (Aqua redesign, new splash/icon, two apps, legacy purge) and the feature exists in v5 in the file named, **RESTORED** = something accidentally lost that I put back, **SUPERSEDED** = replaced by a different v5 mechanism, no client needs the old one.

## 1. Backend regressions

### 1.1 The 7 remote-only routes

| Route | Remote callers | v5 equivalent | Verdict |
|---|---|---|---|
| `GET /rides/:id/payment` | remote Android `TripSettlement`/`RideRepository.getRidePayment`, remote `test-smoke.js` (205cc08), remote `test-admin.js` helper | none (v5 `POST /payments` 404s for a trip id and 409s after completion, so v5 Android could never confirm cash) | **RESTORED** as `GET /rides/:rideId/payment`: same access rule as `GET /payments/:id` (payer, the ride's assigned driver, staff; anyone else 403, unknown 404, no token 401; returns only `paymentOut`, no rider/driver profile). In `openapi.yaml` (`getRidePayment`); `verify-spec.py` 0 diffs (244 ops). 11 contract checks in `test-smoke.js` (lookup, driver, admin, 401, stranger 403 without body leak, 404, confirm-cash stranger 403 / paid / idempotent replay / 409 / lookup after confirm) |
| `GET /admin/commissions` | remote `admin.html` (commissions tab), remote `test-admin.js` | `GET /admin/commissions/overview`, `/unpaid`, `/payments`, `/settlements`, `GET /admin/drivers/:id/commission` (weekly engine, `admin-site/js/pages/commissions.js`) | **SUPERSEDED** |
| `POST /admin/commissions/settlements` | same | weekly engine: driver submits payment, staff `approve`/`reject`, `run-settlement`, `waive` | **SUPERSEDED** |
| `POST /admin/commissions/settlements/:id/void` | same | `POST /admin/commissions/payments/:id/reject`, `/settlements/:id/waive` | **SUPERSEDED** |
| `PATCH /admin/drivers/:driverId/commission` | same | `PATCH /admin/drivers/:driverId/commission-rate` (perm `pricing.edit`) | **SUPERSEDED** |
| `GET /admin/permissions` | same (matrix test builds a staff with every permission) | the permission catalogue is `PERMISSIONS` in server + `admin-site/js/perms.js` | **SUPERSEDED** (no client) |
| `GET /admin/stats/overview` | remote `admin.html` KPI strip | `GET /admin/stats` + `/admin/commissions/overview`, admin-site `overview.js` | **SUPERSEDED** |

Who calls the 6 admin routes today: nobody. The kept legacy console (`backend/admin/admin.html`, served at `/admin-legacy`) in v5 does not contain a single call to them (grep: no `/admin/commissions`, `/admin/permissions`, `stats/overview`, `.../commission`); the redesigned `admin-site` uses the v5 paths. So no compatibility aliases were added (they would also have re-introduced the flat settlement model next to the weekly engine). If the owner wants the remote's old `admin.html` back, it is archived (`backend/admin/admin.html`).

### 1.2 Other backend behaviour the remote had and v5 lacked (found by running the remote assertions against v5)

I compared every `check('...')` name of the 11 remote test files with all v5 test files. Result: 144/144 test-security, 24/24 test-payments minus 1 rename, test-providers/test-push/test-storage fully covered; the gaps were in `test-smoke.js` (24) and the deleted `test-admin.js` (77). Disposition:

| Remote behaviour | v5 state | Action |
|---|---|---|
| `GET /ratings?mine=true` (did I already rate this trip) | missing (filter ignored: a stranger saw the rider's rating) | **RESTORED** in server + openapi + 3 checks in test-smoke |
| Trip rating accept/duplicate/invalid/non-participant/unknown assertions | behaviour present, assertions missing | **RESTORED** (test-smoke: 8 checks, all pass) |
| Admin manual confirm of a refunded/failed payment must 409 (else a refunded payment could be pushed back into the ledger) | missing | **RESTORED** (server guard + test in `test-payments.js`) |
| Legacy console served with a per-response CSP nonce (without it the inline script was blocked: blank page) | `/admin-legacy` allowed `unsafe-inline` scripts; the `/admin` fallback (when `admin-site/` is not deployed) sent `script-src 'self'` = blank page | **RESTORED**: both go through `sendLegacyAdmin()` with a nonce; tests in `test-admin-authz.js` |
| Authorization matrix over every admin/permission route (anon/rider/driver/wrong staff/right staff/super_admin), staff with every permission still 403 on super_admin-only routes, staff cannot self-grant, suspended staff rejected, pricing stays super_admin-only | v5 had only the rider/driver sweep in `test-security-v3.js` | **RESTORED** as new suite `test-admin-authz.js` (71 routes, 11 checks) adapted to v5 |
| Driver/rider **phone privacy** (rider never receives the driver's number; driver never receives the rider's number; admin and the rider themself do) | **not enforced in v5**: `rideOut` returns both phones | **NOT restored: owner decision.** v5 clients dial those numbers (passenger "call driver" `RideGlassWiring.kt:184`, driver "call rider" `DriverGlassFlow.kt:194`, iOS `NegotiationView.swift:288`); blanking them server-side silently kills the call buttons. Options: keep (current), or add masked-call/in-app chat and then blank. The 6 failing phone-blanking assertions were left out of `test-smoke.js` (comment there); the 10 non-blanking privacy assertions (trip detail, offers list, admin sees phones, rider keeps own phone) are kept and pass |
| Flat `commission_settlements` model, per-driver override via `PATCH .../commission`, ops overview | replaced by weekly commission engine | **SUPERSEDED** (46 + 65 + engine tests pass) |
| Parcel PIN 4 digits, `price = 300 + 30/km` | contracts v2: 6-digit PIN, regional pricing | **REPLACED-INTENTIONAL** (test-pricing-v2) |

Data risk (documented, not changed): a SQLite file created by the `ca43c43` server has a `commission_settlements` table with the old flat columns; v5 creates a table of the same name with weekly columns (`CREATE TABLE IF NOT EXISTS` would keep the old one). Production databases come from the pre-redesign lineage (fixture `pre-redesign-2026-12-02.db`; migration suites pass), so this only matters for a dev DB made by remote code: rename the old table first (`ALTER TABLE commission_settlements RENAME TO commission_settlements_flat_ca43c43`).

## 2. Android

### 2.1 The 41 remote-only Android files

| File(s) | Feature | Status |
|---|---|---|
| `TripSettlement.kt` + `TripSettlementTest.kt` | cash payment and rating succeed **only** on a server answer (look up the ride payment, create only if 404, confirm-cash, 409 = already paid; rating 201 echo, 409 = already rated, offline/5xx = queued, not a success) | **FEATURE LOST in v5, RESTORED**. v5 created a payment with `ride.trip.id` (server: 404 Ride) or the ride id (409 after completion), swallowed errors and marked the rating DONE even when only queued. Now `RideRepository` + `PassengerViewModel` use it; UI shows queued / already-rated messages (EN/FR/AR); `checkAlreadyRated()` when the rating screen opens |
| `TripEndScreens.kt` (completion, payment, rating) | screens | present in `RideGlass.kt` (`RideCompletedContent`, `RideRatingContent`, `RideReceiptContent`); logic fixed as above |
| `DriverMatchScreens.kt` (driver found, arrival, assigned ride, driver location card, stale banner, cancel queued note) | screens | present in `ActiveTripScreenGlass` phases; **driver location on the map was not wired in v5: RESTORED** (`liveMap` with trip/driver coordinates; falls back to the placeholder map when no Maps key) |
| `BookingRules.kt` + test | same place / no coords / no estimate / bad fare checks | **same-place guard LOST, RESTORED** (`sameRoute` disables Request + inline message). Fare bounds exist (`FareStepper`); unknown distance is now a notice, not a block (v5 design) |
| `PlaceSelection.kt` + test, `LocationPickerScreen.kt` | pickup/destination picker, saved places, GPS | present (`PlaceFields.kt`, `PlaceSearch.kt`, `RideMemory.kt`, routes `RIDE_PICKUP`/`RIDE_DESTINATION`) |
| `RideStage.kt` + test, `TripSummary.kt` + test | stage mapping, summary | present (`TripLogic`, receipt/complete screens, `PassengerGlassLogicTest`) |
| `AuthFlow.kt` | phone/OTP/profile | present (`OnboardingAuthGlass.kt`, wiring) |
| `GoodsDeliveryScreens.kt`, `ParcelScreens.kt`, `NegotiationScreens.kt`, `OfflineScreens.kt`, `PassengerFlow.kt` | goods, parcel, offers/negotiation, BUBU Offline SMS, home/book/active/my rides/profile | present in `ui/screens/passenger/glass/*` (Delivery, Parcel, Stitch offers, ChatOffline, PassengerGlassFlow, AccountGlass) |
| `BubuComponents.kt` | old component layer | **REPLACED-INTENTIONAL** (`ui/glass/*`, includes reduced motion + press feedback) |
| `bubu*.png` (5), launcher icons (13) | old art / old icon | **REPLACED-INTENTIONAL**; `bubu_logo_bu.png` restored for the classic splash; per-flavor Aqua adaptive icons exist |
| `bubu_splash_scare_final.mp4`, `moto_horn.mp3`, `MotoEngineSound.kt` | old video splash + horn | **RESTORED as a selectable option** (owner requirement, section 4); Aqua stays default |

Features of the old screens that v5 does not show (owner may veto): list of individual ratings received on the passenger/driver profile (aggregate is shown; `myRatings` data path still exists), the iOS earnings "all" period tab, the home "week at a glance" strip.

### 2.2 Manifest, permissions, services

The v5 `AndroidManifest.xml` is a strict superset of the remote one: INTERNET, ACCESS_NETWORK_STATE, FINE/COARSE_LOCATION, POST_NOTIFICATIONS, READ_MEDIA_IMAGES, `location.gps` feature, `kherja://` deep-link filter, FCM `KherjaMessagingService`, WorkManager initializer provider are all still there; added: BLUETOOTH(_ADMIN max 30), BLUETOOTH_SCAN (neverForLocation), ADVERTISE, CONNECT, FOREGROUND_SERVICE(_CONNECTED_DEVICE), BLE feature, `MeshRelayService` (user-started, connectedDevice), per-app locale service + `localeConfig`. Receivers: the remote declared none. Merged per-flavor manifests are compared in section 7. `applicationId`: `dz.kherja.app` -> `dz.bubu.passenger` / `dz.bubu.driver` (owner requirement d); `namespace` stays `dz.kherja.app`.

## 3. iOS

Deleted: `EarningsView.swift` (REPLACED-INTENTIONAL by `DriverEarningsView.swift`: today/week/month, gross/commission/net via KPIs, trips, online hours, commission dashboard, withdrawals) and the shared scheme `KHERJA.xcscheme` (replaced by the schemes `BUBU` and `BUBU Driver`). Info.plist is a superset (Bluetooth/speech/mic keys, background modes, fonts; no key removed), entitlements unchanged (push only), `Localizable.xcstrings`: 370 -> 1294 keys, **0 removed**, 2 values changed (OTP length). App icons: Aqua (owner requirement c). The old video splash, mp4, horn and `SplashVideoPlayer` were still in the bundle but unused: now reachable again as the selectable Classic splash. Everything iOS is parse/Linux-checked only (no Xcode here).

iOS has the same cash-payment gap Android had (`PassengerViewModel.createCashPayment` posts `/payments`, which 409s once the trip is complete; the driver path searches transactions by description). It is not a regression of this merge (the remote iOS did the same) and I did not touch it without Xcode; the new `GET /rides/{id}/payment` is the fix to adopt.

## 4. Selectable Classic BUBU splash (owner requirement added during the review)

* Settings > **Splash style**: *Aqua (default)* / *Classic BUBU video*; when Classic is selected a *horn sound* toggle appears. Persisted locally (Android `SharedPreferences` "bubu_splash", read synchronously so the intro never flips; iOS `@AppStorage bubu.splashStyle/bubu.splashSound`). EN/FR/AR strings on both platforms.
* Android: `ClassicSplash.kt` plays `res/raw/bubu_splash_scare_final.mp4` with the platform `VideoView` (the old ExoPlayer/media3 dependency is **not** re-added; no new library), logo 1.5 s first, video muted, horn via the restored `MotoEngineSound` (`MediaPlayer`), immersive mode, tap/Skip leaves. Fallback to Aqua when: Reduce Motion (system animation scale 0 or app toggle), the raw resource is missing, or `VideoView` reports an error. Horn is muted when the sound toggle is off or the phone is in silent/vibrate mode or media volume is 0. Both flavors share `src/main`, so both apps get it. Pure logic `SplashStyle`/`SplashChoice` in `SplashStyle.kt`.
* APK size impact: +4,140,250 B (mp4) + 24,241 B (mp3) + 113,688 B (logo png) = **about +4.28 MB per APK** (raw resources are stored uncompressed in the APK); no library added.
* Differences from the old splash: `VideoView` keeps the video's aspect ratio (letterboxed on screens that are not 9:16) where ExoPlayer used aspect-fill; the engine loop file never shipped, so only the horn is audible, as before.
* iOS: `ClassicSplashView` (restored old intro) in `SplashIntroView.swift`, chosen in `KHERJAApp.swift` when the style is classic, Reduce Motion is off and the mp4 is in the bundle, else Aqua; horn only if the sound toggle is on (AVAudioPlayer follows the hardware silent switch). `swiftc -parse` clean; NOT VERIFIED on device/simulator.

## 5. Verdict

**Counts** (184 listed files): restored/touched by restoration 21 rows, replaced intentionally 90, superseded 4, no functional effect 69 (the exact class of every file is in section 6).

**Restored (was accidentally lost)**
1. `GET /rides/:rideId/payment` (+ openapi, + 11 contract checks): without it the v5 apps could never confirm a cash ride.
2. Android server-confirmed cash payment + rating (`TripSettlement.kt`, `TripSettlementTest.kt`, wiring, EN/FR/AR messages, already-rated check).
3. `GET /ratings?mine=true` (server + spec + tests).
4. Admin manual confirm refuses refunded/failed payments (ledger integrity).
5. Legacy admin console CSP nonce (also fixes the blank `/admin` fallback page).
6. Authorization matrix suite `test-admin-authz.js`.
7. Same-place booking guard (pickup == destination) on the confirm screen.
8. Driver position on the passenger trip map.
9. Old splash video + horn + logo as a selectable "Classic BUBU video" option on Android and iOS (Aqua default).

**Intentional replacements (owner can veto any)** : blue/burgundy Android screens and `BubuComponents` -> Aqua glass; video splash as DEFAULT -> vector Aqua splash; old launcher icons and iOS app icons -> Aqua icons; single `KHERJA` app/scheme/package -> `dz.bubu.passenger` + `dz.bubu.driver` / schemes `BUBU` + `BUBU Driver`; iOS `EarningsView` -> `DriverEarningsView` (the "all" period tab is gone); remote flat commission settlements and the 6 admin routes -> weekly commission engine; 4-digit parcel PIN -> 6-digit; old Android `Pick place / Driver found / Driver arrival / Trip complete / Ride payment` routes -> phases and screens inside the glass trip flow; media3/ExoPlayer dependency removed (Classic splash uses `VideoView`); individual received-ratings list on profiles not shown (aggregate is).

**Still missing / owner must decide**
1. Phone privacy (rider never sees driver's number and vice-versa): present in the remote, absent in v5 and **conflicts with v5's call buttons**. Decide: keep calls (current) or mask + blank.
2. iOS cash payment still uses `POST /payments` (409 after completion) and a transaction-description search for the driver: adopt `GET /rides/{id}/payment` on iOS (needs Xcode to verify).
3. Classic splash uses `VideoView` (letterboxed when the screen is not 9:16) instead of aspect-fill ExoPlayer; say if you want fill (needs a TextureView/MediaPlayer version or re-adding media3 ~+1.5 MB).
4. Dev DBs created by the `ca43c43` server need the one-line rename of the flat `commission_settlements` table before v5 starts on them.
5. Not testable here: see section 7.

## 6. Every deleted or modified file (184)

Mechanical large diffs, with evidence: `ios/KHERJA/Localizable.xcstrings` (+22,195/-1,867: pretty-printed JSON, old key set is a subset of the new one, 0 keys removed, 2 values changed), the 12 `AppIcon.appiconset/icon-*.png` and the 13 launcher icons (binary replacements by the Aqua icon; old files archived byte-exact, checked with `git hash-object`), `backend/openapi.yaml` (+2,823: new v5 operations; `verify-spec.py` 0 diffs), `android/.../res/values*/strings.xml` (111 added / 70 removed per language: the removed ones are strings of the deleted screens, listed in the rows below). Files marked "(see diff)" do not exist; every row carries a reason.

### Backend (30 files)

| path | st | lines | what changed | affects functionality? | where it lives now / what was restored |
|---|---|---|---|---|---|
| `backend/admin/README.md` | M | +3/-34 | doc | NONE |  |
| `backend/admin/admin.html` | M | +56/-65 | legacy console: remote version (commissions tab, job cancel, ops overview) -> v5-era single file | SUPERSEDED | redesigned /admin (admin-site) has commissions/pricing/finance/rides; legacy page (/admin-legacy) no longer calls the 6 removed admin routes; remote version archived |
| `backend/deploy/deploy.sh` | M | +0/-0 |  | NONE |  |
| `backend/deploy/nginx/kherja.conf` | M | +4/-0 |  | NONE |  |
| `backend/migrations/README.md` | M | +5/-0 |  | NONE |  |
| `backend/migrations/postgres.sql` | M | +69/-1 | PG schema follows db.js (users.role CHECK dropped for staff roles; weekly commission tables; v5 tables) | SUPERSEDED | `commission_settlements` flat remote table replaced by weekly-settlement table of the same name (see risks) |
| `backend/openapi.yaml` | M | +2558/-265 | +2823 lines; adds `getRidePayment`, `ratings mine`; the 7 remote-only operations are not in the spec (6 superseded) | RESTORED / SUPERSEDED | verify-spec.py: 0 diffs (244 ops) |
| `backend/scripts/backup.sh` | M | +0/-0 |  | NONE |  |
| `backend/scripts/migrate-sqlite-to-pg.js` | M | +1/-0 |  | NONE |  |
| `backend/scripts/restore-verify.sh` | M | +0/-0 |  | NONE |  |
| `backend/server/.env.example` | M | +58/-0 | new env vars | NONE |  |
| `backend/server/README.md` | M | +71/-11 | docs | NONE |  |
| `backend/server/db.js` | M | +799/-151 | v5 schema/migrations (weekly commission, mesh, AI, SOS...); drops flat commission_settlements | SUPERSEDED |  |
| `backend/server/legal.js` | M | +56/-1 | export shape | NONE |  |
| `backend/server/maps.js` | M | +2/-0 |  | NONE |  |
| `backend/server/package.json` | M | +1/-1 |  | NONE |  |
| `backend/server/pg-testutil.js` | M | +5/-6 |  | NONE |  |
| `backend/server/pgwire.js` | M | +15/-7 | TLS options | NONE |  |
| `backend/server/server.js` | M | +2510/-392 | v5 (+2510/-392): see backend section | RESTORED / SUPERSEDED | RESTORED: GET /rides/:rideId/payment, GET /ratings?mine=true, legacy-console CSP nonce, refunded/failed payment re-confirm guard. SUPERSEDED: 6 admin routes. NOT restored: phone privacy (owner decision) |
| `backend/server/sms.js` | M | +8/-6 | phone masked in logs | NONE |  |
| `backend/server/test-admin.js` | D | +0/-295 | admin authz matrix, per-driver commission, flat commission settlements, admin job cancel, stats overview, refund/ledger, CSP nonce | SUPERSEDED / RESTORED | authz matrix + CSP nonce + staff privilege checks RESTORED as `test-admin-authz.js`; refunded re-confirm RESTORED in `test-payments.js`; commission/settlement/overview assertions superseded by `test-commission.js`, `test-commission-engine.js` (weekly engine) |
| `backend/server/test-payments.js` | M | +10/-10 | OTP 1234 + refunded re-confirm test added | RESTORED |  |
| `backend/server/test-pg-driver.js` | M | +10/-6 |  | NONE |  |
| `backend/server/test-pricing.js` | M | +20/-20 | pricing v2 (regional) values | SUPERSEDED | removed assertions "parcel price = 300+30/km", "goods fare_dzd=1 ignored" are superseded by test-pricing-v2.js |
| `backend/server/test-providers.js` | M | +3/-3 |  | NONE |  |
| `backend/server/test-push.js` | M | +1/-1 |  | NONE |  |
| `backend/server/test-security.js` | M | +59/-62 |  | NONE | all 144 remote checks still present by name except one renamed (Karim -> Ahmed seed) |
| `backend/server/test-smoke.js` | M | +77/-108 | privacy+rating+payment contract blocks | RESTORED | ride payment, ratings mine=true and non-phone privacy checks RESTORED; 6 phone-blanking checks not restored (owner decision) |
| `backend/server/test-smoke.sh` | M | +8/-8 | seed names | NONE |  |
| `backend/server/verify-spec.py` | M | +6/-0 |  | NONE |  |

### Android — main code (50 files)

| path | st | lines | what changed | affects functionality? | where it lives now / what was restored |
|---|---|---|---|---|---|
| `android/app/src/main/java/dz/kherja/app/KherjaApp.kt` | M | +11/-0 | +11 lines (mesh/AI/capabilities wiring in the container) | NONE | additions only |
| `android/app/src/main/java/dz/kherja/app/MainActivity.kt` | M | +135/-103 | root navigation: intro flow, role gating per flavor, deep links, companion FAB | NONE | splash/intro now `BubuIntroFlow` (Aqua default, optional Classic); deep links kherja://ride\|parcel\|bubu preserved |
| `android/app/src/main/java/dz/kherja/app/data/api/ApiClient.kt` | M | +10/-2 | additions (capabilities/headers) | NONE |  |
| `android/app/src/main/java/dz/kherja/app/data/api/ApiService.kt` | M | +279/-9 | +279 lines new endpoints (AI, mesh, SOS, commission, scheduled, pricing...) and `getRidePayment`, `listRatings(mine)` | RESTORED | `GET rides/{id}/payment` and `ratings?mine=` RESTORED from remote (the rest is v5) |
| `android/app/src/main/java/dz/kherja/app/data/api/AuthService.kt` | M | +21/-9 | PIN/OTP length, tester flow | NONE |  |
| `android/app/src/main/java/dz/kherja/app/data/local/Entities.kt` | M | +22/-0 | new outbox operation types | NONE | additions only |
| `android/app/src/main/java/dz/kherja/app/data/local/KherjaDatabase.kt` | M | +47/-4 | Room migrations v1 -> current | NONE | RoomMigrationTest covers it |
| `android/app/src/main/java/dz/kherja/app/data/model/BookingRules.kt` | D | +0/-35 | pre-request checks: same place, missing coordinates, no/invalid estimate, invalid fare | RESTORED (partly) / REPLACED-INTENTIONAL | same-place guard RESTORED in glass confirm screen (`RideConfirmUiState.sameRoute`, `RecentPlaces.sameAs`, string `rq_same_place`); fare bounds = `FareStepper.isWithinBounds`; "missing coordinates / unknown distance" is now a visible notice (`distanceUnknown`) because v5 allows typed addresses (server prices them) |
| `android/app/src/main/java/dz/kherja/app/data/model/Models.kt` | M | +277/-31 | new models (AI, mesh, SOS, offers, commission) | NONE | additions; `ModelsWireFormatTest` passes |
| `android/app/src/main/java/dz/kherja/app/data/model/PlaceSelection.kt` | D | +0/-54 | pure rules of the old pickup/destination picker (typed place 3..500 chars, saved place, GPS place, same place) | REPLACED-INTENTIONAL | `ui/screens/passenger/glass/PlaceFields.kt` + `PlaceSearch.kt` + `RideMemory.kt` (RecentPlaces); 500-char limit is enforced by the server (`address_text`) |
| `android/app/src/main/java/dz/kherja/app/data/model/RideStage.kt` | D | +0/-50 | server status -> passenger stage + driver detail reduction | REPLACED-INTENTIONAL | `TripLogic.phaseOf` / `TripLogic.driverInfo` (`PassengerGlassUtils.kt`), covered by `PassengerGlassLogicTest` |
| `android/app/src/main/java/dz/kherja/app/data/model/TripSummary.kt` | D | +0/-19 | completion summary values (fare, measured distance only, completed time) | REPLACED-INTENTIONAL | `RideCompletedContent` / receipt screen (`RideGlass.kt`) show fare, distance (only when known), receipt |
| `android/app/src/main/java/dz/kherja/app/data/repository/DriverRepository.kt` | M | +30/-131 | old driver queue/accept/trip logic (-131) | REPLACED-INTENTIONAL | `DriverWorkRepository.kt` (accept/decline/trip status/earnings) behind `DriverGlassViewModel` |
| `android/app/src/main/java/dz/kherja/app/data/repository/GoodsRepository.kt` | M | +23/-3 | 4-digit -> 6-digit PIN contract, estimate | NONE |  |
| `android/app/src/main/java/dz/kherja/app/data/repository/ParcelRepository.kt` | M | +14/-4 | PIN contract | NONE |  |
| `android/app/src/main/java/dz/kherja/app/data/repository/RideRepository.kt` | M | +141/-56 | settlement wiring + v5 additions | RESTORED | cash payment now looks up/creates via GET /rides/{id}/payment; rating uses TripSettlement (server-confirmed) |
| `android/app/src/main/java/dz/kherja/app/data/repository/TripSettlement.kt` | D | +0/-208 | cash-payment + rating settlement: success only from a server answer | RESTORED | RESTORED to `data/repository/TripSettlement.kt` (byte-identical) and wired in `RideRepository` / `PassengerViewModel`; test `TripSettlementTest.kt` restored |
| `android/app/src/main/java/dz/kherja/app/data/sync/OfflineSyncService.kt` | M | +24/-4 | backoff, outbox rules | NONE | `SyncBackoffTest` |
| `android/app/src/main/java/dz/kherja/app/ui/navigation/KherjaNav.kt` | M | +62/-20 | +62/-20: many new routes; removed routes DRIVER_FOUND, DRIVER_ARRIVAL, PICK_PLACE, RIDE_PAYMENT, TRIP_COMPLETE | REPLACED-INTENTIONAL | phases inside ActiveTrip, RIDE_PICKUP/DESTINATION, RIDE_RATING, RIDE_RECEIPT (all old features reachable) |
| `android/app/src/main/java/dz/kherja/app/ui/screens/auth/AuthFlow.kt` | D | +0/-337 | old phone/OTP/profile screens | REPLACED-INTENTIONAL | `OnboardingAuthGlass.kt` + `OnboardingAuthWiring.kt` (phone, OTP, register, role) ; AuthViewModel unchanged in behaviour |
| `android/app/src/main/java/dz/kherja/app/ui/screens/driver/DriverFlow.kt` | M | +19/-993 | old driver dashboard/requests/active trip/earnings/profile (-993) | REPLACED-INTENTIONAL | `ui/screens/driver/glass/*` (Dashboard, Requests, Trip, Earnings, Commission, Account, Onboarding, Scheduled) |
| `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/DriverMatchScreens.kt` | D | +0/-428 | Driver Found, Driver Arrival, assigned-ride screen, stale-ride banner, driver location card, cancel with queued note | REPLACED-INTENTIONAL / RESTORED | `ActiveTripScreenGlass` phases FOUND/APPROACHING/ARRIVED (`RideGlass.kt`); driver location on the live map RESTORED (`liveMap` in `RideGlassWiring.kt`); cancel flow = `CancelRideScreenGlass` |
| `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/GoodsDeliveryScreens.kt` | D | +0/-347 | goods delivery booking screen | REPLACED-INTENTIONAL | `DeliveryGlass.kt` + `DeliveryGlassWiring.kt` (goods + food), GoodsViewModel |
| `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/LocationPickerScreen.kt` | D | +0/-300 | pickup/destination picker with saved places, GPS, swap | REPLACED-INTENTIONAL | `PlaceField`/`SavedPlaceChips` (`PlaceFields.kt`), routes RIDE_PICKUP / RIDE_DESTINATION, home quick places (`PassengerHomeGlass.kt`) |
| `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/NegotiationScreens.kt` | D | +0/-312 | proposed price + driver offers list + finding-driver screen | REPLACED-INTENTIONAL | Stitch offers/negotiation screens (`PassengerFeatures.kt`, `OfferMapping`, multi-driver threads), `NegotiationViewModel`; `test-negotiation.js` passes |
| `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/OfflineScreens.kt` | D | +0/-294 | BUBU Offline SMS request screen | REPLACED-INTENTIONAL | `ChatOfflineGlass.kt` (offline request + SMS fallback) + mesh screens; OfflineViewModel |
| `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/ParcelScreens.kt` | D | +0/-424 | parcel booking + tracking | REPLACED-INTENTIONAL | `ParcelGlass.kt` + `ParcelGlassWiring.kt` |
| `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/PassengerFlow.kt` | D | +0/-1306 | home, book ride, finding driver, active trip, my rides, activity, profile | REPLACED-INTENTIONAL | `PassengerGlassFlow.kt`, `PassengerHomeGlass.kt`, `RideRequest*`, `RideGlass.kt`, `AccountGlass.kt` |
| `android/app/src/main/java/dz/kherja/app/ui/screens/passenger/TripEndScreens.kt` | D | +0/-366 | trip completion, ride payment, rating screens | REPLACED-INTENTIONAL / RESTORED | `RideCompletedContent`, `RideRatingContent`, `RideReceiptContent` (`RideGlass.kt`); the LOGIC (server-confirmed payment/rating) was lost and is RESTORED, see TripSettlement |
| `android/app/src/main/java/dz/kherja/app/ui/screens/shared/BubuChatScreen.kt` | M | +116/-260 | old chat UI (-260) | REPLACED-INTENTIONAL | `AiChatScreen.kt` + BubuChatViewModel (rule chat kept for non-AI path) |
| `android/app/src/main/java/dz/kherja/app/ui/screens/shared/SplashIntroScreen.kt` | M | +4/-200 | old ExoPlayer video splash (-200) | RESTORED | file is a thin entry to the Aqua splash; the old video+horn are RESTORED as the selectable Classic splash (`ClassicSplash.kt`) |
| `android/app/src/main/java/dz/kherja/app/ui/shared/BubuCompanion.kt` | M | +37/-75 | old companion bubble | REPLACED-INTENTIONAL | glass companion; BUBU on/off + animation toggles kept in Settings |
| `android/app/src/main/java/dz/kherja/app/ui/shared/Common.kt` | M | +57/-13 | map, helpers | NONE | `KherjaMap` keeps driver/pickup/dropoff markers |
| `android/app/src/main/java/dz/kherja/app/ui/shared/LegalScreens.kt` | M | +8/-62 | old legal viewer | REPLACED-INTENTIONAL | same content/ViewModel, glass styling; consent screens added |
| `android/app/src/main/java/dz/kherja/app/ui/shared/MotoEngineSound.kt` | D | +0/-67 | MediaPlayer wrapper: horn (and optional engine loop) for the old video splash | RESTORED | RESTORED byte-identical to `ui/shared/MotoEngineSound.kt`; used by the selectable Classic splash (`ClassicSplash.kt`) |
| `android/app/src/main/java/dz/kherja/app/ui/shared/OfflineBanner.kt` | M | +10/-106 | banner + PendingSyncList | REPLACED-INTENTIONAL | `OfflineStrip` + `SyncListScreen` route SYNC_LIST |
| `android/app/src/main/java/dz/kherja/app/ui/shared/SavedPlacesScreen.kt` | M | +4/-146 | old saved places list/form | REPLACED-INTENTIONAL | `SavedPlacesGlass`/account glass (same ViewModel) |
| `android/app/src/main/java/dz/kherja/app/ui/shared/SettingsScreens.kt` | M | +7/-663 | old settings/support/notifications/sync (-663) | REPLACED-INTENTIONAL | `AccountGlass.kt` + `AccountGlassWiring.kt` (settings, language, notifications, support, delete account, sync) |
| `android/app/src/main/java/dz/kherja/app/ui/theme/BubuComponents.kt` | D | +0/-455 | old blue/burgundy component layer (glass card, vehicle card, loading/empty/error states, press scale, haptics, fare bar) | REPLACED-INTENTIONAL | `ui/glass/*` (BubuGlass, BubuStates, BubuForms, BubuMotionKit incl. reduced-motion, press feedback) |
| `android/app/src/main/java/dz/kherja/app/ui/theme/KherjaDesign.kt` | M | +197/-31 | old palette/components | REPLACED-INTENTIONAL | Aqua tokens in `ui/glass/BubuTokens.kt`; legacy file kept for compatibility |
| `android/app/src/main/java/dz/kherja/app/ui/theme/Theme.kt` | M | +37/-49 | old theme | REPLACED-INTENTIONAL | `BubuTheme` |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/AuthViewModel.kt` | M | +59/-7 | PIN/OTP/tester | NONE |  |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/DriverViewModel.kt` | M | +258/-73 | old driver VM (+258/-73) | REPLACED-INTENTIONAL | `DriverGlassViewModel`; ratings-received list not shown in glass profile (aggregate only) |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/GoodsViewModel.kt` | M | +29/-5 |  | NONE |  |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/NegotiationViewModel.kt` | M | +39/-5 | multi-driver threads | NONE |  |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/OfflineViewModel.kt` | M | +6/-6 |  | NONE |  |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/ParcelViewModel.kt` | M | +57/-8 |  | NONE |  |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/PassengerViewModel.kt` | M | +192/-247 | booking VM rewrite; selectPlace/swapPlaces/currentLocationPlace/clearEstimates/refreshCurrentRide removed | RESTORED / REPLACED-INTENTIONAL | place picking now in glass wiring; payment/rating logic RESTORED (server-confirmed, paymentError, alreadyRated) |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/SavedPlacesViewModel.kt` | M | +10/-3 |  | NONE |  |
| `android/app/src/main/java/dz/kherja/app/ui/viewmodel/SettingsViewModel.kt` | M | +8/-2 | + Splash style/sound prefs | RESTORED | selectable Classic splash |

### Android — resources, build, tests (35 files)

| path | st | lines | what changed | affects functionality? | where it lives now / what was restored |
|---|---|---|---|---|---|
| `android/RELEASE.md` | M | +7/-0 | release guide: two apps, keystore.properties signing | NONE | documentation |
| `android/app/build.gradle.kts` | M | +130/-52 | flavors passenger/driver (dz.bubu.passenger/driver), signing per flavor, Paparazzi/mockito/sqlite-jdbc test deps, Room schema export, media3 REMOVED | REPLACED-INTENTIONAL | media3 (ExoPlayer) was only used by the old video splash; Classic splash now uses the platform VideoView (no dependency) |
| `android/app/src/main/AndroidManifest.xml` | M | +33/-7 | adds BLUETOOTH*, FOREGROUND_SERVICE(_CONNECTED_DEVICE), BLE feature, MeshRelayService, per-app language service, localeConfig; removed nothing | NONE | all old permissions/features/services/deep link (`kherja://`) preserved; verified by diff (see Android section) |
| `android/app/src/main/res/drawable/bubu.png` | D | bin | old BUBU art | REPLACED-INTENTIONAL | Aqua art/illustrations (`drawable-nodpi`, `ui/glass/BubuArt.kt`); archived |
| `android/app/src/main/res/drawable/bubu_hero.png` | D | bin | old BUBU hero art | REPLACED-INTENTIONAL | Aqua illustrations; archived |
| `android/app/src/main/res/drawable/bubu_light_blue.png` | D | bin | old BUBU art | REPLACED-INTENTIONAL | Aqua illustrations; archived |
| `android/app/src/main/res/drawable/bubu_logo_bu.png` | D | bin | old BU logo (used by old splash/auth) | RESTORED | RESTORED to `res/drawable/bubu_logo_bu.png` (the Classic splash shows it for 1.5 s as before) |
| `android/app/src/main/res/drawable/bubu_shades.png` | D | bin | old BUBU art | REPLACED-INTENTIONAL | Aqua illustrations; archived |
| `android/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | D | +0/-9 | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | D | +0/-8 | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-hdpi/ic_launcher.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-hdpi/ic_launcher_round.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-mdpi/ic_launcher.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-mdpi/ic_launcher_round.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-xhdpi/ic_launcher.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-xhdpi/ic_launcher_round.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-xxhdpi/ic_launcher.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-xxhdpi/ic_launcher_round.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png` | D | bin | old launcher icon (blue BUBU) | REPLACED-INTENTIONAL | per-flavor Aqua adaptive icons in `src/passenger/res/mipmap-anydpi-v26` and `src/driver/res/mipmap-anydpi-v26` (owner requirement c); archived |
| `android/app/src/main/res/raw/bubu_splash_scare_final.mp4` | D | bin | old 10 s video splash | RESTORED | RESTORED to `res/raw/` as the SELECTABLE Classic splash (Settings > Splash style); Aqua remains default. APK +4.14 MB |
| `android/app/src/main/res/raw/moto_horn.mp3` | D | bin | old splash horn | RESTORED | RESTORED to `res/raw/` (24 KB), played by `MotoEngineSound` with the Classic splash |
| `android/app/src/main/res/values-ar/strings.xml` | M | +111/-70 | strings: 111 added / 70 removed | REPLACED-INTENTIONAL | removed = strings of the deleted screens (picker_*, match_*, complete_*, payment_*, booking_error_*); 5 values changed (OTP wording 4->6 digits etc.); no live string missing (build resolves R) |
| `android/app/src/main/res/values-fr/strings.xml` | M | +111/-70 | same as ar | REPLACED-INTENTIONAL | same |
| `android/app/src/main/res/values/colors.xml` | M | +9/-10 | blue/burgundy -> Aqua | REPLACED-INTENTIONAL | intentional redesign |
| `android/app/src/main/res/values/strings.xml` | M | +111/-70 | same as ar | REPLACED-INTENTIONAL | same |
| `android/app/src/main/res/values/themes.xml` | M | +14/-5 | theme parents | REPLACED-INTENTIONAL | intentional redesign |
| `android/app/src/test/java/dz/kherja/app/BookingRulesTest.kt` | D | +0/-49 | tests of BookingRules | REPLACED-INTENTIONAL | BookingRules not restored 1:1; same-place rule is covered by `RideRequestLogicTest.samePlaceByCoordinatesOrByTextWhenThereAreNone`; archived |
| `android/app/src/test/java/dz/kherja/app/ModelsWireFormatTest.kt` | M | +4/-5 | test adapted to new models | NONE | passes |
| `android/app/src/test/java/dz/kherja/app/PlaceSelectionTest.kt` | D | +0/-58 | tests of PlaceSelection | REPLACED-INTENTIONAL | `RideRequestLogicTest` (RecentPlaces, address field); archived |
| `android/app/src/test/java/dz/kherja/app/RideStageTest.kt` | D | +0/-67 | tests of rideStage() | REPLACED-INTENTIONAL | `PassengerGlassLogicTest` (TripLogic); archived |
| `android/app/src/test/java/dz/kherja/app/TripSettlementTest.kt` | D | +0/-314 | tests of TripSettlement | RESTORED | RESTORED (byte-identical) in `src/test/java/dz/kherja/app/TripSettlementTest.kt` |
| `android/app/src/test/java/dz/kherja/app/TripSummaryTest.kt` | D | +0/-35 | tests of tripSummary() | REPLACED-INTENTIONAL | summary logic is presentation-only in glass; archived |
| `android/build.gradle.kts` | M | +7/-0 | Paparazzi plugin | NONE |  |

### iOS (68 files)

| path | st | lines | what changed | affects functionality? | where it lives now / what was restored |
|---|---|---|---|---|---|
| `ios/Assets.xcassets/AppIcon.appiconset/icon-1024.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-120.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-152.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-167.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-180.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-20.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-29.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-40.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-58.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-60.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-80.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/Assets.xcassets/AppIcon.appiconset/icon-87.png` | M | bin | Aqua app icon | REPLACED-INTENTIONAL | new Aqua icon (owner requirement); old icons archived |
| `ios/ExportOptions.plist` | M | +3/-1 | comment: passenger target dz.bubu.passenger | NONE |  |
| `ios/KHERJA.xcodeproj/project.pbxproj` | M | +786/-75 | two targets BUBU / BUBU Driver, bundle ids, fonts, mesh/AI/safety sources | REPLACED-INTENTIONAL | scheme KHERJA replaced by BUBU + BUBU Driver |
| `ios/KHERJA.xcodeproj/xcshareddata/xcschemes/KHERJA.xcscheme` | D | +0/-23 | shared scheme `KHERJA` (single target) added for Bitrise | REPLACED-INTENTIONAL | two targets => schemes `BUBU` and `BUBU Driver` (`xcshareddata/xcschemes/*.xcscheme`); `bitrise-ios.yml` builds scheme `BUBU` |
| `ios/KHERJA/Info.plist` | M | +38/-1 | + speech/mic (AI), Bluetooth + UIBackgroundModes bluetooth-central/peripheral, UIAppFonts; location text reworded; CFBundleURLTypes/permissions preserved | NONE | strict superset of the remote plist |
| `ios/KHERJA/KHERJAApp.swift` | M | +56/-5 | root: intro, driver/passenger flavors, AI FAB, consent, splash choice | RESTORED | selectable Classic splash wiring |
| `ios/KHERJA/Localizable.xcstrings` | M | +22195/-1867 | +22195/-1867 lines: 924 keys added, 0 removed, 2 values changed (OTP 4->6 digits); reformatting | NONE | checked by script: keys(old) subset of keys(new) |
| `ios/KHERJA/Models/Negotiation.swift` | M | +52/-0 | additions: new fields | NONE |  |
| `ios/KHERJA/Models/Notification.swift` | M | +26/-0 | additions: new fields | NONE |  |
| `ios/KHERJA/Models/Parcel.swift` | M | +9/-1 | additions: new fields | NONE |  |
| `ios/KHERJA/Models/Ride.swift` | M | +6/-2 | additions: new fields | NONE |  |
| `ios/KHERJA/Models/User.swift` | M | +30/-3 | additions: new fields | NONE |  |
| `ios/KHERJA/Models/Vehicle.swift` | M | +5/-1 | additions: new fields | NONE |  |
| `ios/KHERJA/Repositories/DriverRepository.swift` | M | +9/-4 | additions | NONE |  |
| `ios/KHERJA/Repositories/ParcelRepository.swift` | M | +6/-5 | additions | NONE |  |
| `ios/KHERJA/Repositories/RideRepository.swift` | M | +16/-7 | additions | NONE |  |
| `ios/KHERJA/Services/APIClient.swift` | M | +305/-22 | additions (new endpoints, deep links) | NONE |  |
| `ios/KHERJA/Services/AuthService.swift` | M | +9/-4 | additions (new endpoints, deep links) | NONE |  |
| `ios/KHERJA/Services/DeepLink.swift` | M | +18/-1 | additions (new endpoints, deep links) | NONE |  |
| `ios/KHERJA/Services/KeychainStore.swift` | M | +1/-1 | additions (new endpoints, deep links) | NONE |  |
| `ios/KHERJA/Utilities/MotoEngineSound.swift` | M | +10/-9 | comment text only | NONE | kept; used by Classic splash |
| `ios/KHERJA/ViewModels/AccountViewModel.swift` | M | +1/-1 | additions: capability/AI/mesh/SOS wiring | NONE |  |
| `ios/KHERJA/ViewModels/AuthViewModel.swift` | M | +40/-10 | additions: capability/AI/mesh/SOS wiring | NONE |  |
| `ios/KHERJA/ViewModels/BubuChatViewModel.swift` | M | +1/-1 | additions: capability/AI/mesh/SOS wiring | NONE |  |
| `ios/KHERJA/ViewModels/DriverViewModel.swift` | M | +250/-5 | additions: capability/AI/mesh/SOS wiring | NONE |  |
| `ios/KHERJA/ViewModels/GoodsDeliveryViewModel.swift` | M | +5/-3 | additions: capability/AI/mesh/SOS wiring | NONE |  |
| `ios/KHERJA/ViewModels/ParcelViewModel.swift` | M | +9/-1 | additions: capability/AI/mesh/SOS wiring | NONE |  |
| `ios/KHERJA/ViewModels/PassengerViewModel.swift` | M | +99/-10 | additions: capability/AI/mesh/SOS wiring | NONE |  |
| `ios/KHERJA/ViewModels/SettingsViewModel.swift` | M | +3/-0 | additions: capability/AI/mesh/SOS wiring | NONE |  |
| `ios/KHERJA/Views/Auth/AuthFlowView.swift` | M | +283/-69 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Auth/DriverRegisterView.swift` | M | +78/-54 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Driver/DriverDashboardView.swift` | M | +358/-96 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Driver/DriverDocumentsView.swift` | M | +179/-48 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Driver/DriverRequestsView.swift` | M | +861/-134 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Driver/EarningsView.swift` | D | +0/-68 | driver earnings (today/week/month/all), gross/commission/net, online hours, trip list, link to withdrawals | REPLACED-INTENTIONAL | `DriverEarningsView.swift` (today/week/month, trips, online hours, commission rate/dashboard, withdrawal route). The "all" period tab is not offered any more (owner may veto) |
| `ios/KHERJA/Views/Driver/WithdrawalView.swift` | M | +52/-48 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/ActiveTripView.swift` | M | +264/-85 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/BookRideView.swift` | M | +509/-109 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/FindingDriverView.swift` | M | +258/-91 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/GoodsDeliveryView.swift` | M | +279/-81 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/MyRidesView.swift` | M | +168/-102 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/NegotiationView.swift` | M | +325/-72 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/OfflineRequestView.swift` | M | +74/-92 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/ParcelBookingView.swift` | M | +350/-96 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Passenger/PassengerHomeView.swift` | M | +288/-98 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/BUBUCompanionView.swift` | M | +1/-1 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/BubuChatView.swift` | M | +61/-51 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/DeleteAccountView.swift` | M | +23/-48 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/LegalViews.swift` | M | +20/-31 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/OfflineBanner.swift` | M | +40/-28 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/ReceiptView.swift` | M | +75/-43 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/SafetyViews.swift` | M | +17/-29 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/SavedPlacesView.swift` | M | +63/-55 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/SettingsView.swift` | M | +78/-48 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/KHERJA/Views/Shared/SplashIntroView.swift` | M | +172/-70 | video intro replaced by Aqua splash | RESTORED | old video intro restored as `ClassicSplashView` (selectable) |
| `ios/KHERJA/Views/Shared/SupportViews.swift` | M | +165/-75 | screen restyled to Aqua glass / new flows (no feature removal found: diff additions >> deletions) | REPLACED-INTENTIONAL | same screen + ViewModel |
| `ios/scripts/verify-project.py` | M | +151/-56 | checks for two targets/icons/mp4 | NONE | passes |

### Other (1 files)

| path | st | lines | what changed | affects functionality? | where it lives now / what was restored |
|---|---|---|---|---|---|
| `bitrise.yml` | M | +31/-1 | adds Paparazzi record step | NONE |  |

## 7. Verification (real results, this session)

Backend (Node 24, scratch SQLite DBs, own ports, `DEMO_OTP=true`; shared-server suites each on a fresh server+DB):

| Suite | Result |
|---|---|
| test-smoke (182 checks, incl. the 11 ride-payment contract checks, 3 `mine=true`, 8 trip-rating, privacy that still holds) | 182/182 |
| test-admin-authz (new) | 11/11 (SQLite) and 11/11 (Postgres 16) |
| test-payments (incl. new refunded re-confirm) | 25/25 |
| test-security / security-v3 | 171/171, 52/52 |
| test-pricing, pricing-v2, providers, push, storage | 57, 42, 37, 43, 51 passed, 0 failed |
| test-ai-booking/conversation/night/notifications/routine/security | 39, 37, 36, 29, 34, 34 passed |
| test-capabilities, offline, tester | 11, 18, 46 |
| test-commission-engine, commission (HTTP) | 46, 65 |
| test-gender, legal, mesh, negotiation, pin, requests-v3, sos | 50, 44, 34, 33, 47, 30, 37 |
| test-migration-preservation, migration-crash, app-split-identity (fixture `pre-redesign-2026-12-02.db` copies) | 164, 386, 12 |
| test-pg-driver / test-pg-schema on scratch Postgres 16 (`127.0.0.1:55432`, role `postgres`, trust) | 49/49, 33/33 |
| Same suites on Postgres 16 (`BUBU_TEST_PG_URL`): admin-authz 11, ai-booking 39, ai-conversation 37, ai-night 36, ai-notifications 29, ai-routine 34, ai-security 34, capabilities 11, offline 18, security-v3 54, tester 46 | all passed, 0 failed |
| verify-spec.py | 0 diffs (244 operations) |
| validate_render_blueprint.py | 49 passed, 0 warnings, 0 failed |

Admin end-to-end (Playwright, each on a fresh scratch DB; scripts run from a scratch copy so tracked `design/evidence` files were not rewritten): admin_e2e 16/16, admin_v2_e2e 23/23, admin_v3_e2e 16/16, admin_commission_lifecycle 11/11. (A first admin_e2e run without the demo seed failed 4 steps with "run seed_demo_data.js": my runner error, not a product failure.)

Android (AGP/Gradle as in the repo, via the flock wrapper): `testPassengerDebugUnitTest` and `testDriverDebugUnitTest`: 435 tests each, 0 failures, 0 errors, 1 skipped (includes `TripSettlementTest`, `SplashStyleTest`, the Paparazzi renders incl. the new Settings "Splash style" shots `settingsClassicSplash` in EN/FR/AR, recorded into `src/test/snapshots/images`; the existing settings goldens en/fr/ar/font13/s_p62 were re-recorded because the Settings screen gained the Splash style section; the page is cropped at the device height so the classic card is only partly visible); `assemblePassengerDebug` and `assembleDriverDebug` both succeed (47.59 MB each debug APK). Merged manifests of both flavors keep INTERNET, ACCESS_NETWORK_STATE, FINE/COARSE_LOCATION, POST_NOTIFICATIONS, READ_MEDIA_IMAGES, the GPS feature and the `kherja://` scheme; they add BLE/foreground-service/boot/wake permissions; the passenger app additionally has RECORD_AUDIO + microphone feature (BUBU AI voice), the driver app has no microphone.

iOS (Linux only): `ios/LinuxTests/run.sh` 345 passed / 0 failed; `scripts/verify-project.py` ALL CHECKS PASS; `design/tools/check_ios_assets.py` PASS; `swiftc -parse` on all 120 Swift files: 0 failures; `design/tools/check_strings.py`: ar/fr/en 2088 keys each, 0 missing.

### What could NOT be tested
* Any native iOS build, Xcode project load, simulator or device run (the Classic splash, Settings option, AVPlayer/AVAudioPlayer behaviour, silent switch).
* Any real Android device or emulator: the Classic splash `VideoView` playback, horn through `MediaPlayer`, silent-mode detection, immersive mode, aspect handling on real screens, deep links, BLE mesh, foreground service.
* Push notifications (FCM/APNs real delivery; only the fake-provider tests ran), real Supabase (only a local Postgres 16), real Gemini (only the deterministic double), real SMS/payment/maps providers, TLS-to-Postgres checks, release signing, Play/App Store builds.
* The new `GET /rides/:rideId/payment` against the Android app end to end (server contract and the Kotlin settlement logic are tested separately; no emulator run of the full pay-and-rate flow).
