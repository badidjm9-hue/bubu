package dz.kherja.app.glass

import dz.kherja.app.data.api.Capabilities
import dz.kherja.app.data.api.apiErrorCodeOf
import dz.kherja.app.data.api.ApiClient
import dz.kherja.app.data.local.SyncOperationType
import dz.kherja.app.data.model.CreateGoodsDeliveryRequest
import dz.kherja.app.data.model.CreateParcelRequest
import dz.kherja.app.data.model.CreateRideRequest
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.PlaceInput
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.UpdateProfileRequest
import dz.kherja.app.data.model.User
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.sync.OutboxRules
import dz.kherja.app.ui.screens.passenger.glass.PassengerFeatures
import dz.kherja.app.ui.screens.passenger.glass.WomenDriver
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Women-driver option, capability gating and the offline outbox rules (pure JVM, no device). */
class PassengerWomenOutboxTest {
    private val place = PlaceInput("Hay Hydra", 36.7, 3.0, null)
    private fun rideJson(prefer: Boolean?, ceid: String? = null): JsonObject =
        ApiClient.json.encodeToJsonElementCompat(CreateRideRequest(place, place, VehicleType.CAR, PaymentMethod.CASH, 400.0, preferFemaleDriver = prefer, clientEventId = ceid))

    private fun Json.encodeToJsonElementCompat(r: CreateRideRequest): JsonObject = parseToJsonElement(encodeToString(CreateRideRequest.serializer(), r)).jsonObject

    // ---- visibility / what is sent
    @Test fun optionIsVisibleOnlyForFemaleProfiles() {
        assertTrue(WomenDriver.visible("female"))
        assertFalse(WomenDriver.visible("male")); assertFalse(WomenDriver.visible("unspecified")); assertFalse(WomenDriver.visible(null))
    }
    @Test fun optionIsHiddenWhenTheServerCapabilityIsOff() {
        assertFalse(WomenDriver.visible("female", capabilityOn = false))
        val off = Capabilities(Json.parseToJsonElement("""{"features":{"women_driver_option":false}}""").jsonObject)
        assertFalse(PassengerFeatures(off).womenDriver)
        assertFalse(PassengerFeatures(Capabilities()).womenDriver) // first release: LaunchConfig.WOMEN_DRIVER is off whatever the server says
    }
    @Test fun aStaleRememberedChoiceNeverLeaksForANonFemaleProfile() {
        assertTrue(WomenDriver.effective("female", true)); assertFalse(WomenDriver.effective("female", false))
        assertFalse(WomenDriver.effective("male", true)); assertFalse(WomenDriver.effective(null, true)); assertFalse(WomenDriver.effective("female", true, capabilityOn = false))
    }
    @Test fun serverRefusalCodesAreRecognised() {
        assertTrue(WomenDriver.isNotAllowed("WOMEN_DRIVER_NOT_ALLOWED")); assertTrue(WomenDriver.isNotAllowed("FEMALE_PREFERENCE_NOT_ALLOWED"))
        assertFalse(WomenDriver.isNotAllowed("VALIDATION_ERROR")); assertFalse(WomenDriver.isNotAllowed(null))
    }
    @Test fun errorCodeIsReadFromTheEnvelope() {
        assertEquals("WOMEN_DRIVER_NOT_ALLOWED", apiErrorCodeOf("""{"error":{"code":"WOMEN_DRIVER_NOT_ALLOWED","message":"x"}}"""))
        assertEquals("X", apiErrorCodeOf("""{"code":"X"}"""))
        assertNull(apiErrorCodeOf("not json")); assertNull(apiErrorCodeOf(null))
    }

    // ---- wire format: defensive while the backend field is missing
    @Test fun preferFemaleDriverIsOmittedUnlessTrue() {
        assertFalse(rideJson(null).containsKey("prefer_female_driver"))
        assertTrue(rideJson(true)["prefer_female_driver"]!!.jsonPrimitive.boolean)
    }
    @Test fun clientEventIdRidesAlongForReplaySafeCreation() {
        assertEquals("k-123456789", rideJson(null, "k-123456789")["client_event_id"]!!.jsonPrimitive.content)
        assertFalse(rideJson(null).containsKey("client_event_id"))
        val parcel = Json.parseToJsonElement(ApiClient.json.encodeToString(CreateParcelRequest.serializer(), CreateParcelRequest(place, place, "A", "0555", ParcelSize.SMALL, preferFemaleDriver = true, clientEventId = "p-123456789"))).jsonObject
        assertTrue(parcel["prefer_female_driver"]!!.jsonPrimitive.boolean); assertEquals("p-123456789", parcel["client_event_id"]!!.jsonPrimitive.content)
        val goods = Json.parseToJsonElement(ApiClient.json.encodeToString(CreateGoodsDeliveryRequest.serializer(), CreateGoodsDeliveryRequest(GoodsCategory.PARCEL, "a", "b", clientEventId = "g-123456789"))).jsonObject
        assertEquals("g-123456789", goods["client_event_id"]!!.jsonPrimitive.content)
    }
    @Test fun genderIsOmittedFromProfileUpdatesUntilAnswered() {
        val none = Json.parseToJsonElement(ApiClient.json.encodeToString(UpdateProfileRequest.serializer(), UpdateProfileRequest(fullName = "A"))).jsonObject
        assertFalse(none.containsKey("gender"))
        val set = Json.parseToJsonElement(ApiClient.json.encodeToString(UpdateProfileRequest.serializer(), UpdateProfileRequest(gender = "female"))).jsonObject
        assertEquals("female", set["gender"]!!.jsonPrimitive.content)
    }
    @Test fun usersAndRidesDecodeWithAndWithoutTheNewFields() {
        val old = ApiClient.json.decodeFromString(User.serializer(), """{"id":"u","phone":"+213555","full_name":"A"}""")
        assertNull(old.gender); assertFalse(old.isFemale)
        assertTrue(ApiClient.json.decodeFromString(User.serializer(), """{"id":"u","phone":"+213555","full_name":"A","gender":"female"}""").isFemale)
        val ride = ApiClient.json.decodeFromString(RideRequest.serializer(), """{"id":"r","pickup":{"address_text":"a"},"dropoff":{"address_text":"b"},"prefer_female_driver":true}""")
        assertEquals(true, ride.preferFemaleDriver)
        assertNull(ApiClient.json.decodeFromString(RideRequest.serializer(), """{"id":"r","pickup":{"address_text":"a"},"dropoff":{"address_text":"b"}}""").preferFemaleDriver)
    }

    // ---- capability gating of entries
    @Test fun smsFallbackNeedsAConfiguredGatewayAndAServerThatTakesIt() {
        assertFalse(PassengerFeatures(Capabilities(), smsGateway = null).smsFallback)
        assertFalse(PassengerFeatures(Capabilities(), smsGateway = " ").smsFallback)
        assertFalse(PassengerFeatures(Capabilities(), smsGateway = "+213700000000").smsFallback) // first release: LaunchConfig.OFFLINE is off
        val off = Capabilities(Json.parseToJsonElement("""{"features":{"offline_sms_intake":false,"mesh_sync":false,"food_ordering":false}}""").jsonObject)
        val f = PassengerFeatures(off, smsGateway = "+213700000000")
        assertFalse(f.smsFallback); assertFalse(f.mesh); assertFalse(f.food)
    }

    // ---- outbox rules
    @Test fun aRideRequestThatWaitedTooLongIsNotReplayed() {
        val t0 = 1_000_000L
        assertFalse(OutboxRules.isStale(SyncOperationType.CREATE_RIDE, t0, t0 + 9 * 60_000L))
        assertTrue(OutboxRules.isStale(SyncOperationType.CREATE_RIDE, t0, t0 + 11 * 60_000L))
        assertFalse(OutboxRules.isStale(SyncOperationType.CREATE_PARCEL, t0, t0 + 30 * 60_000L)); assertTrue(OutboxRules.isStale(SyncOperationType.CREATE_PARCEL, t0, t0 + 61 * 60_000L))
        assertFalse(OutboxRules.isStale(SyncOperationType.CANCEL_RIDE, t0, t0 + 24 * 3_600_000L)) // cancellations / ratings are never dropped by age
    }
    @Test fun failedRecordsAreOnlySentOnAnExplicitRetryAndStaleCreationsNever() {
        val t = 5_000L
        assertTrue(OutboxRules.shouldSend(SyncOperationType.CREATE_RIDE, t, failed = false, now = t + 1000, explicitRetry = false))
        assertFalse(OutboxRules.shouldSend(SyncOperationType.CREATE_RIDE, t, failed = true, now = t + 1000, explicitRetry = false))
        assertTrue(OutboxRules.shouldSend(SyncOperationType.CREATE_RIDE, t, failed = true, now = t + 1000, explicitRetry = true))
        assertFalse(OutboxRules.shouldSend(SyncOperationType.CREATE_RIDE, t, failed = true, now = t + 20 * 60_000L, explicitRetry = true))
    }

    @Test fun savedPlacesCacheRoundTripsAndFallsBackOnlyWhenTheFreshListIsEmpty() {
        val a = dz.kherja.app.data.model.SavedAddress(id = "1", label = "home", addressText = "Hydra", latitude = 36.7, longitude = 3.0)
        assertEquals(listOf(a), dz.kherja.app.ui.screens.passenger.glass.SavedPlacesCache.decode(dz.kherja.app.ui.screens.passenger.glass.SavedPlacesCache.encode(listOf(a))))
        assertTrue(dz.kherja.app.ui.screens.passenger.glass.SavedPlacesCache.decode("garbage").isEmpty())
        assertEquals(listOf(a), dz.kherja.app.ui.screens.passenger.glass.SavedPlacesCache.effective(emptyList(), listOf(a)))
        assertEquals(emptyList<dz.kherja.app.data.model.SavedAddress>(), dz.kherja.app.ui.screens.passenger.glass.SavedPlacesCache.effective(emptyList(), emptyList()))
    }
}
