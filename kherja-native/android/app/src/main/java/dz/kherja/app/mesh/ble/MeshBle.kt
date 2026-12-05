package dz.kherja.app.mesh.ble

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.security.SecureRandom
import java.util.UUID

/** BUBU mesh GATT identifiers (app-level GATT relay — NOT Bluetooth SIG Mesh). */
object MeshBleIds {
    val SERVICE: UUID = UUID.fromString("830a8f4e-d1e6-4a7c-9514-7f9828a802e0")
    /** Central → peripheral chunks (write with response). */
    val INBOX: UUID = UUID.fromString("24fee56f-e313-4bd1-803c-76dd86227bdf")
    /** Peripheral → central chunks (notify). */
    val OUTBOX: UUID = UUID.fromString("81e3ff09-7dd0-4703-a8a9-a44c69039259")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    const val DESIRED_MTU = 517
}

enum class MeshRadioStatus { STOPPED, STARTING, RUNNING, PAUSED_BATTERY, BLUETOOTH_OFF, PERMISSION_DENIED, LOCATION_OFF, UNSUPPORTED, CONSENT_REQUIRED, ERROR }

/** A nearby BUBU device as shown in the UI: anonymous rotating id + signal only. Never names, phones or MACs. */
data class MeshPeerInfo(
    val ephemeralId: String,
    val rssi: Int,
    val lastSeenAt: Long,
    val relay: Boolean,
    val driver: Boolean,
    val hasData: Boolean,
    val platform: String,
    /** false when the advert had no BUBU service data (iOS): relay/driver/hasData are assumptions until the HELLO. */
    val flagsKnown: Boolean = true,
) {
    val label: String get() = (if (driver) "drv_" else "eph_") + ephemeralId
    val signal: Signal get() = when { rssi >= -65 -> Signal.STRONG; rssi >= -80 -> Signal.FAIR; else -> Signal.WEAK }
    enum class Signal { STRONG, FAIR, WEAK }
}

/**
 * Scan-response service data (4 bytes, fits the 31-byte legacy advertising PDU next to the 128-bit service UUID):
 *   [0..2] ephemeral id (3 random bytes, rotated every [ROTATE_MS]) · [3] flags
 * flags: bit0 relay consent · bit1 driver accepting mesh rides · bit2 has data to send · bit3 iOS.
 */
object MeshAdvert {
    const val ROTATE_MS = 15 * 60_000L
    private val rnd = SecureRandom()

    fun newEphemeralId(): String = ByteArray(3).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }

    fun encode(eph: String, relay: Boolean, driver: Boolean, hasData: Boolean): ByteArray {
        val id = eph.chunked(2).map { it.toInt(16).toByte() }
        require(id.size == 3)
        var f = 0
        if (relay) f = f or 1
        if (driver) f = f or 2
        if (hasData) f = f or 4
        return (id + f.toByte()).toByteArray()
    }

    data class Decoded(val eph: String, val relay: Boolean, val driver: Boolean, val hasData: Boolean, val ios: Boolean)

    /**
     * Turns one scan result (already matched by the BUBU service-UUID ScanFilter) into a peer. iOS CoreBluetooth cannot
     * put service data in its advertisement, so a result WITHOUT our 4-byte service data is still accepted: the peer gets
     * a placeholder id derived from its (rotating, private) BLE address, flags are unknown (treated as "may relay / may
     * have data", platform "unknown"), and its real ephemeral id + role arrive in the GATT HELLO, where every envelope is
     * still signature-checked. Returns null only when the result does not carry the BUBU service UUID at all.
     */
    fun peerFromScan(serviceData: ByteArray?, hasServiceUuid: Boolean, address: String, rssi: Int, now: Long): MeshPeerInfo? {
        val d = decode(serviceData)
        if (d != null) return MeshPeerInfo(d.eph, rssi, now, d.relay, d.driver, d.hasData, if (d.ios) "ios" else "android")
        if (!hasServiceUuid) return null
        val tag = java.security.MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).take(3).joinToString("") { "%02x".format(it) }
        return MeshPeerInfo(tag, rssi, now, relay = true, driver = false, hasData = true, platform = UNKNOWN_PLATFORM, flagsKnown = false)
    }

    const val UNKNOWN_PLATFORM = "unknown"

    /**
     * Who opens the GATT link. Between two Android peers with flags, the lower ephemeral id initiates (no double links).
     * A peer without flags (iOS / no service data) is always initiated by us: an iOS app in the background may not scan
     * or connect at all. Never initiate when neither side has anything to send, and respect a per-peer cooldown.
     */
    fun shouldInitiate(ownEph: String, peer: MeshPeerInfo, weHaveData: Boolean, lastExchangeAt: Long?, now: Long, cooldownMs: Long = 60_000): Boolean {
        if (lastExchangeAt != null && now - lastExchangeAt < cooldownMs) return false
        if (!weHaveData && !peer.hasData) return false
        if (!peer.flagsKnown || peer.platform == "ios") return true
        return ownEph < peer.ephemeralId
    }

    fun decode(b: ByteArray?): Decoded? {
        if (b == null || b.size < 4) return null
        val f = b[3].toInt()
        return Decoded(b.take(3).joinToString("") { "%02x".format(it) }, f and 1 != 0, f and 2 != 0, f and 4 != 0, f and 8 != 0)
    }
}

/**
 * Battery-aware duty cycle (pure; unit-tested). The cycle is never shorter than 30 s, so the app starts at most one
 * scan per 30 s — well under Android 7+'s limit of 5 scan starts per 30 s per app (beyond which scans silently return
 * nothing).
 */
object MeshBatteryPolicy {
    enum class ScanMode { LOW_POWER, BALANCED }
    data class Schedule(val scanWindowMs: Long, val cycleMs: Long, val mode: ScanMode, val advertise: Boolean, val paused: Boolean = false)

    const val LOW_BATTERY = 15

    fun schedule(level: Int, charging: Boolean, powerSave: Boolean, uiVisible: Boolean, ownPending: Boolean, sosPending: Boolean): Schedule = when {
        sosPending -> Schedule(10_000, 30_000, ScanMode.BALANCED, advertise = true)
        charging -> Schedule(10_000, 30_000, if (uiVisible) ScanMode.BALANCED else ScanMode.LOW_POWER, advertise = true)
        level in 0..LOW_BATTERY && !ownPending -> Schedule(0, 120_000, ScanMode.LOW_POWER, advertise = false, paused = true)
        level in 0..LOW_BATTERY -> Schedule(5_000, 120_000, ScanMode.LOW_POWER, advertise = true)
        powerSave -> Schedule(5_000, 90_000, ScanMode.LOW_POWER, advertise = true)
        uiVisible || ownPending -> Schedule(8_000, 30_000, ScanMode.BALANCED, advertise = true)
        else -> Schedule(6_000, 45_000, ScanMode.LOW_POWER, advertise = true)
    }
}

/** Runtime permission + adapter + location-services checks (Android 8–15). */
object MeshPermissions {
    /** Runtime permissions to request before starting the relay service. */
    fun required(sdk: Int = Build.VERSION.SDK_INT): List<String> = if (sdk >= Build.VERSION_CODES.S) {
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        // API 26–30: BLE scan results are only delivered with location permission AND location services on.
        listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    /** POST_NOTIFICATIONS (33+) is optional: the FGS runs without it, but the notification is then hidden from the shade. */
    fun optional(sdk: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdk >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()

    fun missing(ctx: Context): List<String> = required().filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }

    fun bluetoothOn(ctx: Context): Boolean =
        (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true

    fun hasBle(ctx: Context): Boolean = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)

    /** Location services matter for BLE scanning only on API ≤ 30 (12+ uses BLUETOOTH_SCAN neverForLocation). */
    fun locationOk(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return true
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lm.isLocationEnabled
        else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    /** What blocks the radio right now, or null when it can run. */
    fun blocker(ctx: Context, consent: Boolean, ownPending: Boolean): MeshRadioStatus? = when {
        !hasBle(ctx) -> MeshRadioStatus.UNSUPPORTED
        !consent && !ownPending -> MeshRadioStatus.CONSENT_REQUIRED
        missing(ctx).isNotEmpty() -> MeshRadioStatus.PERMISSION_DENIED
        !bluetoothOn(ctx) -> MeshRadioStatus.BLUETOOTH_OFF
        !locationOk(ctx) -> MeshRadioStatus.LOCATION_OFF
        else -> null
    }
}
