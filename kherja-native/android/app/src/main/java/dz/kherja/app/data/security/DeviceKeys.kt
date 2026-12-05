package dz.kherja.app.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device identity for offline-signed events (CONTRACTS_V2 §1 offline PIN confirmation; the mesh agent
 * reuses the same key for BUBU_MESH_V1 envelopes).
 *
 * - EC P-256 key pair generated INSIDE the Android Keystore (private key never leaves it),
 *   signature = SHA256withECDSA → DER, base64 (NO_WRAP).
 * - `device_id` = random UUID persisted in app-private prefs (not a hardware id).
 * - Public key is exported as X.509 SubjectPublicKeyInfo (SPKI), base64 → `POST /devices/keys`.
 */
class DeviceKeyManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("bubu_device_identity", Context.MODE_PRIVATE)

    val deviceId: String
        get() = prefs.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_DEVICE_ID, it).apply() }

    private fun keyStore() = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun ensureKeyPair() {
        if (keyStore().containsAlias(SIGN_ALIAS)) return
        val gen = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
        gen.initialize(
            KeyGenParameterSpec.Builder(SIGN_ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        )
        gen.generateKeyPair()
    }

    /** SPKI (X.509) public key, base64 without line wraps. */
    fun publicKeySpkiB64(): String {
        ensureKeyPair()
        val cert = keyStore().getCertificate(SIGN_ALIAS)
        return Base64.encodeToString(cert.publicKey.encoded, Base64.NO_WRAP)
    }

    /** ECDSA P-256 / SHA-256 signature (DER) over UTF-8 [payload], base64 without wraps. */
    fun sign(payload: String): String {
        ensureKeyPair()
        val key = keyStore().getKey(SIGN_ALIAS, null) as PrivateKey
        val sig = Signature.getInstance("SHA256withECDSA").apply { initSign(key); update(payload.toByteArray(Charsets.UTF_8)) }
        return Base64.encodeToString(sig.sign(), Base64.NO_WRAP)
    }

    /** Has the current public key been registered for [userId] (one active key per user+device)? */
    fun isRegisteredFor(userId: String?): Boolean = userId != null && prefs.getString(KEY_REGISTERED_USER, null) == userId
    fun markRegistered(userId: String?) { prefs.edit().putString(KEY_REGISTERED_USER, userId ?: "unknown").apply() }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val SIGN_ALIAS = "bubu_device_sign_p256_v1"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_REGISTERED_USER = "registered_user"
    }
}

/**
 * Field-level encryption for secrets stored in Room (the offline PIN). The app has no SQLCipher, so the
 * Room file itself is NOT encrypted at rest (documented limitation in design/status); this AES-256-GCM
 * key lives in the Android Keystore so the PIN column is ciphertext on disk. Format: base64(iv || ct).
 */
object FieldCipher {
    private const val ALIAS = "bubu_field_aes_v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv + ct, Base64.NO_WRAP)
    }

    fun decrypt(blob: String): String {
        val raw = Base64.decode(blob, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12)) }
        return String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    }
}
