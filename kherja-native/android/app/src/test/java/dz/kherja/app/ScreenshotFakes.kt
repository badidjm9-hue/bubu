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
import dz.kherja.app.data.model.FareEstimate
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
import dz.kherja.app.data.model.SyncState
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
import kotlinx.coroutines.runBlocking
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

/**
 * Fake data + Mockito fakes for the Paparazzi screenshot tests.
 *
 * Everything here is STATIC data from the Dec 1 BuBu board (Samira /
 * Ahmed B. / Hay Hydra -> Grande Poste, 320 DA Economy car, 250 DA moto,
 * 450 DA parcel).
 * No network, no database, no GPS: repositories are Mockito mocks whose
 * flows are stubbed BEFORE the ViewModels are constructed, because
 * several ViewModels read repository flows in their constructors
 * (PassengerViewModel.history, ParcelViewModel.parcels,
 * DriverViewModel.requests/earnings, GoodsViewModel.deliveries,
 * OfflineViewModel.savedRequests) — an unstubbed mock returns null
 * there and the screen would crash on collectAsState.
 *
 * Suspend functions are stubbed explicitly too: an unstubbed Mockito
 * mock of a suspend function returns null at runtime (the JVM return
 * type is Object), even for a non-null Kotlin return type — the two
 * build #15 blank screenshots (p04_searching, parcel_booking) were the
 * poll/refresh effects assigning exactly such a null into a
 * non-nullable StateFlow. Every suspend call a screenshot effect can
 * reach is stubbed below, and the ViewModels also guard the assignment.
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
    val ahmedUser = User(
        id = "user-ahmed",
        phone = "+213555654321",
        fullName = "Ahmed B.",
        role = UserRole.DRIVER,
        language = Language.ARABIC
    )
    val ahmedVehicle = Vehicle(
        make = "Toyota",
        model = "Corolla",
        year = 2022,
        color = "White",
        plateNumber = "12345 112 16"
    )
    val ahmedDriver = DriverProfile(
        id = "driver-ahmed",
        userId = "user-ahmed",
        user = ahmedUser,
        vehicle = ahmedVehicle,
        approvalStatus = DriverApprovalStatus.APPROVED,
        averageRating = 4.9,
        ratingsCount = 312,
        totalTrips = 1240
    )

    // -- Rides --------------------------------------------------------------
    /** The reference ride: Hay Hydra -> Grande Poste, Economy car, 320 DA, ETA 2 min (board: "Arriving in 2 min"). */
    val ride320 = RideRequest(
        id = "ride-1",
        rider = samira,
        driver = ahmedDriver,
        pickup = Place.hayHydra,
        dropoff = Place.grandePoste,
        vehicleType = VehicleType.CAR,
        status = RideStatus.ACCEPTED,
        fareDzd = 320.0,
        etaMinutes = 2
    )

    /**
     * One completed demo ride (Hay Hydra -> Grande Poste, 320 DA) for the
     * My Rides / Activity screenshots: without seeded history both screens
     * render only "No rides yet" (build #15). Test data only — production
     * history comes from the server / Room cache.
     */
    val completedDemoRide = StoredRide(
        id = "ride-completed-1",
        pickupName = "Hay Hydra",
        destinationName = "Grande Poste",
        fareDzd = 320.0,
        vehicleType = VehicleType.CAR.name,
        statusRaw = RideStatus.COMPLETED.name,
        syncStateRaw = SyncState.CONFIRMED_ONLINE.name,
        createdAtMillis = System.currentTimeMillis() - 3_600_000L,
        driverName = "Ahmed B.",
        paymentMethod = "cash"
    )

    /** A ride still being negotiated (no driver yet, proposed 300 DA against a 320 DA suggestion). */
    val rideOffered = ride320.copy(
        id = "ride-2",
        driver = null,
        status = RideStatus.OFFERED,
        proposedFare = 300.0,
        fareDzd = 300.0,
        etaMinutes = null
    )

    /** Three driver offers: below price / accepts price / counter-offer. */
    val offers = listOf(
        RideOffer(
            id = "offer-1", rideId = "ride-2", driverId = "driver-yacine",
            kind = "offer", fareDzd = 280.0, proposedFare = 280.0, status = "pending"
        ),
        RideOffer(
            id = "offer-2", rideId = "ride-2", driverId = "driver-ahmed",
            kind = "offer", fareDzd = 300.0, proposedFare = 300.0, status = "pending"
        ),
        RideOffer(
            id = "offer-3", rideId = "ride-2", driverId = "driver-amine",
            kind = "counter_offer", fareDzd = 350.0, counterFare = 350.0, status = "pending"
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
        ride = rideOffered.copy(id = "ride-3", fareDzd = 320.0)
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
            EarningTrip(tripId = "trip-1", fareDzd = 320.0, date = "2026-11-30"),
            EarningTrip(tripId = "trip-2", fareDzd = 250.0, date = "2026-11-29"),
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

    fun mockRideRepository(
        history: List<StoredRide> = listOf(completedDemoRide)
    ): RideRepository {
        val repo = mock(RideRepository::class.java)
        // PassengerViewModel.history reads this in its constructor.
        `when`(repo.observeHistory()).thenReturn(flowOf<List<StoredRide>>(history))
        // Suspend calls the screenshot effects can reach: stub them
        // explicitly (an unstubbed mock returns null at runtime — see the
        // header comment). Estimates use the Dec 1 board fares.
        runBlocking {
            `when`(repo.listOffers(anyString())).thenReturn(emptyList())
            `when`(repo.estimate(any(), any(), any())).thenReturn(
                listOf(
                    FareEstimate(
                        vehicleType = VehicleType.CAR, fareDzd = 320.0,
                        etaMinutes = 4, distanceKm = 8.4, durationMinutes = 18
                    ),
                    FareEstimate(
                        vehicleType = VehicleType.MOTORCYCLE, fareDzd = 250.0,
                        etaMinutes = 3, distanceKm = 8.4, durationMinutes = 12
                    )
                )
            )
        }
        return repo
    }

    fun mockParcelRepository(): ParcelRepository {
        val repo = mock(ParcelRepository::class.java)
        // ParcelViewModel.parcels reads this in its constructor.
        `when`(repo.observeParcels()).thenReturn(flowOf<List<StoredParcel>>(emptyList()))
        // ParcelBookingScreen refreshes the server list on open (see the
        // header comment on unstubbed suspend mocks).
        runBlocking {
            `when`(repo.listParcels(any())).thenReturn(emptyList())
        }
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
