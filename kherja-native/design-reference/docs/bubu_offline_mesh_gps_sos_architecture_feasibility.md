# BUBU — Advanced Offline Mesh Network, GPS & SOS Safety Architecture

## 1. Repository & Feasibility Audit

### Current Workspace State
- **Existing Assets**: BUBU Design System (`DESIGN.md`, `tailwind.config.js`), Component Kit (`components/*.html`), and 60+ static HTML/CSS/JS UI prototypes across Passenger, Driver, Admin, and BUBU AI (`screens/`).
- **Missing Implementation Layers**: There is currently **no native Android (Kotlin), native iOS (Swift), or backend/database codebase** in this workspace. All screens are interactive UI specifications and design contracts; live BLE, GPS, SMS, cryptography, and server synchronization must be built in the native mobile and backend repositories.

---

## 2. BLE Architecture Evaluation: Standard BLE Mesh vs. Application-Level BLE GATT Relay

| Dimension | Bluetooth SIG Mesh | Application-Level BLE GATT + Store-Carry-Forward (Recommended) |
| :--- | :--- | :--- |
| **Payload Size** | 11-byte unsegmented / ~380-byte segmented PDUs | Flexible chunked GATT payloads (encrypted ride/SOS packets ~512B–2KB) |
| **iOS Compatibility** | No native `CoreBluetooth` Mesh stack; requires custom provisioning & continuous connection | Uses standard `CoreBluetooth` (`CBCentralManager` / `CBPeripheralManager`) |
| **Mobility & Churn** | Designed for static IoT nodes; provisioning overhead breaks fast-moving vehicles | Stateless/ephemeral peer discovery; handles nodes entering/leaving range |
| **Privacy** | Network/App keys shared across mesh subnet | End-to-end encrypted per-request/per-recipient; relays cannot read ride PII |
| **Decision** | Rejected for mobile ride-hailing | **Selected** — custom store-carry-forward relay over BLE GATT |

---

## 3. GPS + Bluetooth Separation of Responsibilities

- **GPS / Location Services**: Captures pickup coordinates, destination coordinates, active trip checkpoints, and SOS coordinates with UTC timestamp and horizontal accuracy (`accuracy_meters`). **GPS never transmits data.**
- **Bluetooth LE (BLE)**: Discovers nearby opted-in BUBU devices, establishes short-lived GATT sessions, exchanges encrypted multi-hop packets, and relays driver responses back to the passenger.

---

## 4. Secure Multi-Hop Protocol Specification

Every packet transmitted over BLE GATT (`BUBU_MESH_V1`) uses the following envelope:

```json
{
  "protocol_version": 1,
  "message_id": "0193a8f2-7c1b-7000-8a11-4f9e2b10c301",
  "request_id": "req_offline_9941a",
  "origin_ephemeral_id": "eph_7f3a91c0",
  "routing_hint": "zone_dz_16_algiers_centre",
  "created_at_utc": 1796261400000,
  "expires_at_utc": 1796262000000,
  "hop_count": 2,
  "max_hops": 5,
  "message_type": "RIDE_OFFER | DRIVER_ACK | BOOKING_CONFIRM | SOS_ALERT | CANCEL",
  "encrypted_payload": "<base64_x25519_chacha20_poly1305_ciphertext>",
  "signature": "<ed25519_signature_over_header_and_ciphertext>",
  "dup_hash": "sha256(message_id + request_id)"
}
```

### Security & Anti-Abuse Controls
1. **End-to-End Encryption**: Payloads (precise GPS coordinates, fare, passenger/driver names) are encrypted with X25519 + ChaCha20-Poly1305. Intermediate relay devices only inspect `routing_hint`, `ttl`, `hop_count`, and `dup_hash`.
2. **No Trust by BLE Name Alone**: Advertising a BUBU Service UUID never grants trust. Drivers carry offline-cached **Ed25519 certificates** signed by BUBU's backend; passengers verify driver signatures locally.
3. **Replay & Flood Protection**: Relays maintain a bounded LRU cache of `(message_id, dup_hash)` with `expires_at_utc` eviction, enforce `hop_count < max_hops`, and apply per-peer rate limits (max 10 packets/minute/peer).
4. **Explicit User Consent**: Relay participation is strictly opt-in and toggleable at any time in Passenger and Driver Mesh settings.

---

## 5. Platform Feasibility Audit: Android vs. iOS

### Android (API 31–35+)
- **APIs**: `BluetoothLeAdvertiser`, `BluetoothLeScanner`, `BluetoothGattServer`, `BluetoothGatt`, `FusedLocationProviderClient`, `SmsManager` (GSM fallback).
- **Permissions**: `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`, `ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION` (only during active trip/SOS), `SEND_SMS`.
- **Background Execution**: Reliable background BLE relay requires a **Foreground Service** (`foregroundServiceType="connectedDevice|location"`) with a persistent notification. Without it, Android Doze throttles BLE scans.
- **Local Storage**: **Room + SQLCipher** for encrypted durable event logs + `WorkManager` (`NetworkType.CONNECTED`) for idempotent sync.

### iOS (iOS 17+)
- **APIs**: `CBCentralManager`, `CBPeripheralManager` (`CoreBluetooth`), `CLLocationManager` (`CoreLocation`), **SwiftData** (iOS 17+ persistent storage).
- **Honest Background BLE Limitations**:
  - iOS **does not support continuous unrestricted background BLE mesh relay** when the app is suspended or terminated.
  - In background mode (`bluetooth-peripheral`), `CBPeripheralManager` strips the local name and places service UUIDs in Apple's proprietary overflow area (discoverable only by other iOS devices explicitly scanning for that exact UUID). Background scanning (`bluetooth-central`) is heavily coalesced/throttled by iOS.
  - **Honest Fallback**: Full multi-hop relay operates reliably when the iOS app is **in the foreground** (or during an active trip with `allowsBackgroundLocationUpdates` active). When backgrounded, iOS relies on `CoreBluetooth` State Preservation/Restoration for wake-on-event and stores pending events durably in SwiftData until foregrounded or online.
- **iOS SMS Limitation**: `MFMessageComposeViewController` requires **manual user confirmation** to send an SMS; iOS prohibits silent background SMS sending.

---

## 6. Offline Ride Booking & Conflict-Free Sync Rules

1. **Booking State Machine**: `CREATED_OFFLINE` → `RELAYED` → `DRIVER_ACCEPTED` → `PASSENGER_CONFIRMED` → `TRIP_ACTIVE_OFFLINE` → `TRIP_COMPLETED_OFFLINE` → `SYNCED`.
2. **Never Assume Confirmation**: Sending a request, discovering a BLE peer, or receiving a driver ACK never confirms a ride. The passenger must explicitly tap **Confirm & Request** to lock the offline agreement.
3. **Server-Authoritative Online Rules**: Online bookings continue using server-authoritative pricing. Offline bookings record the agreed fare and signed driver/passenger events locally; on reconnection, `POST /v1/offline-sync/batch` validates signatures, deduplicates by `event_id`, flags conflicting double-bookings, and records sync status for Admin review.

---

## 7. Required Native, Backend & Admin Components

- **Android Modules**: `BleMeshService`, `GattRelayManager`, `CryptoEnvelope` (Tink/Libsodium), `OfflineLocationTracker`, `EncryptedEventStore` (Room+SQLCipher), `SyncWorker`, `SosSmsDispatcher`.
- **iOS Modules**: `CoreBluetoothMeshManager`, `ForegroundRelayCoordinator`, `CryptoKitEnvelope`, `CoreLocationTracker`, `SwiftDataEventStore`, `BackgroundSyncTask`, `SosMessageComposer`.
- **Backend & DB**: `offline_mesh_events`, `offline_ride_agreements`, `sos_incidents`, `admin_audit_logs` tables; idempotent batch sync API; SOS incident intake & SMS/push fan-out; RBAC-enforced Admin endpoints.
- **Multi-Device Test Plan**: Physical device matrix (Android-to-Android, Android-to-iOS foreground, iOS-to-iOS, 3–4 hop relay with airplane mode enabled, range drop/reconnect, duplicate flood test, and offline-to-online conflict sync). No simulated/mock GPS or fake BLE claims.
