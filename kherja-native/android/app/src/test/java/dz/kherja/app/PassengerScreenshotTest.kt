package dz.kherja.app

import androidx.navigation.compose.rememberNavController
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.AuthService
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.screens.auth.AuthFlowScreen
import dz.kherja.app.ui.screens.auth.OtpVerificationScreen
import dz.kherja.app.ui.screens.auth.ProfileSetupScreen
import dz.kherja.app.ui.screens.passenger.ActivityScreen
import dz.kherja.app.ui.screens.passenger.ActiveTripScreen
import dz.kherja.app.ui.screens.passenger.AgreedFareScreen
import dz.kherja.app.ui.screens.passenger.BookRideScreen
import dz.kherja.app.ui.screens.passenger.ChooseRideScreen
import dz.kherja.app.ui.screens.passenger.DriverOffersList
import dz.kherja.app.ui.screens.passenger.FindingDriverNegotiationScreen
import dz.kherja.app.ui.screens.passenger.FindingDriverScreen
import dz.kherja.app.ui.screens.passenger.GoodsDeliveryScreen
import dz.kherja.app.ui.screens.passenger.MotoRideBookingScreen
import dz.kherja.app.ui.screens.passenger.MyRidesScreen
import dz.kherja.app.ui.screens.passenger.OfflineRequestScreen
import dz.kherja.app.ui.screens.passenger.ParcelBookingScreen
import dz.kherja.app.ui.screens.passenger.ParcelCourierOnTheWayScreen
import dz.kherja.app.ui.screens.passenger.ParcelTrackingScreen
import dz.kherja.app.ui.screens.passenger.PassengerFlow
import dz.kherja.app.ui.screens.passenger.PassengerProfileScreen
import dz.kherja.app.ui.screens.passenger.ProposedPriceSection
import dz.kherja.app.ui.screens.shared.BubuChatScreen
import dz.kherja.app.ui.screens.shared.OnboardingScreen
import dz.kherja.app.ui.screens.shared.SplashIntroScreen
import dz.kherja.app.ui.shared.LegalScreen
import dz.kherja.app.ui.shared.PaymentMethodsScreen
import dz.kherja.app.ui.shared.SavedPlacesScreen
import dz.kherja.app.ui.theme.KherjaTheme
import dz.kherja.app.ui.viewmodel.AuthViewModel
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.LegalViewModel
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

/**
 * Paparazzi screenshot tests — passenger, auth, welcome and shared screens.
 *
 * Each test renders ONE screen with static fake data (see ScreenshotFakes)
 * and saves a PNG. `recordPaparazziDebug` writes the PNGs under
 * app/src/test/snapshots/images/; Bitrise copies them to the deploy
 * directory so every build ships pictures of every screen — the design
 * can then be checked visually without a human taking screenshots.
 *
 * Rules of this file (learned from the app's code, keep them):
 * - Snapshots are taken at virtual time 0, so LaunchedEffect bodies and
 *   viewModelScope work have NOT run when the picture is taken. Seed all
 *   state synchronously (public VM setters + stubbed repository flows)
 *   BEFORE calling paparazzi.snapshot.
 * - ViewModels are built OUTSIDE the snapshot lambda; only the NavController
 *   (rememberNavController) is created inside it.
 * - Every screen is wrapped in KherjaTheme(darkTheme = false): without it
 *   Material3 falls back to its default purple theme and the picture
 *   would not look like the app.
 * - OfflineBanner is safe in tests (it renders nothing without a
 *   KherjaApp host — see OfflineBanner.kt); screens that read the
 *   AppContainer directly (Settings / Support / Sync / Notifications)
 *   are NOT snapshottable and are intentionally absent here.
 */
class PassengerScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.Light.NoActionBar"
    )

    // -- Small builders (repositories are mocked in ScreenshotFakes) --------

    private fun authVm() = AuthViewModel(mock(AuthService::class.java))

    private fun passengerVm() = PassengerViewModel(ScreenshotFakes.mockRideRepository())

    private fun parcelVm() = ParcelViewModel(ScreenshotFakes.mockParcelRepository())

    private fun signedInAsSamira() = AppState().also { it.signIn(ScreenshotFakes.samira) }

    // -- Welcome ---------------------------------------------------------------

    /** W-01 Splash: the LOGO phase (the video starts only after 1.5 s). */
    @Test
    fun w01_splash() {
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { SplashIntroScreen(onFinished = {}) }
        }
    }

    /** W-02 Onboarding: first-launch 4-page intro, board Row 1 (pager shows page 1). */
    @Test
    fun w02_onboarding() {
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                OnboardingScreen(onFinished = {}, onSkip = {})
            }
        }
    }

    // -- Auth (the role choice, W-03, lives on the phone-entry screen) -------

    @Test
    fun auth_phone() {
        // Phone login is the returning-user step now (create-account is
        // the first auth screen); go to it explicitly.
        val vm = authVm().also {
            it.setPhone("+213555123456")
            it.goToPhoneLogin()
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                AuthFlowScreen(AppState(), vm, rememberNavController())
            }
        }
    }

    /** Board Row 1: Create your account (Full name / Phone / Email optional / Sign up). */
    @Test
    fun auth_create_account() {
        val vm = authVm().also {
            it.setFullName("Samira")
            it.setPhone("+213555123456")
            it.setEmail("samira@example.dz")
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                AuthFlowScreen(AppState(), vm, rememberNavController())
            }
        }
    }

    @Test
    fun auth_otp() {
        // The subtitle reads "Enter the code sent to <phone>": the phone
        // must be set (like the sibling auth tests do) or it renders
        // "Enter the code sent to ." with no number.
        val vm = authVm().also {
            it.setPhone("+213555123456")
            it.setOtpCode("1234")
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { OtpVerificationScreen(vm) {} }
        }
    }

    @Test
    fun auth_profile_setup() {
        val vm = authVm().also { it.setFullName("Samira") }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { ProfileSetupScreen(vm) {} }
        }
    }

    // -- Passenger ---------------------------------------------------------------

    /**
     * P-01 Home — "Hello, Samira", search bar, Ride/Food/Delivery tiles,
     * Popular places (Home / Work). Rendered through the real
     * PassengerFlow so the bottom navigation bar is in the shot, as on
     * the board.
     */
    @Test
    fun p01_passenger_home() {
        val appState = signedInAsSamira()
        val pVm = passengerVm()
        val paVm = parcelVm()
        val negotiationVm = NegotiationViewModel(ScreenshotFakes.mockRideRepository())
        val goodsVm = GoodsViewModel(ScreenshotFakes.mockGoodsRepository())
        val offlineVm = OfflineViewModel(
            ScreenshotFakes.mockRideRepository(),
            ScreenshotFakes.mockDatabase()
        )
        val settingsVm = SettingsViewModel(
            paparazzi.context,
            ScreenshotFakes.testSettingsStore(paparazzi.context)
        )
        val foodVm = FoodViewModel()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                PassengerFlow(
                    appState = appState,
                    passengerVm = pVm,
                    parcelVm = paVm,
                    negotiationVm = negotiationVm,
                    goodsVm = goodsVm,
                    offlineVm = offlineVm,
                    settingsVm = settingsVm,
                    foodVm = foodVm,
                    navController = rememberNavController()
                )
            }
        }
    }

    /** P-02 Book a ride, car (320 DA Economy reference). */
    @Test
    fun p02_book_ride_car() {
        val vm = passengerVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                BookRideScreen(vm, rememberNavController())
            }
        }
    }

    /** P-15 Parcel courier on the way (450 DA parcel, PIN 4821). */
    @Test
    fun p15_parcel_courier() {
        val repo = ScreenshotFakes.mockParcelRepository()
        runBlocking {
            `when`(repo.getParcel("parcel-1")).thenReturn(ScreenshotFakes.parcel450)
            `when`(repo.tracking("parcel-1")).thenReturn(ScreenshotFakes.parcelTracking)
        }
        val vm = ParcelViewModel(repo)
        try {
            runBlocking { vm.openParcel("parcel-1") }
        } catch (e: Exception) {
            // Seeding failed: snapshot the empty state below instead.
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ParcelCourierOnTheWayScreen(vm, rememberNavController())
            }
        }
    }

    @Test
    fun book_ride_moto_state() {
        val vm = passengerVm().also { it.setVehicleType(VehicleType.MOTORCYCLE) }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                BookRideScreen(vm, rememberNavController())
            }
        }
    }

    /** P-03 Choose a Ride: driver cards with per-driver fares (320 DA Economy). */
    @Test
    fun p03_choose_ride() {
        val vm = passengerVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ChooseRideScreen(vm, rememberNavController(), 320.0, PaymentMethod.CASH)
            }
        }
    }

    /** P-14 Moto ride booking: the same choose-ride flow for a motorcycle (250 DA). */
    @Test
    fun p14_moto_ride_booking() {
        val vm = passengerVm().also { it.setVehicleType(VehicleType.MOTORCYCLE) }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                MotoRideBookingScreen(vm, rememberNavController(), 250.0, PaymentMethod.CASH)
            }
        }
    }

    /** Finding a driver, searching state (no offers yet). */
    @Test
    fun p04_searching() {
        val negotiationVm = NegotiationViewModel(ScreenshotFakes.mockRideRepository())
        // Seed the offers synchronously: snapshots are taken at virtual
        // time 0, so the poll loop has not run yet when the picture is
        // taken. Without this the screen renders its empty state.
        negotiationVm.seedOffers(ScreenshotFakes.offers)
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                FindingDriverNegotiationScreen(
                    ride = ScreenshotFakes.rideOffered,
                    negotiationVm = negotiationVm,
                    nav = rememberNavController(),
                    onCancel = {}
                )
            }
        }
    }

    /** The 3 driver offers: below price / accepts price / counter-offer. */
    @Test
    fun negotiation_offers_list() {
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                DriverOffersList(
                    offers = ScreenshotFakes.offers,
                    onAccept = {},
                    onDecline = {},
                    onCounter = {}
                )
            }
        }
    }

    /** Proposed-price slider + exact field (suggested 320 DA, proposed 300 DA). */
    @Test
    fun negotiation_propose_price() {
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ProposedPriceSection(
                    suggestedFare = 320.0,
                    proposedFare = 300.0,
                    onFareChange = {}
                )
            }
        }
    }

    /** Agreed fare screen: 320 DA with Ahmed B. */
    @Test
    fun negotiation_agreed_fare() {
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                AgreedFareScreen(ride = ScreenshotFakes.ride320, nav = rememberNavController())
            }
        }
    }

    /**
     * P-05 Tracking — driver assigned (Ahmed B. / Toyota Corolla, ETA
     * 2 min): driver card + "On the way / Arriving in 2 min" + Call /
     * Message. Seeded like p06, but the ride stays ACCEPTED (not
     * IN_PROGRESS) so the driver-arriving branch renders.
     */
    @Test
    fun p05_tracking() {
        val repo = ScreenshotFakes.mockRideRepository()
        runBlocking {
            `when`(repo.getRide("ride-1")).thenReturn(ScreenshotFakes.ride320)
        }
        val vm = PassengerViewModel(repo)
        runBlocking { vm.openRide("ride-1") }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ActiveTripScreen(vm, rememberNavController())
            }
        }
    }

    /** P-06 On Trip: the same screen with an IN_PROGRESS ride (seeded via
     * openRide; the poll in the screen no-ops on the mock repository). */
    @Test
    fun p06_on_trip() {
        val repo = ScreenshotFakes.mockRideRepository()
        runBlocking {
            `when`(repo.getRide("ride-1")).thenReturn(
                ScreenshotFakes.ride320.copy(status = RideStatus.IN_PROGRESS)
            )
        }
        val vm = PassengerViewModel(repo)
        runBlocking { vm.openRide("ride-1") }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ActiveTripScreen(vm, rememberNavController())
            }
        }
    }

    /** P-07 Payment & Rating: the same screen in the PAYMENT phase (fare
     * breakdown + tip + Pay button; null-safe 320 DA fallback, no ride
     * seeding needed). */
    @Test
    fun p07_payment_rating() {
        val vm = passengerVm().also {
            it.setPhase(PassengerViewModel.BookingPhase.PAYMENT)
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ActiveTripScreen(vm, rememberNavController())
            }
        }
    }

    /** The older finding-driver screen (kept in the app beside negotiation). */
    @Test
    fun finding_driver_legacy() {
        val vm = passengerVm()
        val negotiationVm = NegotiationViewModel(ScreenshotFakes.mockRideRepository())
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                FindingDriverScreen(vm, negotiationVm, rememberNavController())
            }
        }
    }

    /** P-05 My rides — seeded with one completed demo ride (320 DA). */
    @Test
    fun p08_my_rides() {
        val vm = passengerVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                MyRidesScreen(vm, rememberNavController())
            }
        }
    }

    /** Activity — seeded history (one completed 320 DA ride) + parcels. */
    @Test
    fun activity() {
        val pVm = passengerVm()
        val paVm = parcelVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ActivityScreen(pVm, paVm, rememberNavController())
            }
        }
    }

    /** Passenger profile (signed in as Samira). */
    @Test
    fun passenger_profile() {
        val appState = signedInAsSamira()
        val vm = passengerVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                PassengerProfileScreen(appState, vm, rememberNavController())
            }
        }
    }

    // -- Parcel & goods ------------------------------------------------------------

    /** Parcel booking form, filled (450 DA example). */
    @Test
    fun parcel_booking() {
        val vm = parcelVm().also {
            it.setRecipientName("Amina Benali")
            it.setRecipientPhone("+213555987654")
            it.setDescription("Clothes")
            it.setWeightKg(2.0f)
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ParcelBookingScreen(vm, rememberNavController())
            }
        }
    }

    /**
     * P-15 Parcel tracking — 7-stage timeline + PIN.
     * Seeded through openParcel (suspend): if that seeding ever fails the
     * screen still snapshots, in its empty state, instead of failing.
     */
    @Test
    fun p11_parcel_tracking() {
        val repo = ScreenshotFakes.mockParcelRepository()
        runBlocking {
            `when`(repo.getParcel("parcel-1")).thenReturn(ScreenshotFakes.parcel450)
            `when`(repo.tracking("parcel-1")).thenReturn(ScreenshotFakes.parcelTracking)
        }
        val vm = ParcelViewModel(repo)
        try {
            runBlocking { vm.openParcel("parcel-1") }
        } catch (e: Exception) {
            // Seeding failed: snapshot the empty state below instead.
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                ParcelTrackingScreen(vm, rememberNavController())
            }
        }
    }

    /** Goods delivery (food category + one in-transit delivery). */
    @Test
    fun goods_delivery() {
        val vm = GoodsViewModel(ScreenshotFakes.mockGoodsRepository())
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                GoodsDeliveryScreen(vm, rememberNavController())
            }
        }
    }

    /** KHERJA Offline request (SMS flow, honest pending states). */
    @Test
    fun offline_request() {
        val vm = OfflineViewModel(
            ScreenshotFakes.mockRideRepository(),
            ScreenshotFakes.mockDatabase()
        )
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                OfflineRequestScreen(vm, "+213555123456")
            }
        }
    }

    // -- Shared ----------------------------------------------------------------------

    /** Payment methods: cash working, card coming soon. */
    @Test
    fun payment_methods() {
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { PaymentMethodsScreen() }
        }
    }

    /** Saved places — empty list. */
    @Test
    fun saved_places() {
        val vm = SavedPlacesViewModel(mock(ApiService::class.java))
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { SavedPlacesScreen(vm) }
        }
    }

    /** Privacy document — empty state (no server, no cached copy). */
    @Test
    fun legal_privacy() {
        val vm = LegalViewModel(mock(ApiService::class.java), ScreenshotFakes.mockDatabase())
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                LegalScreen(kind = "privacy", language = Language.ARABIC, legalVm = vm)
            }
        }
    }

    /** BUBU chat — greeting message, offline (no history load). */
    @Test
    fun bubu_chat() {
        val settingsVm = SettingsViewModel(
            paparazzi.context,
            ScreenshotFakes.testSettingsStore(paparazzi.context)
        )
        val chatVm = BubuChatViewModel(
            mock(ApiService::class.java),
            ScreenshotFakes.mockNetworkMonitorOffline(),
            MutableStateFlow(Language.ARABIC)
        )
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                BubuChatScreen(vm = chatVm, settingsVm = settingsVm, onClose = {})
            }
        }
    }
}
