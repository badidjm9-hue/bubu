# BUBU Mesh (offline BLE relay) — Android status (honest)

**Status: NOT production-ready. Radio behaviour (BLE advertise / scan / GATT between real phones) is NOT VERIFIED.**
Everything below that says "tested" was tested on the JVM only. No physical device has been used. Do not mark Mesh complete
from unit tests.

Branch `redesign/bubu-premium`. Architecture = application-level BLE GATT store-carry-forward (NOT Bluetooth SIG Mesh), per
`design/stitch_reference/bubu_offline_mesh_gps_sos_architecture_feasibility.md` and `design/CONTRACTS_V2.md` §3.

## 1. What exists (files)

| Layer | Files (all under `android/app/src/main/java/dz/kherja/app/`) |
|---|---|
| Core (pure Kotlin) | `mesh/core/MeshEnvelope.kt` (BUBU_MESH_V1 + canonical signing string), `MeshCrypto.kt` (ECDSA P-256), `MeshValidator.kt`, `MeshRelay.kt` (DedupCache, PeerRateLimiter, RelayPolicy, MeshRelayEngine), `MeshChunking.kt` (chunk/reassemble + CRC32, frames, HELLO), `MeshRequestState.kt` (state machine), `MeshPayloads.kt` |
| Outbox / store | `mesh/MeshOutbox.kt` (public API), `mesh/MeshNode.kt`, `mesh/data/MeshDatabase.kt` (separate Room DB `bubu_mesh.db`, v1), `mesh/data/MeshStores.kt` |
| BLE | `mesh/ble/MeshBle.kt` (UUIDs, advert codec, battery policy, permissions), `mesh/ble/MeshGatt.kt` (GATT server + client), `mesh/ble/MeshRelayService.kt` (foreground service, type connectedDevice) |
| Sync | `mesh/sync/MeshSync.kt` (POST /mesh/sync, POST /devices/keys, GET /mesh/requests/:id, PATCH /users/me consent), `mesh/sync/MeshApi.kt` (Retrofit + WorkManager `MeshSyncWorker`) |
| Runtime | `mesh/MeshRuntime.kt` (Keystore signer alias `bubu_mesh_device`, prefs, lazily built graph) |
| UI m01–m06 | `ui/screens/mesh/MeshHubScreens.kt` (m01, m02), `MeshDetailScreens.kt` (m03–m06), `MeshComponents.kt`, `MeshUiModels.kt`, `MeshEntry.kt` (nav hook + SOS bridge) |
| Strings | `res/values{,-ar,-fr}/glass_mesh_strings.xml` (EN/AR/FR parity checked with `design/tools/check_strings.py`) |
| Manifest (additive) | BLUETOOTH/BLUETOOTH_ADMIN maxSdk 30, BLUETOOTH_SCAN `neverForLocation`, BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT, FOREGROUND_SERVICE, FOREGROUND_SERVICE_CONNECTED_DEVICE, `bluetooth_le` required=false, `<service .mesh.ble.MeshRelayService foregroundServiceType="connectedDevice">` |

m07/m08 (SOS, emergency contacts) are implemented by the SOS work in `ui/screens/safety/SafetyGlass.kt`; the mesh side only
provides the channel: `MeshEntry.installSosBridge()` sets `SosMeshBridge.enqueueSos` → `MeshOutbox.enqueueSos` (SOS_ALERT
envelope reusing the same `client_event_id` as POST /sos). Not duplicated here.

## 2. Wire format — checked against the real backend (backend/server/server.js `processEnvelope`, openapi MeshEnvelope)

- **Times** `created_at_utc` / `expires_at_utc` = UTC epoch **milliseconds** (Long). Server `meshTime()` accepts epoch ms
  (number or 10–16 digit string) or ISO-8601 → **no mismatch**. Server limits: TTL ≤ 24 h, clock skew 5 min, payload ≤ 8192 chars;
  Android is stricter (TTL ≤ 30 min, skew 2 min, payload ≤ 2048) — compatible.
- **Canonical signing input** — identical on both sides:
  `BUBU_MESH_V1|protocol_version|message_id|request_id|origin_device_id|created_at_utc|expires_at_utc|max_hops|message_type|payload`
  (`hop_count` excluded; `signature` = base64 DER ECDSA P-256/SHA-256). Verified end-to-end (§3a).
- `origin_public_key_spki_b64` (additive, for offline integrity checks) is ignored by the server, which verifies with the key
  registered via `POST /devices/keys` — confirmed (a valid signature by an unregistered key → `bad_signature`).
- **Payloads — mismatches found and FIXED on Android (2026-12-04):** the server runs the normal create functions on the payload,
  so Android now sends exactly those bodies:
  - RIDE_REQUEST = `POST /rides` body: `{pickup:{address_text, latitude, longitude}, dropoff:{address_text}, vehicle_type, proposed_fare, payment_method:"cash", pickup_accuracy_m}`
    (was `{vehicle, pickup_lat, …, proposed_fare_dzd}` → would have been `invalid`). Unnamed pickup → `address_text` "GPS lat, lng" (never an invented address).
    `proposed_fare` is bounded by the server to 50–300 % of its estimate (without dropoff coords the server assumes 5.2 km) → out of range = `invalid` → FAILED.
  - DELIVERY_REQUEST = `POST /goods-deliveries` body `{kind:"goods", category, pickup, dropoff, fare, description, payment_method}`. Parcels over mesh are not offered (server needs recipient_phone).
  - SOS_ALERT `captured_at` is now **ISO-8601** (server `createSosCore` requires ISO there; envelope times stay epoch ms).
  - DRIVER_ACK `{request_message_id, fare_dzd, vehicle, driver_ephemeral_id}` works: the server resolves the ride by request_id
    (it must be the ONLY mesh ride with that request_id, and the RIDE_REQUEST must have been synced first → Android uploads
    requests before acks).
  - CANCEL resolves by request_id; a cancel for a request that never reached the server → `invalid (NOT_FOUND)` → FAILED (honest).
- **BOOKING_CONFIRM gap (contract/backend):** the server's BOOKING_CONFIRM needs `payload.offer_id` (the driver_offers row created when
  the DRIVER_ACK syncs). An offline passenger cannot know it, so **Android does not upload BOOKING_CONFIRM**; it is a mesh-only
  message telling the driver the passenger agreed. The binding confirmation is done online in the normal offers screen after
  CONFIRMED_BY_BACKEND (server-authoritative, passenger-controlled). If the backend wants offline confirmations, it should resolve
  the offer from (request_id, ack message_id / driver device) — lead decision.
- `/mesh/sync` results read as `{message_id, result (alias status), resource_id, resource_type, detail}`. `duplicate` with a
  `resource_id` → CONFIRMED_BY_BACKEND directly; without → GET /mesh/requests/:id.
- A mesh RIDE/DELIVERY request becomes a **normal backend request** (ride `sync_state` pending_sync → confirmed_online) only when
  `/mesh/sync` answers `accepted`/`duplicate(resource_id)` → `resource_id` goes to the app's normal ride screen (`onOpenLiveRequest`).

## 3a. REAL END-TO-END CHECK against a local backend (2026-12-04) — PASSED

Own server: `PORT=8197 KHERJA_DB=<scratchpad>/mesh-e2e.db DEMO_OTP=true node backend/server/server.js` (Node 22), started and
stopped by this agent only. Test: `app/src/test/java/dz/kherja/app/mesh/MeshBackendE2ETest.kt` (skipped unless `MESH_E2E_BASE` is
set; run with `MESH_E2E_BASE=http://localhost:8197/api/v1`). It uses Android's own signer code path (JCA key — the Android Keystore
itself is not on the JVM), canonical string, `MeshOutbox`, `MeshSyncService`, the Retrofit `MeshApi` and kotlinx serialization.
Result: **1/1 passed, 17 × POST /mesh/sync 200**:
1. `/devices/keys` 201 → own RIDE_REQUEST `accepted` → real ride id; `GET /mesh/requests/:id` returns that ride.
2. Replay of the same envelope (hop_count 2) → `duplicate` with the same resource_id.
3. Tampered payload (fare 400→250) → `bad_signature`; signature from another key → `bad_signature`.
4. Relay user uploads a carried envelope: `invalid (relay_consent_required)` → after `PATCH /users/me {mesh_relay_enabled:true}` → accepted; the origin then gets `duplicate(resource_id)` → CONFIRMED_BY_BACKEND.
5. Signed DRIVER_ACK from a real admin-approved driver → accepted (driver_offers thread).
6. SOS_ALERT over mesh → accepted (sos_alert). Offline-cancelled request: not uploaded, CANCEL → `invalid NOT_FOUND`, no ride created (404 on /mesh/requests).

This proves wire/crypto compatibility only. It does **not** exercise BLE.

## 3. SIMULATED (JVM unit tests — what exactly was simulated)

Command: `./gradlew :app:testPassengerDebugUnitTest --tests 'dz.kherja.app.mesh.*'` — **70 tests, 0 failures, 1 skipped** (the E2E test
without `MESH_E2E_BASE`) on both passengerDebug and driverDebug (62 logic tests + 7 Paparazzi test methods rendering 26 PNGs).

| Capability | Test class (`app/src/test/java/dz/kherja/app/mesh/`) | What is simulated / NOT covered |
|---|---|---|
| Envelope + signature (9) | `MeshEnvelopeSignatureTest` | java.security EC keys (NOT the Android Keystore). Tampered payload / header / key / empty signature rejected; hop_count increment keeps signature valid; JSON field names; validator limits (max_hops ≤ 5, lifetime ≤ 30 min, clock skew, id charset). |
| Dedup, TTL/hops, rate limit, relay rules (15) | `MeshRelayPolicyTest` | Bounded LRU with expiry; hop_count < max_hops and +1 on forward; expired never accepted/forwarded; never back to sender or origin (device tag); at most once per peer; 10/min/peer inbound + outbound; SOS first. Time is a fake clock. |
| Chunking / reassembly (8) | `MeshChunkingTest` | MTU 23/185/247/517 sizes, reorder, duplication, loss + timeout + retransmit, CRC corruption, two interleaved senders, malformed input. Bytes only — no GATT stack. |
| State machine (8) | `MeshStateMachineTest` | All transitions incl. "ack only when a signed DRIVER_ACK verifies", confirm requires ack, expiry, terminal states, backend authority. |
| Outbox + multi-hop + sync (13) | `MeshOutboxFlowTest` | 4 simulated phones (`SimPhone`, in-memory stores, no radio): passenger → relay → relay → driver (hop 3) and the signed ack back; forged ack ignored; no-consent bystander carries nothing; cancel; expiry; fake `MeshBackend` for key registration, `accepted / duplicate / expired / bad_signature`, failure keeps items queued; advert codec; battery policy never > 1 scan start / 30 s. |
| iOS / no-service-data scan peers (5) | `MeshScanPeerTest` | Scan result with the BUBU service UUID but WITHOUT service data (iOS cannot advertise service data) is accepted as a peer with unknown flags (id = hash of its rotating BLE address, real id/role learned in the GATT HELLO, every envelope still signature-checked); results without the UUID ignored; we always initiate to such peers; lower-id tie-break between Android peers; cooldown. Pure logic — real iOS adverts NOT tested. |
| UI mapping (4) | `MeshUiMappingTest` | TTL/short id, honest chips (WAITING_FOR_SYNC is never "Synced"), driver list filters, trip only after verified ack + passenger confirm. |
| Screens (Paparazzi) | `MeshScreenshotTest`, `MeshArabicScreenshotTest` | m01 ×5 states, m02 ×2, m03 ×3, m04 ×6, m05 ×2, m06 ×2, + 6 Arabic RTL. PNGs in `android/app/src/test/snapshots/images/dz.kherja.app.mesh_*`. Viewed next to `design-reference/png/m0*.png` (Aqua). Reduced-motion frames. |

Not simulated anywhere: Room DAO on a device (in-memory store used in tests), Android Keystore signing, WorkManager scheduling,
the foreground service lifecycle, any Bluetooth callback.

### Screen comparison (rendered vs Aqua reference) — deliberate, honest deviations
- "E2E AES", "X25519 + ChaCha20-Poly1305", "Ed25519 ID", "Verified E2E signature", "Payload unreadable", "Signed Driver Cert / Verified"
  are **not shown**: v1 is signed (P-256) but NOT end-to-end encrypted and there are no backend-issued driver certificates.
  Replaced by "P-256 SIGNED", "Signature valid", "Signed device key (P-256)", and the m04 body says relays can read the minimal request.
- m01: fare is the passenger's own offer (stepper, 50 DZD steps) — no invented prices; destination is a text field; an
  outbox list with honest states and the battery/background notice are added below the Stitch content.
- m03: peers are identified only by rotating `eph_`/`drv_` ids + RSSI + platform flag; the "Verified" badge is replaced by the
  signal chip; iOS node uses the `devices` glyph (no `smartphone` symbol installed).
- m04: the relay path shows only what this phone can observe (the peers it handed the request to, and the hop count carried by the
  driver's ack) — never an invented chain.
- m06: driver shown as `drv_<ephemeral id>` (no names over the mesh); "encrypted local storage" replaced by "app-private storage"
  (bubu_mesh.db is not SQLCipher-encrypted).
- Radar animation (m02 request card) = transform-only scale 1 → 1.015 (BubuMotionSpec.Radar*), disabled under Reduce Motion;
  text colours untouched.

## 4. OS-RESTRICTION ANALYSIS (Android 8–15; from the official docs, cited)

| Topic | What Android allows (source) | What the code does |
|---|---|---|
| BLE permissions 12+ (API 31+) | BLUETOOTH_SCAN / ADVERTISE / CONNECT are runtime ("Nearby devices") permissions; legacy BLUETOOTH/BLUETOOTH_ADMIN should carry `maxSdkVersion=30`; `neverForLocation` may be set when scan results never derive location, and then "some BLE beacons are filtered from the scan results". — developer.android.com/develop/connectivity/bluetooth/bt-permissions | Declared exactly so; requested from a user tap (`MeshEntry.rememberRadioFixer`). Our own adverts are not beacons, but **whether neverForLocation filters BUBU adverts on any OEM is NOT VERIFIED**. |
| API 26–30 scanning | "ACCESS_FINE_LOCATION is necessary because, on Android 11 and lower, a Bluetooth scan could potentially be used to gather information about the location"; on Android 10/11 a *service* that discovers devices must also declare ACCESS_BACKGROUND_LOCATION. — same page | Fine location requested; location-services-off is detected (`MeshPermissions.locationOk`) and shown. **ACCESS_BACKGROUND_LOCATION is NOT requested** → on Android 10/11 scanning from the service while the app is in the background is expected NOT to return results. Documented limitation. |
| Foreground service type (14+) | Type must be declared; `connectedDevice` needs FOREGROUND_SERVICE_CONNECTED_DEVICE + one granted runtime permission among BLUETOOTH_CONNECT/ADVERTISE/SCAN (or others) **before** `startForeground`. Play Console requires the FGS type declaration. — developer.android.com/develop/background-work/services/fgs/service-types | Service checks permissions first and calls `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)`. **Play Console FGS declaration not done** (release task). |
| Background FGS start (12+) | Apps targeting 12+ "can't start foreground services while the app is running in the background" except listed cases (user action on a notification/activity, etc.) → ForegroundServiceStartNotAllowedException. — .../fgs/restrictions-bg-start | Started only from a UI tap; `START_NOT_STICKY` (no background restart). After the OS kills it, the user must reopen BUBU. |
| Doze / App Standby | Doze suspends network, ignores wakelocks, defers JobScheduler/WorkManager to maintenance windows. Battery-optimisation exemption via ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS is Play-policy-restricted; "Safety app" is listed as acceptable. — developer.android.com/training/monitoring-device-state/doze-standby | Sync uses WorkManager (CONNECTED) → may wait for a maintenance window. No exemption is requested (product/Play decision). BLE callbacks under Doze with an FGS: **NOT VERIFIED**. |
| Scan throttling | AOSP Bluetooth stack: an app starting more than `scan_quota_count` = **5** scans within `scan_quota_window_millis` = **30 s** is "scanning too frequently" (results suppressed); scans longer than 10 min are forced to opportunistic; unfiltered scans are paused while the screen is off; screen-off scan windows are downgraded (LOW_POWER 512 ms / 10 240 ms). — AOSP `packages/modules/Bluetooth/.../btservice/AdapterService.java` (DEFAULT_SCAN_QUOTA_COUNT=5, DEFAULT_SCAN_QUOTA_WINDOW_MILLIS=30 s, DEFAULT_SCAN_TIMEOUT_MILLIS=10 min), `le_scan/AppScanStats.java`, `le_scan/ScanManager.java` | Duty cycle never starts more than 1 scan / 30 s (unit-tested), each scan ≤ 10 s, always with a service-UUID ScanFilter (so not paused as "unfiltered"). Screen-off discovery latency will be much worse than screen-on — **NOT MEASURED**. Google's guide: "Never scan on a loop, and always set a time limit" — developer.android.com/develop/connectivity/bluetooth/ble/find-ble-devices. |
| Advertising | Legacy advertising PDU = 31 bytes; a 128-bit service UUID uses 18. | Service UUID in the advert, 4-byte service data (ephemeral id + flags) in the scan response, no device name. Devices without `bluetoothLeAdvertiser` (some low-end phones) → UNSUPPORTED status; they can still act as GATT central. |
| GATT | ATT MTU defaults to 23; Android allows `requestMtu` up to 517. GATT link encryption requires pairing/bonding (system dialog). | Chunks fit any MTU (13-byte header); MTU 517 requested. Characteristics are **unencrypted** (no pairing prompt per peer) — contract's "per-hop GATT encryption" is therefore **not implemented**; integrity comes from origin signatures only. Needs a product decision. |
| OEM battery killers | Not in AOSP docs; vendors (Xiaomi/MIUI, Huawei, Oppo/ColorOS, Samsung "sleeping apps") kill or freeze FGS apps. | Not mitigated. UI states: "BLE relay works while BUBU is open or the relay service is running; Android may stop background scanning (battery optimisation)." |
| iOS peers | iOS apps cannot put service data in adverts; a backgrounded iOS app moves service UUIDs to the Apple "overflow area", visible only to iOS scanners; background scanning is coalesced (architecture doc §5). | Android scan filters on the BUBU service UUID and accepts adverts **without** service data (iOS foreground); identity/role come from the GATT HELLO; Android always initiates to such peers. A backgrounded iOS device is expected to be invisible to Android. Android↔iOS NOT TESTED. |

## 5. PHYSICAL-DEVICE TESTS — **NONE RUN. NOT TESTED HERE.** Exact plan

Devices (minimum): A = Pixel 7/8 (Android 14/15), B = Samsung A-series (Android 13/14, One UI), C = Xiaomi/Redmi (MIUI/HyperOS, Android 12+),
D = an Android 10 or 11 phone, E = Android 8.x phone (minSdk 26). Backend reachable from one phone (staging or local + adb reverse).
Install passenger build on A, D, E; driver build on B; relay (passenger build) on C. Enable `adb logcat -s BubuMeshService BubuMeshGatt`.

| # | Steps | Expected |
|---|---|---|
| P1 Permissions | Fresh install on A (14) and D (11). Open mesh hub, toggle relay. | A: "Nearby devices" dialog (+ notifications); D: location dialog; denying shows "Nearby-devices permission needed" + Allow; Location off on D shows the location banner. |
| P2 FGS | Start relay on A; check `adb shell dumpsys activity services dz.bubu.passenger`. | Service foreground, type connectedDevice, persistent notification with "Stop relay". No ForegroundServiceStartNotAllowedException. |
| P3 Discovery | A and B within 2 m, both relay on, screens on. | Each sees the other in m03 within ≤ 45 s; ids `eph_…`/`drv_…` only; RSSI plausible; ids rotate after 15 min. |
| P4 One hop | A airplane mode + BT on, broadcast ride (850 DZD). B (driver, accepting) near A. | B m02 lists the request (1 hop) with correct fare/destination; A shows RELAYED(1). |
| P5 Signed ack | B taps Accept. | A m04 → DRIVER_ACK_RECEIVED; Confirm enabled; after Confirm → WAITING_FOR_SYNC, BOOKING_CONFIRM queued. |
| P6 Multi-hop | A — C — B chain, 25–40 m apart so A cannot reach B directly (verify in m03), A and B offline, C relay on. | B receives with hop 2; ack returns via C; no duplicates in logs; C never sends A's request back to A. |
| P7 3–4 hops | Add D (and E) to the chain. | hop_count increments per hop; nothing forwarded at hop_count = max_hops (5). |
| P8 Sync via relay | C turns mobile data on. | C uploads carried envelopes (`/mesh/sync` 200, results accepted); later A (online) gets CONFIRMED_BY_BACKEND via duplicate + GET /mesh/requests/:id; backend shows ONE request. |
| P9 Sync by origin | Repeat P4, then A goes online. | `/devices/keys` once, `/mesh/sync` accepted → CONFIRMED_BY_BACKEND; "Open live request" routes to the normal ride screen. |
| P10 Expiry | Broadcast, keep all phones offline > 10 min. | EXPIRED on A; relays stop forwarding; server answers `expired` if uploaded later. |
| P11 Flood / rate limit | Debug build sending 30 envelopes/min from one phone. | Receiver accepts ≤ 10/min from that peer; logs RateLimited. |
| P12 Tamper | Debug build that alters payload after signing. | Receivers drop (BadSignature); server answers bad_signature. |
| P13 BT off / on | Turn BT off while relay runs. | Service stops, hub shows "Bluetooth is off" + Turn on. |
| P14 Background / Doze | Relay running, screen off 30 min; then `adb shell dumpsys deviceidle force-idle`. | Record whether scans/connections still happen (logcat timestamps) on A, B, C. Expected degradation; document per OEM. |
| P15 OEM killer | C (MIUI) with default battery settings, app swiped away. | Record if/when the service dies. |
| P16 Android 10/11 background | D: relay on, app backgrounded. | Expect no scan results (no ACCESS_BACKGROUND_LOCATION) — confirm and document. |
| P17 MTU | Log negotiated MTU per pair (A↔B, A↔E). | Exchange completes even at MTU 23. |
| P18 SOS over mesh | SafetyGlass SOS while offline → mesh channel "Queued"; relay reaches internet. | Server shows SOS with source=mesh and the same client_event_id (no duplicate when the online POST also lands). |
| P19 Battery | 1 h relay on A at 50 % battery, screen off. | Measure drain (Battery Historian); < 15 % → pause path triggers; SOS still runs. |
| P20 Android↔iOS | When the iOS client exists: iOS foreground ↔ Android. | Exchange works with iOS in foreground; iOS background expected to fail — document. |

## 6. Known gaps / risks
- Not end-to-end encrypted; relays can read area, destination label and fare (contract: documented limitation). No per-hop GATT encryption.
- No backend-issued driver certificates → offline "Signature valid" proves integrity, not that the signer is a vetted driver.
- `bubu_mesh.db` is app-private but not SQLCipher-encrypted.
- Keystore unusable → ephemeral JCA key fallback (new key each process; re-registers via /devices/keys).
- A relay can rewrite hop_count (unsigned by design); bounded by dedup + expiry + rate limits.
- Android 10/11 background scanning; Doze; OEM killers; screen-off latency — see §4/§5. Background behaviour is NOT guaranteed.
- BOOKING_CONFIRM is not uploaded (server needs offer_id, see §2). Delivery over mesh = goods only (no parcels).
