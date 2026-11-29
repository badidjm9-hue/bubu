# iOS ↔ backend reconciliation — what still blocks a live server connection

Checked 2026-11-29 ~16:20 UTC (Africa/Algiers 17:20) against
`backend/openapi.yaml`, `ios/KHERJA/**` and `android/.../Models.kt` + `ApiService.kt`.

## Bottom line

- Paths, OTP bodies, driver online/offline, ratings POST and profile PATCH on iOS
  already match the spec (fixed earlier today). **Paths are not the problem any more.**
- The remaining problem is the **wire shape**: iOS still encodes/decodes its local
  demo models (camelCase, local field names, local enum values), while the server
  speaks snake_case with different enums. **Every `GET` that returns a Ride,
  Parcel, User, Driver, Place, Payment, Trip, EarningSummary or Notification
  will fail to decode on iOS, and the `POST /rides` / `POST /parcels` bodies
  iOS sends are missing fields the server requires.**
- Android does **not** have this problem: `Models.kt` uses `@SerialName`
  snake_case throughout, the server enum values verbatim, and dedicated
  request DTOs (`CreateRideRequest`, `CreateParcelRequest`, …). **Android is
  the reference implementation for this fix — copy its shapes, don't redesign.**
- Nothing here was compiled: no Swift toolchain exists on this Linux VM.
  Any fix must be verified with a first build in Xcode.

## 1. Decoding: server responses iOS cannot decode today

| Server type (`openapi.yaml`) | iOS type | Why decoding fails |
|---|---|---|
| `RideRequest` — `rider_id`, `dropoff`, `status` in `[searching, matched, driver_en_route, arrived, in_progress, completed, cancelled, no_driver_found]`, `fare_dzd` number, `sync_state`, no `idempotency_key`, no `completed_at` | `Ride` (`Models/Ride.swift`) | `destination` vs `dropoff`; `passengerId` vs `rider_id`; `RideStatus` cases are `requested / searching_driver / driver_assigned / driver_arriving` — none of the server values `searching / matched / driver_en_route / arrived` decode; `idempotencyKey` and `completedAt` are required but absent from the server; `fareDZD: Int` is fragile against a JSON `850.0` (`fare_dzd` is `number`) |
| `Parcel` — `dropoff`, `current_stage`, `delivery_pin_hash`, `status`, `size`, `sender_id` | `Parcel` (`Models/Parcel.swift`) | `destination` vs `dropoff`; `stage` vs `current_stage`; `deliveryPIN` vs `delivery_pin_hash` — and a bcrypt hash is **not** the PIN, so the plaintext PIN must never be decoded from this field (spec: PIN is returned only to the sender at creation, never after); `idempotencyKey` required but absent; no `size` field at all |
| `User` — `full_name`, `role: rider`, `average_rating`, `status`, `notifications_enabled`, `ratings_count` | `User` (`Models/User.swift`) | `fullName` vs `full_name`; `UserRole.passenger` vs server `rider` (no `rider` case); `rating` vs `average_rating`; `createdAt` present, `updated_at` ignored (fine) |
| `Place` — `place_name`, `address_text`, lat/lon, **no `id`** | `Place` (`Models/Vehicle.swift`) | `name` vs `place_name`; `address` vs `address_text`; `id` and `isSaved` required but absent from the server |
| `Vehicle` — `plate_number`, `driver_id`, `created_at` | `Vehicle` (`Models/Vehicle.swift`) | `plateNumber` vs `plate_number` |
| `DriverProfile` — `user`, `vehicle`, `approval_status` in `[pending_documents, under_review, approved, rejected, suspended]`, `is_online`, `average_rating`, `ratings_count`, `total_trips`, `city`, `wilaya` | `Driver` (`Models/User.swift`) | `approvalStatus` cases are `pending / approved / rejected / suspended` — `pending_documents` / `under_review` don't decode; `documents` and `totalEarningsDZD` required but absent; server document kinds are `driving_licence / vehicle_registration / insurance / national_id / profile_photo` vs iOS `identityCard / photo` |
| `DriverRequest` (`{data: [DriverRequest]}` from `GET /drivers/requests`) — wrapper with `kind: ride | parcel`, nested `ride` / `parcel`, `offered_at`, `expires_at`, `distance_to_pickup_km` | `incomingRequests()` (`Services/APIClient.swift`) decodes `[Ride]` directly | Response is an object with a `data` array of wrappers, not a bare ride array; the nested ride still has the Ride row's problems |
| `Payment` — `reference_type`, `reference_id`, `method: cash | digital`, `status: pending | paid | failed | refunded` | `Payment` (`Models/Parcel.swift`) | `rideId`/`parcelId` vs `reference_type` + `reference_id`; `Method` has `card / ccp / edahabia` but no `digital`, and the server never sends those three; `Status.succeeded` vs server `paid` |
| `Trip` — `driver_latitude`, `driver_longitude`, `started_at / arrived_at / completed_at`, `final_fare_dzd` | `Trip` (`Models/Ride.swift`) | `currentLatitude`/`currentLongitude` vs `driver_latitude`/`driver_longitude`; `etaMinutes` absent from server; `Trip` status values are the server `TripStatus` enum, not iOS `RideStatus` |
| `EarningsSummary` — `period`, `gross_dzd`, `commission_dzd`, `net_dzd`, `trips_count`, `online_hours` | `EarningSummary` (`Models/Notification.swift`) | Completely different shape: iOS expects `todayDZD / weekDZD / monthDZD / tripsToday / tripsWeek / averageRating`, none of which the server sends |
| `Notification` — `type` in `[ride_matched, driver_arrived, trip_completed, parcel_update, payment, rating, driver_approved, support_reply, system]`, `read_at` | `AppNotification` (`Models/Notification.swift`) | `kind` values (`rideUpdate / parcelUpdate / payment / promo / system`) don't match server `type`; `isRead` vs `read_at`; `rideId`/`parcelId` vs generic `data` object |
| `Rating` — `rater_id`, `target_type`, `target_id` | `Rating` (`Models/Ride.swift`) | `fromUserId`/`toUserId`/`rideId` vs `rater_id`/`target_type`/`target_id` (only matters if ratings are ever decoded; `rateRide` currently only sends and expects `EmptyResponse`) |

Non-fatal (extra server keys are ignored on decode): `FareEstimate` is missing
`fare_min_dzd` / `fare_max_dzd` / `duration_minutes` from the estimate response;
`AuthResponse` ignores `refresh_token` / `expires_in` (fine — but there is no
refresh-token handling anywhere on iOS, unlike Android `ApiService` `auth/refresh`).

## 2. Encoding: request bodies iOS sends that the server will reject

- **`POST /rides`** (`APIClient.createRide`, `Services/APIClient.swift`) sends the
  whole `Ride` struct. The server requires only
  `pickup, dropoff, vehicle_type, payment_method` (openapi.yaml `createRide`).
  iOS `Ride` has **no `payment_method` field at all**, and sends junk the server
  doesn't expect (`id`, `idempotencyKey`, `passengerId`, `driver`, `status`,
  `syncState`, `createdAt`). Android sends `CreateRideRequest`
  (`Models.kt:711`) — copy that shape.
- **`POST /parcels`** (`APIClient.createParcel`) sends the whole `Parcel` struct.
  The server requires `pickup, dropoff, recipient_name, recipient_phone, size`.
  iOS `Parcel` has **no `size` field at all**, so a valid parcel request cannot
  currently be built. Android sends `CreateParcelRequest` (`Models.kt:782`,
  including `size: ParcelSize` and `payment_method`, default cash).
- **`POST /drivers/requests/{requestId}/accept|decline`** take the
  `DriverRequest` id; iOS `acceptRequest`/`declineRequest` pass the **ride**
  id (`Services/APIClient.swift`). Same wrapper issue as §1: decode
  `DriverRequest` first, then accept by its id.
- **`POST /payments/{paymentId}/confirm-cash`** exists on the server and on
  Android (`ApiService.kt:233`). iOS `OfflineSyncService.send` (`.submitPayment`)
  instead posts to **`payments/confirm`, a path the spec never had**
  (`Services/OfflineSyncService.swift:104`). Nothing enqueues `.submitPayment`
  yet, so this is latent, not live — but the fix is: carry the `paymentId` in
  the queued payload and call `payments/{id}/confirm-cash`, mirroring Android's
  `confirmCashPayment(paymentId, idempotencyKey)`. A payment must never be
  shown as succeeded until that call confirms it (already the rule in the code).

## 3. Base URL (unchanged)

iOS default is still the placeholder `https://api.kherja.dz/api/v1`
(`APIClient.baseURL`), overridable only via the `KHERJA_API_BASE_URL`
Info.plist key. No local-backend default. The backend spec's dev server is a
localhost URL (see `memory/2026-11-29.md`). Pick one base and set it in both
clients before the first live test; Android uses the same placeholder.

## 4. Suggested fix order (mirror Android, keep Swift property names)

1. Add `CodingKeys` + `decodeIfPresent` defaults (local-only fields:
   `idempotencyKey`, `syncState`, `isSaved`, generated `Place.id`) to
   `Ride`, `Parcel`, `User`, `Driver`, `Vehicle`, `Place`, `Payment`,
   `Trip`, `EarningSummary`, `AppNotification` — decoding must tolerate
   server-absent fields instead of failing.
2. Map server `RideStatus` values onto the existing UI cases
   (`searching` → searching driver, `matched` → driver assigned,
   `driver_en_route`/`arrived` → driver arriving, `no_driver_found` → failed)
   and server `rider` → `UserRole.passenger` on decode.
3. Add dedicated request DTOs `CreateRideRequest` (with `payment_method`) and
   `CreateParcelRequest` (with `size` + `payment_method`) and use them in
   `createRide`/`createParcel`; stop sending whole models. Add `paymentMethod`
   to the ride flow and `size` to the parcel flow (UI + view models).
4. Add `APIClient.confirmCashPayment(paymentId:)` (`payments/{id}/confirm-cash`)
   and rewire `.submitPayment` to it with the payment id in the payload.
5. Reconcile `Payment.Method` (`cash | digital` only, per spec) and
   `Payment.Status.paid`, `EarningSummary`, `AppNotification` and `Trip`
   shapes with the spec — these are decode-only until the UI uses them.
6. Verify in Xcode (first build): no Swift toolchain on this VM, so none of
   the above is compile-checked here.

## 5. Decision the user still has to make (bigger than this fix)

The native apps still implement the **old V1 spec**: fixed-price estimate,
no price negotiation, no goods categories beyond parcels, and offline = queue
+ sync on reconnect. On 2026-11-29 ~15:49 UTC the user pivoted the **prototype**
to a new inDrive-style concept — passenger proposes a price, drivers
counter-offer, car or motorcycle, goods delivery including food/parcels/clothes,
and **KHERJA Offline by SMS** (rider offline, driver online, confirmation by
SMS, never shown booked before confirmation) — delivered as the
`kherja-new-concept` prototype at 16:03 UTC. **None of that is in the native
iOS/Android code.** Before spending the fix in §4, decide:

- **(A)** Rework native iOS + Android to the new concept (negotiation,
  goods categories, SMS offline), and fold the §4 wire-shape fixes into that
  rework — or
- **(B)** finish the V1 native apps as specified first (first Xcode/Android
  Studio build + §4), and treat the new concept as prototype-only for now.

Either way, §4's decode fixes are needed before any native client talks to a
real server; the new concept changes *which* endpoints and models exist, not
the fact that iOS must speak snake_case.
