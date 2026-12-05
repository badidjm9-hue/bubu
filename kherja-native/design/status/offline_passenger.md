# Passenger offline behaviour (Android) — what works, what does not, what is tested

Branch `redesign/bubu-premium`, 2026-12-05. Scope: `ui/screens/passenger/**`, passenger ViewModels / repositories / outbox.
**No device or emulator exists here.** "Tested" below means JVM unit tests or Paparazzi renders. Nothing was run on a phone.

## Principles (enforced in code)
1. A request that has not reached the server is never shown as sent, booked or matched. States: **Waiting for network** (in the outbox), **Not sent** (the outbox gave up or the server refused), real status only after the server answered.
2. Prices come only from the server. Offline there is no estimate, so there is no price to show and the ride cannot be requested from a cold start offline.
3. Every create (ride, parcel, goods) carries ONE key used as `Idempotency-Key` header AND as `client_event_id` in the body (backend `client_event_ids: true`), so a replay from the outbox can never create a second request.

## What works with no network
| Feature | Source | Notes |
|---|---|---|
| Trip history list + trip details | Room `stored_rides` (refreshed whenever online) | Offline strip shown. Includes rides still waiting for the network (badge "Waiting for network"). |
| Last vehicle, last 5 destinations (with coordinates) | `RideMemory` (SharedPreferences) | Recents appear on "Where to?" and as one-tap chips on Home. |
| Home / Work / saved places chips | `SavedPlacesCache` (SharedPreferences, written whenever the list loads) — **new** | Before this change the chips vanished on a cold start offline. |
| Destination typed by hand | no geocoder offline | The typed text is still a choice ("Go to ..."), but a ride to it cannot be priced offline. |
| Parcel / goods / profile / notifications | Room caches where they existed | Not re-audited in this pass. |
| Women-driver choice | `RideMemory` | Remembered; sent only for female profiles. |

## What does NOT work offline (by design or not built)
- Requesting a ride from scratch: no server price -> the Request button is disabled and a banner says nothing was sent ("No connection. Nothing has been sent ...").
- Parcel request: Send is disabled offline (price is server-priced; a parcel needs an estimate).
- Goods / food: offline submit enqueues in the outbox and the screen says it is saved and will be sent (existing string `gs_order_offline`); the order is created only if the network returns within 60 min.
- Tracking, offers, chat, receipts, wallet, support tickets, notifications refresh: need the server.
- Mesh relay / SOS over BLE: a different agent's module; the passenger entries only appear when the capability `mesh_sync` is on.

## Outbox (WorkManager + Room), passenger side
- `OfflineSyncService.enqueue` writes the request JSON to Room BEFORE the live call (so a crash or a drop mid-request keeps it). On live success the entry is removed; on 5xx / network error it stays. Replay: `POST /sync/queue` with the original body and key, from (a) every `isOnline` transition in `KherjaApp`, (b) `SyncWorker` (WorkManager unique work, `NetworkType.CONNECTED`, exponential backoff).
- **New:** `OutboxRules` (pure, unit-tested): a ride request older than **10 min** and parcel/goods older than **60 min** are NOT replayed (marked failed `stale_request`) — a driver must never be sent to a passenger who left long ago. Records the outbox gave up on (`FAILED`) are no longer re-sent by every reconnect; only the explicit "Retry" on the sync list re-sends them (stale ones never).
- **New:** a 4xx answer (validation, 403 women-driver refusal ...) to a live create removes the queue entry and reports failure (parcel and goods used to keep a doomed entry and retry it 5 times). A refused ride is no longer written to the trip history.
- **New:** a ride created while the network dropped keeps `id = outbox key`. `reconcileOutbox()` (run at each history refresh): key still queued -> row stays "Waiting for network"; key gone -> the server created it, the local row is deleted and the server ride arrives with the refresh; outbox gave up -> row becomes "Not sent". `PassengerViewModel.resolvePendingRide()` swaps the real ride into the waiting screen once the key is confirmed (poll every 4 s while online and pending).
- Visible states: "Finding a driver" screen phase `PENDING_SYNC` (existing honest text, radar still), My Trips row badge, trip details badge, parcel tracking banner (existing).

## SMS fallback
- Only offered when **both** are true: a gateway number is configured (`-Pbubu.smsGateway=+213...` -> `BuildConfig.SMS_GATEWAY_NUMBER`; empty by default, the number is never invented) **and** the server capability `offline_sms_intake` is not off. Otherwise the entries (All services row, "Request by SMS" on the offline confirm screen) are removed.
- The SMS is composed in the system SMS app (`ACTION_SENDTO`); the app cannot know whether the user pressed send, so it is never shown as sent. The request becomes "booked" only when the server reports `MATCHED` + ride id.

## Capability-gated entries (removed, not greyed out)
`women_driver_option`, `offline_sms_intake` (+ configured gateway), `mesh_sync`, `food_ordering`, `bubu_ai` (assistant card). Unknown capabilities / endpoint down = available (`Capabilities` default). Business (hub, tile, sheet) and the "digital payment" row were removed because no backend exists for them.

## Tested vs NOT tested
| Item | Unit (JVM) | Paparazzi | Device |
|---|---|---|---|
| `OutboxRules` (stale, failed-not-resent) | yes (`PassengerWomenOutboxTest`) | - | NO |
| Capability gating (`PassengerFeatures`), wire format of `client_event_id` / `prefer_female_driver` / `gender` omitted when null | yes | - | NO |
| `SavedPlacesCache` round trip + fallback | yes | - | NO |
| Waiting / not-sent rows, offline confirm, no-SMS services | - | yes (`PassengerWomenShots*`) | NO |
| `reconcileOutbox`, `resolvePendingRide`, `syncAll` against Room + a real WorkManager | **no** (needs Room/Android instrumentation) | - | NO |
| WorkManager firing on reconnect, doze, process death, Android 12+ background limits | - | - | **NO** |
| Real `/sync/queue` replay of a women-driver ride (403 inside the batch result) | no | - | NO (server side covered by the backend tests) |
| Real connectivity transitions (`NetworkMonitor`) | - | - | NO |

## Known gaps
- A queued ride replayed through `/sync/queue` that the server refuses (403 women-driver) ends as "Not sent" with the generic error, not the women-specific message (the batch result carries no code the client keeps).
- `resolvePendingRide` assumes one open request at a time (the newest active server ride is the queued one).
- Saved-place edits offline are refused (not queued), by design.
