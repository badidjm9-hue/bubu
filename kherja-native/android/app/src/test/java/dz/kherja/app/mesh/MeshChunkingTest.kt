package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.MeshChunker
import dz.kherja.app.mesh.core.MeshFrame
import dz.kherja.app.mesh.core.MeshReassembler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MeshChunkingTest {
    private val rnd = Random(42)
    private fun payload(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    private fun feed(r: MeshReassembler, chunks: List<ByteArray>, now: Long = 0): List<MeshReassembler.Result> = chunks.map { r.accept("dev", it, now) }

    @Test fun roundTripAtSeveralMtus() {
        for (mtu in listOf(23, 185, 247, 517)) {
            val data = MeshFrame.encode(MeshFrame.ENVELOPE, MeshFixtures.signedEnvelope(TestClock()).toJson())
            val chunks = MeshChunker.split(7, data, mtu - 3)
            assertTrue(chunks.all { it.size <= mtu - 3 })
            val res = feed(MeshReassembler(), chunks)
            assertArrayEquals(data, (res.last() as MeshReassembler.Result.Complete).payload)
        }
    }

    @Test fun emptyPayloadIsOneChunk() {
        val chunks = MeshChunker.split(1, ByteArray(0), 50)
        assertEquals(1, chunks.size)
        assertArrayEquals(ByteArray(0), (MeshReassembler().accept("d", chunks[0], 0) as MeshReassembler.Result.Complete).payload)
    }

    @Test fun reorderedChunksReassemble() {
        val data = payload(1500)
        val chunks = MeshChunker.split(9, data, 100).shuffled(rnd)
        val res = feed(MeshReassembler(), chunks)
        assertArrayEquals(data, res.filterIsInstance<MeshReassembler.Result.Complete>().single().payload)
    }

    @Test fun duplicatedChunksIgnored() {
        val data = payload(900)
        val chunks = MeshChunker.split(3, data, 120)
        val withDups = chunks.flatMap { listOf(it, it) }
        val res = feed(MeshReassembler(), withDups)
        assertEquals(1, res.count { it is MeshReassembler.Result.Complete })
        assertTrue(res.count { it == MeshReassembler.Result.Duplicate } >= chunks.size - 1)
        assertArrayEquals(data, res.filterIsInstance<MeshReassembler.Result.Complete>().single().payload)
    }

    @Test fun lostChunkNeverCompletesAndTimesOut() {
        val chunks = MeshChunker.split(4, payload(800), 100)
        val r = MeshReassembler(timeoutMs = 1000)
        val res = feed(r, chunks.filterIndexed { i, _ -> i != 3 })
        assertTrue(res.none { it is MeshReassembler.Result.Complete })
        assertEquals(1, r.pendingCount())
        r.accept("dev", byteArrayOf(0), 5000) // any later call evicts the stale transfer
        assertEquals(0, r.pendingCount())
        // retransmission of the full transfer after the timeout completes
        assertTrue(feed(r, chunks, 6000).last() is MeshReassembler.Result.Complete)
    }

    @Test fun corruptedChunkFailsChecksum() {
        val chunks = MeshChunker.split(5, payload(600), 100).toMutableList()
        chunks[2] = chunks[2].copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        val r = MeshReassembler()
        assertEquals(MeshReassembler.Result.Corrupt, feed(r, chunks).last())
        assertEquals(1, r.corruptCount)
    }

    @Test fun interleavedTransfersFromTwoSenders() {
        val a = payload(500); val b = payload(700)
        val ca = MeshChunker.split(1, a, 64); val cb = MeshChunker.split(1, b, 64) // same transfer id, different senders
        val r = MeshReassembler()
        val out = mutableMapOf<String, ByteArray>()
        for (i in 0 until maxOf(ca.size, cb.size)) {
            ca.getOrNull(i)?.let { (r.accept("A", it, 0) as? MeshReassembler.Result.Complete)?.let { c -> out["A"] = c.payload } }
            cb.getOrNull(i)?.let { (r.accept("B", it, 0) as? MeshReassembler.Result.Complete)?.let { c -> out["B"] = c.payload } }
        }
        assertArrayEquals(a, out["A"]); assertArrayEquals(b, out["B"])
    }

    @Test fun malformedInputRejected() {
        val r = MeshReassembler()
        assertEquals(MeshReassembler.Result.Malformed, r.accept("d", byteArrayOf(1, 2, 3), 0))
        val c = MeshChunker.split(1, payload(10), 40)[0].copyOf().also { it[0] = 0 }
        assertEquals(MeshReassembler.Result.Malformed, r.accept("d", c, 0))
    }
}
