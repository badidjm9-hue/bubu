package dz.kherja.app

import android.app.Application
import dz.kherja.app.data.api.ApiClient
import dz.kherja.app.data.api.AuthService
import dz.kherja.app.data.api.LocationService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.api.PushRegistrar
import dz.kherja.app.data.api.SettingsStore
import dz.kherja.app.data.api.TokenStore
import dz.kherja.app.data.api.settingsDataStore
import dz.kherja.app.data.api.tokenDataStore
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.repository.DriverRepository
import dz.kherja.app.data.repository.GoodsRepository
import dz.kherja.app.data.repository.ParcelRepository
import dz.kherja.app.data.repository.RideRepository
import dz.kherja.app.data.sync.OfflineSyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * BUBU — Algerian ride-hailing + parcel delivery (V1).
 * Application entry point. Manual dependency container (no DI framework),
 * mirroring the iOS app's singleton services. Room is the single
 * persistence store; the server is the source of truth once online.
 */
class KherjaApp : Application() {
    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Lets the system-instantiated KherjaMessagingService reach the
        // same PushRegistrar the sign-in flow uses (FCM token → server).
        PushRegistrar.bindShared(container.pushRegistrar)
        // Cold start: if a session already exists, fetch the current FCM
        // token and register it (no-op without Firebase — see PushRegistrar).
        applicationScope.launch {
            container.pushRegistrar.fetchAndRegisterToken()
        }
        // One-time migration of tokens written by the old plain-DataStore
        // build into the encrypted token store (no-op when nothing to move).
        applicationScope.launch {
            container.tokenStore.migrateLegacyTokens(tokenDataStore)
        }
        // Auto-sync: on app start AND on every reconnect, replay the
        // offline queue (and schedule the background WorkManager run).
        // `isOnline` emits its current value immediately, so app start is
        // covered by the same collector — there is no separate "sync once"
        // call to forget.
        applicationScope.launch {
            container.networkMonitor.isOnline.collect { online ->
                if (online) {
                    container.syncService.syncAll()
                    container.syncService.scheduleBackgroundSync()
                }
            }
        }
    }
}

class AppContainer(context: android.content.Context) {
    val tokenStore = TokenStore(context)
    val settingsStore = SettingsStore(context.settingsDataStore)
    val api = ApiClient.create(tokenStore)
    val networkMonitor = NetworkMonitor(context)
    val locationService = LocationService(context)
    val database: KherjaDatabase = KherjaDatabase.get(context)
    val pushRegistrar = PushRegistrar(api)
    val authService = AuthService(api, tokenStore, pushRegistrar)
    val syncService = OfflineSyncService(context, api, database, networkMonitor)
    val rideRepository = RideRepository(api, database, networkMonitor, syncService)
    val parcelRepository = ParcelRepository(api, database, networkMonitor, syncService)
    val goodsRepository = GoodsRepository(api, database, networkMonitor, syncService)
    val driverRepository = DriverRepository(context, api, networkMonitor, syncService)
}
