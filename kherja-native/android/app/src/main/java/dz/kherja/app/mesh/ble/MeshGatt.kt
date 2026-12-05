package dz.kherja.app.mesh.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.util.Log
import dz.kherja.app.mesh.MeshNode
import dz.kherja.app.mesh.core.MeshChunker
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshFrame
import dz.kherja.app.mesh.core.MeshHello
import dz.kherja.app.mesh.core.MeshJson
import dz.kherja.app.mesh.core.MeshPeer
import dz.kherja.app.mesh.core.MeshReassembler
import dz.kherja.app.mesh.core.MeshRelayEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "BubuMeshGatt"

/** Shared frame handling for both GATT roles. [onRelayed] counts envelopes of others this device forwarded. */
internal class MeshLinkLogic(private val node: MeshNode, private val ephemeralId: () -> String, private val onRelayed: (Int) -> Unit) {
    private val transferIds = AtomicInteger((System.nanoTime() and 0x7fffffff).toInt())

    fun chunks(frame: ByteArray, mtu: Int): List<ByteArray> = MeshChunker.split(transferIds.incrementAndGet(), frame, (mtu - 3).coerceAtLeast(MeshChunker.HEADER + 1))

    suspend fun helloFrame(): ByteArray = MeshFrame.encode(MeshFrame.HELLO, MeshJson.encodeToString(MeshHello.serializer(), node.hello(ephemeralId())))

    fun parseHello(frame: ByteArray): MeshPeer? = runCatching {
        val h = MeshJson.decodeFromString(MeshHello.serializer(), MeshFrame.body(frame))
        MeshPeer(h.eph, h.deviceTag)
    }.getOrNull()

    /** Envelope frames for [peer] (already hop_count+1 and marked as sent once each). */
    suspend fun envelopeFrames(peer: MeshPeer): List<Pair<MeshEnvelope, ByteArray>> =
        node.outgoingFor(peer).map { it to MeshFrame.encode(MeshFrame.ENVELOPE, it.toJson()) }

    suspend fun onEnvelopeSent(e: MeshEnvelope, peer: MeshPeer) {
        node.onSent(e, peer)
        if (e.originDeviceId != node.deviceId) onRelayed(1)
    }

    suspend fun onEnvelopeFrame(frame: ByteArray, fromPeer: String) {
        val env = runCatching { MeshEnvelope.fromJson(MeshFrame.body(frame)) }.getOrNull() ?: return
        val r = node.onReceived(env, fromPeer)
        if (r !is MeshRelayEngine.Ingest.Accepted) Log.d(TAG, "ingest ${env.messageId.take(8)} -> $r")
    }
}

/**
 * Peripheral role: GATT server exposing INBOX (write) and OUTBOX (notify). A central writes its HELLO, we answer with
 * our HELLO and our envelopes as notifications (queued one at a time on onNotificationSent), then it writes its envelopes.
 */
@SuppressLint("MissingPermission")
internal class MeshGattServer(private val ctx: Context, private val scope: CoroutineScope, private val logic: MeshLinkLogic) {
    private var server: BluetoothGattServer? = null
    private val reassembler = MeshReassembler()
    private val mtu = ConcurrentHashMap<String, Int>()
    private val peerOf = ConcurrentHashMap<String, MeshPeer>()
    private val subscribed = ConcurrentHashMap.newKeySet<String>()
    /** Chunk + optional action run once the stack confirms that chunk was sent (last chunk of an envelope → RELAYED). */
    private class Item(val chunk: ByteArray, val onSent: (suspend () -> Unit)? = null)
    private val queues = ConcurrentHashMap<String, ArrayDeque<Item>>()
    private val inFlight = ConcurrentHashMap<String, Item>()
    private lateinit var outbox: BluetoothGattCharacteristic

    fun start(): Boolean {
        val mgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val s = mgr.openGattServer(ctx, callback) ?: return false
        val svc = BluetoothGattService(MeshBleIds.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        // NOTE: plain (unencrypted) characteristic permissions. PERMISSION_WRITE_ENCRYPTED would force a pairing prompt
        // with every new peer, which breaks ad-hoc store-carry-forward. v1 relies on origin signatures + minimal payload.
        val inbox = BluetoothGattCharacteristic(MeshBleIds.INBOX, BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE)
        outbox = BluetoothGattCharacteristic(MeshBleIds.OUTBOX, BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ)
        outbox.addDescriptor(BluetoothGattDescriptor(MeshBleIds.CCCD, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
        svc.addCharacteristic(inbox); svc.addCharacteristic(outbox)
        s.addService(svc)
        server = s
        return true
    }

    fun stop() { runCatching { server?.close() }; server = null; queues.clear(); subscribed.clear(); peerOf.clear() }

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val a = device.address
                mtu.remove(a); peerOf.remove(a); subscribed.remove(a); queues.remove(a); inFlight.remove(a); reassembler.clear(a)
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, m: Int) { mtu[device.address] = m }

        override fun onDescriptorWriteRequest(device: BluetoothDevice, requestId: Int, d: BluetoothGattDescriptor, prepared: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?) {
            if (d.uuid == MeshBleIds.CCCD && value != null && value.isNotEmpty() && value[0].toInt() != 0) subscribed += device.address
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }

        override fun onCharacteristicWriteRequest(device: BluetoothDevice, requestId: Int, c: BluetoothGattCharacteristic, prepared: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?) {
            val ok = c.uuid == MeshBleIds.INBOX && value != null && !prepared && offset == 0
            if (responseNeeded) server?.sendResponse(device, requestId, if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE, 0, null)
            if (!ok) return
            val r = reassembler.accept(device.address, value!!, System.currentTimeMillis())
            if (r is MeshReassembler.Result.Complete) scope.launch { onFrame(device, r.payload) }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            val done = inFlight.remove(device.address)
            if (status == BluetoothGatt.GATT_SUCCESS) done?.onSent?.let { scope.launch { it() } } else queues.remove(device.address)
            pump(device)
        }
    }

    private suspend fun onFrame(device: BluetoothDevice, frame: ByteArray) {
        when (MeshFrame.type(frame)) {
            MeshFrame.HELLO -> {
                val peer = logic.parseHello(frame) ?: return
                peerOf[device.address] = peer
                val m = mtu[device.address] ?: 23
                val out = ArrayList<Item>()
                logic.chunks(logic.helloFrame(), m).forEach { out += Item(it) }
                for ((env, f) in logic.envelopeFrames(peer)) {
                    val cs = logic.chunks(f, m)
                    cs.forEachIndexed { i, c -> out += Item(c, if (i == cs.lastIndex) ({ logic.onEnvelopeSent(env, peer) }) else null) }
                }
                logic.chunks(MeshFrame.encode(MeshFrame.DONE, "{}"), m).forEach { out += Item(it) }
                queues.getOrPut(device.address) { ArrayDeque() }.addAll(out)
                pump(device)
            }
            MeshFrame.ENVELOPE -> logic.onEnvelopeFrame(frame, peerOf[device.address]?.ephemeralId ?: device.address)
            else -> Unit
        }
    }

    @Suppress("DEPRECATION")
    private fun pump(device: BluetoothDevice) {
        val a = device.address
        if (a !in subscribed || inFlight.containsKey(a)) return
        val s = server ?: return
        val next = synchronized(queues) { queues[a]?.removeFirstOrNull() } ?: return
        inFlight[a] = next
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            s.notifyCharacteristicChanged(device, outbox, false, next.chunk) == BluetoothGatt.GATT_SUCCESS
        } else {
            outbox.value = next.chunk
            s.notifyCharacteristicChanged(device, outbox, false)
        }
        if (!ok) { inFlight.remove(a); queues.remove(a) }
    }
}

/**
 * Central role: one short exchange with one peer. connect → MTU 517 → discover → subscribe OUTBOX → write HELLO →
 * read peer HELLO → write our envelopes → collect the peer's envelopes until DONE/idle → disconnect. Hard timeout 25 s.
 */
@SuppressLint("MissingPermission")
internal class MeshGattClient(private val ctx: Context, private val scope: CoroutineScope, private val logic: MeshLinkLogic) {
    private val lock = Mutex() // one central connection at a time (keeps the radio and battery cost low)

    suspend fun exchange(device: BluetoothDevice, advertisedEph: String): Boolean = lock.withLock {
        withTimeoutOrNull(25_000) { runExchange(device, advertisedEph) } ?: false
    }

    @Suppress("DEPRECATION")
    private suspend fun runExchange(device: BluetoothDevice, advertisedEph: String): Boolean {
        val reassembler = MeshReassembler()
        val connected = CompletableDeferred<Boolean>()
        val mtuDone = CompletableDeferred<Int>()
        val discovered = CompletableDeferred<Boolean>()
        val subscribedD = CompletableDeferred<Boolean>()
        val peerHello = CompletableDeferred<MeshPeer>()
        val peerDone = CompletableDeferred<Unit>()
        val writes = Channel<Boolean>(Channel.UNLIMITED)
        var lastRx = System.currentTimeMillis()

        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) connected.complete(true)
                else { connected.complete(false); peerDone.complete(Unit) }
            }
            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { mtuDone.complete(if (status == BluetoothGatt.GATT_SUCCESS) mtu else 23) }
            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { discovered.complete(status == BluetoothGatt.GATT_SUCCESS) }
            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { subscribedD.complete(status == BluetoothGatt.GATT_SUCCESS) }
            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { writes.trySend(status == BluetoothGatt.GATT_SUCCESS) }
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = rx(value)
            @Deprecated("API < 33") override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { c.value?.let { rx(it) } }
            fun rx(value: ByteArray) {
                lastRx = System.currentTimeMillis()
                val r = reassembler.accept(device.address, value, lastRx)
                if (r !is MeshReassembler.Result.Complete) return
                val f = r.payload
                when (MeshFrame.type(f)) {
                    MeshFrame.HELLO -> logic.parseHello(f)?.let { peerHello.complete(it) }
                    MeshFrame.ENVELOPE -> scope.launch { logic.onEnvelopeFrame(f, peerHello.takeIf { it.isCompleted }?.getCompleted()?.ephemeralId ?: advertisedEph) }
                    MeshFrame.DONE -> peerDone.complete(Unit)
                }
            }
        }

        val gatt = device.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE) ?: return false
        try {
            if (!connected.await()) return false
            gatt.requestMtu(MeshBleIds.DESIRED_MTU)
            val mtu = withTimeoutOrNull(5_000) { mtuDone.await() } ?: 23
            if (!gatt.discoverServices() || !discovered.await()) return false
            val svc = gatt.getService(MeshBleIds.SERVICE) ?: return false
            val inbox = svc.getCharacteristic(MeshBleIds.INBOX) ?: return false
            val outbox = svc.getCharacteristic(MeshBleIds.OUTBOX) ?: return false
            gatt.setCharacteristicNotification(outbox, true)
            val cccd = outbox.getDescriptor(MeshBleIds.CCCD) ?: return false
            val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) gatt.writeDescriptor(cccd, enable) else { cccd.value = enable; gatt.writeDescriptor(cccd) }
            if (withTimeoutOrNull(5_000) { subscribedD.await() } != true) return false

            suspend fun write(chunk: ByteArray): Boolean {
                val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeCharacteristic(inbox, chunk, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
                } else { inbox.value = chunk; inbox.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; gatt.writeCharacteristic(inbox) }
                return started && (withTimeoutOrNull(3_000) { writes.receive() } == true)
            }

            for (c in logic.chunks(logic.helloFrame(), mtu)) if (!write(c)) return false
            val peer = withTimeoutOrNull(5_000) { peerHello.await() } ?: MeshPeer(advertisedEph, null)
            for ((env, frame) in logic.envelopeFrames(peer)) {
                var ok = true
                for (c in logic.chunks(frame, mtu)) if (!write(c)) { ok = false; break }
                if (!ok) return false
                logic.onEnvelopeSent(env, peer)
            }
            for (c in logic.chunks(MeshFrame.encode(MeshFrame.DONE, "{}"), mtu)) write(c)
            // Let the peer finish its notifications (DONE frame, or 3 s without data).
            withTimeoutOrNull(8_000) {
                while (!peerDone.isCompleted && System.currentTimeMillis() - lastRx < 3_000) delay(200)
            }
            return true
        } catch (t: Throwable) {
            Log.w(TAG, "exchange failed: ${t.javaClass.simpleName}")
            return false
        } finally {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }
}
