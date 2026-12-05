# BUBU Driver (Android) — use-it-like-a-user audit, 2026-12-04

Scope: every driver flow, read from code + exercised where possible. **No device or emulator was available.** What was actually run:

* **Scripted API replay** against a local backend (`PORT=18431 DEMO_OTP=true KHERJA_DB=<scratch> node backend/server/server.js`, own port, own DB, stopped afterwards). The script replays the calls the app makes, in the order the app makes them (`driver_flow_probe.js`, output quoted below). This verified server behaviour, not the Compose UI.
* **JVM renders** (Paparazzi): EN / FR / AR (RTL) / font scale 1.3 of every changed screen, viewed by me.
* **Unit tests** for every new rule.
* Not exercised: the Compose UI against the live backend, location permission dialog, system picker/camera, Keystore signing, process death. Those are "code-read only".

Taps = taps from the Home screen (or from the stated start) to the goal, counting every tap the driver must make, system dialogs excluded. "Screens" = distinct screens shown.

## 1. Before / after tap counts

| Flow (start -> goal) | Before | After | What changed |
|---|---|---|---|
| **Returning registered driver signs in -> dashboard** | **blocked**: Welcome (Continue) -> Registration form (4 fields, Save) -> server 409 -> 15 s spinner -> generic error; the back stack was already popped, so no way forward | **0 taps** (one account check, ~1 s, then Home) | `DriverRoleScreenGlass` asks `GET /drivers/me` first; 409 on register is treated as "already registered" |
| Go online | 1 tap (permission dialog first time). **Offline: showed "online" while the server did not know** | 1 tap. Offline: refused with a clear message | `reportOnlineNeedsNetwork` |
| **Accept a ride** (offer the passenger's fare) | 3 taps / 3 screens: Requests tile -> row -> "Offer 620 DZD" | **2 taps / 2 screens**: Requests tile (or the "Requests waiting" banner) -> **Accept** on the row | one-tap Accept on the list row; the detail screen is still there for "propose a different price" |
| Propose a different price | 4 taps: tile -> row -> "Propose Different Price" -> Send | 4 taps (unchanged) | the stepper chips are now 48 dp |
| **Passenger confirms me -> trip open** | +1 tap ("Continue" on the Accepted screen) | **0 taps**: opens the trip automatically (also from the list: "Active job - Resume" banner; polled on Home/queue) | auto-continue |
| **Ride, start of offer -> back on Home** | 9 taps: tile, row, Offer, Continue, Arrived, Start, Complete, Confirm, Back home | **7 taps**: tile, Accept, Arrived, Start, Complete, Confirm, Back home | -2 (Offer screen skipped, Continue skipped) |
| Arrived -> Start -> Complete | 3 primary taps + 1 confirm | 3 + 1 (kept on purpose: Complete cannot be undone) | one primary button per stage, 56 dp, step indicator, Navigate button |
| **Food order, accept -> delivered -> Home** (online PIN) | 16 taps: tile, row, Accept, Continue, Preparing, Ready, Picked up, Enter PIN, 6 digits, Verify, Home | **13 taps**: tile, row, Accept, **Picked up** (walks preparing -> ready -> picked_up itself), Enter PIN, 6 digits, Verify, Home | -3 |
| **Parcel**, same | 16 taps (picked_up, in_transit, out_for_delivery taps) | **13 taps** (one "Picked up" tap walks every server step) | -3 |
| **Goods**, same | 15 taps | **13 taps** | -2 |
| Delivery PIN, **6-digit PIN** | **impossible**: the screen showed 4 boxes because the server omits `pin_length` | works: 6 boxes, 4 (legacy) or 6 digits accepted | `PinLogic.isCompleteFlexible` |
| Offline PIN confirmation | unchanged (Confirm offline -> "waiting for sync") | unchanged | |
| Pay overdue commission (from the Home banner) | 7-8 taps: Pay now, Settle, Next, Attach proof (+picker), Submit, Done | 7-8 taps when 2+ methods are enabled; **5-6 taps when exactly one method is enabled** (method screen skipped) | explanation added (why blocked + 3 numbered steps) |
| Earnings (this week) | 1 tap (tab) | 1 tap; **a driver with only cash rides saw "0 DZD"** -> now sums the trips and labels the commission as an estimate | `EarningsLogic` |
| History | 1 tap (tab) | 1 tap | |
| SOS from the trip | 1 tap (chip) -> shared SOS screen | unchanged (shared screen not re-audited) | |
| Mesh entry | 2 taps: Profile -> Offline Mesh | unchanged | |
| Profile / vehicle / documents | 2 taps | 2 taps; the documents screen now has a back arrow (it was a dead end while "under review") | |
| Resume an active parcel/goods job after the app was killed | **lost** (no server endpoint; PIN screen unreachable) | 1 tap ("Resume" banner on Home) | `ActiveJobStore` |

## 2. Problems found (and what was done)

### Blocking / wrong
1. **Returning driver forced through registration** (above). Fixed in `DriverGlassOnboardingWiring.kt` + `DriverViewModel.checkAccount/register`. Server evidence: `A4 SECOND register -> 409 "Driver profile already exists"`.
2. **6-digit PIN cannot be typed.** Server evidence: `D3 driver GET parcel exposes pin? []` (no `pin_length`), app default = 4 boxes. Fixed client side; backend request #1 in driver_requests.md.
3. **Courier choice ignored.** The Welcome screen's "Courier" role was never sent (`RegisterDriverRequest` had no `role`), so a courier was registered as a driver. Now sent (`role: "courier"`; server evidence: courier queue has no rides). `RegisterDriverRequest.role` added to Models.kt (additive, non-null default so it is never serialised as `null`).
4. **Request countdown was 18 s, the server's window is 120 s.** Server evidence: `B1 ... expires_in_s=120`. The ring showed e.g. "117" in a ring scaled for 18. Replaced by "Time left 1:52" + a bar scaled to 120 s (calm -> warning under 60 s -> danger under 20 s; the number is always shown, never colour alone).
5. **Earnings showed 0 for cash rides** (`B10 gross=0 net=0 trips=1`). Client reconcile + backend request #2.
6. **Active parcel/goods/food job lost on app restart**; no PIN screen reachable. `ActiveJobStore` + `restoreActiveJob` (backend request #3).
7. **"Online" while offline**: toggle queued the change and flipped the UI. Now refused with a message.

### Confusing / duplicated / dead ends
8. Home "map" card and the whole "driver map" screen were a drawn pseudo-map with no data behind them and a second Go-Online button: removed (zone card with city + status instead; `DriverMapContent` deleted).
9. A driver sitting on Home never saw a new request unless they opened the list: Home now polls the queue every 5 s while online and shows "Requests waiting: N - View".
10. Accept button said "Offer 620 DZD" with no explanation of who decides: now "Accept 620 DZD" + "The passenger makes the final choice."
11. After the passenger confirmed, the driver stayed on a "Waiting" screen until they tapped around: now auto-opens the trip; the list shows an "Active job - Resume" banner.
12. Food: courier had to tap "Mark preparing", "Order is ready", "Picked up" (restaurant states the server forces step by step). One tap now.
13. Documents hub had no back (dead end while under review). Added.
14. Overdue block: said what, not why/how. Added "Why am I blocked?" + 3 numbered steps; screen scrolls, Pay button pinned.
15. Trip screen: "Cash fare" shown even for in-app payments; now "Paid in the app. Do not collect cash." when `payment_method != cash` (trip + completion screen).
16. Trip screen: Navigate was a 44 dp icon; now a labelled button ("Navigate to pickup/drop-off"). Chat button was dead UI (`canMessage` never true): removed.
17. Registration form: no error channel (always a 15 s timeout message). Now shows offline / network / server validation message.
18. Vehicle edit errors were hard-coded English ("Offline", "Network", "HTTP 500"): localised.
19. Seconds shown as `18s` (not localised): now `m:ss`.
20. Welcome and Vehicle screens used blurry cropped 3D photos: replaced by a Compose-drawn vehicle hero (vector glyphs on the aqua gradient; marked as an illustration in code, content description for TalkBack).

### Touch targets / legibility (in-car, sunlight)
* Primary action 56 dp, secondary >= 48 dp, everywhere in the driver package (`DriverButton`, `DriverTextButton`; was 40/44/32 dp in places). Round icon buttons 48 dp. Profile rows >= 56 dp. Buttons grow with the font and wrap to 2 lines instead of truncating.
* Map-sheet screens (offer, trip, delivery): the sheet scrolls and the action buttons are **pinned** — at font scale 1.3 the primary button used to fall off the screen (fixed-height sheet, `SpaceBetween`). The schematic map shrinks to 24 % of the height at large font.
* Fare is the biggest element of the offer screen (display size, tinted card); pickup distance and trip length are labelled facts; contrast uses the existing Aqua tokens (navy text on white).
* No gesture-only action anywhere in the driver flows (all taps; no swipe-to-accept, no long-press).

### Error / empty states checked
Offer: new, sending, error, blocked (pay slot), expired, cancelled, taken (409), declined. Queue: loading skeleton, empty (online / offline / blocked / unapproved), error + retry, one-tap-accept error (inline, with COMMISSION_OVERDUE turning the list into the blocked state). Trip: busy, advance error, cancel confirm, complete confirm. PIN: wrong (401), locked (409), expired (410), already delivered (409), format (400), offline pending, per-event sync results. Earnings: loading, error, empty. Commission: none / due / pending / rejected / overdue / settled. Documents: loading, pending, under review, rejected (reason), approved.

## 3. Not covered / known gaps (honest)
* The Compose UI was never run against the backend or on a device. Behaviour above "verified" means: compiles, unit-tested logic, JVM render, server behaviour replayed by script.
* Live map: the map on offer/trip/delivery is a drawn schematic with no live data (KherjaMap forces a 240 dp height; not wired into the sheet layout). Navigation opens the external maps app. The schematic is decoration only and takes <= 34 % of the screen.
* Shared screens not redesigned by this pass: Notifications, Settings, Support, SOS / emergency contacts (shared agent).
* Withdrawal: the server balance only counts in-app payments, so for cash-only drivers "Withdraw" ends in "exceeds available balance (0 DZD)" (`E2`). Left in place (the server is the authority); backend request noted.
* `GET /drivers/requests` is polled (4-5 s) — no push to wake the app; a driver with the screen locked relies on the existing FCM notification path.
* Passenger "chose another driver" is only noticed while the list/negotiation screen or Home is open (polling).
* Mixed accounts (online parcel fees + cash rides in one period) can still under-report gross: `EarningsLogic` takes max(server gross, trip fares); the proper fix is server-side (#2).
* Arabic digits: the app uses Latin digits everywhere (existing product decision, `BubuFormat`).

## 4. API probe output (local backend)
See `design/status/driver_flow_probe_output.txt` (same lines as quoted here).

## 2026-12-05 addendum: second reading + local-backend probe (`design/tools/driver_v3_probe.js`)
Probe output (own port, scratch DB, stopped afterwards): women-only ride hidden from every driver except a staff-verified woman (`gender=female` alone is not enough, G3/W2/W4); a driver changing gender loses verification (W5); `pin_length: 6` is on the parcel the driver reads (P3) and on `GET /drivers/jobs/active` (P4); signed offline events answer `rejected_pin` / `verified` / `duplicate` / `invalid`, 51 events -> 400 (P6-P10); a 700 DZD cash ride now gives `total_gross_dzd 700`, `total_net_dzd 595` (E1).
Defects found by reading the flows and fixed in the app (details in `driver_android.md`):
1. **Vehicle edit never worked**: `PATCH /drivers/me` carried `"city":null` -> server 400 (G1, reproduced). Nulls are now omitted.
2. Going online sent the centre of Algiers when there was no GPS fix (invented position). Now no position is sent.
3. After an app restart a driver the server still had online got no position updates (tracking only started from the toggle).
4. Offline PIN: `invalid` stayed "waiting for sync" forever; > 50 pending events would 400 forever; a wrong-PIN rejection left no way to type the PIN again; a verified offline confirmation did not close the job; a stale "completed" could jump the next PIN screen to "done".
5. Dashboard kept saying "online" and showed a stale "requests nearby" count with no connection; Accept stayed enabled on a stale offer.
6. Dead UI removed: three identical support-topic rows, a decorative "service modes" card, an unused button, ~150 lines of unreachable view-model/repository code (it also enqueued sync records no screen ever showed).
Not covered: Compose UI against the live backend, system dialogs, Keystore, process death (no device).
