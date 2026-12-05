package dz.kherja.app.mesh.core

import java.nio.ByteBuffer
import java.util.zip.CRC32

/**
 * GATT chunking. Every chunk is self-describing so reassembly tolerates loss (timeout), duplication and reordering:
 *
 *   [0]     magic 0xB1
 *   [1..4]  transfer id (int, per sender)
 *   [5..6]  chunk index (unsigned short)
 *   [7..8]  chunk count (unsigned short, ≥ 1)
 *   [9..12] CRC32 of the WHOLE reassembled payload
 *   [13..]  data
 *
 * The usable chunk size is (ATT MTU − 3) − 13; at the default MTU 23 that is 7 bytes, after an MTU 517 request 501.
 */
object MeshChunker {
    const val MAGIC: Byte = 0xB1.toByte()
    const val HEADER = 13
    const val MAX_PAYLOAD = 16 * 1024

    fun crc(data: ByteArray): Int = CRC32().apply { update(data) }.value.toInt()

    fun split(transferId: Int, data: ByteArray, maxChunkBytes: Int): List<ByteArray> {
        require(maxChunkBytes > HEADER) { "MTU too small" }
        require(data.size <= MAX_PAYLOAD) { "payload too large" }
        val per = maxChunkBytes - HEADER
        val count = maxOf(1, (data.size + per - 1) / per)
        require(count <= 0xFFFF)
        val c = crc(data)
        return (0 until count).map { i ->
            val from = i * per
            val to = minOf(data.size, from + per)
            ByteBuffer.allocate(HEADER + (to - from)).apply {
                put(MAGIC); putInt(transferId); putShort(i.toShort()); putShort(count.toShort()); putInt(c)
                put(data, from, to - from)
            }.array()
        }
    }
}

/**
 * Reassembles chunks per (sender, transfer id). Duplicated chunks are ignored, incomplete transfers are dropped after
 * [timeoutMs], a CRC mismatch drops the transfer, and at most [maxTransfers] are pending at once (oldest evicted).
 */
class MeshReassembler(private val timeoutMs: Long = 30_000L, private val maxTransfers: Int = 16) {
    private class Pending(val count: Int, val crc: Int, val startedAt: Long) {
        val parts = arrayOfNulls<ByteArray>(count)
        var received = 0
    }

    sealed class Result {
        data class Complete(val payload: ByteArray) : Result()
        data object Partial : Result()
        data object Duplicate : Result()
        data object Corrupt : Result()
        data object Malformed : Result()
    }

    private val pending = LinkedHashMap<String, Pending>()
    var corruptCount = 0
        private set

    @Synchronized
    fun accept(sender: String, chunk: ByteArray, now: Long): Result {
        expire(now)
        if (chunk.size < MeshChunker.HEADER || chunk[0] != MeshChunker.MAGIC) return Result.Malformed
        val b = ByteBuffer.wrap(chunk)
        b.get()
        val tid = b.int
        val idx = b.short.toInt() and 0xFFFF
        val count = b.short.toInt() and 0xFFFF
        val crc = b.int
        if (count == 0 || idx >= count) return Result.Malformed
        val key = "$sender#$tid"
        var p = pending[key]
        if (p == null || p.count != count || p.crc != crc) {
            if (p == null && pending.size >= maxTransfers) pending.remove(pending.keys.first())
            p = Pending(count, crc, now); pending[key] = p
        }
        if (p.parts[idx] != null) return Result.Duplicate
        p.parts[idx] = chunk.copyOfRange(MeshChunker.HEADER, chunk.size)
        p.received++
        val total = p.parts.sumOf { it?.size ?: 0 }
        if (total > MeshChunker.MAX_PAYLOAD) { pending.remove(key); return Result.Malformed }
        if (p.received < p.count) return Result.Partial
        pending.remove(key)
        val out = ByteArray(total)
        var off = 0
        for (part in p.parts) { part!!.copyInto(out, off); off += part.size }
        if (MeshChunker.crc(out) != p.crc) { corruptCount++; return Result.Corrupt }
        return Result.Complete(out)
    }

    @Synchronized fun pendingCount(): Int = pending.size

    @Synchronized fun clear(sender: String) { pending.keys.removeAll { it.startsWith("$sender#") } }

    private fun expire(now: Long) { pending.entries.removeAll { now - it.value.startedAt > timeoutMs } }
}

/** Frames carried inside a chunked transfer: 1 type byte + UTF-8 JSON body. */
object MeshFrame {
    const val HELLO: Byte = 1
    const val ENVELOPE: Byte = 2
    const val DONE: Byte = 3

    fun encode(type: Byte, body: String): ByteArray = byteArrayOf(type) + body.toByteArray(Charsets.UTF_8)
    fun type(frame: ByteArray): Byte = frame.firstOrNull() ?: 0
    fun body(frame: ByteArray): String = String(frame, 1, frame.size - 1, Charsets.UTF_8)
}

/** HELLO body: anonymous ephemeral id, role and relay consent. No names/phones. [deviceTag] is sent ONLY while this
 *  device has its own live envelopes in flight (so peers never forward them back to it); otherwise null. */
@kotlinx.serialization.Serializable
data class MeshHello(
    val v: Int = 1,
    val eph: String,
    @kotlinx.serialization.SerialName("dt") val deviceTag: String? = null,
    val driver: Boolean = false,
    val relay: Boolean = false,
    val platform: String = "android",
)
