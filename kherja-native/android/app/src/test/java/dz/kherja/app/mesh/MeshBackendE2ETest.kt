package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.MeshCrypto
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshJson
import dz.kherja.app.mesh.core.MeshRequestState
import dz.kherja.app.mesh.data.HeldSyncState
import dz.kherja.app.mesh.sync.MeshApi
import dz.kherja.app.mesh.sync.MeshSyncOutcome
import dz.kherja.app.mesh.sync.MeshSyncRequest
import dz.kherja.app.mesh.sync.MeshSyncService
import dz.kherja.app.mesh.sync.RetrofitMeshBackend
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.Base64
import kotlin.random.Random

/**
 * REAL end-to-end check against a locally started backend (not a fake): Android's own signer, canonical string,
 * Retrofit interface and sync service talk to `backend/server/server.js`.
 * Skipped unless MESH_E2E_BASE is set, e.g.
 *   PORT=8197 KHERJA_DB=<tmp>/mesh-e2e.db DEMO_OTP=true node backend/server/server.js
 *   MESH_E2E_BASE=http://localhost:8197/api/v1 ./gradlew :app:testPassengerDebugUnitTest --tests '*MeshBackendE2ETest'
 */
class MeshBackendE2ETest {
    private val base = System.getenv("MESH_E2E_BASE")
    private val http = OkHttpClient()
    private val jsonType = "application/json".toMediaType()

    private fun call(method: String, path: String, body: JsonObject?, token: String?): Pair<Int, JsonObject?> {
        val b = Request.Builder().url(base!!.trimEnd('/') + path).method(method, body?.toString()?.toRequestBody(jsonType))
        token?.let { b.header("Authorization", "Bearer $it") }
        http.newCall(b.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            return r.code to runCatching { MeshJson.parseToJsonElement(text).jsonObject }.getOrNull()
        }
    }

    private fun phone() = "+2135" + Random.nextInt(10_000_000, 99_999_999)
    private fun login(ph: String = phone()): String {
        call("POST", "/auth/phone/send-otp", buildJsonObject { put("phone", ph); put("purpose", "login") }, null)
        val (code, j) = call("POST", "/auth/phone/verify-otp", buildJsonObject { put("phone", ph); put("otp", "1234") }, null)
        assertEquals("login $ph", 200, code)
        return j!!["access_token"]!!.jsonPrimitive.content
    }

    private fun api(token: String): MeshApi {
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { it.proceed(it.request().newBuilder().header("Authorization", "Bearer $token").build()) }).build()
        return Retrofit.Builder().baseUrl(base!!.trimEnd('/') + "/").client(client)
            .addConverterFactory(MeshJson.asConverterFactory(jsonType)).build().create(MeshApi::class.java)
    }

    private fun syncService(p: SimPhone, api: MeshApi): MeshSyncService {
        var registered = false
        return MeshSyncService(RetrofitMeshBackend(api), p.outbox, p.heldStore, p.deviceId, { p.signer.publicKeySpkiB64 }, { registered }, { registered = true })
    }

    /** Approved, online car driver created through the admin API (same steps as backend/server/test-v2-util.js makeDriver). */
    private fun makeDriver(): String {
        val admin = login("+213555000000")
        val ph = phone()
        var tk = login(ph)
        val (_, reg) = call("POST", "/drivers/register", buildJsonObject {
            putJsonObject("vehicle") { put("type", "car"); put("make", "Toyota"); put("model", "Corolla"); put("plate_number", "E2E-" + Random.nextInt(1, 99999)) }
            put("city", "Algiers"); put("wilaya", "Alger")
        }, tk)
        val pid = reg!!["id"]!!.jsonPrimitive.content
        for (d in listOf("driving_licence", "vehicle_registration", "insurance", "national_id", "profile_photo")) {
            val (_, doc) = call("POST", "/drivers/documents", buildJsonObject { put("type", d); put("file_url", "https://example.com/$d.pdf") }, tk)
            call("POST", "/admin/drivers/$pid/documents/${doc!!["id"]!!.jsonPrimitive.content}/review", buildJsonObject { put("status", "approved") }, admin)
        }
        call("POST", "/admin/drivers/$pid/approve", buildJsonObject { }, admin)
        tk = login(ph)
        return tk
    }

    @Test fun endToEndAgainstLocalBackend() = runBlocking {
        assumeTrue("MESH_E2E_BASE not set — real backend check skipped", !base.isNullOrBlank())
        val clock = TestClock(System.currentTimeMillis())
        val paxToken = login()
        val paxApi = api(paxToken)
        val pax = SimPhone("e2e-pax-" + Random.nextInt(100000), clock)
        val ride = MeshRideRequest("car", "Grande Poste, Alger Centre", 400, 36.745, 3.05, 8, "Hay Hydra")

        // 1) origin syncs its own request: key registered, accepted, real ride id
        val req = pax.outbox.enqueueRideRequest(ride)
        assertEquals(MeshSyncOutcome.SYNCED, syncService(pax, paxApi).syncOnce())
        val after = pax.outbox.all().first { it.snapshot.messageId == req.snapshot.messageId }
        assertEquals(after.snapshot.failureReason, MeshRequestState.CONFIRMED_BY_BACKEND, after.snapshot.state)
        val rideId = after.snapshot.resourceId
        assertNotNull(rideId)
        val (rc, rj) = call("GET", "/mesh/requests/${req.snapshot.requestId}", null, paxToken)
        assertEquals(200, rc); assertEquals(rideId, rj!!["resource_id"]!!.jsonPrimitive.content)

        // 2) replay of the exact envelope (even after one more hop) → duplicate with the same resource
        val replay = paxApi.sync(MeshSyncRequest(listOf(req.envelope.copy(hopCount = 2)))).results.single()
        assertEquals("duplicate", replay.outcome); assertEquals(rideId, replay.resourceId)

        // 3) tampered payload → bad_signature; wrong key → bad_signature
        val fresh = pax.outbox.enqueueRideRequest(ride.copy(destinationLabel = "Bab Ezzouar"))
        val tampered = fresh.envelope.copy(payload = MeshEnvelope.encodePayload(fresh.envelope.payloadJson().replace("400", "250")))
        assertEquals("bad_signature", paxApi.sync(MeshSyncRequest(listOf(tampered))).results.single().outcome)
        val forgedSig = fresh.envelope.copy(signature = Base64.getEncoder().encodeToString(dz.kherja.app.mesh.core.JcaMeshSigner().sign(byteArrayOf(1))))
        assertEquals("bad_signature", paxApi.sync(MeshSyncRequest(listOf(forgedSig))).results.single().outcome)

        // 4) a relay uploads what it carries: refused without consent, accepted after PATCH /users/me
        val relayToken = login()
        val relayApi = api(relayToken)
        val relay = SimPhone("e2e-relay-" + Random.nextInt(100000), clock)
        val other = pax.outbox.enqueueRideRequest(ride.copy(destinationLabel = "Kouba"))
        pax.exchangeWith(relay)
        val carried = relay.heldStore.all().first { it.envelope.messageId == other.snapshot.messageId }
        assertTrue(carried.envelope.hopCount == 1 && MeshCrypto.verifyEnvelope(carried.envelope))
        syncService(relay, relayApi).syncOnce()
        assertEquals(HeldSyncState.REJECTED, relay.heldStore.get(other.snapshot.messageId)!!.syncState) // relay_consent_required
        relay.heldStore.upsert(carried) // pending again
        assertEquals(200, call("PATCH", "/users/me", buildJsonObject { put("mesh_relay_enabled", true) }, relayToken).first)
        syncService(relay, relayApi).syncOnce()
        assertEquals(HeldSyncState.SYNCED, relay.heldStore.get(other.snapshot.messageId)!!.syncState)
        // origin later learns it via duplicate(resource_id)
        syncService(pax, paxApi).syncOnce()
        assertEquals(MeshRequestState.CONFIRMED_BY_BACKEND, pax.outbox.all().first { it.snapshot.messageId == other.snapshot.messageId }.snapshot.state)

        // 5) signed DRIVER_ACK from a real approved driver → driver_offers thread on that ride
        val drvToken = makeDriver()
        val drv = SimPhone("e2e-drv-" + Random.nextInt(100000), clock, driver = true)
        val ack = drv.outbox.enqueueDriverAck(other.envelope, 450, "car", "49a2b7")
        syncService(drv, api(drvToken)).syncOnce()
        val ackRec = drv.outbox.all().first { it.snapshot.messageId == ack.snapshot.messageId }
        assertEquals(ackRec.snapshot.failureReason, MeshRequestState.CONFIRMED_BY_BACKEND, ackRec.snapshot.state)

        // 6) SOS over mesh (captured_at ISO) and CANCEL by request_id
        val sos = pax.outbox.enqueueSos(MeshSos(36.75, 3.05, 7, clock.now))
        // Cancelled offline before any sync: the request is never uploaded (terminal), so no ride is created; the CANCEL
        // envelope reaches the server, which has nothing to cancel (invalid) — both end honestly as FAILED.
        val toCancel = pax.outbox.enqueueRideRequest(ride.copy(destinationLabel = "Hydra centre"))
        assertTrue(pax.outbox.cancel(toCancel.snapshot.messageId))
        syncService(pax, paxApi).syncOnce()
        val all = pax.outbox.all().associateBy { it.snapshot.messageId }
        assertEquals(all[sos.snapshot.messageId]!!.snapshot.failureReason, MeshRequestState.CONFIRMED_BY_BACKEND, all[sos.snapshot.messageId]!!.snapshot.state)
        assertEquals(MeshRequestState.FAILED, all[toCancel.snapshot.messageId]!!.snapshot.state)
        assertEquals(404, call("GET", "/mesh/requests/${toCancel.snapshot.requestId}", null, paxToken).first)
        println("E2E OK ride=$rideId results: " + all.values.joinToString { it.envelope.messageType.name + "=" + it.snapshot.state + (it.snapshot.failureReason?.let { r -> "($r)" } ?: "") })
    }
}
