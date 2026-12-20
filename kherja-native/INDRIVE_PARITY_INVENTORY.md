# BUBU vs inDrive — Phase 1 & 2 report (investigation + feature inventory)

Date: 2026-12-20. Status: **draft for review. No application code was written.**

## 1. What I found

1. **BUBU already exists** in `badidjm9-hue/bubu` (`kherja-native/`): SwiftUI iOS app, Kotlin/Compose Android app,
   Node.js backend (zero deps, SQLite, Postgres migration ready), OpenAPI spec (115 routes), web admin
   (`backend/admin/admin.html` and `admin-site/`). Its own reports state the last decision was **NO-GO**
   because no native build has ever run on a real machine and no external provider (SMS, payments, push, maps) is live.
2. **Negotiation (inDrive's core mechanic) is already in the API**: `POST /rides` (with proposed fare),
   `POST /rides/{id}/offer`, `/counter-offer`, `/offers/{offerId}/accept|decline`, `GET /rides/{id}/offers`.
   Server-authoritative fare bounds [50%, 300%] are tested (`test-pricing.js`, 57/57 per the repo's own report).
3. **My earlier Expo + Next.js + Supabase scaffold contradicts your rule "do not create a second application".**
   I deleted it (`/home/user/bubu`, my own scratch folder). It never touched your repo. Please disregard that stack choice.
4. The brief asks for "Arabic, French, English" and "Algerian market": the repo already ships ar/fr/en
   (359 iOS keys x3, 298 Android keys x3 per its report) plus offline SMS booking, which inDrive does not have.

## 2. Evidence and limitations (REA investigation of inDrive)

| Item | Status |
|---|---|
| Ran REA against the inDrive iOS binary | **No. Not done.** |
| Reason 1 | REA runs on a computer with Hopper/Ghidra/IDA and needs the app binary locally. This cloud session has none of these. |
| Reason 2 | `apps.apple.com` is not reachable from this session, and App Store IPAs are FairPlay-encrypted. A decrypted IPA must come from your own device. |
| Reason 3 | Even with the binary, REA shows code and strings. It does not show server-side business rules (matching, pricing, fraud checks). Those would stay assumptions. |
| What the feature list below is based on | My general knowledge of inDrive's public product, **not** verified evidence. Treat every inDrive row as a hypothesis. |
| What the BUBU column is based on | Route names in `openapi.yaml`, screen file names in iOS/Android, and admin routes. **Nothing was executed or tested by me.** |

To do the REA phase for real: on your Mac, install REA (`npx rea-agents setup`), put a decrypted inDrive IPA
on disk (your own device, your own Apple ID), and run the investigation there with your agent. Then bring me
the resulting evidence notes. I will not claim findings I could not access.

Legal note: studying behaviour to build an independent product is fine. Copying inDrive code, assets, copy or
exact layouts is not, and the plan keeps BUBU's own design.

## 3. Feature inventory and gap map

Legend: **Present** = a matching route/screen exists in the repo (unverified by me). **Partial/unknown** = a hint exists
but I cannot tell from names alone. **Not found** = no trace in the spec or screens.

### 3.1 Passenger

| Capability (inDrive-style) | BUBU evidence | Status |
|---|---|---|
| Phone + OTP registration/login | `/auth/phone/send-otp`, `/verify-otp`, `/auth/register`, `AuthFlowView` | Present |
| Home map, pickup/destination, saved places | `PassengerHomeView`, `BookRideView`, `/users/me/addresses`, `SavedPlacesView` | Present |
| Fare estimate | `POST /rides/estimate` | Present |
| Passenger proposes own price | `POST /rides` with `proposed_fare` | Present |
| Driver offers/counteroffers, passenger picks | `/rides/{id}/offers`, `/offer`, `/counter-offer`, `NegotiationView` | Present |
| Driver rating/profile shown on offers | not visible in route names | Partial/unknown |
| Live driver tracking, trip status | `/trips/active`, `/trips/{id}`, `/trips/{id}/status`, `ActiveTripView`, `/drivers/location` | Present. Transport is polling: no WebSocket/SSE found. |
| Cancellation (+ refund rules) | `/rides/{id}/cancel`, UAT notes refund to net 0 | Present |
| Cash payment, history, receipt | `/payments/*`, `ReceiptView`, `MyRidesView` | Present |
| Card/digital payment | webhook code verified only vs stubs | Partial: no live provider |
| Ratings and reviews | `/ratings` | Present |
| Ride history | `GET /rides`, `MyRidesView` | Present |
| Notifications | `/notifications`, device register | Present in code; push is `log` only |
| Support | `/support/tickets/*`, `SupportViews` | Present |
| Safety (SOS, share trip) | `SafetyViews`; "share trip" strings in server | Partial/unknown: needs a real read |
| In-ride chat/call passenger-driver | `chat` hits are mostly BUBU AI chat | Partial/unknown |
| Promo codes, scheduled rides, multi-stop | weak string hits only | Partial/unknown |
| Parcels, goods, food, offline SMS booking | dedicated routes + screens | Present (beyond inDrive's core) |

### 3.2 Driver

| Capability | BUBU evidence | Status |
|---|---|---|
| Registration + documents upload/review | `/drivers/register`, `/drivers/documents`, `DriverDocumentsView`, admin review routes | Present |
| Approval status | `/drivers/approval-status` | Present |
| Online/offline | `/drivers/online`, `/drivers/offline` | Present |
| Incoming requests, accept/decline | `/drivers/requests`, `/accept`, `/decline`, `DriverRequestsView` | Present |
| Offer/counter a price | `/rides/{id}/offer` | Present |
| Trip lifecycle (arrived, start, complete) | `/trips/{id}/status` | Present |
| Earnings, stats, withdrawals | `/drivers/earnings`, `/drivers/withdrawals`, `EarningsView`, `WithdrawalView` | Present |
| Commission handling | 0.15 default, ledger tested | Present |
| Heatmap/demand zones, navigation hand-off | not found | Not found |

### 3.3 Admin

Present (routes): stats, users, drivers (approve/reject, document review), rides, parcels, food orders,
goods, offline requests, payments confirm, finance + transactions, support tickets, staff with permissions,
config (pricing/commission), audit log, push-device cleanup. Not found: live map of drivers and trips,
promo/campaign management, fraud flags, payouts export.

## 4. Real blockers (from the repo's own report, not new findings)

No native build has run; no provider account is live (SMS, payments, push, maps); production domain is a
placeholder (`api.kherja.dz`); Android Gradle wrapper jar is missing; iOS has no Team ID/entitlements.
These block "real end-to-end" far more than any missing screen does.

## 5. Decisions I need from you (nothing below is started)

1. **Architecture:** keep the existing native iOS + Android + Node backend, no stack change (my recommendation).
2. **Scope of "parity":** fix the Partial/unknown rows first (verify them by reading code), then add the Not found rows.
3. **Design:** the brand palette (#075BFF, #85003F, #F7F8FC, #101A3C) must be compared with the current theme
   (the repo already has a "premium redesign"). I have not yet checked how they differ.
4. **REA phase:** are you able to run it on your Mac with a decrypted IPA? If not, I will label all inDrive
   behaviour as assumption.
5. **Motion demo (separate deliverable):** still waiting on your 8-12 states, and the music file. You chose "one accent
   colour"; I need the hue.

Nothing is claimed as complete. Phases 3 to 8 have not started.

## 6. Evidence added: user-supplied screen recording (2026-12-20)

Source: a 6.07 s, 1080x1920 screen recording provided by the owner (HEVC, no audio track). It shows the French-language
Algerian build of the reference app (prices in DA). I looked at 6 frames (1 per second). This is **observed behaviour of
the booking and negotiation screen only**; it is not a REA analysis and says nothing about server rules.

| Observation | Frame | Implication for BUBU |
|---|---|---|
| Route preview on map, destination chip with ETA at top | 1, 5 | Present in concept in `BookRideView`; check route line rendering |
| Bottom sheet lists vehicle classes (car, moto, premium) each with ETA, capacity, price | 1, 5 | `rides/estimate` per class: verify it returns all classes at once |
| A **recommended fare** (288 DA) with large -/+ stepper to change the offer (254 DA) | 1, 5 | Matches `proposed_fare`; the stepper UX and the "recommended" label are the key UI pattern |
| "Confirm" button disabled until a price is set | 2-4 | Verify validation of bounds client-side |
| Search phase with countdown timer (1:56 -> 1:09) and progress bar | 2-4 | Needs a request expiry/timeout state: check `rides` status values and server expiry |
| Live counter "6 drivers viewing your request", "14 drivers have looked" with avatars | 3, 4 | **Not found in BUBU spec.** Would need a "viewed by" count on the ride |
| Stage titles: searching -> "Proposal of your fare" -> "Waiting for responses, you choose your driver" | 2-4 | Maps to offers list; verify the passenger chooses among offers |
| "Verified drivers" shield badge | 2 | Ties to driver document approval; cosmetic trust cue |
| **Auto-accept offer** toggle ("accept an offer of X DA within N min") | 1-5 | **Not found in BUBU spec.** Candidate feature |
| Home sheet: "Where and for how much?", recent places, service tiles (city rides, delivery, intercity, freight) | 6 | BUBU has delivery/parcels/goods; intercity not found |

Design reference image provided (a lime-green Dribbble-style ride UI collage): treated as mood only. BUBU keeps its own
palette (#075BFF, #85003F, #F7F8FC, #101A3C). No layout or asset will be copied.
