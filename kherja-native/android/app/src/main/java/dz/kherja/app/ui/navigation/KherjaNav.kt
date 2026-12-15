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
    /** Access-to-requests set-up (notifications, location, battery), shown after verification and from the profile. */
    const val DRIVER_ACCESS = "driver_access"
    /** Courier food-order queue (GET /food-orders?scope=queue). */
    const val DRIVER_FOOD_DELIVERIES = "driver_food_deliveries"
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

    // ---- BUBU glass redesign: passenger routes (inner passenger NavHost + outer NavHost) ----
    // Ride booking wizard (P15-P20), negotiation (P21-P23), trip (P24-P28), rating/receipt/cancel (P29-P31)
    const val RIDE_PICKUP = "ride_pickup"
    const val RIDE_DESTINATION = "ride_destination"
    const val RIDE_ROUTE = "ride_route"
    const val RIDE_VEHICLE = "ride_vehicle"
    const val RIDE_FARE = "ride_fare"
    const val COUNTER_OFFER = "counter_offer/{offerId}"
    const val RIDE_CANCEL = "ride_cancel"
    const val RIDE_RATING = "ride_rating"
    const val RIDE_RECEIPT = "ride_receipt"
    const val TRIP_DETAILS = "trip_details/{rideId}"
    // Home extras
    const val ALL_SERVICES = "all_services"
    // Delivery (P32-P39, P51-P52)
    const val DELIVERY_HOME = "delivery_home"
    const val DELIVERY_ADDRESS = "delivery_address"
    const val DELIVERY_FARE = "delivery_fare"
    const val DELIVERY_CONFIRM = "delivery_confirm"
    const val DELIVERY_COMPLETED_ROUTE = "delivery_completed/{kind}/{id}"
    const val DELIVERY_TRACKING = "delivery_tracking/{kind}/{id}"
        const val DELIVERY_DETAILS = "delivery_details/{kind}/{id}"
    // Parcels (P40-P48, P53-P54)
    const val PARCEL_PACKAGE = "parcel_package"
    const val PARCEL_SENDER = "parcel_sender"
    const val PARCEL_RECIPIENT = "parcel_recipient"
    const val PARCEL_PRICE = "parcel_price"
    const val PARCEL_CONFIRM = "parcel_confirm"
    const val PARCEL_PIN = "parcel_pin"
    const val PARCEL_DONE = "parcel_done"
    const val PARCEL_DETAILS = "parcel_details/{id}"
    // Account / finance
    const val WALLET = "wallet"
    const val PAYMENT_DETAILS = "payment_details/{id}"
    const val EDIT_PROFILE = "edit_profile"
    const val PRIVACY_SECURITY = "privacy_security"
    const val SUPPORT_TICKET = "support_ticket/{id}"
    const val LANGUAGE = "language"
    // Onboarding / auth (outer NavHost)
    const val ONBOARDING_FLOW = "onboarding_flow"
    const val BUSINESS = "business"

    // ---- v1.1: split apps, SOS (CONTRACTS_V2 §2, §5) — outer NavHost, both apps
    const val WRONG_APP = "wrong_app"
    const val SOS = "sos?rideId={rideId}&tripId={tripId}"
    const val EMERGENCY_CONTACTS = "emergency_contacts"
    fun sos(rideId: String? = null, tripId: String? = null): String = "sos?rideId=${rideId.orEmpty()}&tripId=${tripId.orEmpty()}"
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
    /** kherja://commission/payment/<id> or /settlement/<id> (driver commission payments). */
    data class Commission(val kind: String, val id: String) : DeepLink()
    data object Bubu : DeepLink()

    companion object {
        fun parse(uri: android.net.Uri?): DeepLink? {
            if (uri == null || uri.scheme != "kherja") return null
            return when (uri.host) {
                "ride" -> uri.pathSegments.firstOrNull()?.let { Ride(it) }
                "parcel" -> uri.pathSegments.firstOrNull()?.let { Parcel(it) }
                "commission" -> uri.pathSegments.takeIf { it.size >= 2 && it[0] in setOf("payment", "settlement") }?.let { Commission(it[0], it[1]) }
                "bubu" -> Bubu
                else -> null
            }
        }
    }
}
