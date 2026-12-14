package dz.kherja.app.data.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import java.util.UUID

/**
 * Wire value of a `@Serializable` enum: its `@SerialName` string
 * (e.g. `RideStatus.SEARCHING` -> `"searching"`). Retrofit `@Query` enums
 * must be sent in this form — Retrofit's default `toString()` sends the
 * UPPERCASE constant name, which the server filters on lowercase values
 * and would return empty lists. See `EnumQueryConverterFactory` in
 * ApiClient, which applies this to every `@Query` enum automatically.
 */
inline fun <reified E : Enum<E>> E.wireValue(): String =
    Json.encodeToString(serializer(), this).trim('"')

/**
 * BUBU domain models — wire format follows backend/openapi.yaml exactly
 * (snake_case JSON, same enum values). iOS differences are reconciled here:
 * - RideStatus uses the OpenAPI enum (searching / offered / counter_offered /
 *   accepted / matched / driver_en_route / arrived / in_progress / completed /
 *   cancelled / no_driver_found) — the negotiation states are real server states.
 * - ParcelStage uses the OpenAPI enum (created / driver_assigned / picked_up /
 *   in_transit / at_hub / out_for_delivery / delivered). The 7-stage
 *   display labels use the Dec 1 board wording in spec order (see
 *   ParcelStage.specDisplayOrder): "Driver assigned" is its own stage and
 *   "Driver heading to pickup" is stage 3 — the wire `at_hub` value is
 *   shown under that label, because the board has no hub stage; "Parcel
 *   in transit" is stage 5. `at_hub` is optional for direct deliveries.
 * - PaymentMethod is cash | digital only (digital = placeholder provider).
 * - DocumentType uses national_id (OpenAPI), DriverApprovalStatus uses
 *   pending_documents / under_review (OpenAPI).
 * - Goods delivery includes food, parcels, clothes and documents. Food is a
 *   goods-delivery category; there is no restaurant/menu feature.
 */

@Serializable
enum class Language(val code: String) {
    @SerialName("ar") ARABIC("ar"),
    @SerialName("fr") FRENCH("fr"),
    @SerialName("en") ENGLISH("en");

    val displayName: String
        get() = when (this) {
            ARABIC -> "العربية"
            FRENCH -> "Français"
            ENGLISH -> "English"
        }
    val isRtl: Boolean get() = this == ARABIC
    val localeTag: String get() = when (this) {
        ARABIC -> "ar"
        FRENCH -> "fr"
        ENGLISH -> "en"
    }
}

@Serializable
enum class UserRole {
    @SerialName("rider") RIDER,
    @SerialName("driver") DRIVER,
    @SerialName("admin") ADMIN
}

@Serializable
enum class VehicleType {
    @SerialName("car") CAR,
    @SerialName("motorcycle") MOTORCYCLE;

    /** Reference base fare in DZD (V1 reference fares; the server estimate is authoritative). */
    val baseFareDzd: Int get() = if (this == CAR) 200 else 120
}

@Serializable
enum class PaymentMethod {
    @SerialName("cash") CASH,
    @SerialName("digital") DIGITAL
}

@Serializable
data class PlaceInput(
    @SerialName("address_text") val addressText: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("place_name") val placeName: String? = null
)

@Serializable
data class Place(
    @SerialName("address_text") val addressText: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("place_name") val placeName: String? = null
) {
    val displayName: String get() = placeName ?: addressText

    companion object {
        /** Reference places from the V1 spec (Algiers). */
        val hayHydra = Place("Hay Hydra, Algiers", 36.745, 3.035, "Hay Hydra")
        val grandePoste = Place("Grande Poste, Algiers", 36.773, 3.059, "Grande Poste")
        val airport = Place("Aéroport Houari Boumediene, Dar El Beïda, Alger", 36.691, 3.215, "Aéroport Houari Boumediene")
        val savedPlaces = listOf(hayHydra, grandePoste, airport)
    }
}

@Serializable
data class SavedAddress(
    val id: String? = null,
    @SerialName("user_id") val userId: String? = null,
    val label: String = "other", // home | work | other
    val name: String? = null,
    @SerialName("address_text") val addressText: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class User(
    val id: String = UUID.randomUUID().toString(),
    val phone: String,
    @SerialName("full_name") val fullName: String,
    val role: UserRole = UserRole.RIDER,
    val status: String? = "active", // active | suspended | banned
    val language: Language = Language.ARABIC,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("average_rating") val averageRating: Double = 5.0,
    @SerialName("ratings_count") val ratingsCount: Int = 0,
    @SerialName("notifications_enabled") val notificationsEnabled: Boolean = true,
    /** Self-declared, optional: "female" | "male" | "unspecified"; null while the backend does not send it. */
    val gender: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
) {
    /** The "Prefer a woman driver" option exists only for passengers who declared themselves female. */
    val isFemale: Boolean get() = gender == UserGender.FEMALE
}

/** Wire values of `users.gender` (self-declared, optional). */
object UserGender {
    const val FEMALE = "female"; const val MALE = "male"; const val UNSPECIFIED = "unspecified"
}

@Serializable
data class AuthTokens(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("expires_in") val expiresIn: Int = 900,
    val user: User
)

@Serializable
data class VehicleInput(
    val type: VehicleType,
    val make: String,
    val model: String,
    val year: Int? = null,
    val color: String? = null,
    @SerialName("plate_number") val plateNumber: String? = null
)

@Serializable
data class Vehicle(
    val id: String? = null,
    @SerialName("driver_id") val driverId: String? = null,
    val type: VehicleType = VehicleType.CAR,
    val make: String,
    val model: String,
    val year: Int? = null,
    val color: String? = null,
    @SerialName("plate_number") val plateNumber: String? = null,
    @SerialName("created_at") val createdAt: String? = null
) {
    val displayName: String get() = "$make $model"
}

@Serializable
enum class DocumentType {
    @SerialName("driving_licence") DRIVING_LICENCE,
    @SerialName("vehicle_registration") VEHICLE_REGISTRATION,
    @SerialName("insurance") INSURANCE,
    @SerialName("national_id") NATIONAL_ID,
    @SerialName("profile_photo") PROFILE_PHOTO
}

@Serializable
data class Document(
    val id: String? = null,
    @SerialName("driver_id") val driverId: String? = null,
    val type: DocumentType,
    @SerialName("file_url") val fileUrl: String? = null,
    val status: String = "pending", // pending | approved | rejected
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    @SerialName("uploaded_at") val uploadedAt: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null
)

@Serializable
enum class DriverApprovalStatus {
    @SerialName("pending_documents") PENDING_DOCUMENTS,
    @SerialName("under_review") UNDER_REVIEW,
    @SerialName("approved") APPROVED,
    @SerialName("rejected") REJECTED,
    @SerialName("suspended") SUSPENDED
}

@Serializable
data class DriverProfile(
    val id: String? = null,
    @SerialName("user_id") val userId: String? = null,
    val user: User? = null,
    val vehicle: Vehicle? = null,
    @SerialName("approval_status") val approvalStatus: DriverApprovalStatus = DriverApprovalStatus.PENDING_DOCUMENTS,
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("current_latitude") val currentLatitude: Double? = null,
    @SerialName("current_longitude") val currentLongitude: Double? = null,
    @SerialName("average_rating") val averageRating: Double = 0.0,
    @SerialName("ratings_count") val ratingsCount: Int = 0,
    @SerialName("total_trips") val totalTrips: Int = 0,
    val city: String? = "Algiers",
    val wilaya: String? = "Alger",
    /** Self-declared, sensitive, present only on the driver's OWN profile: "female" | "male" | "unspecified" (null = not set / older server). */
    val gender: String? = null,
    /** Staff verified the woman-driver option from documents (GET /drivers/me). Without it, women-only requests are NOT shown even when gender = female. */
    @SerialName("gender_verified") val genderVerified: Boolean = false,
    @SerialName("women_driver_eligible") val womenDriverEligible: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

/** Honest offline/sync states. A pending item has NOT been confirmed by the server. */
@Serializable
enum class SyncState {
    @SerialName("available_offline") AVAILABLE_OFFLINE,
    @SerialName("pending_sync") PENDING_SYNC,
    @SerialName("confirmed_online") CONFIRMED_ONLINE,
    @SerialName("sync_failed") SYNC_FAILED
}

@Serializable
enum class RideStatus {
    @SerialName("searching") SEARCHING,
    @SerialName("offered") OFFERED,
    @SerialName("counter_offered") COUNTER_OFFERED,
    @SerialName("accepted") ACCEPTED,
    @SerialName("matched") MATCHED,
    @SerialName("driver_en_route") DRIVER_EN_ROUTE,
    @SerialName("arrived") ARRIVED,
    @SerialName("in_progress") IN_PROGRESS,
    @SerialName("completed") COMPLETED,
    @SerialName("cancelled") CANCELLED,
    @SerialName("no_driver_found") NO_DRIVER_FOUND;

    val isActive: Boolean
        get() = this in setOf(SEARCHING, OFFERED, COUNTER_OFFERED, ACCEPTED, MATCHED, DRIVER_EN_ROUTE, ARRIVED, IN_PROGRESS)
}

@Serializable
data class FareEstimate(
    @SerialName("vehicle_type") val vehicleType: VehicleType,
    @SerialName("fare_min_dzd") val fareMinDzd: Double? = null,
    @SerialName("fare_max_dzd") val fareMaxDzd: Double? = null,
    @SerialName("fare_dzd") val fareDzd: Double,
    @SerialName("eta_minutes") val etaMinutes: Int,
    @SerialName("distance_km") val distanceKm: Double? = null,
    @SerialName("duration_minutes") val durationMinutes: Int? = null,
    val currency: String = "DZD"
)

@Serializable
data class RideRequest(
    val id: String = UUID.randomUUID().toString(),
    @SerialName("rider_id") val riderId: String? = null,
    val rider: User? = null,
    @SerialName("driver_id") val driverId: String? = null,
    val driver: DriverProfile? = null,
    val pickup: Place,
    val dropoff: Place,
    @SerialName("vehicle_type") val vehicleType: VehicleType = VehicleType.CAR,
    val status: RideStatus = RideStatus.SEARCHING,
    @SerialName("fare_dzd") val fareDzd: Double = 0.0,
    @SerialName("proposed_fare") val proposedFare: Double? = null,
    @SerialName("distance_km") val distanceKm: Double? = null,
    @SerialName("duration_minutes") val durationMinutes: Int? = null,
    @SerialName("eta_minutes") val etaMinutes: Int? = null,
    @SerialName("payment_method") val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    @SerialName("scheduled_for") val scheduledFor: String? = null,
    @SerialName("cancel_reason") val cancelReason: String? = null,
    @SerialName("sync_state") val syncState: SyncState = SyncState.CONFIRMED_ONLINE,
    /** True when the passenger asked for a woman driver (server echo; null while the backend does not send it). */
    @SerialName("prefer_female_driver") val preferFemaleDriver: Boolean? = null,
    val trip: Trip? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
) {
    /** Local idempotency key for this ride creation. Never persisted to the server as a field. */
    @kotlinx.serialization.Transient
    var idempotencyKey: String = UUID.randomUUID().toString()

    /** Server error code of a refused creation (SYNC_FAILED only), e.g. WOMEN_DRIVER_NOT_ALLOWED. Local, never serialized. */
    @kotlinx.serialization.Transient
    var errorCode: String? = null
}

@Serializable
data class RideList(
    val data: List<RideRequest> = emptyList(),
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 20,
    val total: Int = 0
)

@Serializable
enum class TripStatus {
    @SerialName("matched") MATCHED,
    @SerialName("driver_en_route") DRIVER_EN_ROUTE,
    @SerialName("arrived") ARRIVED,
    @SerialName("in_progress") IN_PROGRESS,
    @SerialName("completed") COMPLETED,
    @SerialName("cancelled") CANCELLED
}

@Serializable
data class Trip(
    val id: String = UUID.randomUUID().toString(),
    @SerialName("ride_id") val rideId: String? = null,
    @SerialName("rider_id") val riderId: String? = null,
    @SerialName("driver_id") val driverId: String? = null,
    val status: TripStatus = TripStatus.MATCHED,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("arrived_at") val arrivedAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("final_fare_dzd") val finalFareDzd: Double? = null,
    @SerialName("driver_latitude") val driverLatitude: Double? = null,
    @SerialName("driver_longitude") val driverLongitude: Double? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class DriverRequest(
    val id: String = UUID.randomUUID().toString(),
    val kind: String = "ride", // ride | parcel
    val ride: RideRequest? = null,
    val parcel: Parcel? = null,
    val goods: GoodsDelivery? = null,
    @SerialName("offered_at") val offeredAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("distance_to_pickup_km") val distanceToPickupKm: Double? = null,
    /** Server estimate of the driver's minutes to the pickup (rides). Null on older servers. */
    @SerialName("eta_minutes") val etaMinutes: Int? = null
) {
    /** The passenger asked for a woman driver (the server only shows such requests to verified women drivers). Defensive: missing = false. */
    val womenOnly: Boolean get() = ride?.preferFemaleDriver == true || parcel?.preferFemaleDriver == true || goods?.preferFemaleDriver == true
}

@Serializable
data class EarningsSummary(
    val period: String = "week",
    @SerialName("gross_dzd") val grossDzd: Double = 0.0,
    @SerialName("commission_dzd") val commissionDzd: Double = 0.0,
    @SerialName("net_dzd") val netDzd: Double = 0.0,
    @SerialName("trips_count") val tripsCount: Int = 0,
    @SerialName("online_hours") val onlineHours: Double = 0.0,
    val currency: String = "DZD",
    val trips: List<EarningTrip> = emptyList(),
    // Backend adds cash jobs on top of the in-app ledger (openapi EarningsSummary). All null on older servers.
    @SerialName("cash_gross_dzd") val cashGrossDzd: Double? = null,
    @SerialName("cash_commission_dzd") val cashCommissionDzd: Double? = null,
    @SerialName("total_gross_dzd") val totalGrossDzd: Double? = null,
    @SerialName("total_commission_dzd") val totalCommissionDzd: Double? = null,
    @SerialName("total_net_dzd") val totalNetDzd: Double? = null,
)

@Serializable
data class EarningTrip(
    @SerialName("trip_id") val tripId: String,
    @SerialName("fare_dzd") val fareDzd: Double,
    val date: String
)

@Serializable
data class Withdrawal(
    val id: String? = null,
    @SerialName("driver_id") val driverId: String? = null,
    @SerialName("amount_dzd") val amountDzd: Double,
    val method: String, // bank_transfer | ccp | cash_pickup
    val status: String = "requested", // requested | processing | paid | rejected
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
enum class ParcelSize {
    @SerialName("small") SMALL,
    @SerialName("medium") MEDIUM,
    @SerialName("large") LARGE
}

@Serializable
enum class ParcelStatus {
    @SerialName("created") CREATED,
    @SerialName("searching") SEARCHING,
    @SerialName("matched") MATCHED,
    @SerialName("picked_up") PICKED_UP,
    @SerialName("in_transit") IN_TRANSIT,
    @SerialName("out_for_delivery") OUT_FOR_DELIVERY,
    @SerialName("delivered") DELIVERED,
    @SerialName("cancelled") CANCELLED,
    @SerialName("failed") FAILED
}

/**
 * The 7 tracking stages, in wire order (OpenAPI ParcelStage). Display
 * labels use the Dec 1 board wording; see ParcelStage.labelRes.
 *
 * The board's display order is NOT the wire order: the board lists
 * "Driver heading to pickup" as stage 3 and "Parcel in transit" as
 * stage 5, while the wire order has picked_up 3rd and in_transit 4th
 * (at_hub 5th). The timeline therefore renders [specDisplayOrder], not
 * [entries]: the wire `at_hub` value is displayed as "Driver heading to
 * pickup" (the board has no hub stage; at_hub is optional for direct
 * deliveries). The wire values themselves are unchanged.
 */
@Serializable
enum class ParcelStage {
    @SerialName("created") CREATED,
    @SerialName("driver_assigned") DRIVER_ASSIGNED,
    @SerialName("picked_up") PICKED_UP,
    @SerialName("in_transit") IN_TRANSIT,
    @SerialName("at_hub") AT_HUB,
    @SerialName("out_for_delivery") OUT_FOR_DELIVERY,
    @SerialName("delivered") DELIVERED;

    /** Index in the wire 7-stage order. `at_hub` is optional for direct deliveries. */
    val order: Int get() = entries.indexOf(this)

    companion object {
        /**
         * Display order for the tracking timeline (Dec 1 board):
         * 1 Request created, 2 Driver assigned, 3 Driver heading to
         * pickup, 4 Parcel collected, 5 Parcel in transit, 6 Driver
         * arriving, 7 Parcel delivered.
         */
        val specDisplayOrder: List<ParcelStage> = listOf(
            CREATED, DRIVER_ASSIGNED, AT_HUB, PICKED_UP, IN_TRANSIT,
            OUT_FOR_DELIVERY, DELIVERED
        )
    }
}

@Serializable
data class Parcel(
    val id: String = UUID.randomUUID().toString(),
    @SerialName("sender_id") val senderId: String? = null,
    val sender: User? = null,
    @SerialName("driver_id") val driverId: String? = null,
    val pickup: Place,
    val dropoff: Place,
    @SerialName("recipient_name") val recipientName: String,
    @SerialName("recipient_phone") val recipientPhone: String,
    val size: ParcelSize = ParcelSize.MEDIUM,
    @SerialName("weight_kg") val weightKg: Double = 0.5,
    val description: String? = null,
    @SerialName("price_dzd") val priceDzd: Double = 0.0, // server value only (no invented default)
    val status: ParcelStatus = ParcelStatus.CREATED,
    @SerialName("current_stage") val currentStage: ParcelStage = ParcelStage.CREATED,
    /**
     * 4-digit delivery PIN, returned by the server ONLY at creation
     * (OpenAPI Parcel schema). The server stores only a hash afterwards and
     * never returns the PIN again; the client holds the creation-time value
     * to show the sender (never log it). There is no client-side PIN
     * generation anywhere in the app.
     */
    @SerialName("delivery_pin") val deliveryPin: String? = null,
    @SerialName("payment_method") val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    @SerialName("sync_state") val syncState: SyncState = SyncState.CONFIRMED_ONLINE,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("delivered_at") val deliveredAt: String? = null,
    /** CONTRACTS_V2 §1: 4 for legacy rows, 6 for new ones. Null on old servers (treat as 4). */
    @SerialName("pin_length") val pinLength: Int? = null,
    /** Women-driver request (server echo; missing = false). */
    @SerialName("prefer_female_driver") val preferFemaleDriver: Boolean? = null,
) {
    @kotlinx.serialization.Transient
    var idempotencyKey: String = UUID.randomUUID().toString()

    /** Server error code of a refused creation (SYNC_FAILED only). Local, never serialized. */
    @kotlinx.serialization.Transient
    var errorCode: String? = null

    val isDelivered: Boolean get() = currentStage == ParcelStage.DELIVERED
}

@Serializable
data class ParcelTrackingEvent(
    val id: String? = null,
    @SerialName("parcel_id") val parcelId: String? = null,
    val stage: ParcelStage,
    val note: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("recorded_by") val recordedBy: String? = null, // system | driver | admin
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class ParcelTrackingResponse(
    @SerialName("parcel_id") val parcelId: String,
    @SerialName("current_stage") val currentStage: ParcelStage,
    val events: List<ParcelTrackingEvent> = emptyList()
)

@Serializable
enum class PaymentStatus {
    @SerialName("pending") PENDING,
    @SerialName("paid") PAID,
    @SerialName("failed") FAILED,
    @SerialName("refunded") REFUNDED
}

@Serializable
data class Payment(
    val id: String? = null,
    @SerialName("reference_type") val referenceType: String, // ride | parcel
    @SerialName("reference_id") val referenceId: String,
    @SerialName("payer_id") val payerId: String? = null,
    @SerialName("amount_dzd") val amountDzd: Double,
    val currency: String = "DZD",
    val method: PaymentMethod,
    val status: PaymentStatus = PaymentStatus.PENDING,
    @SerialName("provider_reference") val providerReference: String? = null,
    @SerialName("cash_confirmed_at") val cashConfirmedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class Transaction(
    val id: String? = null,
    val kind: String, // ride_fare | parcel_fee | commission | withdrawal | refund
    @SerialName("amount_dzd") val amountDzd: Double,
    val currency: String = "DZD",
    @SerialName("payment_id") val paymentId: String? = null,
    val description: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class Rating(
    val id: String? = null,
    @SerialName("rater_id") val raterId: String? = null,
    @SerialName("target_type") val targetType: String, // trip | parcel | driver | rider
    @SerialName("target_id") val targetId: String,
    val stars: Int, // 1..5
    val comment: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
enum class NotificationType {
    @SerialName("ride_matched") RIDE_MATCHED,
    @SerialName("driver_arrived") DRIVER_ARRIVED,
    @SerialName("trip_completed") TRIP_COMPLETED,
    @SerialName("parcel_update") PARCEL_UPDATE,
    @SerialName("payment") PAYMENT,
    @SerialName("rating") RATING,
    @SerialName("driver_approved") DRIVER_APPROVED,
    @SerialName("support_reply") SUPPORT_REPLY,
    @SerialName("system") SYSTEM,
    // AI_CONTRACT_V1 §8: without these entries one new type fails the whole GET /notifications decode.
    @SerialName("ai_booking_confirmed") AI_BOOKING_CONFIRMED,
    @SerialName("scheduled_ride_reminder") SCHEDULED_RIDE_REMINDER,
    @SerialName("scheduled_driver_assigned") SCHEDULED_DRIVER_ASSIGNED,
    @SerialName("scheduled_driver_lost") SCHEDULED_DRIVER_LOST,
    @SerialName("scheduled_no_replacement") SCHEDULED_NO_REPLACEMENT,
    @SerialName("scheduled_searching") SCHEDULED_SEARCHING,
    @SerialName("scheduled_no_driver") SCHEDULED_NO_DRIVER,
    @SerialName("routine_generated") ROUTINE_GENERATED,
    @SerialName("scheduled_direct_request") SCHEDULED_DIRECT_REQUEST,
    @SerialName("night_dispatch_available") NIGHT_DISPATCH_AVAILABLE,
    @SerialName("scheduled_programme_accepted") SCHEDULED_PROGRAMME_ACCEPTED,
    @SerialName("scheduled_ready_check") SCHEDULED_READY_CHECK,
    @SerialName("scheduled_passenger_cancelled") SCHEDULED_PASSENGER_CANCELLED,
    @SerialName("scheduled_rescheduled") SCHEDULED_RESCHEDULED,
    @SerialName("scheduled_assignment_lost") SCHEDULED_ASSIGNMENT_LOST,
    @SerialName("scheduled_replacement_needed") SCHEDULED_REPLACEMENT_NEEDED,
    @SerialName("scheduled_proposal_lost") SCHEDULED_PROPOSAL_LOST,
    // Commission payments V2 (design/COMMISSION_PAYMENTS_V2.md section 5)
    @SerialName("commission_payment_submitted") COMMISSION_PAYMENT_SUBMITTED,
    @SerialName("commission_payment_approved") COMMISSION_PAYMENT_APPROVED,
    @SerialName("commission_unblocked") COMMISSION_UNBLOCKED,
    @SerialName("commission_payment_rejected") COMMISSION_PAYMENT_REJECTED,
    @SerialName("commission_payment_needs_info") COMMISSION_PAYMENT_NEEDS_INFO,
    @SerialName("commission_reminder_due_soon") COMMISSION_REMINDER_DUE_SOON,
    @SerialName("commission_reminder_due_today") COMMISSION_REMINDER_DUE_TODAY,
    @SerialName("commission_overdue") COMMISSION_OVERDUE
}

@Serializable
data class AppNotification(
    val id: String = UUID.randomUUID().toString(),
    @SerialName("user_id") val userId: String? = null,
    val type: NotificationType = NotificationType.SYSTEM,
    val title: String,
    val body: String,
    /**
     * Opaque server payload (object with mixed value types). Kept as a
     * JsonObject so unknown fields never break decoding — the old
     * `Map<String, String>` crashed on non-string values.
     */
    val data: kotlinx.serialization.json.JsonObject? = null,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null
) {
    val isRead: Boolean get() = readAt != null
}

@Serializable
data class SupportTicket(
    val id: String? = null,
    @SerialName("user_id") val userId: String? = null,
    val subject: String,
    val category: String, // ride | parcel | payment | account | driver | other
    val status: String = "open", // open | in_progress | resolved | closed
    @SerialName("reference_id") val referenceId: String? = null,
    val messages: List<TicketMessage> = emptyList(),
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class TicketMessage(
    val author: String, // user | admin
    val message: String,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class AdminStats(
    @SerialName("rides_today") val ridesToday: Int = 0,
    @SerialName("active_drivers_now") val activeDriversNow: Int = 0,
    @SerialName("total_users") val totalUsers: Int = 0,
    @SerialName("total_drivers") val totalDrivers: Int = 0,
    @SerialName("pending_driver_approvals") val pendingDriverApprovals: Int = 0,
    @SerialName("revenue_today_dzd") val revenueTodayDzd: Double = 0.0,
    @SerialName("open_support_tickets") val openSupportTickets: Int = 0,
    @SerialName("parcels_in_transit") val parcelsInTransit: Int = 0
)

@Serializable
data class FinanceSummary(
    @SerialName("gross_dzd") val grossDzd: Double = 0.0,
    @SerialName("commission_dzd") val commissionDzd: Double = 0.0,
    @SerialName("driver_payouts_dzd") val driverPayoutsDzd: Double = 0.0,
    @SerialName("cash_dzd") val cashDzd: Double = 0.0,
    @SerialName("digital_dzd") val digitalDzd: Double = 0.0,
    val currency: String = "DZD"
)

@Serializable
data class PlatformConfig(
    @SerialName("base_fare_car_dzd") val baseFareCarDzd: Double = 200.0,
    @SerialName("per_km_car_dzd") val perKmCarDzd: Double = 60.0,
    @SerialName("base_fare_motorcycle_dzd") val baseFareMotorcycleDzd: Double = 150.0,
    @SerialName("per_km_motorcycle_dzd") val perKmMotorcycleDzd: Double = 40.0,
    @SerialName("parcel_base_dzd") val parcelBaseDzd: Double = 300.0,
    @SerialName("parcel_per_km_dzd") val parcelPerKmDzd: Double = 30.0,
    @SerialName("commission_rate") val commissionRate: Double = 0.15,
    @SerialName("service_cities") val serviceCities: List<String> = listOf("Algiers", "Oran", "Constantine"),
    @SerialName("support_phone") val supportPhone: String = "+21323000000",
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
enum class SyncStatus {
    @SerialName("pending") PENDING,
    @SerialName("confirmed") CONFIRMED,
    @SerialName("conflict") CONFLICT,
    @SerialName("failed") FAILED
}

@Serializable
data class SyncOperation(
    @SerialName("client_mutation_id") val clientMutationId: String,
    val method: String, // POST | PATCH | DELETE
    val path: String,
    // The real request body, as JSON. /sync/queue replays this object verbatim
    // as the request body, so it must be the payload itself — never wrapped.
    val body: Map<String, kotlinx.serialization.json.JsonElement> = emptyMap(),
    @SerialName("queued_at") val queuedAt: String? = null
)

@Serializable
data class SyncResult(
    @SerialName("client_mutation_id") val clientMutationId: String,
    val status: SyncStatus,
    @SerialName("http_status") val httpStatus: Int? = null,
    @SerialName("resource_id") val resourceId: String? = null,
    val error: ApiError? = null,
    @SerialName("conflict_reason") val conflictReason: String? = null
)

@Serializable
data class SyncRecord(
    val id: String = UUID.randomUUID().toString(),
    @SerialName("user_id") val userId: String? = null,
    @SerialName("client_mutation_id") val clientMutationId: String,
    val method: String,
    val path: String,
    val status: SyncStatus = SyncStatus.PENDING,
    @SerialName("http_status") val httpStatus: Int? = null,
    @SerialName("resource_id") val resourceId: String? = null,
    @SerialName("error_message") val errorMessage: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("resolved_at") val resolvedAt: String? = null
)

@Serializable
data class ApiError(
    val code: String? = null,
    val message: String? = null,
    val details: Map<String, String> = emptyMap()
)

// ---------------------------------------------------------------------------
// Request bodies (OpenAPI request schemas)
// ---------------------------------------------------------------------------

@Serializable
data class SendOtpRequest(val phone: String, val purpose: String = "login")

@Serializable
data class SendOtpResponse(
    @SerialName("expires_in_seconds") val expiresInSeconds: Int = 300,
    @SerialName("demo_otp") val demoOtp: String? = null // Demo only; absent in production.
)

@Serializable
data class VerifyOtpRequest(
    val phone: String,
    val otp: String,
    val role: UserRole? = null,
    @SerialName("full_name") val fullName: String? = null,
    /** Optional email (signup form, board Row 1). Omitted (null) when blank. */
    val email: String? = null,
    val language: Language? = null,
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) val gender: String? = null
)

@Serializable
data class RegisterRequest(
    val phone: String,
    @SerialName("full_name") val fullName: String,
    val role: UserRole,
    /** Optional email (signup form, board Row 1). Omitted (null) when blank. */
    val email: String? = null,
    val language: Language? = null,
    @SerialName("verification_token") val verificationToken: String? = null
)

@Serializable
data class LoginRequest(val phone: String, val otp: String)

@Serializable
data class RefreshRequest(@SerialName("refresh_token") val refreshToken: String)

@Serializable
data class LogoutRequest(
    @SerialName("all_devices") val allDevices: Boolean = false,
    /**
     * The current refresh token. The server revokes exactly this token when
     * `all_devices` is false (see POST /auth/logout in openapi.yaml); when
     * null the server can only revoke by the access token's session.
     */
    @SerialName("refresh_token") val refreshToken: String? = null
)

@Serializable
data class UpdateProfileRequest(
    @SerialName("full_name") val fullName: String? = null,
    /** Optional email (signup form, board Row 1). Omitted (null) when blank. */
    val email: String? = null,
    val language: Language? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("notifications_enabled") val notificationsEnabled: Boolean? = null,
    /** Optional self-declared gender; omitted from the JSON while null (an older backend never sees it). */
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) val gender: String? = null
)

@Serializable
data class CreateAddressRequest(
    val label: String, // home | work | other
    val name: String? = null,
    @SerialName("address_text") val addressText: String,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
data class EstimateRideRequest(
    val pickup: PlaceInput,
    val dropoff: PlaceInput,
    @SerialName("vehicle_type") val vehicleType: VehicleType? = null,
    @SerialName("scheduled_for") val scheduledFor: String? = null
)

@Serializable
data class EstimateRideResponse(val estimates: List<FareEstimate> = emptyList())

@Serializable
data class CreateRideRequest(
    val pickup: PlaceInput,
    val dropoff: PlaceInput,
    @SerialName("vehicle_type") val vehicleType: VehicleType,
    @SerialName("payment_method") val paymentMethod: PaymentMethod,
    @SerialName("proposed_fare") val proposedFare: Double? = null,
    @SerialName("scheduled_for") val scheduledFor: String? = null,
    @SerialName("note_for_driver") val noteForDriver: String? = null,
    /** Sent only when true (server accepts it only for female profiles); omitted otherwise so older servers never see it. */
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("prefer_female_driver") val preferFemaleDriver: Boolean? = null,
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("client_event_id") val clientEventId: String? = null
)

@Serializable
data class CancelRideRequest(
    val reason: String? = null, // changed_plans | driver_too_far | wrong_pickup | other
    val note: String? = null
)

@Serializable
data class UpdateTripStatusRequest(
    val status: TripStatus,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
data class RegisterDriverRequest(
    val vehicle: VehicleInput,
    val city: String? = "Algiers",
    val wilaya: String? = "Alger",
    /** "driver" (rides + deliveries) or "courier" (deliveries only). The server defaults to driver; never send null. */
    val role: String = "driver"
)

@Serializable
data class UpdateDriverRequest(
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) val vehicle: VehicleInput? = null,
    // null must be OMITTED: the server answers 400 "city must be a string" to {"city":null}.
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) val city: String? = null,
    /** Self-declared gender ("female" | "male" | "unspecified"); omitted from the JSON while null. */
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) val gender: String? = null,
)

@Serializable
data class LocationUpdateRequest(
    val latitude: Double,
    val longitude: Double,
    val heading: Double? = null,
    @SerialName("speed_kmh") val speedKmh: Double? = null,
    @SerialName("recorded_at") val recordedAt: String? = null
)

@Serializable
data class DeclineRequest(val reason: String? = null)

@Serializable
data class CreateWithdrawalRequest(
    @SerialName("amount_dzd") val amountDzd: Double,
    val method: String, // bank_transfer | ccp | cash_pickup
    @SerialName("account_reference") val accountReference: String? = null
)

@Serializable
data class EstimateParcelRequest(
    val pickup: PlaceInput,
    val dropoff: PlaceInput,
    val size: ParcelSize,
    @SerialName("weight_kg") val weightKg: Double? = null
)

@Serializable
data class EstimateParcelResponse(
    @SerialName("price_dzd") val priceDzd: Double,
    @SerialName("eta_minutes") val etaMinutes: Int,
    @SerialName("distance_km") val distanceKm: Double? = null,
    val currency: String = "DZD"
)

/** `POST /goods-deliveries/estimate` (backend v3): the price of the real request. */
@Serializable
data class GoodsEstimate(
    @SerialName("fare_dzd") val fareDzd: Double,
    @SerialName("distance_km") val distanceKm: Double? = null,
    @SerialName("distance_unknown") val distanceUnknown: Boolean = false,
    @SerialName("eta_minutes") val etaMinutes: Int? = null,
)

@Serializable
data class CreateParcelRequest(
    val pickup: PlaceInput,
    val dropoff: PlaceInput,
    @SerialName("recipient_name") val recipientName: String,
    @SerialName("recipient_phone") val recipientPhone: String,
    val size: ParcelSize,
    @SerialName("weight_kg") val weightKg: Double? = null,
    val description: String? = null,
    @SerialName("payment_method") val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("prefer_female_driver") val preferFemaleDriver: Boolean? = null,
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("client_event_id") val clientEventId: String? = null
)

@Serializable
data class AssignParcelRequest(@SerialName("driver_id") val driverId: String)

@Serializable
data class CreateTrackingEventRequest(
    val stage: ParcelStage,
    val note: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
data class ConfirmDeliveryRequest(val pin: String)

@Serializable
data class CreatePaymentRequest(
    @SerialName("reference_type") val referenceType: String, // ride | parcel
    @SerialName("reference_id") val referenceId: String,
    @SerialName("amount_dzd") val amountDzd: Double,
    val method: PaymentMethod
)

@Serializable
data class CreateRatingRequest(
    @SerialName("target_type") val targetType: String, // trip | parcel | driver | rider
    @SerialName("target_id") val targetId: String,
    val stars: Int,
    val comment: String? = null
)

@Serializable
data class RegisterPushDeviceRequest(
    val platform: String = "android",
    val token: String,
    // The real app version (BuildConfig.VERSION_NAME, "1.0.0" in
    // app/build.gradle.kts) — never a hardcoded string.
    @SerialName("app_version") val appVersion: String = dz.kherja.app.BuildConfig.VERSION_NAME
)

/** Body for DELETE /notifications/devices (logout deregistration). */
@Serializable
data class DeregisterPushDeviceRequest(val token: String)

@Serializable
data class CreateSupportTicketRequest(
    val subject: String,
    val category: String, // ride | parcel | payment | account | driver | other
    val message: String,
    @SerialName("reference_id") val referenceId: String? = null
)

@Serializable
data class ReplyTicketRequest(
    val message: String,
    @SerialName("new_status") val newStatus: String? = null
)

@Serializable
data class UpdateAdminUserRequest(
    val status: String? = null, // active | suspended | banned
    val role: UserRole? = null
)

@Serializable
data class RejectDriverRequest(val reason: String)

@Serializable
data class UploadSyncQueueRequest(
    val operations: List<SyncOperation>,
    @SerialName("device_id") val deviceId: String? = null
)

@Serializable
data class UploadSyncQueueResponse(val results: List<SyncResult> = emptyList())

@Serializable
data class DataList<T>(val data: List<T> = emptyList())

@Serializable
data class NotificationsResponse(
    val data: List<AppNotification> = emptyList(),
    @SerialName("unread_count") val unreadCount: Int = 0
)

@Serializable
data class RatingsResponse(
    val data: List<Rating> = emptyList(),
    @SerialName("average_stars") val averageStars: Double? = null
)

@Serializable
data class PaymentReceiptResponse(
    @SerialName("receipt_number") val receiptNumber: String,
    val payment: Payment,
    @SerialName("issued_at") val issuedAt: String? = null
)

@Serializable
data class ApprovalStatusResponse(
    val status: DriverApprovalStatus,
    @SerialName("missing_documents") val missingDocuments: List<DocumentType> = emptyList(),
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null
)

@Serializable
data class ActiveTripResponse(val trip: Trip? = null)

// ---------------------------------------------------------------------------
// Price negotiation (inDrive-style) — backend/openapi.yaml, Rides tag.
// A ride created with a proposed_fare starts in status `offered`; drivers
// counter with `counter_fare`; accepting an offer fixes the fare and the
// ride becomes `accepted`. The server returns proposed_fare / counter_fare
// on each offer; fare_dzd is the offer's fare.
// ---------------------------------------------------------------------------

@Serializable
data class RideOffer(
    val id: String,
    @SerialName("ride_id") val rideId: String,
    @SerialName("offered_by_user_id") val offeredByUserId: String? = null,
    @SerialName("driver_id") val driverId: String? = null,
    val kind: String = "offer", // offer | counter_offer
    @SerialName("fare_dzd") val fareDzd: Double,
    @SerialName("proposed_fare") val proposedFare: Double? = null,
    @SerialName("counter_fare") val counterFare: Double? = null,
    val status: String = "pending", // pending | accepted | declined
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
) {
    val isCounterOffer: Boolean get() = kind == "counter_offer"
    /** The price this offer proposes, whichever side made it. */
    val priceDzd: Double get() = counterFare ?: proposedFare ?: fareDzd
}

@Serializable
data class ProposeOfferRequest(@SerialName("proposed_fare") val proposedFare: Double)

@Serializable
data class CounterOfferRequest(
    @SerialName("counter_fare") val counterFare: Double,
    @SerialName("driver_id") val driverId: String? = null
)

// ---------------------------------------------------------------------------
// Goods delivery — categories food | parcel | clothes | documents.
// Food orders ALSO have their own restaurant/menu endpoints below
// (GET /restaurants, POST /food-orders); the goods-delivery FOOD category
// remains for generic food pickups. The 4-digit delivery PIN is returned
// ONLY at creation (GoodsDelivery.delivery_pin); the server stores only a
// hash afterwards. Confirmation is PIN-only.
// ---------------------------------------------------------------------------

@Serializable
enum class GoodsCategory {
    @SerialName("food") FOOD,
    @SerialName("parcel") PARCEL,
    @SerialName("clothes") CLOTHES,
    @SerialName("documents") DOCUMENTS
}

@Serializable
data class GoodsDelivery(
    val id: String,
    @SerialName("sender_id") val senderId: String? = null,
    @SerialName("driver_id") val driverId: String? = null,
    val category: GoodsCategory,
    val pickup: Place? = null,
    val dropoff: Place? = null,
    @SerialName("pickup_address") val pickupAddress: String,
    @SerialName("dropoff_address") val dropoffAddress: String,
    val description: String? = null,
    @SerialName("weight_kg") val weightKg: Double? = null,
    val fare: Double? = null,
    @SerialName("fare_dzd") val fareDzd: Double? = null,
    val status: String = "created", // created | searching | matched | picked_up | in_transit | delivered | cancelled | failed
    @SerialName("delivery_pin") val deliveryPin: String? = null, // Present ONLY at creation.
    @SerialName("payment_method") val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    /** CONTRACTS_V2 §1: 4 for legacy rows, 6 for new ones. Null on old servers (treat as 4). */
    @SerialName("pin_length") val pinLength: Int? = null,
    @SerialName("prefer_female_driver") val preferFemaleDriver: Boolean? = null,
) {
    val priceDzd: Double get() = fareDzd ?: fare ?: 0.0
}

@Serializable
data class GoodsList(
    val data: List<GoodsDelivery> = emptyList(),
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 20,
    val total: Int = 0
)

@Serializable
data class CreateGoodsDeliveryRequest(
    val category: GoodsCategory,
    @SerialName("pickup_address") val pickupAddress: String,
    @SerialName("dropoff_address") val dropoffAddress: String,
    /** Optional structured places (with coordinates); the server prefers them over the plain address strings. */
    val pickup: PlaceInput? = null,
    val dropoff: PlaceInput? = null,
    val description: String? = null,
    @SerialName("weight_kg") val weightKg: Double? = null,
    val fare: Double? = null,
    @SerialName("payment_method") val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    @OptIn(ExperimentalSerializationApi::class) @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("client_event_id") val clientEventId: String? = null
)

// ---------------------------------------------------------------------------
// Food ordering — restaurants / menus / food orders (backend Phase 9).
// Field names follow server.js foodOrderOut / restaurantOut / menuItemOut
// exactly. Lifecycle: placed -> confirmed -> preparing -> ready ->
// picked_up -> delivered (PIN ONLY, via POST /food-orders/:id/confirm-delivery
// — never via a status update, never a QR/barcode scan). Payment is cash
// on delivery for V1. Totals: items sum + flat food_delivery_fee_dzd.
// ---------------------------------------------------------------------------

@Serializable
data class Restaurant(
    val id: String,
    val name: String,
    val category: String,
    val rating: Double = 0.0,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("eta_minutes") val etaMinutes: Int = 0,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    /** Street address — null when the server has none for this restaurant. */
    val address: String? = null,
    /** Flat delivery fee for this restaurant (server: 150 DZD). */
    @SerialName("delivery_fee_dzd") val deliveryFeeDzd: Double = 0.0,
    /** Menu items — present only on GET /restaurants/:id. */
    val menu: List<MenuItem> = emptyList(),
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class MenuItem(
    val id: String,
    @SerialName("restaurant_id") val restaurantId: String,
    val name: String,
    val description: String? = null,
    /** DZD price (server may return a whole or decimal number). */
    @SerialName("price_dzd") val priceDzd: Double,
    val category: String = "",
    @SerialName("is_available") val isAvailable: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class FoodOrderItem(
    val id: String,
    @SerialName("menu_item_id") val menuItemId: String,
    val name: String,
    @SerialName("unit_price_dzd") val unitPriceDzd: Double,
    val quantity: Int,
    @SerialName("line_total_dzd") val lineTotalDzd: Double
)

@Serializable
data class FoodDeliveryLocation(
    val latitude: Double,
    val longitude: Double
)

@Serializable
data class FoodOrder(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    val user: User? = null,
    @SerialName("restaurant_id") val restaurantId: String,
    val restaurant: Restaurant? = null,
    @SerialName("driver_id") val driverId: String? = null,
    /** placed | confirmed | preparing | ready | picked_up | delivered | cancelled */
    val status: String = "placed",
    val items: List<FoodOrderItem> = emptyList(),
    @SerialName("items_total_dzd") val itemsTotalDzd: Double = 0.0,
    @SerialName("delivery_fee_dzd") val deliveryFeeDzd: Double = 0.0,
    @SerialName("total_dzd") val totalDzd: Double = 0.0,
    @SerialName("delivery_address") val deliveryAddress: String = "",
    @SerialName("delivery_location") val deliveryLocation: FoodDeliveryLocation? = null,
    val note: String? = null,
    @SerialName("payment_method") val paymentMethod: String = "cash",
    /** The 4-digit delivery PIN — present ONLY in the POST /food-orders response. */
    @SerialName("delivery_pin") val deliveryPin: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    /** CONTRACTS_V2 §1: 4 for legacy rows, 6 for new ones. Null on old servers (treat as 4). */
    @SerialName("pin_length") val pinLength: Int? = null,
)

@Serializable
data class FoodOrderLine(
    @SerialName("menu_item_id") val menuItemId: String,
    val quantity: Int
)

@Serializable
data class CreateFoodOrderRequest(
    @SerialName("restaurant_id") val restaurantId: String,
    val items: List<FoodOrderLine>,
    @SerialName("delivery_address") val deliveryAddress: String,
    @SerialName("delivery_latitude") val deliveryLatitude: Double? = null,
    @SerialName("delivery_longitude") val deliveryLongitude: Double? = null,
    val note: String? = null,
    /** Food orders are cash on delivery for V1 (the server rejects anything else). */
    @SerialName("payment_method") val paymentMethod: String = "cash"
)

@Serializable
data class ConfirmFoodDeliveryRequest(val pin: String)

// ---------------------------------------------------------------------------
// BUBU Offline — SMS ride requests. A request is stored as `pending_sms`
// and is NEVER a booking: only after an online driver accepts it and a
// confirmation SMS is sent does it become a ride (ride_id set, status
// `matched`). SMS text format: "KHERJA <pickup> > <dropoff> <fare> DA".
// The SMS gateway itself is a server-side placeholder (see backend README).
// ---------------------------------------------------------------------------

@Serializable
enum class OfflineRequestStatus {
    @SerialName("pending_sms") PENDING_SMS,
    @SerialName("dispatched") DISPATCHED,
    @SerialName("accepted") ACCEPTED,
    @SerialName("matched") MATCHED,
    @SerialName("expired") EXPIRED,
    @SerialName("failed") FAILED
}

@Serializable
data class OfflineRequest(
    val id: String,
    val phone: String,
    val pickup: String,
    val dropoff: String,
    @SerialName("vehicle_type") val vehicleType: VehicleType,
    @SerialName("proposed_fare") val proposedFare: Double? = null,
    val channel: String = "sms",
    val status: OfflineRequestStatus = OfflineRequestStatus.PENDING_SMS,
    @SerialName("sms_text") val smsText: String,
    @SerialName("confirmation_sms_text") val confirmationSmsText: String? = null,
    @SerialName("ride_id") val rideId: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
) {
    /** True only once a driver accepted and the confirmation SMS was sent. */
    val isConfirmedBooking: Boolean get() = status == OfflineRequestStatus.MATCHED && rideId != null

    companion object {
        /**
         * BUBU Offline SMS gateway number (the number the passenger texts
         * to request a ride without internet). NOT YET KNOWN: there is no
         * gateway number from the backend team yet (the server-side gateway
         * is a placeholder — see backend/server/README.md). Until a real
         * number is supplied, the in-app SMS composer opens with no
         * prefilled recipient so the user can enter the number they were
         * given; the number must never be invented. It now comes from the Gradle
         * property `bubu.smsGateway` (BuildConfig.SMS_GATEWAY_NUMBER); empty = every SMS entry is hidden.
         */
        // NOTE: plain `val`, not `const val` — a const must be a non-null
        // String (or primitive); the gateway number is unknown (null) until
        // the backend team supplies a real one.
        val GATEWAY_NUMBER: String? = dz.kherja.app.BuildConfig.SMS_GATEWAY_NUMBER.trim().takeIf { it.isNotEmpty() }

        fun smsText(pickup: String, dropoff: String, fareDzd: Double?): String =
            "KHERJA $pickup > $dropoff" + if (fareDzd != null) " ${fareDzd.toInt()} DA" else ""
    }
}

@Serializable
data class CreateOfflineRequestRequest(
    val phone: String,
    val pickup: String,
    val dropoff: String,
    @SerialName("vehicle_type") val vehicleType: VehicleType,
    @SerialName("proposed_fare") val proposedFare: Double? = null,
    val channel: String = "sms"
)

// ---------------------------------------------------------------------------
// Legal — GET /privacy and GET /terms, AR/FR/EN, cached in Room.
// ---------------------------------------------------------------------------

@Serializable
data class LegalDocument(
    val lang: String,
    val title: String,
    @SerialName("updated_at") val updatedAt: String? = null,
    val body: String
)

// ---------------------------------------------------------------------------
// Account deletion — DELETE /users/me (alias DELETE /auth/account) with an
// OTP re-check in the body. The server anonymises the user row, revokes
// tokens and deletes addresses/devices/OTP codes.
// ---------------------------------------------------------------------------

@Serializable
data class DeleteAccountRequest(val otp: String)

@Serializable
data class DeleteAccountResponse(val deleted: Boolean = false)

// ---------------------------------------------------------------------------
// BUBU AI chat — POST /bubu/chat, GET /bubu/chat/history.
// Contract (backend, added in parallel): request
// `{message, language?: "ar"|"dz"|"fr"|"en", ride_id?, parcel_id?}`;
// response `{reply, language, intents, actions, ticket_id, data, created_at}`;
// history `{data: [{id, role: "user"|"bubu", message, language, intent,
// ticket_id, created_at}]}` oldest-first. `data` is an opaque server
// object, kept as a JsonObject so unknown fields never break decoding.
// The app has no separate Darija locale: the app language is sent as-is
// ("ar" | "fr" | "en"); the server may still tag a Darija reply "dz" and
// the reply is displayed verbatim either way.
// ---------------------------------------------------------------------------

@Serializable
data class BubuChatRequest(
    val message: String,
    val language: String? = null,
    @SerialName("ride_id") val rideId: String? = null,
    @SerialName("parcel_id") val parcelId: String? = null
)

@Serializable
data class BubuChatAction(
    val type: String,
    val label: String,
    @SerialName("ride_id") val rideId: String? = null,
    @SerialName("parcel_id") val parcelId: String? = null
)

@Serializable
data class BubuChatResponse(
    val reply: String = "",
    val language: String? = null,
    val intents: List<String> = emptyList(),
    val actions: List<BubuChatAction> = emptyList(),
    @SerialName("ticket_id") val ticketId: String? = null,
    val data: kotlinx.serialization.json.JsonObject? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class BubuChatMessage(
    val id: String,
    val role: String, // user | bubu
    val message: String = "",
    val language: String? = null,
    val intent: String? = null,
    @SerialName("ticket_id") val ticketId: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class BubuChatHistoryResponse(
    val data: List<BubuChatMessage> = emptyList()
)

// Server-computed food delivery quote (POST /food-orders/estimate): restaurant-to-address distance x per-km rate.
@Serializable
data class FoodEstimateRequest(
    @SerialName("restaurant_id") val restaurantId: String,
    @SerialName("delivery_address") val deliveryAddress: String? = null,
    @SerialName("delivery_latitude") val deliveryLatitude: Double? = null,
    @SerialName("delivery_longitude") val deliveryLongitude: Double? = null
)

@Serializable
data class FoodEstimate(
    @SerialName("restaurant_id") val restaurantId: String = "",
    val currency: String = "DZD",
    @SerialName("distance_km") val distanceKm: Double = 0.0,
    @SerialName("distance_unknown") val distanceUnknown: Boolean = false,
    @SerialName("per_km_dzd") val perKmDzd: Double = 0.0,
    @SerialName("base_dzd") val baseDzd: Double = 0.0,
    @SerialName("delivery_fee_dzd") val deliveryFeeDzd: Double = 0.0
)

/** GET /drivers/nearby-count: only a COUNT of online approved drivers around a point, never identities. */
@Serializable
data class NearbyDriversCount(
    val count: Int = 0,
    @SerialName("radius_km") val radiusKm: Double = 0.0,
    @SerialName("women_only") val womenOnly: Boolean = false,
    @SerialName("vehicle_type") val vehicleType: String? = null,
)
