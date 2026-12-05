package dz.kherja.app.mesh

import dz.kherja.app.mesh.ble.MeshAdvert
import dz.kherja.app.mesh.ble.MeshPeerInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scan-result → peer rules, incl. iOS adverts that carry the BUBU service UUID but no service data. */
class MeshScanPeerTest {
    private val now = 1_000_000L

    @Test fun androidAdvertWithServiceDataKeepsFlags() {
        val p = MeshAdvert.peerFromScan(MeshAdvert.encode("8c21f0", relay = true, driver = true, hasData = false), true, "AA:BB:CC:DD:EE:01", -60, now)!!
        assertEquals("8c21f0", p.ephemeralId); assertTrue(p.driver); assertFalse(p.hasData); assertTrue(p.flagsKnown); assertEquals("android", p.platform)
        assertEquals("drv_8c21f0", p.label)
    }

    @Test fun iosAdvertWithoutServiceDataIsAccepted() {
        val p = MeshAdvert.peerFromScan(null, hasServiceUuid = true, address = "5A:11:22:33:44:55", rssi = -70, now = now)
        assertNotNull(p)
        assertFalse(p!!.flagsKnown)
        assertEquals(MeshAdvert.UNKNOWN_PLATFORM, p.platform)
        assertTrue(p.hasData && p.relay) // unknown → assume it may carry data, confirmed at HELLO
        assertEquals(6, p.ephemeralId.length)
        // stable for the same (rotating) address, different for another
        assertEquals(p.ephemeralId, MeshAdvert.peerFromScan(null, true, "5A:11:22:33:44:55", -50, now)!!.ephemeralId)
        assertTrue(p.ephemeralId != MeshAdvert.peerFromScan(null, true, "5A:11:22:33:44:56", -50, now)!!.ephemeralId)
    }

    @Test fun truncatedServiceDataFallsBackToUuidOnly() {
        val p = MeshAdvert.peerFromScan(byteArrayOf(1, 2), true, "5A:11:22:33:44:57", -70, now)
        assertNotNull(p); assertFalse(p!!.flagsKnown)
    }

    @Test fun noServiceUuidNoServiceDataIsIgnored() {
        assertNull(MeshAdvert.peerFromScan(null, hasServiceUuid = false, address = "00:00:00:00:00:01", rssi = -40, now = now))
    }

    @Test fun initiationRules() {
        val android = MeshPeerInfo("bbbbbb", -60, now, relay = true, driver = false, hasData = true, platform = "android")
        assertTrue(MeshAdvert.shouldInitiate("aaaaaa", android, weHaveData = true, lastExchangeAt = null, now = now))  // lower id initiates
        assertFalse(MeshAdvert.shouldInitiate("cccccc", android, weHaveData = true, lastExchangeAt = null, now = now)) // higher id waits
        val ios = MeshAdvert.peerFromScan(null, true, "5A:00:00:00:00:01", -70, now)!!
        assertTrue(MeshAdvert.shouldInitiate("ffffff", ios, weHaveData = false, lastExchangeAt = null, now = now))    // always initiate to iOS/unknown
        assertFalse(MeshAdvert.shouldInitiate("aaaaaa", ios, weHaveData = true, lastExchangeAt = now - 10_000, now = now)) // cooldown
        val idle = android.copy(hasData = false)
        assertFalse(MeshAdvert.shouldInitiate("aaaaaa", idle, weHaveData = false, lastExchangeAt = null, now = now))  // nothing to exchange
    }
}
