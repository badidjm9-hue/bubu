package dz.kherja.app.mesh

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dz.kherja.app.mesh.ble.MeshPeerInfo
import dz.kherja.app.mesh.ble.MeshRadioStatus
import dz.kherja.app.mesh.core.JcaMeshSigner
import dz.kherja.app.mesh.core.MeshCrypto
import dz.kherja.app.mesh.core.MeshRelayEngine
import dz.kherja.app.mesh.core.MeshSigner
import dz.kherja.app.mesh.data.MeshDatabase
import dz.kherja.app.mesh.data.RoomHeldStore
import dz.kherja.app.mesh.data.RoomOutboxStore
import dz.kherja.app.mesh.sync.MeshApiFactory
import dz.kherja.app.mesh.sync.MeshSyncService
import dz.kherja.app.mesh.sync.MeshSyncWorker
import dz.kherja.app.mesh.sync.RetrofitMeshBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.UUID

/**
 * P-256 key in the Android Keystore under alias `bubu_mesh_device` (non-exportable, SHA-256 ECDSA).
 * Hardware-backed where the device supports it; never leaves the Keystore.
 */
class AndroidKeystoreSigner : MeshSigner {
    companion object { const val ALIAS = "bubu_mesh_device"; private const val PROVIDER = "AndroidKeyStore" }

    private val ks: KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    init {
        if (!ks.containsAlias(ALIAS)) {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER).apply {
                initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build())
            }.generateKeyPair()
        }
    }

    override val publicKeySpkiB64: String get() = Base64.getEncoder().encodeToString(ks.getCertificate(ALIAS).publicKey.encoded)
    override fun sign(data: ByteArray): ByteArray = MeshCrypto.signWith(ks.getKey(ALIAS, null) as PrivateKey, data)
}

/** Local mesh settings (app-private SharedPreferences `bubu_mesh`). Consent defaults to OFF (contract: mesh_relay_enabled=false). */
class MeshPrefs(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("bubu_mesh", Context.MODE_PRIVATE)

    /** Random per-install id (UUID, no hardware identifier) — the `device_id` of /devices/keys and origin_device_id. */
    val deviceId: String = p.getString("device_id", null) ?: UUID.randomUUID().toString().also { p.edit().putString("device_id", it).apply() }

    var relayConsent: Boolean
        get() = p.getBoolean("relay_consent", false)
        set(v) { p.edit().putBoolean("relay_consent", v).putBoolean("consent_synced", false).apply() }
    var consentSynced: Boolean
        get() = p.getBoolean("consent_synced", true)
        set(v) { p.edit().putBoolean("consent_synced", v).apply() }
    var driverAcceptsMeshRides: Boolean
        get() = p.getBoolean("driver_accepts", false)
        set(v) { p.edit().putBoolean("driver_accepts", v).apply() }
    var registeredKey: String?
        get() = p.getString("registered_key", null)
        set(v) { p.edit().putString("registered_key", v).apply() }
}

/** Everything the mesh needs, built lazily from the application context (no edits to KherjaApp/AppContainer). */
class MeshGraph(context: Context, val appRole: String?) {
    val appContext: Context = context.applicationContext
    val prefs = MeshPrefs(appContext)
    val signer: MeshSigner = runCatching { AndroidKeystoreSigner() as MeshSigner }.getOrElse { JcaMeshSigner() } // ephemeral fallback, never persisted
    private val db = MeshDatabase.get(appContext)
    val outboxStore = RoomOutboxStore(db.dao())
    val heldStore = RoomHeldStore(db.dao())
    val engine = MeshRelayEngine(prefs.deviceId)
    val outbox = MeshOutbox(outboxStore, signer, prefs.deviceId, onEnqueued = { MeshSyncWorker.schedule(appContext) })
    val isDriverApp: Boolean get() = appRole == "driver"
    val node = MeshNode(prefs.deviceId, engine, outbox, heldStore, { MeshNodeSettings(prefs.relayConsent, isDriverApp && prefs.driverAcceptsMeshRides) })
    val backend = RetrofitMeshBackend(MeshApiFactory.create(appContext, appRole))
    val sync = MeshSyncService(
        backend, outbox, heldStore, prefs.deviceId, { signer.publicKeySpkiB64 },
        isKeyRegistered = { prefs.registeredKey == signer.publicKeySpkiB64 },
        markKeyRegistered = { prefs.registeredKey = signer.publicKeySpkiB64 },
    )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Radio state published by MeshRelayService (UI observes these).
    internal val _status = MutableStateFlow(MeshRadioStatus.STOPPED)
    val status: StateFlow<MeshRadioStatus> = _status.asStateFlow()
    internal val _peers = MutableStateFlow<List<MeshPeerInfo>>(emptyList())
    val peers: StateFlow<List<MeshPeerInfo>> = _peers.asStateFlow()
    internal val _relayedCount = MutableStateFlow(0)
    /** Envelopes of OTHER users this device forwarded since the service started. */
    val relayedCount: StateFlow<Int> = _relayedCount.asStateFlow()

    internal val _eph = MutableStateFlow<String?>(null)
    /** The rotating BLE ephemeral id the relay service currently advertises (null while stopped). */
    val currentEphemeralId: StateFlow<String?> = _eph.asStateFlow()

    init { scope.launch { runCatching { node.restore(); node.refreshCaches() } } }

    /** User toggled relay consent: stored locally at once, sent to PATCH /users/me {mesh_relay_enabled} when online. */
    fun setRelayConsent(enabled: Boolean) {
        prefs.relayConsent = enabled
        scope.launch { if (runCatching { backend.setRelayConsent(enabled) }.isSuccess) prefs.consentSynced = true }
    }
}

object MeshRuntime {
    @Volatile private var graph: MeshGraph? = null

    /** [appRole] = "passenger" | "driver" (BuildConfig.APP_ROLE). Read reflectively so the mesh package compiles with or
     *  without the flavor split. */
    fun get(context: Context): MeshGraph = graph ?: synchronized(this) {
        graph ?: MeshGraph(context, appRoleFromBuildConfig()).also { graph = it }
    }

    private fun appRoleFromBuildConfig(): String? = runCatching {
        Class.forName("dz.kherja.app.BuildConfig").getField("APP_ROLE").get(null) as? String
    }.getOrNull()
}
