package dz.kherja.app.data.repository

import android.content.Context
import android.net.Uri
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.model.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.util.UUID

sealed class DResult<out T> {
    data class Ok<T>(val value: T) : DResult<T>()
    data class Err(val error: DriverApiError) : DResult<Nothing>()
    val okOrNull: T? get() = (this as? Ok)?.value
}

/** What an accepted request turned into (the response shape depends on the request kind). */
sealed class AcceptedWork {
    data class RideTrip(val trip: Trip) : AcceptedWork()
    data class ParcelJob(val parcel: Parcel) : AcceptedWork()
    data class GoodsJob(val goods: GoodsDelivery) : AcceptedWork()
}

/** The job `GET /drivers/jobs/active` reports (rides keep their own trip flow, see DriverViewModel.restoreActiveTrip). */
sealed class RemoteJob {
    data class Ride(val ride: RideRequest?, val trip: Trip?) : RemoteJob()
    data class ParcelJob(val parcel: Parcel) : RemoteJob()
    data class GoodsJob(val goods: GoodsDelivery) : RemoteJob()
    data class FoodJob(val order: FoodOrder) : RemoteJob()
}

object ActiveJobParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    /** null = no job or an unknown kind / malformed body (never throws: a bad body must not break the dashboard). */
    fun parse(job: JsonObject?): RemoteJob? = try {
        when ((job?.get("kind") as? kotlinx.serialization.json.JsonPrimitive)?.content) {
            "parcel" -> RemoteJob.ParcelJob(json.decodeFromJsonElement(Parcel.serializer(), job!!["parcel"]!!))
            "goods" -> RemoteJob.GoodsJob(json.decodeFromJsonElement(GoodsDelivery.serializer(), job!!["goods"]!!))
            "food" -> RemoteJob.FoodJob(json.decodeFromJsonElement(FoodOrder.serializer(), job!!["food_order"]!!))
            "ride" -> RemoteJob.Ride(
                job!!["ride"]?.let { json.decodeFromJsonElement(RideRequest.serializer(), it) },
                job["trip"]?.let { json.decodeFromJsonElement(Trip.serializer(), it) })
            else -> null
        }
    } catch (_: Exception) { null }
}

/**
 * Driver commission, history, delivery and parcel calls. Every call reports a typed [DriverApiError]
 * (offline, COMMISSION_OVERDUE with the amount, HTTP code/message) so screens never show a dead end.
 */
class DriverWorkRepository(
    private val context: Context?,
    private val api: ApiService,
    private val network: NetworkMonitor?,
) : CommissionPort {
    private val json = Json { ignoreUnknownKeys = true }
    private fun online() = network?.isOnline?.value != false

    suspend fun <T> call(block: suspend () -> T): DResult<T> {
        if (!online()) return DResult.Err(DriverApiError.Offline)
        return try {
            DResult.Ok(block())
        } catch (e: HttpException) {
            DResult.Err(DriverApiErrors.parse(e.code(), try { e.response()?.errorBody()?.string() } catch (_: Exception) { null }))
        } catch (e: java.io.IOException) {
            DResult.Err(DriverApiError.Network)
        } catch (e: Exception) {
            DResult.Err(DriverApiError.Http(0, null, e.message))
        }
    }

    suspend fun commission() = call { api.getDriverCommission() }
    suspend fun settlements() = call { api.listCommissionSettlements().data }
    suspend fun settlement(id: String) = call { api.getCommissionSettlement(id) }
    suspend fun commissionPayments() = call { api.listCommissionPayments().data }
    suspend fun history(kind: String) = call { api.getDriverHistory(kind).data }
    suspend fun requests() = call { api.listDriverRequestsPage() }
    suspend fun offers(rideId: String) = call { api.listOffers(rideId).data }
    suspend fun getGoods(id: String) = call { api.getGoodsDelivery(id) }
    suspend fun getParcel(id: String) = call { api.getParcel(id) }
    suspend fun foodQueue() = call { api.listFoodOrders(scope = "queue").data }

    suspend fun instructions(settlementId: String) = call { api.getCommissionInstructions(settlementId) }
    suspend fun commissionPayment(id: String) = call { api.getCommissionPayment(id) }
    suspend fun paymentReceipt(id: String) = call { api.getCommissionPaymentReceipt(id) }
    suspend fun settlementReceipt(id: String) = call { api.getCommissionSettlementReceipt(id) }

    private val text = "text/plain".toMediaTypeOrNull()
    private fun part(p: ProofFile?) = p?.let { MultipartBody.Part.createFormData("proof", it.name, java.io.File(it.path).asRequestBody(it.mime.toMediaTypeOrNull())) }

    // CommissionPort: the idempotency key is chosen by the caller (once per attempt) so a retry re-sends the SAME key.
    override fun isOnline() = online()
    override suspend fun submit(settlementId: String, idemKey: String, method: String, amount: Double, reference: String, proof: ProofFile?): DResult<CommissionPayment> =
        call { api.submitCommissionPayment(settlementId, idemKey, method.toRequestBody(text), CommissionPay.amountField(amount).toRequestBody(text), reference.trim().toRequestBody(text), part(proof)) }
    override suspend fun respond(paymentId: String, idemKey: String, message: String, proof: ProofFile?): DResult<CommissionPayment> =
        call { api.respondCommissionPayment(paymentId, idemKey, message.trim().takeIf { it.isNotEmpty() }?.toRequestBody(text), part(proof)) }

    suspend fun acceptAny(req: DriverRequest): DResult<AcceptedWork> = call {
        val raw = api.acceptRequestAny(req.id, UUID.randomUUID().toString())
        parseAccepted(req.kind, raw)
    }

    fun parseAccepted(kind: String, raw: JsonObject): AcceptedWork = when (kind) {
        "parcel" -> AcceptedWork.ParcelJob(json.decodeFromJsonElement(Parcel.serializer(), raw))
        "goods" -> AcceptedWork.GoodsJob(json.decodeFromJsonElement(GoodsDelivery.serializer(), raw))
        else -> AcceptedWork.RideTrip(json.decodeFromJsonElement(Trip.serializer(), raw))
    }

    suspend fun goodsStatus(id: String, status: String) = call { api.updateGoodsStatus(id, UUID.randomUUID().toString(), UpdateGoodsStatusRequest(status)) }
    suspend fun confirmGoods(id: String, pin: String) = call { api.confirmGoodsDelivery(id, UUID.randomUUID().toString(), ConfirmDeliveryRequest(pin)) }
    suspend fun parcelEvent(id: String, stage: ParcelStage) =
        call { api.createTrackingEvent(id, UUID.randomUUID().toString(), CreateTrackingEventRequest(stage)) }
    suspend fun confirmParcel(id: String, pin: String) = call { api.confirmParcelDelivery(id, UUID.randomUUID().toString(), ConfirmDeliveryRequest(pin)) }
    suspend fun acceptFood(id: String) = call { api.acceptFoodOrder(id, UUID.randomUUID().toString()) }
    suspend fun foodStatus(id: String, status: String) = call { api.updateFoodStatus(id, UUID.randomUUID().toString(), UpdateFoodStatusRequest(status)) }
    suspend fun confirmFood(id: String, pin: String) = call { api.confirmFoodDelivery(id, UUID.randomUUID().toString(), ConfirmFoodDeliveryRequest(pin)) }
    suspend fun withdrawals() = call { api.listWithdrawals().data }
    suspend fun withdraw(amount: Double, method: String, ref: String?) =
        call { api.createWithdrawal(UUID.randomUUID().toString(), CreateWithdrawalRequest(amount, method, ref)) }
    suspend fun earnings(period: String) = call { api.getEarnings(period) }
    suspend fun approval() = call { api.getApprovalStatus() }
    suspend fun profile() = call { api.getDriverProfile() }
    suspend fun register(v: VehicleInput, role: String) = call { api.registerDriver(RegisterDriverRequest(vehicle = v, role = role)) }
    suspend fun updateVehicle(v: VehicleInput) = call { api.updateDriverProfile(UpdateDriverRequest(vehicle = v)) }
    suspend fun counterOffer(rideId: String, fare: Double) =
        call { api.counterOffer(rideId, UUID.randomUUID().toString(), CounterOfferRequest(fare)) }
    suspend fun acceptPassengerOffer(rideId: String, offerId: String) = call { api.acceptOffer(rideId, offerId, UUID.randomUUID().toString()) }
    suspend fun activeTrip() = call { api.getActiveTrip().trip }
    /** Ok(null) = the server says the driver is idle; Err(Http 404) = older server without the endpoint. */
    suspend fun activeJob(): DResult<RemoteJob?> = call { api.getDriverActiveJob().job?.let { ActiveJobParser.parse(it) ?: throw java.io.IOException("unreadable active job") } }
    suspend fun setGender(gender: String) = call { api.updateDriverProfile(UpdateDriverRequest(gender = gender)) }
    suspend fun getTrip(id: String) = call { api.getTrip(id) }
    suspend fun getRide(id: String) = call { api.getRide(id) }
    suspend fun tripStatus(tripId: String, status: TripStatus) = call { api.updateTripStatus(tripId, UUID.randomUUID().toString(), UpdateTripStatusRequest(status)) }
    suspend fun goOnline(lat: Double, lng: Double) = call { api.goOnline(LocationUpdateRequest(lat, lng)) }
    suspend fun goOffline() = call { api.goOffline() }
    suspend fun unreadCount() = call { api.listNotifications(1, true).unreadCount }
    suspend fun documents() = call { api.listDocuments().data }
    suspend fun cancelRide(rideId: String) = call { api.cancelRide(rideId, UUID.randomUUID().toString(), CancelRideRequest(reason = "other")) }
    suspend fun rateRider(tripId: String, stars: Int) =
        call { api.createRating(UUID.randomUUID().toString(), CreateRatingRequest(targetType = "trip", targetId = tripId, stars = stars)) }
    // ---- multi-driver negotiation
    private fun body(fare: Double?, version: Int?) = kotlinx.serialization.json.buildJsonObject {
        fare?.let { put("fare_dzd", kotlinx.serialization.json.JsonPrimitive(it)) }
        version?.let { put("expected_version", kotlinx.serialization.json.JsonPrimitive(it)) }
    }
    /** fare == null accepts the passenger's fare as-is (thread driver_accepted); with a fare it is a counter-offer (pending). */
    suspend fun openOffer(rideId: String, fare: Double?) = call { api.openDriverOffer(rideId, UUID.randomUUID().toString(), body(fare, null)) }
    suspend fun myOffers() = call { api.listMyDriverOffers().data }
    suspend fun counterThread(id: String, fare: Double, version: Int) = call { api.counterDriverOffer(id, UUID.randomUUID().toString(), body(fare, version)) }
    suspend fun acceptThread(id: String, version: Int) = call { api.acceptDriverOffer(id, UUID.randomUUID().toString(), body(null, version)) }
    suspend fun rejectThread(id: String, version: Int) = call { api.rejectDriverOffer(id, UUID.randomUUID().toString(), body(null, version)) }
    suspend fun decline(id: String) = call { api.declineRequest(id, DeclineRequest()) ; Unit }
}
