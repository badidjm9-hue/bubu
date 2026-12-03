package dz.kherja.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dz.kherja.app.data.model.User
import dz.kherja.app.data.model.UserRole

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
    // Auth / welcome
    const val ONBOARDING = "onboarding"
    const val AUTH_PHONE = "auth_phone"
    const val AUTH_OTP = "auth_otp"
    const val AUTH_PROFILE = "auth_profile"
    // Passenger tabs
    const val PASSENGER_HOME = "passenger_home"
    const val MY_RIDES = "my_rides"
    const val PARCEL = "parcel"
    const val ACTIVITY = "activity"
    const val PROFILE = "profile"
    // Stitch passenger phase (P32/P40/P55/P64): delivery hub, parcel
    // home + booking, honest wallet (no balance API), delete-account
    // screen. All passenger-inner except DELETE_ACCOUNT (outer).
    const val DELIVERY_HUB = "delivery_hub"
    const val PARCEL_HOME = "parcel_home"
    const val PARCEL_BOOK = "parcel_book"
    const val WALLET = "wallet"
    const val RIDE_RECEIPT = "ride_receipt"
    const val DELETE_ACCOUNT = "delete_account"
    // Passenger flows
    const val BOOK_RIDE = "book_ride"
    const val CHOOSE_RIDE = "choose_ride?fare={fare}&payment={payment}"
    const val MOTO_RIDE = "moto_ride?fare={fare}&payment={payment}"
    const val FINDING_DRIVER = "finding_driver"
    const val ACTIVE_TRIP = "active_trip"
    const val PARCEL_TRACKING = "parcel_tracking"
    const val PARCEL_COURIER = "parcel_courier"
    const val GOODS_DELIVERY = "goods_delivery"
    const val OFFLINE_REQUEST = "offline_request"
    // Food ordering (board Row 2/3): server catalogue (GET /restaurants),
    // checkout places a real food order (POST /food-orders).
    const val FOOD_RESTAURANTS = "food_restaurants"
    const val FOOD_MENU = "food_menu/{restaurantId}"
    const val FOOD_CART = "food_cart"
    const val FOOD_CHECKOUT = "food_checkout"
    // Driver tabs
    const val DRIVER_DASHBOARD = "driver_dashboard"
    const val DRIVER_REQUESTS = "driver_requests"
    const val DRIVER_ACTIVE_TRIP = "driver_active_trip"
    const val DRIVER_EARNINGS = "driver_earnings"
    const val DRIVER_PROFILE = "driver_profile"
    // Driver flows
    const val DRIVER_ROLE = "driver_role"
    const val DRIVER_REGISTER = "driver_register"
    const val DRIVER_DOCUMENTS = "driver_documents"
    /** Courier food-order queue (GET /food-orders?scope=queue). */
    const val DRIVER_FOOD_DELIVERIES = "driver_food_deliveries"
    // Stitch driver phase (D07–D68): document steps + pending are OUTER
    // routes (reached from registration, above the tab host); the rest
    // are INNER tab-host routes (DriverFlow NavHost).
    const val DRIVER_DOC_LICENCE = "driver_doc_licence"
    const val DRIVER_DOC_REGISTRATION = "driver_doc_registration"
    const val DRIVER_DOC_INSURANCE = "driver_doc_insurance"
    const val DRIVER_PENDING = "driver_pending"
    const val DRIVER_REQUEST_DETAIL = "driver_request_detail/{requestId}"
    const val DRIVER_COUNTEROFFER = "driver_counteroffer/{rideId}"
    const val DRIVER_NAVIGATE = "driver_navigate"
    const val DRIVER_RIDE_COMPLETED = "driver_ride_completed"
    const val DRIVER_FOOD_DETAIL = "driver_food_detail/{orderId}"
    const val DRIVER_PARCEL_DETAIL = "driver_parcel_detail/{requestId}"
    const val DRIVER_PARCEL_PIN = "driver_parcel_pin/{parcelId}"
    const val DRIVER_COMMISSION = "driver_commission"
    const val DRIVER_COMMISSION_PAY = "driver_commission_pay"
    const val DRIVER_COMMISSION_WARNING = "driver_commission_warning"
    const val DRIVER_SETTLEMENTS = "driver_settlements"
    const val DRIVER_VEHICLE = "driver_vehicle"
    const val DRIVER_LANGUAGE_SUPPORT = "driver_language_support"
    // Stitch BUBU AI (AI01–AI04) + Offline Mesh (M01–M08): outer routes.
    const val BUBU_AI_HOME = "bubu_ai_home"
    const val BUBU_AI_DEMAND = "bubu_ai_demand"
    const val BUBU_AI_VOICE = "bubu_ai_voice"
    const val MESH_PASSENGER = "mesh_passenger"
    const val MESH_DRIVER = "mesh_driver"
    const val MESH_BLE = "mesh_ble"
    const val MESH_PROGRESS = "mesh_progress"
    const val MESH_OFFER = "mesh_offer"
    const val MESH_TRIP = "mesh_trip"
    const val MESH_SOS = "mesh_sos"
    const val MESH_CONTACTS = "mesh_contacts"
    // Shared
    const val LANGUAGE = "language"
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
