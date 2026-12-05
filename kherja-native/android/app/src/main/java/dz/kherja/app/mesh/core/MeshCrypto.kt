package dz.kherja.app.mesh.core

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Signs with this device's P-256 key. Android: Keystore alias `bubu_mesh_device` ([dz.kherja.app.mesh.ble.AndroidKeystoreSigner]). */
interface MeshSigner {
    /** X.509 SubjectPublicKeyInfo DER, base64 — exactly what POST /devices/keys expects as public_key_spki_b64. */
    val publicKeySpkiB64: String
    /** ECDSA P-256 / SHA-256, DER-encoded signature. */
    fun sign(data: ByteArray): ByteArray
}

/** Plain java.security signer (unit tests, and fallback when the Keystore is unusable). */
class JcaMeshSigner(private val keyPair: KeyPair = generateP256()) : MeshSigner {
    override val publicKeySpkiB64: String = Base64.getEncoder().encodeToString(keyPair.public.encoded)
    override fun sign(data: ByteArray): ByteArray = MeshCrypto.signWith(keyPair.private, data)

    companion object {
        fun generateP256(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    }
}

object MeshCrypto {
    const val SIG_ALG = "SHA256withECDSA"

    fun signWith(key: PrivateKey, data: ByteArray): ByteArray =
        Signature.getInstance(SIG_ALG).run { initSign(key); update(data); sign() }

    fun publicKeyFromSpki(spkiB64: String): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(spkiB64)))

    fun verify(spkiB64: String, data: ByteArray, sigDerB64: String): Boolean = runCatching {
        val key = publicKeyFromSpki(spkiB64)
        Signature.getInstance(SIG_ALG).run { initVerify(key); update(data); verify(Base64.getDecoder().decode(sigDerB64)) }
    }.getOrDefault(false)

    /** Returns a copy of [unsigned] carrying the origin signature and public key. hop_count is untouched. */
    fun sign(unsigned: MeshEnvelope, signer: MeshSigner): MeshEnvelope {
        val withKey = unsigned.copy(originPublicKey = signer.publicKeySpkiB64, signature = "")
        val sig = signer.sign(MeshCanonical.signingInput(withKey))
        return withKey.copy(signature = Base64.getEncoder().encodeToString(sig))
    }

    /** Integrity check against the key carried in the envelope (offline). Proves "not modified since signed by that key",
     *  NOT that the key belongs to a BUBU-verified driver (no backend-issued certificates in v1). */
    fun verifyEnvelope(e: MeshEnvelope): Boolean {
        val key = e.originPublicKey ?: return false
        if (e.signature.isBlank()) return false
        return verify(key, MeshCanonical.signingInput(e), e.signature)
    }

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    /** 8-byte hex tag of a device id, exchanged in the GATT HELLO so a relay never sends a message back to its origin. */
    fun deviceTag(deviceId: String): String = sha256(deviceId.toByteArray(Charsets.UTF_8)).take(8).joinToString("") { "%02x".format(it) }
}
