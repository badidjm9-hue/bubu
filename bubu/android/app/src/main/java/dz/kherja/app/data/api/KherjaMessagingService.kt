package dz.kherja.app.data.api

import com.google.firebase.messaging.FirebaseMessagingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * FCM service (Phase 5).
 *
 * INACTIVE until Firebase exists: with no `google-services.json` in `app/`
 * Firebase never initialises, no token is ever issued and [onNewToken]
 * never fires — notifications stay in-app only (`GET /notifications`),
 * which is what the Activity screen shows. Once the user adds their
 * Firebase project (see `android/README.md` "Push notifications"), FCM
 * issues a token on first launch / token rotation and this service
 * forwards it to [PushRegistrar], which registers it with the server via
 * `POST /notifications/devices` (platform `android`).
 *
 * `onMessageReceived` is intentionally NOT overridden: notification
 * messages are displayed by the system when the app is in the background,
 * and the in-app notification list stays the source of truth — no
 * notification content is invented or re-displayed here.
 */
class KherjaMessagingService : FirebaseMessagingService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        val registrar = PushRegistrar.shared ?: return
        registrar.setFcmToken(token)
        scope.launch { registrar.registerDevice(token) }
    }
}
