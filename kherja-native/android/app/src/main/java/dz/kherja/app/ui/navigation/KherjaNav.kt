package dz.kherja.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dz.kherja.app.data.model.RideStage
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.User
import dz.kherja.app.data.model.UserRole
import dz.kherja.app.data.model.rideStage

/**
 * Global navigation / session state (mirrors iOS AppState). Kept deliberately
 * small; feature state lives in the feature ViewModels.
 */
class AppState {
    enum class Flow { AUTH, PASSENGER, DRIVER }

    var flow by mutableStateOf(Flow.AUTH)
        private set
    var isAuthenticated by mutableStateOf(false)
        private set
    var currentUser by mutableStateOf<User?>(null)
        private set
    var role by mutableStateOf(UserRole.RIDER)
        private set
    var showBubu by mutableStateOf(true)

    /**
     * Server-side sign-out hook, set by MainActivity to
     * `AuthService.signOut()` (POST /auth/logout with the refresh token,
     * then local token clear). Every UI sign-out goes through [signOut]
     * below, so the server call can never be skipped by a screen that
     * only clears local state.
     */
    var onSignOut: (() -> Unit)? = null

    /**
     * Deep link waiting to be routed (`kherja://…`, Phase 5). Set by
     * [handleDeepLink] (MainActivity, from the launch / new intent); the
     * RootScreen / passenger / driver flows consume it once the user is
     * signed in. A link received while signed out is kept — not dropped —
     * and routed after sign-in.
     */
    var pendingDeepLink by mutableStateOf<DeepLink?>(null)
        private set

    fun handleDeepLink(uri: android.net.Uri?) {
        DeepLink.parse(uri)?.let { pendingDeepLink = it }
    }

    fun consumeDeepLink(): DeepLink? {
        val link = pendingDeepLink
        pendingDeepLink = null
        return link
    }

    fun signIn(user: User) {
        currentUser = user
        role = user.role
        isAuthenticated = true
        flow = if (user.role == UserRole.DRIVER) Flow.DRIVER else Flow.PASSENGER
    }

    fun signOut() {
        currentUser = null
        isAuthenticated = false
        flow = Flow.AUTH
        onSignOut?.invoke()
    }
}

/** Navigation routes. Names match the iOS screens. */
object Routes {
    // Auth
    const val AUTH_PHONE = "auth_phone"
    const val AUTH_OTP = "auth_otp"
    const val AUTH_PROFILE = "auth_profile"
    // Passenger tabs
    const val PASSENGER_HOME = "passenger_home"
    const val MY_RIDES = "my_rides"
    const val PARCEL = "parcel"
    const val ACTIVITY = "activity"
    const val PROFILE = "profile"
    // Passenger flows
    const val BOOK_RIDE = "book_ride"
    /** Argument: a PlaceField name. */
    const val PICK_PLACE = "pick_place"
    const val FINDING_DRIVER = "finding_driver"
    const val ACTIVE_TRIP = "active_trip"
    const val DRIVER_FOUND = "driver_found"
    const val DRIVER_ARRIVAL = "driver_arrival"
    const val TRIP_COMPLETE = "trip_complete"
    const val RIDE_PAYMENT = "ride_payment"
    const val RIDE_RATING = "ride_rating"

    /** The passenger screen that shows a ride in this status. */
    fun forRide(status: RideStatus): String = when (rideStage(status)) {
        RideStage.MATCHING, RideStage.NO_DRIVER -> FINDING_DRIVER
        RideStage.DRIVER_FOUND -> DRIVER_FOUND
        RideStage.DRIVER_ARRIVED -> DRIVER_ARRIVAL
        RideStage.ON_TRIP, RideStage.CANCELLED -> ACTIVE_TRIP
        RideStage.COMPLETED -> TRIP_COMPLETE
    }
    const val PARCEL_TRACKING = "parcel_tracking"
    const val GOODS_DELIVERY = "goods_delivery"
    const val OFFLINE_REQUEST = "offline_request"
    // Driver tabs
    const val DRIVER_DASHBOARD = "driver_dashboard"
    const val DRIVER_REQUESTS = "driver_requests"
    const val DRIVER_ACTIVE_TRIP = "driver_active_trip"
    const val DRIVER_EARNINGS = "driver_earnings"
    const val DRIVER_PROFILE = "driver_profile"
    // Driver flows
    const val DRIVER_REGISTER = "driver_register"
    const val DRIVER_DOCUMENTS = "driver_documents"
    // Shared
    const val SETTINGS = "settings"
    const val SYNC_LIST = "sync_list"
    const val SUPPORT = "support"
    const val NOTIFICATIONS = "notifications"
    const val PRIVACY = "privacy"
    const val TERMS = "terms"
    const val SAVED_PLACES = "saved_places"
    const val PAYMENT_METHODS = "payment_methods"
    const val BUBU_CHAT = "bubu_chat"
}

/**
 * Deep links (Phase 5): `kherja://ride/{id}`, `kherja://parcel/{id}`,
 * `kherja://bubu` — registered via the `kherja` scheme intent-filter in
 * `AndroidManifest.xml`. The id is the ride/parcel id from the URL path.
 * No production domain is invented here: HTTPS App Links
 * (`https://…` + `assetlinks.json`) are a later step needing the real
 * domain (see `android/README.md`).
 */
sealed class DeepLink {
    data class Ride(val id: String) : DeepLink()
    data class Parcel(val id: String) : DeepLink()
    data object Bubu : DeepLink()

    companion object {
        fun parse(uri: android.net.Uri?): DeepLink? {
            if (uri == null || uri.scheme != "kherja") return null
            return when (uri.host) {
                "ride" -> uri.pathSegments.firstOrNull()?.let { Ride(it) }
                "parcel" -> uri.pathSegments.firstOrNull()?.let { Parcel(it) }
                "bubu" -> Bubu
                else -> null
            }
        }
    }
}
