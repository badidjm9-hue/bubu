package dz.kherja.app.data.api

import com.google.firebase.messaging.FirebaseMessaging
import dz.kherja.app.data.model.DeregisterPushDeviceRequest
import dz.kherja.app.data.model.RegisterPushDeviceRequest
import kotlinx.coroutines.tasks.await

/**
 * Push notifications (FCM).
 *
 * WIRED, but inactive until Firebase exists: [AuthService] calls
 * [fetchAndRegisterToken] on every successful sign-in (and `KherjaApp`
 * on cold start), and the (future) `FirebaseMessagingService.onNewToken`
 * must call [setFcmToken] + [registerDevice]. Until a Firebase project
 * exists there is no token, so the sign-in call is a no-op and
 * notifications are delivered in-app only (GET /notifications), which is
 * what the Activity screen shows. [registerIfTokenAvailable] remains for
 * callers that already hold a cached token.
 *
 * What is still needed from the user / backend team (nothing invented):
 *  1. Create a Firebase project, add the Android app (package dz.kherja.app),
 *     and drop the generated `google-services.json` into `app/` — see
 *     `app/google-services.json.example` for the exact shape (placeholders
 *     only, never real keys) and README.md "Push notifications (FCM)".
 *     A release build fails fast with instructions while the real file
 *     is absent (see app/build.gradle.kts); debug builds keep working
 *     with in-app notifications only.
 *  2. Add the `com.google.gms.google-services` Gradle plugin (root
 *     `build.gradle.kts`) — deliberately NOT applied yet: it fails the
 *     build without `google-services.json`. The `firebase-messaging`
 *     dependency and [KherjaMessagingService] are already in place.
 *  3. Rebuild: FCM issues a token, [KherjaMessagingService.onNewToken]
 *     forwards it here via [setFcmToken] + [registerDevice].
 */
class PushRegistrar(private val api: ApiService) {
    companion object {
        /**
         * Set once by [dz.kherja.app.KherjaApp] from the app container, so
         * the system-instantiated [KherjaMessagingService] can reach the
         * same registrar the sign-in flow uses. Null until the app starts.
         */
        @Volatile
        var shared: PushRegistrar? = null
            private set

        fun bindShared(registrar: PushRegistrar) {
            shared = registrar
        }
    }
    /** The latest FCM token, once Firebase is wired up. Null until then. */
    @Volatile
    var fcmToken: String? = null
        private set

    /** The token most recently registered, if any (logout deregistration). */
    val currentToken: String? get() = fcmToken

    /** Called by the (future) FirebaseMessagingService when FCM issues a token. */
    fun setFcmToken(token: String) {
        fcmToken = token
    }

    /**
     * Registers the device for push if an FCM token is available. Called on
     * sign-in by [AuthService]. Returns false (no-op) when there is no
     * token yet — Firebase is not set up — instead of failing sign-in.
     */
    suspend fun registerIfTokenAvailable(): Boolean {
        val token = fcmToken ?: return false
        return registerDevice(token)
    }

    suspend fun registerDevice(token: String): Boolean {
        return try {
            api.registerPushDevice(
                RegisterPushDeviceRequest(platform = "android", token = token)
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Fetches the current FCM token from Firebase and registers it.
     * No-op (false) when Firebase is not configured — `FirebaseMessaging`
     * throws with no `google-services.json` — so sign-in never fails for
     * lack of Firebase; in-app notifications still work.
     */
    suspend fun fetchAndRegisterToken(): Boolean {
        val token = try {
            FirebaseMessaging.getInstance().token.await()
        } catch (e: Throwable) {
            // Throwable, not Exception: a missing / misconfigured Firebase component in a minified build surfaces as an Error.
            return false
        }
        fcmToken = token
        return registerDevice(token)
    }

    /**
     * Deregisters this device's FCM token (DELETE /notifications/devices)
     * so it stops receiving pushes after logout. Best-effort; the cached
     * token is cleared regardless so a later sign-in never re-registers a
     * token belonging to the old session.
     */
    suspend fun deregister(): Boolean {
        val token = fcmToken
        fcmToken = null
        if (token == null) return false
        return try {
            api.deregisterPushDevice(DeregisterPushDeviceRequest(token))
            true
        } catch (e: Exception) {
            false
        }
    }
}
