# Passenger flow audit — "use it like a user" (Android, Aqua)

Date: 2026-12-04. Scope: every passenger flow, traced in code (no device/emulator exists here), plus scripted API runs against a local backend.
Persona used for judging: a first-time user who is very young or very old, low tech literacy, Algerian phone, bad network.
A "tap" = one deliberate press needed to get through (typing is counted separately). A "screen" = a distinct page the user has to read.

## 0. Method and evidence
| Evidence | What it proves | Where |
|---|---|---|
| Code trace of the nav graph (`PassengerGlassFlow.kt`) and every wiring file | taps/screens per flow, dead ends, back behaviour | this document |
| `design/tools/passenger_flow_e2e.js` against a scratch backend (own port 18931, scratch `KHERJA_DB`, `DEMO_OTP=true`) | the server side of the new ride / parcel / goods / food flows: 21 checks, all PASS (output in section 6) | design/tools |
| `RideRequestLogicTest` (11 JUnit tests) | remembered places/vehicle, one-tap places, price bounds, address field | `android/app/src/test/.../glass/RideRequestLogicTest.kt` |
| Paparazzi state sequences (EN / AR RTL / FR / fontScale 1.3) | every changed screen renders every state (empty, loading, error, offline, filled) | `PassengerRequestScreenshotTest.kt`, PNGs in `android/app/src/test/snapshots/images/` |
| NOT available | any device or emulator run, TalkBack, real GPS, real Geocoder, real Maps tiles | see "Not verified" in section 7 |

## 1. Headline: before / after
| Flow | Before: taps · screens before the request is sent | After: taps · screens | Typing needed |
|---|---|---|---|
| **Ride, from a one-tap place (Home / Work / recent)** | 7 · 6 (no such shortcut existed) | **2 · 1** (chip → *Request ride*) | none |
| **Ride, search / saved / recent** | 7 · 6 (hero → car → *Continue* pickup → pick destination → *Continue* route → *Continue* vehicle → *Submit*) | **3 · 2** (*Where to?* → pick place → *Request ride*) | destination (or none if saved/recent) |
| Ride: times the passenger had to choose the vehicle | 3 (service card, vehicle list, fare card toggle) | **1** (last one is preselected) | |
| Ride: times pickup and destination were re-shown as a form/card | 5 (pickup page, destination page, route page, vehicle subtitle, fare card) | **1** (one route card on the confirm screen) | |
| Ride: confirmations | 3 *Continue* + 1 *Submit* | **1** (*Request ride*) | |
| **Parcel** | 7 · 6 (home → *Send* → package → sender → recipient → price → confirm) | **2 · 1** (tile → *Send parcel*) | to-address, receiver name + phone |
| **Goods delivery** | 5 · 4 (delivery home → goods tile → form → fare info → confirm) | **3 · 2** (delivery home → goods tile → *Request delivery*) | to-address |
| **Food order (after choosing items)** | 5 · 4 (cart *Continue* → address *Continue* → fare *Continue* → confirm *Place order*) | **1 · 1** (cart + address + price + *Place order* on one screen) | address (home / GPS prefilled) |
| Offer card (accept) | 1 tap but 3 equal buttons (Reject / Counter / Accept) side by side | 1 tap, ONE full-width *Accept for X*; counter and "No thanks" are quiet links | |

Progress indicator for the ride: 3 steps (Destination · Confirm · Driver), spoken as "Step 2 of 3: Confirm".

## 2. Ride request — what was wrong (found by tracing the old flow)
1. **Six screens, three confirmations.** `BOOK_RIDE`(car/moto) → `RIDE_PICKUP` → `RIDE_DESTINATION` → `RIDE_ROUTE` → `RIDE_VEHICLE` → `RIDE_FARE`. The vehicle was asked three times, pickup/destination shown five times.
2. **The big search pill on Home did nothing.** `PassengerHomeGlass.kt` had `Modifier.pressTap(...) = this.then(Modifier)` — a no-op — and the pill is a text field; `onSearch` was never invoked. Dead control on the most prominent element. It was also 44 dp tall.
3. **Fake places for everybody.** Pickup defaulted to *Hay Hydra* and destination to *Grande Poste* (and the same in the parcel, goods and offline-SMS view models), so a user who just pressed *Continue* requested a ride from a place they are not at. GPS was never used by any passenger screen (`LocationService` was only used by SOS/mesh/driver).
4. **"Vehicle selection" could show only one price.** `RideRepository.estimate` sent `vehicle_type` = selected vehicle, so the server answered one vehicle; the list `mapNotNull`-ed both types from it. (The server returns both when `vehicle_type` is omitted — verified; an explicit `null` is rejected with 400, so the app now calls both vehicles in parallel.)
5. **Typed addresses have no coordinates**, and the server then prices the *base fare* (`distance_unknown: true`, verified). The old UI showed that number as a normal estimate with no warning. Now: geocoder suggestions give coordinates; free text is still accepted but the price card says it depends on the route and the vehicle rows read "From X".
6. **Back button re-opened the fare screen.** Stack after a request was `…→Fare→Finding`; system back from *Finding* (or later from the active trip) went to *Fare*, where *Submit offer* could create a **second ride**. There was no `BackHandler` anywhere in the passenger code.
7. **An open request could get lost.** Leaving the waiting/trip screen left no way back except *My Trips → Active*; after a process restart the ride was not restored at all (`currentRide` lives in memory).
8. **"Book again" (trip details) lost the route**: it stored bare names with no coordinates.
9. **Small targets**: top-bar back/bell circles 44 dp, primary buttons 52 dp, home search 44 dp.
10. Offer card put a destructive *Reject* next to *Accept* with identical size (mis-tap risk), and "Counter" next to them with an unexplained disabled state.

## 3. Ride request — the new flow (what the code does now)
```
Home ──(1) "Where to?" card──▶ Where to? ──(2) pick a place──▶ Confirm ──(3) "Request ride"──▶ Finding a driver
   └─(1) Home / Work / recent chip ─────────────────────────────▶ Confirm ──(2) "Request ride"
```
* **Where to?** (`WhereToContent`): pickup = phone GPS by default (spinner → "My current location", street name added when the Geocoder knows it; permission asked once on arrival; one tap on the From row to change it). 56 dp search field, keyboard *Search* key submits. Under it: *Choose on the map* (only when a Maps key exists), **Recent places**, **Saved places** (Home, Work first). Typing shows real geocoder suggestions; "Go to “what you typed”" is always offered (works offline). Empty/offline/no-result/loading/error states all have text.
* **Confirm** (`RideConfirmContent`): compact route map; **From / To** card (tap to edit, one place); two vehicle rows with the SERVER price and ETA (last-used vehicle preselected); **Your price** card — starts at the server estimate, ± in 10 DZD steps inside the server's 50–300 % bounds, text *"You can offer your own price. Drivers can accept it or suggest another one."*, "Suggested price" + *Use the suggested price* link once changed; **Cash** row; one 56 dp **Request ride** button in a sticky footer (always reachable, also at fontScale 1.3). Offline: the vehicle block becomes a *Request by SMS* button. Missing GPS: the From row says *Choose where you are* and the button stays off.
* **Finding a driver**: step 3/3, calm radar pulse around the vehicle photo (static when Reduce Motion), status text, route + your price, offer cards, **Cancel request** always in the footer. Back never re-opens Confirm: it goes Home, where an **open-request banner** (also restored from the server after a restart via `restoreActiveRide`) brings the passenger back.
* **Offer card**: avatar, name, ★ rating, vehicle, big price, a badge "Your price / X more than yours / Waiting for the driver…", expiry, then ONE *Accept for X* (56 dp). *Suggest another price* and *No thanks* are text links. Negotiation is unchanged underneath (per-driver threads, turn-taking, server bounds, 409/410 refresh); confirmation is still passenger-only (the e2e script proves a driver cannot confirm: 409).
* Remembered between rides (`RideMemory`, SharedPreferences, this phone only): last vehicle and the last 5 destinations *with coordinates*. Never remembers anything on failure.
* Prices: server-authoritative. Nothing is computed in the app except clamping the user's own offer to the server's bounds. No ETA is shown on offers because the server sends none (request to backend filed).

## 4. Parcel / goods / food (same pass)
* **Parcel** — one screen *Send a parcel*: From (GPS default) · To (suggestions + Home/Work chips) · size (3 big tiles with plain hints) · receiver name/phone · optional content · sender line (not asked again) · price from `POST /parcels/estimate` (debounced, cancelled when stale) · **Send parcel**. PIN screen follows (6 digits; Back goes Home, not into the form again). Weight stepper removed (size covers it).
* **Goods** — one screen: category chips · From (GPS) · To · optional content · **Request delivery**. The server has no goods estimate, so the screen says the price appears right after requesting (backend request filed). Coordinates are now sent (`pickup`/`dropoff` objects) so the server prices the real distance instead of its 5.2 km default.
* **Food** — menu → **Your order** (cart lines with ±, delivery address prefilled with Home or one tap on 📍, courier note, server delivery-fee quote with items / fee / total, **Place order**). Fixed in passing: the old confirm screen would jump straight to the *previous* order's tracking when a second order was started (`placedOrder` was never cleared); the new screen records the id at entry and only reacts to a new order. 6-digit PIN text corrected (old text said 4 digits).
* Removed screens (merged): P40–P45 parcel home/package/sender/recipient/price/confirm; goods fare + confirm; food address, fare, confirm; ride service, pickup, destination, route preview, vehicle selection, fare proposal.

## 5. Other passenger flows — traced, findings
| Flow | Taps / screens | Findings | Status |
|---|---|---|---|
| Open app → Home | 0 | Home had two duplicate "book a ride" CTAs (hero + tile + popular card) and a dead search pill | Hero removed, one big *Where to?* card + quick places; open-request banner added |
| Tracking (P24–P27) | auto-advance, polls 8 s | Back → Home (custom); system back previously fell into the fare screen | Fixed by the new back stack (Home → Finding → Trip) |
| Cancel (P31) | 2 (Cancel → pick reason/confirm) | reason list is optional (defaults to "changed plans"); fine | unchanged |
| Cash payment → rating → receipt | Confirm cash → Rate (skippable) → Done | skippable rating, receipt reachable; no dead end found | unchanged |
| PIN / delivery (parcel, goods, food) | PIN card on tracking; re-fetch via `GET …/pin` | text said 4 digits in the old confirm banners (contract is 6) | fixed in new screens; old strings no longer shown |
| Wallet | Profile → Wallet | no balance by design (honest), payments list has empty/error states | unchanged |
| History (My Trips / Deliveries) | tab, filter chips, details | *Book again* lost coordinates | fixed (re-uses remembered coordinates; pickup = GPS now) |
| Profile / settings / language | bottom bar | not changed in this pass | unchanged |
| SOS / emergency contacts | chip on trip + delivery tracking, Profile | exists, hold-to-confirm; not re-audited visually | unchanged |
| Mesh entry | All services → Offline Mesh, Profile | exists | unchanged |
| Offline ride request (SMS) | All services → *Request by SMS*, now also from the offline confirm screen | form defaulted to Hay Hydra → Grande Poste (a user could SMS a fake route); now empty | fixed |

## 6. Scripted proof (server side) — `design/tools/passenger_flow_e2e.js`
Run against `node backend/server/server.js` on port 18931 with a scratch DB and `DEMO_OTP=true`; server stopped afterwards (only my own process).
```
PASS estimate WITHOUT vehicle_type returns BOTH vehicles in one call
PASS estimate with coordinates has a real distance (3.78 km)
PASS typed address WITHOUT coordinates -> distance unknown (distance_unknown: true)
PASS own price below 50% of the server estimate is refused (400)
PASS ride requested in one call with own price (cash) — offered 360
PASS double tap / retry with the same idempotency key creates ONE ride
PASS driver opens a thread with a counter
PASS rider sees the driver card data (name, vehicle, price, who spoke last, expiry)
PASS NO eta in the offer thread (UI must not invent one)
PASS a driver can NOT confirm the ride himself (passenger-only confirmation) — 409
PASS rider confirms with ONE accept — 200
PASS ride is now accepted with the driver attached
PASS cancel is always possible before the trip starts
PASS parcel estimate from the server / created in one call with 6-digit PIN / PIN re-shown to the sender
PASS GAP: /goods-deliveries/estimate does not exist (404)
PASS goods delivery created in one call, server-priced
PASS restaurants listed / food fee quote from the server / food order placed in one call, 6-digit PIN
21 passed, 0 failed
```

## 7. Remaining gaps / not verified
* No device: GPS fix, permission dialogs, Geocoder suggestions, system back behaviour, TalkBack and the real Google map are **unverified**. The map-pin picker (`MapPinPickerScreenGlass`) only appears with a Maps key and has never been run.
* Offer ETA / distance (backend request), goods price estimate (backend request), an address geocoding endpoint (backend request): see `design/status/passenger_requests.md`.
* "Raise my price while waiting" (re-propose a higher fare on a searching ride) is not built; the server route exists (`POST /rides/:id/offers`).
* Old pre-Aqua files outside the passenger package still compile (`ui/screens/auth/AuthFlow.kt`, `ui/screens/shared/*` old onboarding/splash/chat) — owned by `shared`, listed in the requests file.
* Child/elder usability was judged from code and renders, not from sessions with people.
