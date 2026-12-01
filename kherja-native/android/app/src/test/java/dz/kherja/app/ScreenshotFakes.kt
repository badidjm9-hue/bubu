package dz.kherja.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.api.SettingsStore
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.local.LegalDao
import dz.kherja.app.data.local.OfflineRequestDao
import dz.kherja.app.data.local.StoredOfflineRequest
import dz.kherja.app.data.local.StoredParcel
import dz.kherja.app.data.local.StoredRide
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.model.DriverProfile
import dz.kherja.app.data.model.DriverRequest
import dz.kherja.app.data.model.EarningTrip
import dz.kherja.app.data.model.EarningsSummary
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.data.model.GoodsDelivery
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.Parcel
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.data.model.ParcelTrackingEvent
import dz.kherja.app.data.model.ParcelTrackingResponse
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideOffer
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.User
import dz.kherja.app.data.model.UserRole
import dz.kherja.app.data.model.Vehicle
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.repository.DriverRepository
import dz.kherja.app.data.repository.GoodsRepository
import dz.kherja.app.data.repository.ParcelRepository
import dz.kherja.app.data.repository.RideRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

/**
 * Fake data + Mockito fakes for the Paparazzi screenshot tests.
 *
 * Everything here is STATIC data from the V1 spec (Samira / Karim B. /
 * Hay Hydra -> Grande Poste, 850 DA car, 400 DA moto, 450 DA parcel).
 * No network, no database, no GPS: repositories are Mockito mocks whose
 * flows are stubbed BEFORE the ViewModels are constructed, because
 * several ViewModels read repository flows in their constructors
 * (PassengerViewModel.history, ParcelViewModel.parcels,
 * DriverViewModel.requests/earnings, GoodsViewModel.deliveries,
 * OfflineViewModel.savedRequests) — an unstubbed mock returns null
 * there and the screen would crash on collectAsState.
 *
 * Paparazzi snapshots are taken at virtual time 0 (see the test files),
 * so LaunchedEffect bodies and viewModelScope work have NOT run when the
 * picture is taken: screens render from the state seeded here.
 */
object ScreenshotFakes {

    // -- People (V1 spec reference data) ---------------------------------
    val samira = User(
        id = "user-samira",
        phone = "+213555123456",
        fullName = "Samira",
        role = UserRole.RIDER,
        language = Language.ARABIC
    )
    val karimUser = User(
        id = "user-karim",
        phone = "+213555654321",
        fullName = "Karim B.",
        role = UserRole.DRIVER,
        language = Language.ARABIC
    )
    val karimVehicle = Vehicle(
        make = "Dacia",
        model = "Logan",
        year = 2022,
        color = "White",
        plateNumber = "12345 112 16"
    )
    val karimDriver = DriverProfile(
        id = "driver-karim",
        userId = "user-karim",
        user = karimUser,
        vehicle = karimVehicle,
        approvalStatus = DriverApprovalStatus.APPROVED,
        averageRating = 4.9,
        ratingsCount = 312,
        totalTrips = 1240
    )

    // -- Rides --------------------------------------------------------------
    /** The reference ride: Hay Hydra -> Grande Poste, car, 850 DA, ETA 4 min. */
    val ride850 = RideRequest(
        id = "ride-1",
        rider = samira,
        driver = karimDriver,
        pickup = Place.hayHydra,
        dropoff = Place.grandePoste,
        vehicleType = VehicleType.CAR,
        status = RideStatus.ACCEPTED,
        fareDzd = 850.0,
        etaMinutes = 4
    )

    /** A ride still being negotiated (no driver yet, proposed 750 DA). */
    val rideOffered = ride850.copy(
        id = "ride-2",
        driver = null,
        status = RideStatus.OFFERED,
        proposedFare = 750.0,
        fareDzd = 750.0,
        etaMinutes = null
    )

    /** Three driver offers: below price / accepts price / counter-offer. */
    val offers = listOf(
        RideOffer(
            id = "offer-1", rideId = "ride-2", driverId = "driver-yacine",
            kind = "offer", fareDzd = 700.0, proposedFare = 700.0, status = "pending"
        ),
        RideOffer(
            id = "offer-2", rideId = "ride-2", driverId = "driver-karim",
            kind = "offer", fareDzd = 750.0, proposedFare = 750.0, status = "pending"
        ),
        RideOffer(
            id = "offer-3", rideId = "ride-2", driverId = "driver-amine",
            kind = "counter_offer", fareDzd = 900.0, counterFare = 900.0, status = "pending"
        )
    )

    // -- Parcel (450 DA, PIN 4821 — the backend seed values) ---------------
    val parcel450 = Parcel(
        id = "parcel-1",
        pickup = Place.hayHydra,
        dropoff = Place.grandePoste,
        recipientName = "Amina Benali",
        recipientPhone = "+213555987654",
        size = ParcelSize.MEDIUM,
        weightKg = 2.0,
        description = "Clothes",
        priceDzd = 450.0,
        currentStage = ParcelStage.IN_TRANSIT,
        deliveryPin = "4821"
    )
    val parcelTracking = ParcelTrackingResponse(
        parcelId = "parcel-1",
        currentStage = ParcelStage.IN_TRANSIT,
        events = listOf(
            ParcelTrackingEvent(
                stage = ParcelStage.CREATED,
                note = "Request created",
                createdAt = "2026-11-30T10:00:00Z"
            ),
            ParcelTrackingEvent(
                stage = ParcelStage.DRIVER_ASSIGNED,
                note = "Driver assigned",
                createdAt = "2026-11-30T10:05:00Z"
            ),
            ParcelTrackingEvent(
                stage = ParcelStage.IN_TRANSIT,
                note = "Parcel in transit",
                createdAt = "2026-11-30T10:20:00Z"
            )
        )
    )

    // -- Driver ---------------------------------------------------------------
    val driverRideRequest = DriverRequest(
        id = "req-1",
        kind = "ride",
        ride = rideOffered.copy(id = "ride-3", fareDzd = 800.0)
    )
    val driverParcelRequest = DriverRequest(
        id = "req-2",
        kind = "parcel",
        parcel = parcel450
    )
    val earnings = EarningsSummary(
        period = "week",
        grossDzd = 24800.0,
        commissionDzd = 3720.0,
        netDzd = 21080.0,
        tripsCount = 31,
        onlineHours = 42.5,
        trips = listOf(
            EarningTrip(tripId = "trip-1", fareDzd = 850.0, date = "2026-11-30"),
            EarningTrip(tripId = "trip-2", fareDzd = 400.0, date = "2026-11-29"),
            EarningTrip(tripId = "trip-3", fareDzd = 1200.0, date = "2026-11-28")
        )
    )

    // -- Goods ------------------------------------------------------------------
    val goodsDelivery = GoodsDelivery(
        id = "goods-1",
        category = GoodsCategory.FOOD,
        pickupAddress = "Hay Hydra, Algiers",
        dropoffAddress = "Grande Poste, Algiers",
        description = "Lunch order",
        weightKg = 1.5,
        fareDzd = 500.0,
        status = "in_transit",
        deliveryPin = "7391"
    )

    // -- Mockito fakes (stubbed BEFORE ViewModel construction) -------------------

    fun mockRideRepository(): RideRepository {
        val repo = mock(RideRepository::class.java)
        // PassengerViewModel.history reads this in its constructor.
        `when`(repo.observeHistory()).thenReturn(flowOf<List<StoredRide>>(emptyList()))
        return repo
    }

    fun mockParcelRepository(): ParcelRepository {
        val repo = mock(ParcelRepository::class.java)
        // ParcelViewModel.parcels reads this in its constructor.
        `when`(repo.observeParcels()).thenReturn(flowOf<List<StoredParcel>>(emptyList()))
        return repo
    }

    fun mockDriverRepository(
        requests: List<DriverRequest> = listOf(driverRideRequest, driverParcelRequest),
        earnings: EarningsSummary? = ScreenshotFakes.earnings
    ): DriverRepository {
        val repo = mock(DriverRepository::class.java)
        // DriverViewModel reads these two flows in its constructor.
        `when`(repo.requests).thenReturn(MutableStateFlow(requests))
        `when`(repo.earnings).thenReturn(MutableStateFlow(earnings))
        return repo
    }

    fun mockGoodsRepository(
        deliveries: List<GoodsDelivery> = listOf(goodsDelivery)
    ): GoodsRepository {
        val repo = mock(GoodsRepository::class.java)
        // GoodsViewModel reads these flows in its constructor.
        `when`(repo.deliveries).thenReturn(MutableStateFlow(deliveries))
        `when`(repo.lastPin).thenReturn(MutableStateFlow<String?>(null))
        `when`(repo.lastError).thenReturn(MutableStateFlow<String?>(null))
        return repo
    }

    fun mockDatabase(): KherjaDatabase {
        val db = mock(KherjaDatabase::class.java)
        // OfflineViewModel.savedRequests reads this in its constructor.
        val offlineDao = mock(OfflineRequestDao::class.java)
        `when`(offlineDao.observeAll()).thenReturn(flowOf<List<StoredOfflineRequest>>(emptyList()))
        `when`(db.offlineRequestDao()).thenReturn(offlineDao)
        // LegalViewModel.load() falls back to this when the API call fails.
        `when`(db.legalDao()).thenReturn(mock(LegalDao::class.java))
        return db
    }

    /** Offline: BUBU chat must not try to load history from the server. */
    fun mockNetworkMonitorOffline(): NetworkMonitor {
        val monitor = mock(NetworkMonitor::class.java)
        `when`(monitor.isOnline).thenReturn(MutableStateFlow(false))
        return monitor
    }

    /** A real DataStore (file-backed) so SettingsViewModel can initialise. */
    fun testSettingsStore(context: Context): SettingsStore {
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { File(context.cacheDir, "screenshot-test.preferences_pb") }
        )
        return SettingsStore(dataStore)
    }
}
