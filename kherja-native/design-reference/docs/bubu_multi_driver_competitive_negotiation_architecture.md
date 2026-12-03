# BUBU — Multi-Driver Competitive Price Negotiation Architecture

## 1. Core Model (inDrive-Style Multi-Offer)
BUBU uses a **competitive multi-driver offer model**. A single ride request is broadcast simultaneously to all eligible nearby drivers (`Car` or `Moto`). Each driver independently accepts, rejects, or proposes a counteroffer (higher or lower). The passenger reviews all incoming offers side-by-side and can accept one, reject any, or send individual counteroffers to specific drivers concurrently.

**Critical Invariant**: A ride is **never** confirmed when a driver proposes or matches a price. Confirmation occurs **only** when the passenger accepts a specific driver's offer and the backend atomically reserves that driver.

---

## 2. Backend Data Model

- **`ride_requests`**: `id`, `passenger_id`, `vehicle_category` (`CAR | MOTO`), `pickup_lat`, `pickup_lng`, `dest_lat`, `dest_lng`, `initial_fare_dzd`, `status` (`OPEN | NEGOTIATING | CONFIRMED | CANCELLED | EXPIRED`), `assigned_driver_id` (nullable), `agreed_fare_dzd` (nullable), `expires_at_utc`.
- **`driver_offers`**: `id`, `request_id`, `driver_id`, `current_fare_dzd`, `last_actor` (`DRIVER | PASSENGER`), `status` (`PENDING | COUNTERED | ACCEPTED_BY_PASSENGER | REJECTED | EXPIRED | CLOSED_OTHER_SELECTED`), `expires_at_utc`, `version` (optimistic lock).
- **`offer_negotiation_events`**: `id`, `offer_id`, `actor_role`, `actor_id`, `event_type` (`OFFER_CREATED | COUNTEROFFER | ACCEPTED | REJECTED | EXPIRED | CLOSED`), `fare_dzd`, `created_at_utc`.

---

## 3. Atomic Confirmation & Race-Condition Prevention

When the passenger taps **Accept** on `offer_id`:
```sql
BEGIN TRANSACTION;
  -- 1. Lock ride request row
  SELECT status FROM ride_requests WHERE id = :request_id FOR UPDATE;
  -- Must be OPEN or NEGOTIATING; otherwise ABORT (409 Conflict)

  -- 2. Lock target offer and verify driver is still AVAILABLE & eligible
  SELECT driver_id, current_fare_dzd, status, expires_at_utc
  FROM driver_offers WHERE id = :offer_id AND request_id = :request_id FOR UPDATE;

  -- 3. Atomically assign driver & confirm ride
  UPDATE ride_requests
  SET status = 'CONFIRMED', assigned_driver_id = :driver_id, agreed_fare_dzd = :fare
  WHERE id = :request_id AND status IN ('OPEN', 'NEGOTIATING');

  -- 4. Mark selected offer & close all competing offers
  UPDATE driver_offers SET status = 'ACCEPTED_BY_PASSENGER' WHERE id = :offer_id;
  UPDATE driver_offers SET status = 'CLOSED_OTHER_SELECTED'
  WHERE request_id = :request_id AND id != :offer_id AND status IN ('PENDING', 'COUNTERED');
COMMIT;
```
- **Zero Double-Booking**: Two concurrent `accept` calls serialize on `FOR UPDATE`; the second fails cleanly with `409 Conflict`.
- **Server-Authoritative Validation**: Every initial fare and counteroffer is validated against `PricingConfiguration` (min/max DZD bounds, 50 DZD step, distance, vehicle category, and driver eligibility/verification status).

---

## 4. API & Real-Time Events

- `POST /v1/rides/requests` — Create request & fan-out to eligible nearby drivers.
- `POST /v1/rides/requests/{id}/offers` — Driver submits initial accept or counteroffer.
- `POST /v1/rides/offers/{offerId}/counter` — Passenger or driver sends an individual counteroffer.
- `POST /v1/rides/offers/{offerId}/accept` — Passenger atomically confirms ride with selected driver.
- `POST /v1/rides/offers/{offerId}/reject` — Passenger or driver rejects individual offer.
- `POST /v1/rides/requests/{id}/cancel` — Passenger cancels entire request and closes all open offers.
- **WebSocket / Push**: `offer.received`, `offer.countered`, `offer.rejected`, `ride.confirmed`, `offer.closed_other_selected`, `request.expired`.

---

## 5. Required Automated Test Suite
1. **Simultaneous Offers**: 5 drivers submit concurrent offers/counteroffers on 1 request; all 5 appear independently with isolated histories.
2. **Concurrent Acceptance Race**: Two parallel `POST /accept` requests on different offers for the same ride; exactly 1 returns `200 OK` and 1 returns `409 Conflict`, with competing offers marked `CLOSED_OTHER_SELECTED`.
3. **Individual Counteroffer Routing**: Passenger counters Driver B without altering Driver A or Driver C's offer state.
4. **Timeouts & Expiration**: Offer TTL and request TTL jobs transition stale offers to `EXPIRED` and reject late accepts.
5. **Cancellation**: Cancelling a request closes all active offers and notifies participating drivers.
