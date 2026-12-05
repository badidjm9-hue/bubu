# Driver app: what works offline (2026-12-05)

Scope: `dz.bubu.driver` (Android). **No device or emulator was available.** "Tested (JVM)" = JUnit on the build machine (`DriverWomenOfflineTest`, `PinLogicTest`, `RoomMigrationTest`, `SyncBackoffTest`, `MeshOutboxFlowTest`...). "NOT tested" = needs a phone.
Server side was exercised with `design/tools/driver_v3_probe.js` (local backend, own port, scratch DB, real P-256 signatures): output in the section at the end.

## Works with no connection

| Capability | How it behaves | Tested (JVM) | NOT tested on a device |
|---|---|---|---|
| Confirm a delivery with the 6-digit (or legacy 4) PIN | Screen shows "Confirm offline". The event `{event_id, order_type, order_id, pin, confirmed_at_device, device_id, signature}` is signed with the Android-Keystore EC P-256 key, written to Room (`stored_pin_confirmations`, PIN AES-GCM encrypted), and shown as **"Confirmed offline, waiting for sync"** (never "Delivered") | status mapping, "queued is never delivered", signing payload string (PinLogicTest, DriverWomenOfflineTest) | Keystore signing/encryption (`DeviceKeyManager`, `FieldCipher`), Room write |
| Sync on reconnect | App-level collector (`KherjaApp`) + WorkManager one-shot (now also scheduled the moment an event is queued, network-constrained, exponential backoff). `POST /sync/delivery-confirmations`, **50 events per request**, oldest first | batching 120 -> 50/50/20, per-event result mapping, transport failure keeps `PENDING_SYNC` + counts attempts, backoff curve 2 s ... 60 s cap (SyncBackoffTest) | WorkManager scheduling, a real network drop |
| Replay safety | Event id is a UUID persisted BEFORE any network call; a retry after a lost reply is answered `duplicate` by the server and shown as delivered (once). A row with a final answer is never rewritten | `applyResult` / `applyFailure` on final rows, lost-reply scenario | Race between app collector and worker (guarded by one mutex, single process) |
| Rejected / final sync states | `verified`, `duplicate` = delivered, job closes automatically (even if the driver left the screen). `rejected_pin` / `rejected_signature` = red state + **"Enter the PIN again online"** (online confirm needs no signature). `expired`, `locked`, `invalid` (unknown order / not yours / cancelled) = red state + contact support. Unreadable stored PIN = `INVALID` (used to wait forever) | all result strings, `invalid` (new), retry rules | the screens on a device (Paparazzi EN/AR/FR renders only) |
| Room schema | v1 -> v2 -> v3 migrations keep pending sync rows; `stored_pin_confirmations` columns checked against the exported schema | `RoomMigrationTest` (real SQLite via sqlite-jdbc) | Migration on a real upgrade |
| Active delivery job survives a restart | `kind:id` pointer in SharedPreferences, now second to the server's `GET /drivers/jobs/active` | `ActiveJobParser` (all kinds, malformed bodies) | process death on a device |
| Go offline while disconnected | Queued in the sync queue (`/drivers/offline`) and replayed on reconnect | enqueue rules (SyncBackoffTest only covers backoff) | replay on a device |
| Mesh | Separate subsystem (`design/status/mesh_android.md`). The Profile entry exists only when `GET /config/capabilities` does not report `mesh_sync: false` | `Capabilities` hide rule | BLE on devices |

## Connection drops while the driver is online

* `DriverViewModel.onConnectivity` (fed by `NetworkMonitor` in `DriverGlassFlow`): an online driver who loses the connection sees the red banner **"Connection lost. You are not receiving requests until it returns."** instead of "You are online"; the "requests waiting" banner is hidden; **Accept is disabled** on an open offer (a stale 2 minute offer cannot be "accepted" into the void).
* Position fixes taken during the loss go to an in-memory `LocationBuffer` (50 max). On reconnect the **newest** is sent (`POST /drivers/location`; the server keeps one position and ignores `recorded_at`, so older points are dropped by design), then the profile/queue are re-read (the server's online flag is the truth).
* Going online without a connection is refused with a message (never queued, never faked). Going online no longer sends the centre of Algiers when GPS has no fix: it sends no position.

## Does NOT work offline (says so on screen, nothing is queued or faked)

Accepting / declining / countering a request, trip and delivery steps (pickup -> on my way, arrived, start, complete), cancelling a ride, rating, documents upload, commission payment, withdrawals, earnings / history / commission reads (no cache: skeleton then error with Retry), registration. Location buffer and the PIN queue are NOT persisted beyond what is stated above (the buffer is lost if the process is killed).

## NOT tested

* On a device: Keystore key creation/signing, AES-GCM `FieldCipher`, Room I/O, WorkManager run after reboot, real airplane-mode transitions, GPS, the whole offline PIN round trip end to end.
* `DeliveryPinRepository.syncPending` itself (glue between Room, Keystore and Retrofit): only its pure rules are unit-tested. The server half was run for real with the probe below.
* The PIN column is encrypted; the Room file is not (no SQLCipher), as before.

## Server probe (`design/tools/driver_v3_probe.js`, 2026-12-05)

```
P6 offline event with WRONG pin -> ["rejected_pin"]
P7 offline event with right pin -> ["verified"]
P8 SAME event replayed (lost reply) -> ["duplicate"]
P9 event for unknown order -> ["invalid"]
P10 51 events in one request -> 400 (app sends 50 per request)
P11 jobs/active after delivery -> job=null
```
