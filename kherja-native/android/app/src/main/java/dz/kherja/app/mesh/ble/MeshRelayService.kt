package dz.kherja.app.mesh.ble

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelUuid
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dz.kherja.app.R
import dz.kherja.app.mesh.MeshGraph
import dz.kherja.app.mesh.MeshRuntime
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.sync.MeshSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * User-started foreground service (type connectedDevice) that runs the BLE relay: advertise the BUBU service UUID,
 * low-duty-cycle scan for it, run the GATT server, and open short GATT exchanges with peers.
 *
 * Start ONLY from a user action while the app is visible (Android 12+ forbids starting an FGS from the background;
 * Android 14+ requires the BLUETOOTH_* runtime permission for type connectedDevice BEFORE startForeground).
 * Stops itself when consent is withdrawn, Bluetooth turns off, or a permission disappears; the UI reads
 * [MeshGraph.status]. Background behaviour is NOT guaranteed: OEM battery managers may still kill it.
 */
class MeshRelayService : Service() {
    companion object {
        private const val TAG = "BubuMeshService"
        private const val CHANNEL = "bubu_mesh_relay"
        private const val NOTIF_ID = 0xB0B0
        const val ACTION_STOP = "dz.kherja.app.mesh.STOP"
        @Volatile var uiVisible: Boolean = false

        /** Call from a click handler. Returns the blocker (permission, BT off, …) instead of starting, or null when started. */
        fun start(context: Context): MeshRadioStatus? {
            val g = MeshRuntime.get(context)
            val blocker = MeshPermissions.blocker(context, g.prefs.relayConsent, ownPending = true)
            if (blocker != null) { g._status.value = blocker; return blocker }
            ContextCompat.startForegroundService(context, Intent(context, MeshRelayService::class.java))
            return null
        }

        fun stop(context: Context) { context.startService(Intent(context, MeshRelayService::class.java).setAction(ACTION_STOP)) }
    }

    private lateinit var g: MeshGraph
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
    private var gattServer: MeshGattServer? = null
    private var gattClient: MeshGattClient? = null
    private var eph = MeshAdvert.newEphemeralId()
    private var ephSince = System.currentTimeMillis()
    private var advertising = false
    private var lastAdvertKey = ""
    private val seen = ConcurrentHashMap<String, Pair<MeshPeerInfo, BluetoothDevice>>()
    private val lastExchange = ConcurrentHashMap<String, Long>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        g = MeshRuntime.get(this)
        registerReceiver(btReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { shutdown(MeshRadioStatus.STOPPED); return START_NOT_STICKY }
        val blocker = MeshPermissions.blocker(this, g.prefs.relayConsent, ownPending = true)
        // startForeground must be called promptly after startForegroundService, even if we stop right after.
        val fgsOk = runCatching {
            ServiceCompat.startForeground(this, NOTIF_ID, notification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
        }.isSuccess
        if (!fgsOk || blocker != null) { shutdown(blocker ?: MeshRadioStatus.ERROR); return START_NOT_STICKY }
        if (loop == null) startRadio()
        // Not sticky: after a kill the user restarts it (a sticky restart from the background would be refused on 12+).
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(btReceiver) }
        stopRadio()
        scope.cancel()
        if (g.status.value == MeshRadioStatus.RUNNING || g.status.value == MeshRadioStatus.PAUSED_BATTERY) g._status.value = MeshRadioStatus.STOPPED
        super.onDestroy()
    }

    // ------------------------------------------------------------------ radio
    private fun startRadio() {
        g._status.value = MeshRadioStatus.STARTING
        g._relayedCount.value = 0
        val logic = MeshLinkLogic(g.node, { eph }) { n -> g._relayedCount.value += n }
        gattServer = MeshGattServer(this, scope, logic).takeIf { it.start() }
        gattClient = MeshGattClient(this, scope, logic)
        loop = scope.launch { runLoop() }
    }

    private fun stopRadio() {
        loop?.cancel(); loop = null
        stopScan(); stopAdvertising()
        gattServer?.stop(); gattServer = null
        seen.clear(); g._peers.value = emptyList(); g._eph.value = null
    }

    private suspend fun runLoop() {
        while (scope.isActive) {
            val blocker = MeshPermissions.blocker(this, g.prefs.relayConsent, ownPending = g.node.hasSomethingToSend())
            if (blocker != null) { shutdown(blocker); return }
            runCatching { g.node.housekeeping() }
            if (System.currentTimeMillis() - ephSince > MeshAdvert.ROTATE_MS) { eph = MeshAdvert.newEphemeralId(); ephSince = System.currentTimeMillis(); seen.clear() }
            g._eph.value = eph

            val own = g.outbox.all().filter { !it.snapshot.state.terminal }
            val sched = MeshBatteryPolicy.schedule(batteryLevel(), charging(), powerSave(), uiVisible, own.isNotEmpty(),
                own.any { it.snapshot.messageType == MeshMessageType.SOS_ALERT })
            if (sched.paused) {
                g._status.value = MeshRadioStatus.PAUSED_BATTERY
                stopAdvertising(); delay(sched.cycleMs); continue
            }
            g._status.value = MeshRadioStatus.RUNNING
            val hasData = g.node.hasSomethingToSend()
            if (sched.advertise) startAdvertising(hasData) else stopAdvertising()

            startScan(sched.mode)
            delay(sched.scanWindowMs)
            stopScan()
            publishPeers()

            // Connect to eligible peers: lower ephemeral id initiates (avoids double links); cooldown 60 s per peer.
            val now = System.currentTimeMillis()
            for ((peerEph, pair) in seen.entries.sortedByDescending { it.value.first.rssi }.take(3).map { it.key to it.value }) {
                val (info, device) = pair
                if (!MeshAdvert.shouldInitiate(eph, info, hasData, lastExchange[peerEph], now)) continue
                lastExchange[peerEph] = now
                gattClient?.exchange(device, peerEph)
            }
            if (isOnline()) MeshSyncWorker.schedule(this)
            delay((sched.cycleMs - sched.scanWindowMs).coerceAtLeast(1_000))
        }
    }

    private fun shutdown(status: MeshRadioStatus) {
        stopRadio()
        g._status.value = status
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private val adapter: BluetoothAdapter? get() = (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    @SuppressLint("MissingPermission")
    private fun startAdvertising(hasData: Boolean) {
        val key = "$eph/${g.prefs.relayConsent}/${g.isDriverApp && g.prefs.driverAcceptsMeshRides}/$hasData"
        if (advertising && key == lastAdvertKey) return
        stopAdvertising()
        val adv = adapter?.bluetoothLeAdvertiser ?: run { g._status.value = MeshRadioStatus.UNSUPPORTED; return }
        val settings = AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(true).setTimeout(0).build()
        val data = AdvertiseData.Builder().addServiceUuid(ParcelUuid(MeshBleIds.SERVICE)).setIncludeDeviceName(false).setIncludeTxPowerLevel(false).build()
        val resp = AdvertiseData.Builder().setIncludeDeviceName(false)
            .addServiceData(ParcelUuid(MeshBleIds.SERVICE), MeshAdvert.encode(eph, g.prefs.relayConsent, g.isDriverApp && g.prefs.driverAcceptsMeshRides, hasData)).build()
        runCatching { adv.startAdvertising(settings, data, resp, advCallback); advertising = true; lastAdvertKey = key }
            .onFailure { Log.w(TAG, "advertise failed: $it") }
    }

    @SuppressLint("MissingPermission")
    private fun stopAdvertising() {
        if (!advertising) return
        runCatching { adapter?.bluetoothLeAdvertiser?.stopAdvertising(advCallback) }
        advertising = false
    }

    private val advCallback = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) { advertising = false; Log.w(TAG, "advertise error $errorCode") }
    }

    @SuppressLint("MissingPermission")
    private fun startScan(mode: MeshBatteryPolicy.ScanMode) {
        val scanner = adapter?.bluetoothLeScanner ?: return
        val filters = listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(MeshBleIds.SERVICE)).build())
        val settings = ScanSettings.Builder()
            .setScanMode(if (mode == MeshBatteryPolicy.ScanMode.BALANCED) ScanSettings.SCAN_MODE_BALANCED else ScanSettings.SCAN_MODE_LOW_POWER)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES).setReportDelay(0).build()
        runCatching { scanner.startScan(filters, settings, scanCallback) }.onFailure { Log.w(TAG, "scan failed: $it") }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() { runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) } }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val rec = result.scanRecord
            // The ScanFilter(serviceUuid) already matched, so the BUBU UUID is present (in the advert or scan response).
            val hasUuid = true
            val peer = MeshAdvert.peerFromScan(rec?.getServiceData(ParcelUuid(MeshBleIds.SERVICE)), hasUuid, result.device.address, result.rssi, System.currentTimeMillis()) ?: return
            if (peer.ephemeralId == eph) return
            seen[peer.ephemeralId] = peer to result.device
        }
        override fun onScanFailed(errorCode: Int) { Log.w(TAG, "scan error $errorCode") }
    }

    private fun publishPeers() {
        val cutoff = System.currentTimeMillis() - 90_000
        seen.entries.removeAll { it.value.first.lastSeenAt < cutoff }
        g._peers.value = seen.values.map { it.first }.sortedByDescending { it.rssi }
    }

    // ------------------------------------------------------------------ device state
    private fun batteryLevel(): Int = (getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
    private fun charging(): Boolean = (getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)?.isCharging == true
    private fun powerSave(): Boolean = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val st = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            if (st == BluetoothAdapter.STATE_OFF || st == BluetoothAdapter.STATE_TURNING_OFF) shutdown(MeshRadioStatus.BLUETOOTH_OFF)
        }
    }

    private fun notification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.mesh_notif_channel), NotificationManager.IMPORTANCE_LOW))
        }
        val stop = PendingIntent.getService(this, 1, Intent(this, MeshRelayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 2, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ms_bluetooth_searching)
            .setContentTitle(getString(R.string.mesh_notif_title))
            .setContentText(getString(R.string.mesh_notif_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(getString(R.string.mesh_notif_text)))
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .addAction(0, getString(R.string.mesh_notif_stop), stop)
            .build()
    }
}
