package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.JcaMeshSigner
import dz.kherja.app.mesh.core.MeshCanonical
import dz.kherja.app.mesh.core.MeshCrypto
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class MeshEnvelopeSignatureTest {
    private val clock = TestClock()

    @Test fun signedEnvelopeVerifies() {
        val e = MeshFixtures.signedEnvelope(clock)
        assertTrue(MeshCrypto.verifyEnvelope(e))
        assertEquals(MeshValidator.Result.Ok, MeshValidator.validate(e, clock.now))
    }

    @Test fun tamperedPayloadRejected() {
        val e = MeshFixtures.signedEnvelope(clock)
        val forged = e.copy(payload = MeshEnvelope.encodePayload("""{"vehicle":"car","destination_label":"Grande Poste","proposed_fare_dzd":85}"""))
        assertFalse(MeshCrypto.verifyEnvelope(forged))
        assertEquals(MeshValidator.Result.BadSignature, MeshValidator.validate(forged, clock.now))
    }

    @Test fun tamperedHeaderFieldsRejected() {
        val e = MeshFixtures.signedEnvelope(clock)
        listOf(
            e.copy(requestId = "req_other"), e.copy(expiresAtUtc = e.expiresAtUtc + 60_000), e.copy(maxHops = 4),
            e.copy(messageType = MeshMessageType.SOS_ALERT), e.copy(originDeviceId = "dev_evil"), e.copy(messageId = MeshEnvelope.newMessageId()),
        ).forEach { assertFalse(it.toString(), MeshCrypto.verifyEnvelope(it)) }
    }

    @Test fun signatureFromAnotherKeyRejected() {
        val e = MeshFixtures.signedEnvelope(clock)
        val other = JcaMeshSigner()
        assertFalse(MeshCrypto.verifyEnvelope(e.copy(originPublicKey = other.publicKeySpkiB64)))
        assertFalse(MeshCrypto.verifyEnvelope(e.copy(signature = "")))
        assertFalse(MeshCrypto.verifyEnvelope(e.copy(originPublicKey = null)))
        assertFalse(MeshCrypto.verifyEnvelope(e.copy(signature = Base64.getEncoder().encodeToString(ByteArray(70)))))
    }

    @Test fun hopCountIsNotSignedSoRelaysCanIncrementIt() {
        val e = MeshFixtures.signedEnvelope(clock)
        assertTrue(MeshCrypto.verifyEnvelope(e.copy(hopCount = 3)))
    }

    @Test fun canonicalStringIsStable() {
        val e = MeshEnvelope(messageId = "m1", requestId = "r1", originDeviceId = "d1", createdAtUtc = 10, expiresAtUtc = 20, hopCount = 2,
            maxHops = 5, messageType = MeshMessageType.DRIVER_ACK, payload = "e30=")
        assertEquals("BUBU_MESH_V1|1|m1|r1|d1|10|20|5|DRIVER_ACK|e30=", String(MeshCanonical.signingInput(e)))
    }

    @Test fun jsonRoundTripUsesContractFieldNamesAndKeepsSignatureValid() {
        val e = MeshFixtures.signedEnvelope(clock)
        val json = e.toJson()
        listOf("protocol_version", "message_id", "request_id", "origin_device_id", "created_at_utc", "expires_at_utc", "hop_count", "max_hops",
            "message_type", "payload", "signature").forEach { assertTrue(it, json.contains("\"$it\"")) }
        val back = MeshEnvelope.fromJson(json)
        assertEquals(e, back)
        assertTrue(MeshCrypto.verifyEnvelope(back))
    }

    @Test fun signatureIsDerAndVerifiesWithPlainJca() {
        val signer = JcaMeshSigner()
        val e = MeshFixtures.signedEnvelope(clock, signer)
        assertTrue(MeshCrypto.verify(signer.publicKeySpkiB64, MeshCanonical.signingInput(e), e.signature))
        assertEquals(0x30, Base64.getDecoder().decode(e.signature)[0].toInt()) // DER SEQUENCE
    }

    @Test fun validatorStructuralChecks() {
        val now = clock.now
        assertTrue(MeshValidator.validate(MeshFixtures.signedEnvelope(clock, maxHops = 6), now) is MeshValidator.Result.Invalid)
        assertTrue(MeshValidator.validate(MeshFixtures.signedEnvelope(clock, hop = 6, maxHops = 5), now) is MeshValidator.Result.Invalid)
        assertTrue(MeshValidator.validate(MeshFixtures.signedEnvelope(clock, ttlMs = 31 * 60_000L), now) is MeshValidator.Result.Invalid)
        assertTrue(MeshValidator.validate(MeshFixtures.signedEnvelope(clock, requestId = "bad|id"), now) is MeshValidator.Result.Invalid)
        val future = MeshFixtures.signedEnvelope(TestClock(now + 10 * 60_000L))
        assertTrue(MeshValidator.validate(future, now) is MeshValidator.Result.Invalid)
    }
}
