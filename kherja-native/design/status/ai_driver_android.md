# BUBU AI phase — Android DRIVER (night dispatch + notifications)

Identity: Aqua Splash only. The driver app has NO AI chat in this phase. Contract: `design/AI_CONTRACT_V1.md` §7, §8.

## Built
* **Tomorrow's rides / My accepted rides** (`ui/screens/driver/glass/DriverScheduledGlass.kt`, state machine `ScheduledDriverState.kt`, VM `ScheduledDriverViewModel.kt`, data `data/model/ScheduledDriverModels.kt` + `data/repository/ScheduledDriverRepository.kt`, 7 endpoints appended to `ApiService`).
  Proposals: time, pickup, destination, distance, vehicle, server fare labelled "Expected fare per BUBU data" + "An estimate, not a guaranteed total"; accept one (`POST .../{id}/accept`), select a non-overlapping set and accept all-or-nothing (`accept-bundle`, `allow_partial=false`), decline.
  Accepted: programme summary, "I'm ready" (`.../ready`), cancel with a confirm sheet (passenger is notified, replacement searched, not guaranteed).
* **Atomic results**: a ride moves to "accepted" ONLY from a 200 with `confirmed_by_backend:true` and the ride in `accepted`. 409 `SCHEDULED_RIDE_TAKEN` / `SCHEDULE_CONFLICT` / `PROPOSAL_NOT_AVAILABLE`, 403 `COMMISSION_OVERDUE`, 404, lost reply, offline each show a plain message ("Nothing was assigned"; lost reply says check My accepted rides). `details.rejected[]` is shown per ride (time, route, reason). Both lists are re-read after every write.
* **Notifications**: driver route `gd_notifs` (replaces the bell target inside the driver app) lists notifications (title/body are localized by the server per `users.language`), tapping or "View" deep-links: tomorrow rides / direct request / replacement needed / proposal lost -> proposals tab; programme accepted / reminder / ready-check / passenger cancelled / rescheduled / assignment lost -> accepted tab. A notification never accepts anything. Home shows a "Tomorrow's rides" banner.
* **FCM**: the app has no FCM action buttons and does not override `onMessageReceived` (system displays the push). No action was added; the only "action" is the in-app View. Tapping a system push just opens the app (no intent-extra routing was added).
* **Capability**: `GET /config/capabilities` `night_dispatch:false` hides the Home banner, the notification deep links and the screen (route pops). Absent flag = shown (existing Capabilities rule).
* Skeleton + `bubuDeblur`, `BubuEnterItem` stagger, `BubuSheetSlideUp` for the cancel sheet; buttons >= 48 dp (primary 56); strings EN/FR/AR `driver_scheduled_strings.xml` (59 keys, generator `design/tools/gen_sched_strings.py`).

## Tests
`ScheduledDriverLogicTest` (accept confirmed-only, taken, bundle conflict lines, 200-without-confirmation, error mapping, overlap selection, ready/cancel, notification routing + decode of every driver type, summary). Paparazzi `DriverScheduledScreenshotTest` (EN, FR, AR RTL, EN+AR at fontScale 1.3 on proposals and accepted list).

## Shared edits (additive; also in ai_android_requests.md)
`ApiService.kt` (7 methods at end), `DriverGlassFlow.kt`/`DriverDashboardGlass.kt` (driver-owned). `NotificationType` already had all driver types (added by the passenger side).

## NOT verified
No device, no real FCM/push, no live backend (server half is covered by backend tests with a Gemini double only). Retrofit wiring, idempotency header, Arabic copy quality (assistant-written, no native review), real travel-time conflicts (server decides), TalkBack, motion feel on device.
