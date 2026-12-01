package dz.kherja.app

import dz.kherja.app.data.api.EnumQueryConverterFactory
import dz.kherja.app.data.local.SyncOperationType
import dz.kherja.app.data.local.SyncRecord
import dz.kherja.app.data.model.AppNotification
import dz.kherja.app.data.model.CancelRideRequest
import dz.kherja.app.data.model.ConfirmDeliveryRequest
import dz.kherja.app.data.model.FinanceSummary
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.data.model.OfflineRequest
import dz.kherja.app.data.model.Parcel
import dz.kherja.app.data.model.ParcelStatus
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.SyncStatus
import dz.kherja.app.data.model.UserRole
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.model.wireValue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Converter
import retrofit2.Retrofit

/**
 * Pure-JVM unit tests for the Phase 2 Android fixes. They run with
 * `./gradlew testDebugUnitTest` (JUnit 4) — no Android SDK, emulator, or
 * device is needed, because nothing here touches Android framework classes.
 * (NOT run on the Linux VM used for this phase: it has no Java/Gradle.)
 */
class ModelsWireFormatTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true }

    // -- A-fix: @Query enums must serialise to their lowercase @SerialName. --

    @Test
    fun `ride status wire values are lowercase`() {
        assertEquals("searching", RideStatus.SEARCHING.wireValue())
        assertEquals("counter_offered", RideStatus.COUNTER_OFFERED.wireValue())
        assertEquals("driver_en_route", RideStatus.DRIVER_EN_ROUTE.wireValue())
        assertEquals("no_driver_found", RideStatus.NO_DRIVER_FOUND.wireValue())
    }

    @Test
    fun `parcel status goods category role and approval wire values are lowercase`() {
        assertEquals("in_transit", ParcelStatus.IN_TRANSIT.wireValue())
        assertEquals("out_for_delivery", ParcelStatus.OUT_FOR_DELIVERY.wireValue())
        assertEquals("documents", GoodsCategory.DOCUMENTS.wireValue())
        assertEquals("driver", UserRole.DRIVER.wireValue())
        assertEquals("under_review", DriverApprovalStatus.UNDER_REVIEW.wireValue())
        assertEquals("pending_documents", DriverApprovalStatus.PENDING_DOCUMENTS.wireValue())
    }

    @Test
    fun `enum query converter sends lowercase serial names`() {
        val retrofit = Retrofit.Builder().baseUrl("https://example.invalid/").build()
        val factory = EnumQueryConverterFactory(json)
        @Suppress("UNCHECKED_CAST")
        val converter = factory.stringConverter(
            RideStatus::class.java, emptyArray(), retrofit
        ) as Converter<RideStatus, String>
        assertEquals("searching", converter.convert(RideStatus.SEARCHING))
        assertEquals("counter_offered", converter.convert(RideStatus.COUNTER_OFFERED))
    }

    // -- A6: typed FinanceSummary (incl. currency) instead of Map<String, Double>. --

    @Test
    fun `finance summary decodes with currency`() {
        val summary = json.decodeFromString<FinanceSummary>(
            """{"gross_dzd":1250000,"commission_dzd":187500,"driver_payouts_dzd":1062500,"cash_dzd":980000,"digital_dzd":270000,"currency":"DZD"}"""
        )
        assertEquals(1250000.0, summary.grossDzd, 0.0)
        assertEquals(187500.0, summary.commissionDzd, 0.0)
        assertEquals(1062500.0, summary.driverPayoutsDzd, 0.0)
        assertEquals(980000.0, summary.cashDzd, 0.0)
        assertEquals(270000.0, summary.digitalDzd, 0.0)
        assertEquals("DZD", summary.currency)
    }

    // -- A3: Parcel delivery_pin comes from the server; no client PIN, no hash field. --

    @Test
    fun `parcel decodes server-issued delivery pin`() {
        val parcel = json.decodeFromString<Parcel>(
            """{"id":"p1","pickup":{"address_text":"Hay Hydra, Algiers"},"dropoff":{"address_text":"Grande Poste, Algiers"},"recipient_name":"Karim B.","recipient_phone":"+213555987654","delivery_pin":"4821","status":"in_transit","current_stage":"in_transit","price_dzd":450.0}"""
        )
        assertEquals("4821", parcel.deliveryPin)
        assertEquals(ParcelStatus.IN_TRANSIT, parcel.status)
    }

    @Test
    fun `parcel without a pin decodes with null pin`() {
        val parcel = json.decodeFromString<Parcel>(
            """{"id":"p2","pickup":{"address_text":"Hay Hydra, Algiers"},"dropoff":{"address_text":"Grande Poste, Algiers"},"recipient_name":"Karim B.","recipient_phone":"+213555987654","status":"created","current_stage":"created","price_dzd":450.0}"""
        )
        assertNull(parcel.deliveryPin)
    }

    // -- Mismatch: proposed_fare on the RideRequest model. --

    @Test
    fun `ride request round-trips proposed fare`() {
        val ride = RideRequest(
            pickup = Place.hayHydra, dropoff = Place.grandePoste, proposedFare = 700.0
        )
        val encoded = json.encodeToString(ride)
        assertTrue(encoded.contains("\"proposed_fare\":700.0"))
        assertEquals(700.0, json.decodeFromString<RideRequest>(encoded).proposedFare!!, 0.0)
    }

    // -- Offline queue bodies must be the real request JSON. --

    @Test
    fun `cancel ride body serialises the reason`() {
        val encoded = json.encodeToString(
            CancelRideRequest.serializer(), CancelRideRequest(reason = "changed_plans")
        )
        assertEquals("""{"reason":"changed_plans","note":null}""", encoded)
    }

    @Test
    fun `confirm delivery body is just the pin`() {
        val encoded = json.encodeToString(
            ConfirmDeliveryRequest.serializer(), ConfirmDeliveryRequest("4821")
        )
        assertEquals("""{"pin":"4821"}""", encoded)
    }

    // -- Notification data is an opaque object, not Map<String, String>. --

    @Test
    fun `notification data accepts mixed value types`() {
        val notification = json.decodeFromString<AppNotification>(
            """{"id":"n1","title":"Ride matched","body":"Karim is on the way","data":{"ride_id":"r1","count":3,"ok":true}}"""
        )
        val data = notification.data!!
        assertEquals("r1", data["ride_id"]!!.jsonPrimitive.content)
        assertEquals(3, data["count"]!!.jsonPrimitive.int)
    }

    @Test
    fun `notification without data decodes with null data`() {
        val notification = json.decodeFromString<AppNotification>(
            """{"id":"n2","title":"Hello","body":"World"}"""
        )
        assertNull(notification.data)
    }

    // -- Offline SMS text format (server contract). --

    @Test
    fun `offline sms text follows the server format`() {
        assertEquals(
            "KHERJA Hay Hydra > Grande Poste 700 DA",
            OfflineRequest.smsText("Hay Hydra", "Grande Poste", 700.0)
        )
    }

    // -- Sync record state mapping (honest offline states). --

    @Test
    fun `sync record status maps to honest sync states`() {
        assertEquals(
            SyncState.CONFIRMED_ONLINE,
            SyncRecord("id", "key", SyncOperationType.CREATE_RIDE, "POST", "/rides", "{}", status = SyncStatus.CONFIRMED).syncState
        )
        assertEquals(
            SyncState.PENDING_SYNC,
            SyncRecord("id", "key", SyncOperationType.CREATE_RIDE, "POST", "/rides", "{}", status = SyncStatus.PENDING).syncState
        )
        assertEquals(
            SyncState.SYNC_FAILED,
            SyncRecord("id", "key", SyncOperationType.CREATE_RIDE, "POST", "/rides", "{}", status = SyncStatus.FAILED).syncState
        )
    }
}
