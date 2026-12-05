# BUBU offline matrix — what works offline and what needs the network (backend v3, 2026-12-05)

Honest status. "Server side" = what the Node API does when the device reconnects or when a gateway calls it.
"Verified" = covered by an automated test in `backend/server` (names below). Nothing here was tested with a real phone, BLE radio or SMS gateway.

| Capability | Works with no internet? | What the server does | Verified by |
|---|---|---|---|
| Sign in / OTP | **No.** Needs the network and a deliverable OTP (`otp_sms_delivery` in `GET /config/capabilities`). | Rate-limited, durable. | security-v3 |
| Create ride / parcel / goods **request** while offline | Device queues it; **needs network to be created on the server.** Never shown as booked before the server confirms. | `POST /rides|/parcels|/goods-deliveries` accept `client_event_id`: a replay (retry after a lost response, queue re-run) returns the SAME request (200) and never a second one, per user. | requests-v3 |
| Replay queue | Device side queue; server side `POST /sync/queue` (max 100 ops) | Per (user, `client_mutation_id`) record; a confirmed op replays its stored result; the op is dispatched with the mutation id as `Idempotency-Key`. **v3:** `/sync/*`, `/auth/*`, `/admin/*` and `DELETE /users/me` are refused (no nested queues, no replayed logout/deletion). Failed/conflict ops are re-dispatched on retry. | requests-v3, offline |
| Ride request by **SMS** (no data connection) | Phone sends an SMS to the gateway number. **Requires an external SMS gateway that calls `POST /offline-requests` with `X-SMS-Gateway-Secret` — the gateway itself is NOT part of this repo and not verified end to end.** | Request stored `pending_sms` (never "booked"). Staff/dispatcher `dispatch`, an online driver `accept`s, then a ride is created. Expires after 30 min. 5 requests/phone/hour. Gateway replays: send the SMS id as `client_event_id` -> same request (200). Wrong secrets: 20 failures/IP/10 min then 429. Confirmation SMS goes out only if an SMS provider is configured (`SMS_PROVIDER=log` does not send). | offline |
| Delivery confirmation by PIN, driver offline | Driver app records the PIN + signs with a **device key registered earlier** (`POST /devices/keys`, needs network once). | `POST /sync/delivery-confirmations` (max 50/call, 30 calls/10 min): signature verified, **PIN checked at sync time** (expired PIN or 5 wrong tries = rejected; an order delivered meanwhile = duplicate). Event ids are reserved first (replay = duplicate). **v3:** a reservation stuck `processing` >2 min (server crash) is taken over by the next resubmission instead of being `duplicate` forever. | pin, requests-v3 |
| BLE mesh relay (phone-to-phone) | **Device feature** (BLE). Server cannot see or test the radio. | `POST /mesh/sync`: ECDSA origin signature, expiry, hop limit, replay protection, relay needs the relayer's `mesh_relay_enabled` consent, creates the real ride/parcel/goods for the ORIGINATOR (pending_sync -> confirmed_online), driver ack only opens a negotiation thread and never confirms. Flag `prefer_female_driver` in a mesh payload is honoured only for a female profile. Payload is signed but not end-to-end encrypted (documented limitation). | mesh |
| SOS | Device can fire `source: sms_fallback` or `mesh` while offline. | `POST /sos` is idempotent on `client_event_id`. SMS to emergency contacts is `not_configured` unless a real SMS provider exists; push to contacts needs a real push provider. Admin queue always records it. | sos |
| Prices / estimates | **No** (server pricing). A device may show its last estimate; the server bounds every proposed fare (50%-300%) on creation. | | pricing |
| Matching, negotiation, trip status, payments (digital), push, maps routing, documents upload | **No.** Network required. Cash is settled in person; the cash payment is confirmed online later. | | various |
| Cash earnings display | Needs network (`GET /drivers/earnings` now has a labelled cash split). | | requests-v3 |
| Privacy policy page | `GET /privacy` needs network (the app should cache its own copy). | | legal |

## Known gaps (not hidden)
- No server-initiated SMS-to-driver dispatch: `dispatch` is a staff action; the "SMS driver" step is not automated.
- The SMS gateway contract (field names, secret header) is documented in `openapi.yaml` but no gateway was built or tested.
- Offline PIN confirmation is judged at sync time: a confirmation made offline before the PIN expired but synced after it is rejected `expired` (product decision, N8).
- BLE mesh and offline signing are only as good as the apps; the server only validates what arrives.
