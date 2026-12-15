package dz.kherja.app.data.api

import dz.kherja.app.data.model.*
import retrofit2.http.HTTP
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit interface for the BUBU backend. Paths and payloads follow
 * backend/openapi.yaml exactly. Every mutating call that the OpenAPI spec
 * marks idempotent takes an `Idempotency-Key` header (a fresh UUID per
 * client mutation, reused verbatim on retries — see OfflineSyncService).
 * Goods delivery includes food, parcels, clothes and documents; food
 * ordering ALSO has its own restaurant/menu endpoints (Food section below).
 */
interface ApiService {

    /** Deployment capabilities (tester mode, unavailable features). May 404 on older backends — see [Capabilities]. */
    @GET("config/capabilities")
    suspend fun capabilities(): kotlinx.serialization.json.JsonObject

    // ---------------------------------------------------------------- Auth
    @POST("auth/phone/send-otp")
    suspend fun sendOtp(@Body body: SendOtpRequest): SendOtpResponse

    @POST("auth/phone/verify-otp")
    suspend fun verifyOtp(@Body body: VerifyOtpRequest): AuthTokens

    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthTokens

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): AuthTokens

    @POST("auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): AuthTokens

    @POST("auth/logout")
    suspend fun logout(@Body body: LogoutRequest): Response<Unit>

    // DELETE /users/me is the canonical account-deletion endpoint; the server
    // requires an OTP re-check in the body ({otp}) and returns {deleted: true}.
    // (The old DELETE /auth/account alias was removed — it is not in the
    // OpenAPI spec's canonical flow and must not be called.)
    @DELETE("users/me")
    suspend fun deleteAccount(@Body body: DeleteAccountRequest): DeleteAccountResponse

    // ---------------------------------------------------------------- Users
    @GET("users/me")
    suspend fun getMyProfile(): User

    @PATCH("users/me")
    suspend fun updateMyProfile(@Body body: UpdateProfileRequest): User

    @GET("users/me/addresses")
    suspend fun listSavedAddresses(): DataList<SavedAddress>

    @POST("users/me/addresses")
    suspend fun createSavedAddress(@Body body: CreateAddressRequest): SavedAddress

    @PATCH("users/me/addresses/{addressId}")
    suspend fun updateSavedAddress(
        @Path("addressId") addressId: String,
        @Body body: CreateAddressRequest
    ): SavedAddress

    @DELETE("users/me/addresses/{addressId}")
    suspend fun deleteSavedAddress(@Path("addressId") addressId: String): Response<Unit>

    // ---------------------------------------------------------------- Rides
    @POST("rides/estimate")
    suspend fun estimateRide(@Body body: EstimateRideRequest): EstimateRideResponse

    @POST("rides")
    suspend fun createRide(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateRideRequest
    ): RideRequest

    @GET("rides")
    suspend fun listRides(
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 20,
        @Query("status") status: RideStatus? = null
    ): RideList

    @GET("rides/{rideId}")
    suspend fun getRide(@Path("rideId") rideId: String): RideRequest

    @POST("rides/{rideId}/cancel")
    suspend fun cancelRide(
        @Path("rideId") rideId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CancelRideRequest = CancelRideRequest()
    ): RideRequest

    @GET("trips/{tripId}")
    suspend fun getTrip(@Path("tripId") tripId: String): Trip

    @GET("trips/active")
    suspend fun getActiveTrip(): ActiveTripResponse

    /** The driver's current job across rides / parcels / goods / food (job = null when idle). 404 on servers that predate it. */
    @GET("drivers/jobs/active")
    suspend fun getDriverActiveJob(): dz.kherja.app.data.model.DriverActiveJobResponse

    @POST("trips/{tripId}/status")
    suspend fun updateTripStatus(
        @Path("tripId") tripId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: UpdateTripStatusRequest
    ): Trip

    // ---------------------------------------------------------------- Drivers
    @POST("drivers/register")
    suspend fun registerDriver(@Body body: RegisterDriverRequest): DriverProfile

    @GET("drivers/me")
    suspend fun getDriverProfile(): DriverProfile

    @PATCH("drivers/me")
    suspend fun updateDriverProfile(@Body body: UpdateDriverRequest): DriverProfile

    @Multipart
    @POST("drivers/documents")
    suspend fun uploadDocument(
        @Part("type") type: String,
        @Part file: MultipartBody.Part
    ): Document

    @GET("drivers/documents")
    suspend fun listDocuments(): DataList<Document>

    @GET("drivers/approval-status")
    suspend fun getApprovalStatus(): ApprovalStatusResponse

    @POST("drivers/online")
    suspend fun goOnline(@Body body: LocationUpdateRequest? = null): DriverProfile

    /** Go online when no GPS fix is available: an empty object, never an invented position. */
    @POST("drivers/online")
    suspend fun goOnlineWithoutPosition(@Body body: kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.JsonObject(emptyMap())): DriverProfile

    @POST("drivers/offline")
    suspend fun goOffline(): DriverProfile

    @POST("drivers/location")
    suspend fun updateDriverLocation(@Body body: LocationUpdateRequest): Response<Unit>

    /** Count of online drivers near a point (no identities). vehicle_type = "car" | "motorcycle". */
    @GET("drivers/nearby-count")
    suspend fun nearbyDriversCount(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("radius_km") radiusKm: Double = 5.0,
        @Query("vehicle_type") vehicleType: String? = null,
    ): NearbyDriversCount

    @GET("drivers/requests")
    suspend fun listDriverRequests(@Query("page") page: Int = 1): DataList<DriverRequest>

    @POST("drivers/requests/{requestId}/accept")
    suspend fun acceptRequest(
        @Path("requestId") requestId: String,
        @Header("Idempotency-Key") idempotencyKey: String
    ): Trip

    @POST("drivers/requests/{requestId}/decline")
    suspend fun declineRequest(
        @Path("requestId") requestId: String,
        @Body body: DeclineRequest = DeclineRequest()
    ): Response<Unit>

    @GET("drivers/earnings")
    suspend fun getEarnings(@Query("period") period: String = "week"): EarningsSummary

    @POST("drivers/withdrawals")
    suspend fun createWithdrawal(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateWithdrawalRequest
    ): Withdrawal

    @GET("drivers/withdrawals")
    suspend fun listWithdrawals(): DataList<Withdrawal>

    // ---------------------------------------------------------------- Parcels
    @POST("parcels/estimate")
    suspend fun estimateParcel(@Body body: EstimateParcelRequest): EstimateParcelResponse

    @POST("parcels")
    suspend fun createParcel(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateParcelRequest
    ): Parcel

    @GET("parcels")
    suspend fun listParcels(
        @Query("page") page: Int = 1,
        @Query("status") status: ParcelStatus? = null
    ): DataList<Parcel>

    @GET("parcels/{parcelId}")
    suspend fun getParcel(@Path("parcelId") parcelId: String): Parcel

    @POST("parcels/{parcelId}/cancel")
    suspend fun cancelParcel(
        @Path("parcelId") parcelId: String,
        @Header("Idempotency-Key") idempotencyKey: String
    ): Parcel

    @POST("parcels/{parcelId}/assign")
    suspend fun assignParcel(
        @Path("parcelId") parcelId: String,
        @Body body: AssignParcelRequest
    ): Parcel

    @GET("parcels/{parcelId}/tracking")
    suspend fun getParcelTracking(@Path("parcelId") parcelId: String): ParcelTrackingResponse

    @POST("parcels/{parcelId}/events")
    suspend fun createTrackingEvent(
        @Path("parcelId") parcelId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateTrackingEventRequest
    ): ParcelTrackingEvent

    @POST("parcels/{parcelId}/confirm-delivery")
    suspend fun confirmParcelDelivery(
        @Path("parcelId") parcelId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: ConfirmDeliveryRequest
    ): Parcel

    // ---------------------------------------------------------------- Payments
    @POST("payments")
    suspend fun createPayment(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreatePaymentRequest
    ): Payment

    @GET("payments")
    suspend fun listPayments(@Query("page") page: Int = 1): DataList<Transaction>

    /** The payment row of a ride (auto-created when the trip completes); 404 when none. */
    @GET("rides/{rideId}/payment")
    suspend fun getRidePayment(@Path("rideId") rideId: String): Payment

    @GET("payments/{paymentId}")
    suspend fun getPayment(@Path("paymentId") paymentId: String): Payment

    @GET("payments/{paymentId}/receipt")
    suspend fun getPaymentReceipt(@Path("paymentId") paymentId: String): PaymentReceiptResponse

    @POST("payments/{paymentId}/confirm-cash")
    suspend fun confirmCashPayment(
        @Path("paymentId") paymentId: String,
        @Header("Idempotency-Key") idempotencyKey: String
    ): Payment

    // ---------------------------------------------------------------- Ratings
    @POST("ratings")
    suspend fun createRating(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateRatingRequest
    ): Rating

    @GET("ratings")
    suspend fun listRatings(
        @Query("target_type") targetType: String,
        @Query("target_id") targetId: String,
        @Query("page") page: Int = 1,
        /** true = only the caller's own ratings. */
        @Query("mine") mine: Boolean? = null
    ): RatingsResponse

    // ---------------------------------------------------------------- Notifications
    @GET("notifications")
    suspend fun listNotifications(
        @Query("page") page: Int = 1,
        @Query("unread_only") unreadOnly: Boolean = false
    ): NotificationsResponse

    @POST("notifications/devices")
    suspend fun registerPushDevice(@Body body: RegisterPushDeviceRequest): Map<String, String>




    // Deregister a push device on logout (DELETE /notifications/devices,
    // body {token}) so this device stops receiving pushes. Retrofit's
    // @DELETE forbids @Body, so @HTTP is used. Server returns {deleted: n}.
    @HTTP(method = "DELETE", path = "notifications/devices", hasBody = true)
    suspend fun deregisterPushDevice(@Body body: DeregisterPushDeviceRequest): Map<String, Int>

    @POST("notifications/{notificationId}/read")
    suspend fun markNotificationRead(@Path("notificationId") notificationId: String): Response<Unit>

    // ---------------------------------------------------------------- Support
    @POST("support/tickets")
    suspend fun createSupportTicket(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateSupportTicketRequest
    ): SupportTicket

    @GET("support/tickets")
    suspend fun listSupportTickets(): DataList<SupportTicket>

    @GET("support/tickets/{ticketId}")
    suspend fun getSupportTicket(@Path("ticketId") ticketId: String): SupportTicket

    @POST("support/tickets/{ticketId}/reply")
    suspend fun replyMyTicket(@Path("ticketId") ticketId: String, @Body body: ReplyTicketRequest): SupportTicket

    @POST("support/tickets/{ticketId}/close")
    suspend fun closeMyTicket(@Path("ticketId") ticketId: String): SupportTicket

    // ---------------------------------------------------------------- Admin
    // The admin dashboard is the web app (see backend/openapi.yaml). These
    // calls are exposed for completeness; the Android app has no admin UI.
    @GET("admin/stats")
    suspend fun getAdminStats(): AdminStats

    @GET("admin/users")
    suspend fun listAdminUsers(
        @Query("page") page: Int = 1,
        @Query("role") role: UserRole? = null,
        @Query("q") query: String? = null
    ): DataList<User>

    @GET("admin/users/{userId}")
    suspend fun getAdminUser(@Path("userId") userId: String): User

    @PATCH("admin/users/{userId}")
    suspend fun updateAdminUser(
        @Path("userId") userId: String,
        @Body body: UpdateAdminUserRequest
    ): User

    @GET("admin/drivers")
    suspend fun listAdminDrivers(
        @Query("page") page: Int = 1,
        @Query("approval_status") approvalStatus: DriverApprovalStatus? = null
    ): DataList<DriverProfile>

    @POST("admin/drivers/{driverId}/approve")
    suspend fun approveDriver(@Path("driverId") driverId: String): DriverProfile

    @POST("admin/drivers/{driverId}/reject")
    suspend fun rejectDriver(
        @Path("driverId") driverId: String,
        @Body body: RejectDriverRequest
    ): DriverProfile

    @GET("admin/rides")
    suspend fun listAdminRides(
        @Query("page") page: Int = 1,
        @Query("status") status: RideStatus? = null,
        @Query("from") from: String? = null,
        @Query("to") to: String? = null
    ): RideList

    @GET("admin/parcels")
    suspend fun listAdminParcels(
        @Query("page") page: Int = 1,
        @Query("status") status: ParcelStatus? = null
    ): DataList<Parcel>

    @GET("admin/finance")
    suspend fun getFinanceSummary(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null
    ): FinanceSummary

    @GET("admin/finance/transactions")
    suspend fun listFinanceTransactions(@Query("page") page: Int = 1): DataList<Transaction>

    @GET("admin/config")
    suspend fun getPlatformConfig(): PlatformConfig

    @PATCH("admin/config")
    suspend fun updatePlatformConfig(@Body body: PlatformConfig): PlatformConfig

    @GET("admin/support-tickets")
    suspend fun listAdminSupportTickets(
        @Query("page") page: Int = 1,
        @Query("status") status: String? = null
    ): DataList<SupportTicket>

    @POST("admin/support-tickets/{ticketId}/reply")
    suspend fun replyToSupportTicket(
        @Path("ticketId") ticketId: String,
        @Body body: ReplyTicketRequest
    ): SupportTicket

    // ---------------------------------------------------------------- Negotiation (inDrive-style)
    // Passenger proposes a price (ride becomes `offered`); a driver counters
    // (ride becomes `counter_offered`); accepting an offer fixes the fare and
    // the ride becomes `accepted`. See backend/openapi.yaml, Rides tag.
    @POST("rides/{rideId}/offer")
    suspend fun proposeOffer(
        @Path("rideId") rideId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: ProposeOfferRequest
    ): RideOffer

    @POST("rides/{rideId}/counter-offer")
    suspend fun counterOffer(
        @Path("rideId") rideId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CounterOfferRequest
    ): RideOffer


    // ---------------------------------------------------------------- Multi-driver negotiation (one thread per driver)
    @GET("rides/{rideId}/driver-offers")
    suspend fun listPassengerDriverOffers(@Path("rideId") rideId: String): dz.kherja.app.data.model.PassengerOfferList

    @POST("driver-offers/{id}/counter")
    suspend fun counterPassengerOffer(
        @Path("id") id: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: dz.kherja.app.data.model.DriverOfferCounterBody
    ): dz.kherja.app.data.model.PassengerOfferThread

    @POST("driver-offers/{id}/accept")
    suspend fun acceptPassengerOffer(
        @Path("id") id: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.JsonObject(emptyMap())
    ): dz.kherja.app.data.model.DriverOfferAccepted

    @POST("driver-offers/{id}/reject")
    suspend fun rejectPassengerOffer(
        @Path("id") id: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.JsonObject(emptyMap())
    ): dz.kherja.app.data.model.PassengerOfferThread

    @GET("rides/{rideId}/offers")
    suspend fun listOffers(@Path("rideId") rideId: String): DataList<RideOffer>

    @POST("rides/{rideId}/offers/{offerId}/accept")
    suspend fun acceptOffer(
        @Path("rideId") rideId: String,
        @Path("offerId") offerId: String,
        @Header("Idempotency-Key") idempotencyKey: String
    ): RideRequest

    @POST("rides/{rideId}/offers/{offerId}/decline")
    suspend fun declineOffer(
        @Path("rideId") rideId: String,
        @Path("offerId") offerId: String
    ): RideRequest

    // ---------------------------------------------------------------- Goods delivery
    // Categories: food | parcel | clothes | documents. The 4-digit delivery
    // PIN is returned ONLY at creation (GoodsDelivery.delivery_pin).
    @POST("goods-deliveries/estimate")
    suspend fun estimateGoods(@Body body: CreateGoodsDeliveryRequest): dz.kherja.app.data.model.GoodsEstimate

    @POST("goods-deliveries")
    suspend fun createGoodsDelivery(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateGoodsDeliveryRequest
    ): GoodsDelivery

    @GET("goods-deliveries")
    suspend fun listGoodsDeliveries(
        @Query("page") page: Int = 1,
        @Query("category") category: GoodsCategory? = null,
        @Query("status") status: String? = null
    ): GoodsList

    @GET("goods-deliveries/{id}")
    suspend fun getGoodsDelivery(@Path("id") id: String): GoodsDelivery

    /**
     * Goods-delivery PIN confirmation (PIN-only, mirrors parcels).
     * The backend landed this endpoint in Phase 2
     * (backend/openapi.yaml `confirmGoodsDelivery`, server.js
     * `POST /goods-deliveries/:id/confirm-delivery`, idempotent, body
     * `{pin}`) — the call below matches that contract.
     */
    @POST("goods-deliveries/{id}/confirm-delivery")
    suspend fun confirmGoodsDelivery(
        @Path("id") id: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: ConfirmDeliveryRequest
    ): GoodsDelivery

    // ---------------------------------------------------------------- Food ordering
    // Backend Phase 9 (server.js): restaurants + menus + food orders.
    // Lifecycle: placed -> confirmed -> preparing -> ready -> picked_up ->
    // delivered (PIN ONLY — never via a status update, never a QR/barcode
    // scan). Payment is cash on delivery for V1. The 4-digit delivery PIN
    // is returned ONLY in the POST /food-orders response (FoodOrder.delivery_pin).
    @GET("restaurants")
    suspend fun listRestaurants(
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 50,
        @Query("category") category: String? = null,
        @Query("q") query: String? = null
    ): DataList<Restaurant>

    @GET("restaurants/{restaurantId}")
    suspend fun getRestaurant(@Path("restaurantId") restaurantId: String): Restaurant

    @GET("restaurants/{restaurantId}/menu")
    suspend fun getRestaurantMenu(@Path("restaurantId") restaurantId: String): DataList<MenuItem>

    @POST("food-orders")
    suspend fun createFoodOrder(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateFoodOrderRequest
    ): FoodOrder

    @POST("food-orders/estimate")
    suspend fun estimateFoodOrder(@Body body: dz.kherja.app.data.model.FoodEstimateRequest): dz.kherja.app.data.model.FoodEstimate

    @GET("food-orders")
    suspend fun listFoodOrders(
        @Query("page") page: Int = 1,
        @Query("status") status: String? = null,
        /** Courier queue: "queue" returns the food orders assigned to the caller. */
        @Query("scope") scope: String? = null
    ): DataList<FoodOrder>

    @GET("food-orders/{orderId}")
    suspend fun getFoodOrder(@Path("orderId") orderId: String): FoodOrder

    /**
     * Food-delivery PIN confirmation — courier-side only (the server
     * allows only the assigned courier, or an admin, to confirm). The
     * passenger receives the PIN at order creation and gives it to the
     * courier at the door; the courier confirms with it here.
     */
    @POST("food-orders/{orderId}/confirm-delivery")
    suspend fun confirmFoodDelivery(
        @Path("orderId") orderId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: ConfirmFoodDeliveryRequest
    ): FoodOrder

    // ---------------------------------------------------------------- BUBU Offline (SMS)
    // POST stores the request as `pending_sms` — NOT a booking. It only
    // becomes a ride after an online driver accepts and a confirmation SMS
    // is sent. No auth required (the passenger may be signed out / offline).
    @POST("offline-requests")
    suspend fun createOfflineRequest(@Body body: CreateOfflineRequestRequest): OfflineRequest

    @GET("offline-requests/{id}")
    suspend fun getOfflineRequest(@Path("id") id: String): OfflineRequest

    // ---------------------------------------------------------------- BUBU AI chat
    // POST /bubu/chat (Bearer auth) + GET /bubu/chat/history (oldest first).
    // See data/model/Models.kt (BubuChatRequest / BubuChatResponse).
    @POST("bubu/chat")
    suspend fun bubuChat(@Body body: BubuChatRequest): BubuChatResponse

    @GET("bubu/chat/history")
    suspend fun bubuChatHistory(@Query("limit") limit: Int = 50): BubuChatHistoryResponse

    // ---------------------------------------------------------------- Legal
    @GET("privacy")
    suspend fun getPrivacy(@Query("lang") lang: String): LegalDocument

    @GET("terms")
    suspend fun getTerms(@Query("lang") lang: String): LegalDocument

    // ---------------------------------------------------------------- Sync
    @POST("sync/queue")
    suspend fun uploadSyncQueue(@Body body: UploadSyncQueueRequest): UploadSyncQueueResponse

    @GET("sync/status/{clientMutationId}")
    suspend fun getSyncStatus(@Path("clientMutationId") clientMutationId: String): SyncRecord

    @GET("sync/records")
    suspend fun listSyncRecords(@Query("page") page: Int = 1): DataList<SyncRecord>

    // ---------------------------------------------------------------- Driver commission / history / work (BUBU glass driver)
    @GET("drivers/requests")
    suspend fun listDriverRequestsPage(@Query("page") page: Int = 1): DriverRequestsResponse

    /** Accept for any kind: rides return a Trip, parcels a Parcel, goods a GoodsDelivery. */
    @POST("drivers/requests/{requestId}/accept")
    suspend fun acceptRequestAny(
        @Path("requestId") requestId: String,
        @Header("Idempotency-Key") idempotencyKey: String
    ): kotlinx.serialization.json.JsonObject

    // ---------------------------------------------------------------- Driver wallet V3 (design/WALLET_V3.md); list bodies are read tolerantly (WalletParsers)
    @GET("drivers/wallet")
    suspend fun getDriverWallet(): WalletSummary

    @GET("drivers/wallet/ledger")
    suspend fun getWalletLedger(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int = 20): kotlinx.serialization.json.JsonElement

    @GET("drivers/wallet/packages")
    suspend fun getWalletPackages(): kotlinx.serialization.json.JsonElement

    @GET("drivers/wallet/topup-instructions")
    suspend fun getWalletInstructions(): kotlinx.serialization.json.JsonElement

    @Multipart
    @POST("drivers/wallet/topups")
    suspend fun submitWalletTopup(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Part("method") method: okhttp3.RequestBody,
        @Part("amount_dzd") amountDzd: okhttp3.RequestBody,
        @Part("package_id") packageId: okhttp3.RequestBody?,
        @Part("reference") reference: okhttp3.RequestBody?,
        @Part proof: MultipartBody.Part?
    ): kotlinx.serialization.json.JsonElement

    @GET("drivers/wallet/topups")
    suspend fun listWalletTopups(): kotlinx.serialization.json.JsonElement

    @GET("drivers/commission")
    suspend fun getDriverCommission(): CommissionSummary

    @GET("drivers/commission/settlements")
    suspend fun listCommissionSettlements(@Query("page") page: Int = 1, @Query("status") status: String? = null): PagedList<CommissionSettlement>

    @GET("drivers/commission/settlements/{id}")
    suspend fun getCommissionSettlement(@Path("id") id: String): CommissionSettlement

    @GET("drivers/commission/payments")
    suspend fun listCommissionPayments(@Query("page") page: Int = 1): PagedList<CommissionPayment>

    @Multipart
    @POST("drivers/commission/settlements/{id}/payments")
    suspend fun submitCommissionPayment(
        @Path("id") id: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Part("method") method: okhttp3.RequestBody,
        @Part("amount_dzd") amountDzd: okhttp3.RequestBody,
        @Part("reference") reference: okhttp3.RequestBody?,
        @Part proof: MultipartBody.Part?
    ): CommissionPayment

    // Commission payments V2 (design/COMMISSION_PAYMENTS_V2.md section 3)
    @GET("drivers/commission/settlements/{id}/payment-instructions")
    suspend fun getCommissionInstructions(@Path("id") id: String): PaymentInstructions

    @GET("drivers/commission/payments/{id}")
    suspend fun getCommissionPayment(@Path("id") id: String): CommissionPayment

    @GET("drivers/commission/payments/{id}/receipt")
    suspend fun getCommissionPaymentReceipt(@Path("id") id: String): PaymentReceipt

    @GET("drivers/commission/settlements/{id}/receipt")
    suspend fun getCommissionSettlementReceipt(@Path("id") id: String): SettlementReceipt

    @Multipart
    @POST("drivers/commission/payments/{id}/respond")
    suspend fun respondCommissionPayment(
        @Path("id") id: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Part("message") message: okhttp3.RequestBody?,
        @Part proof: MultipartBody.Part?
    ): CommissionPayment

    @GET("drivers/history")
    suspend fun getDriverHistory(@Query("kind") kind: String = "all", @Query("page") page: Int = 1): PagedList<DriverHistoryItem>

    @POST("goods-deliveries/{id}/status")
    suspend fun updateGoodsStatus(
        @Path("id") id: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: UpdateGoodsStatusRequest
    ): GoodsDelivery

    @POST("food-orders/{orderId}/accept")
    suspend fun acceptFoodOrder(@Path("orderId") orderId: String, @Header("Idempotency-Key") idempotencyKey: String): FoodOrder

    @retrofit2.http.PATCH("food-orders/{orderId}/status")
    suspend fun updateFoodStatus(
        @Path("orderId") orderId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: UpdateFoodStatusRequest
    ): FoodOrder

    // ---- multi-driver negotiation (each driver has an independent thread with the passenger)
    @POST("rides/{rideId}/driver-offers")
    suspend fun openDriverOffer(
        @Path("rideId") rideId: String, @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: kotlinx.serialization.json.JsonObject
    ): DriverOfferThread

    @GET("driver-offers/mine")
    suspend fun listMyDriverOffers(): DriverOfferList

    @GET("rides/{rideId}/driver-offers")
    suspend fun listRideDriverOffers(@Path("rideId") rideId: String): DriverOfferList

    @POST("driver-offers/{id}/counter")
    suspend fun counterDriverOffer(
        @Path("id") id: String, @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: kotlinx.serialization.json.JsonObject
    ): DriverOfferThread

    @POST("driver-offers/{id}/accept")
    suspend fun acceptDriverOffer(
        @Path("id") id: String, @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: kotlinx.serialization.json.JsonObject
    ): DriverOfferThread

    @POST("driver-offers/{id}/reject")
    suspend fun rejectDriverOffer(
        @Path("id") id: String, @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: kotlinx.serialization.json.JsonObject
    ): DriverOfferThread

    // ---------------------------------------------------------------- CONTRACTS_V2 §1 — delivery PIN
    @GET("parcels/{id}/pin")
    suspend fun getParcelPin(@Path("id") id: String): DeliveryPinResponse

    @GET("goods-deliveries/{id}/pin")
    suspend fun getGoodsPin(@Path("id") id: String): DeliveryPinResponse

    @GET("food-orders/{id}/pin")
    suspend fun getFoodPin(@Path("id") id: String): DeliveryPinResponse

    @POST("devices/keys")
    suspend fun registerDeviceKey(@Body body: DeviceKeyRequest): kotlinx.serialization.json.JsonElement

    /** Result per event: verified | rejected_pin | rejected_signature | duplicate | expired | locked (parsed leniently). */
    @POST("sync/delivery-confirmations")
    suspend fun syncDeliveryConfirmations(@Body body: SyncDeliveryConfirmationsRequest): kotlinx.serialization.json.JsonElement

    // ---------------------------------------------------------------- CONTRACTS_V2 §2 — SOS
    @GET("users/me/emergency-contacts")
    suspend fun listEmergencyContacts(): kotlinx.serialization.json.JsonElement

    @POST("users/me/emergency-contacts")
    suspend fun addEmergencyContact(@Body body: CreateEmergencyContactRequest): EmergencyContact

    @DELETE("users/me/emergency-contacts/{id}")
    suspend fun deleteEmergencyContact(@Path("id") id: String): Response<Unit>

    @POST("sos")
    suspend fun createSos(@Body body: SosRequest): SosAlert

    @GET("sos/{id}")
    suspend fun getSos(@Path("id") id: String): SosAlert

    @POST("sos/{id}/cancel")
    suspend fun cancelSos(@Path("id") id: String): SosAlert

    // ---------------------------------------------------------------- AI_CONTRACT_V1 §7 — driver scheduled rides / night dispatch
    @GET("drivers/scheduled-proposals")
    suspend fun listScheduledProposals(): SchedProposalsResponse

    @POST("drivers/scheduled-proposals/{id}/accept")
    suspend fun acceptScheduledProposal(@Path("id") id: String, @Header("Idempotency-Key") key: String): SchedAcceptResponse

    @POST("drivers/scheduled-proposals/accept-bundle")
    suspend fun acceptScheduledBundle(@Header("Idempotency-Key") key: String, @Body body: AcceptBundleRequest): SchedAcceptResponse

    @POST("drivers/scheduled-proposals/{id}/decline")
    suspend fun declineScheduledProposal(@Path("id") id: String): kotlinx.serialization.json.JsonObject

    @GET("drivers/scheduled-rides")
    suspend fun listScheduledDriverRides(): SchedRidesResponse

    @POST("drivers/scheduled-rides/{id}/ready")
    suspend fun markScheduledReady(@Path("id") id: String): SchedReadyResponse

    // ---------------------------------------------------------------- BUBU AI + scheduling (passenger; design/AI_CONTRACT_V1.md). Bodies are JsonObject so absent fields are never sent as null.
    @GET("ai/status") suspend fun aiStatus(): dz.kherja.app.data.ai.AiStatus
    @GET("ai/consent") suspend fun aiConsent(): dz.kherja.app.data.ai.AiConsent
    @POST("ai/consent") suspend fun aiGiveConsent(@Body body: kotlinx.serialization.json.JsonObject): dz.kherja.app.data.ai.AiConsent
    @DELETE("ai/consent") suspend fun aiWithdrawConsent(): kotlinx.serialization.json.JsonObject
    @POST("ai/conversations") suspend fun aiCreateConversation(@Body body: kotlinx.serialization.json.JsonObject): dz.kherja.app.data.ai.AiConversation
    @GET("ai/conversations") suspend fun aiConversations(@Query("limit") limit: Int = 50): dz.kherja.app.data.ai.AiConversationList
    @GET("ai/conversations/{id}") suspend fun aiConversation(@Path("id") id: String): dz.kherja.app.data.ai.AiConversationDetail
    @DELETE("ai/conversations/{id}") suspend fun aiDeleteConversation(@Path("id") id: String): kotlinx.serialization.json.JsonObject
    @DELETE("ai/conversations") suspend fun aiDeleteAllConversations(): kotlinx.serialization.json.JsonObject
    @POST("ai/conversations/{id}/messages") suspend fun aiSend(@Path("id") id: String, @Body body: kotlinx.serialization.json.JsonObject): dz.kherja.app.data.ai.AiSendResponse
    @POST("ai/pending-actions/{id}/confirm") suspend fun aiConfirm(@Path("id") id: String): dz.kherja.app.data.ai.AiActionResponse
    @POST("ai/pending-actions/{id}/cancel") suspend fun aiCancelAction(@Path("id") id: String): dz.kherja.app.data.ai.AiActionResponse
    @GET("ai/prefs") suspend fun aiPrefs(): dz.kherja.app.data.ai.AiPrefs
    @retrofit2.http.PUT("ai/prefs/{key}") suspend fun aiSetPref(@Path("key") key: String, @Body body: kotlinx.serialization.json.JsonObject): kotlinx.serialization.json.JsonObject
    @DELETE("ai/prefs/{key}") suspend fun aiDeletePref(@Path("key") key: String): kotlinx.serialization.json.JsonObject
    @DELETE("ai/prefs") suspend fun aiDeleteAllPrefs(): kotlinx.serialization.json.JsonObject
    @GET("scheduled-rides") suspend fun scheduledRides(@Query("page_size") pageSize: Int = 50): dz.kherja.app.data.ai.ScheduledRideList
    @GET("scheduled-rides/{id}") suspend fun scheduledRide(@Path("id") id: String): dz.kherja.app.data.ai.ScheduledRide
    @PATCH("scheduled-rides/{id}") suspend fun scheduledRidePatch(@Path("id") id: String, @Body body: kotlinx.serialization.json.JsonObject): dz.kherja.app.data.ai.ScheduledRide
    @POST("scheduled-rides/{id}/cancel") suspend fun scheduledRideCancel(@Path("id") id: String, @Header("Idempotency-Key") key: String, @Body body: kotlinx.serialization.json.JsonObject): dz.kherja.app.data.ai.ScheduledRide
    @GET("routines") suspend fun routines(): dz.kherja.app.data.ai.RoutineList
    @GET("routines/{id}") suspend fun routine(@Path("id") id: String): dz.kherja.app.data.ai.Routine
    @POST("routines") suspend fun routineCreate(@Header("Idempotency-Key") key: String, @Body body: kotlinx.serialization.json.JsonObject): dz.kherja.app.data.ai.Routine
    @PATCH("routines/{id}") suspend fun routinePatch(@Path("id") id: String, @Body body: kotlinx.serialization.json.JsonObject): dz.kherja.app.data.ai.Routine
    @DELETE("routines/{id}") suspend fun routineDelete(@Path("id") id: String): kotlinx.serialization.json.JsonObject
    @POST("routines/{id}/pause") suspend fun routinePause(@Path("id") id: String): dz.kherja.app.data.ai.Routine
    @POST("routines/{id}/resume") suspend fun routineResume(@Path("id") id: String): dz.kherja.app.data.ai.Routine
    @POST("routines/{id}/skip") suspend fun routineSkip(@Path("id") id: String, @Body body: kotlinx.serialization.json.JsonObject): dz.kherja.app.data.ai.Routine

    @POST("drivers/scheduled-rides/{id}/cancel")
    suspend fun cancelScheduledDriverRide(@Path("id") id: String, @Header("Idempotency-Key") key: String, @Body body: SchedCancelRequest): SchedCancelResponse
}
