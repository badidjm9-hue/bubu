package dz.kherja.app.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.LayoutDirection as ResDirection
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.*
import org.junit.Rule
import org.junit.Test

/**
 * Women-driver option (ride confirm, waiting/offers badge, parcel), the optional gender question (register, profile setup) and the
 * curved Aqua header on login / register / OTP / profile setup. EN / AR (RTL) / FR + fontScale 1.3. Names are test data.
 */
internal abstract class PassengerWomenShots(private val t: Txt, private val tag: String) {
    abstract val paparazzi: Paparazzi
    private val rtl get() = tag.startsWith("ar")
    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot("w_${tag}_$name") {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr, LocalEnterFrame provides 2_000L) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } }
    }
    private val route get() = RouteSummary(t.pickup, t.dest, 3.8, 11)
    private val both get() = listOf(VehicleOption(VehicleType.CAR, 401.0, 4), VehicleOption(VehicleType.MOTORCYCLE, 301.0, 3))

    @Test fun confirm() {
        snap("confirm_women_off") { RideConfirmContent(RideConfirmUiState(route, both, VehicleType.CAR, 401.0, pickupIsGps = true, womenOption = true), RideConfirmActions()) }
        snap("confirm_women_on") { RideConfirmContent(RideConfirmUiState(route, both, VehicleType.CAR, 401.0, pickupIsGps = true, womenOption = true, preferWomen = true), RideConfirmActions()) }
        snap("confirm_women_refused") { RideConfirmContent(RideConfirmUiState(route, both, VehicleType.CAR, 401.0, pickupIsGps = true, womenOption = true, womenNotAllowed = true), RideConfirmActions()) }
        snap("confirm_offline_no_sms") { RideConfirmContent(RideConfirmUiState(route, error = true, offline = true, pickupIsGps = true), RideConfirmActions()) }
    }

    @Test fun waitingAndParcel() {
        val offers = listOf(OfferItem("a", 401.0, false, t.driverA, 4.9, t.carA, "driver", "pending", 84))
        snap("waiting_women") { RideSearchContent(RideSearchUiState(SearchPhase.SEARCHING, route, proposedDzd = 401.0, womenPreferred = true), RideSearchActions()) }
        snap("offers_women") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 401.0, offers = offers, womenPreferred = true), RideSearchActions()) }
        snap("waiting_women_refused_on_replay") { RideSearchContent(RideSearchUiState(SearchPhase.SYNC_FAILED, route, proposedDzd = 401.0, womenRefused = true), RideSearchActions()) }
        snap("goods_price") { GoodsRequestContent(GoodsRequestUiState(dz.kherja.app.data.model.GoodsCategory.PARCEL, PlaceFieldController(Place(t.pickup, 36.7, 3.0)), PlaceFieldController(Place(t.dest, 36.77, 3.06)), "", priceDzd = 320.0), GoodsRequestActions()) }
        snap("waiting_pending_network") { RideSearchContent(RideSearchUiState(SearchPhase.PENDING_SYNC, route, proposedDzd = 401.0, offline = true), RideSearchActions()) }
        snap("parcel_women") {
            ParcelRequestContent(ParcelRequestUiState(PlaceFieldController(Place(t.pickup, 36.7, 3.0)), PlaceFieldController(Place(t.dest, 36.77, 3.06)), recipientName = t.recipient, recipientPhone = "0555123456", size = ParcelSize.SMALL,
                senderName = t.name, senderPhone = "+213 555 123 456", priceDzd = 227.0, womenOption = true, preferWomen = true), ParcelRequestActions())
        }
    }

    @Test fun authScreens() {
        snap("login") { LoginContent(LoginUiState(), LoginActions(onBack = {})) }
        snap("register_gender") { RegisterContent(RegisterUiState(t.name, "555123456", gender = "female", showGender = true), RegisterActions(onBack = {})) }
        snap("otp") { OtpContent(OtpUiState("+213 555 123 456", "73", resendSeconds = 21), OtpActions()) }
        snap("profile_setup_gender") { ProfileSetupContent(ProfileSetupUiState(t.name, showGender = true), ProfileSetupActions()) }
    }

    @Test fun profileAndOffline() {
        snap("edit_profile_gender") { EditProfileContent(EditProfileUiState(t.name, "", "+213 555 123 456", gender = "female", showGender = true), EditProfileActions()) }
        snap("all_services_no_sms_mesh") { AllServicesContent(AllServicesActions(), showFood = true, showSms = false) }
        snap("trips_waiting_network") {
            MyTripsContent(MyTripsUiState(items = listOf(
                TripListItem("1", t.pickup + " → " + t.dest, "2026-12-05", androidx.compose.ui.res.stringResource(dz.kherja.app.R.string.ob_waiting_network), dz.kherja.app.ui.glass.BubuStatus.Warning, 401.0, "car"),
            )), MyTripsActions())
        }
    }
}

internal class PassengerWomenShotsEn : PassengerWomenShots(EN, "en") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 3200), theme = "android:Theme.Material.Light.NoActionBar")
}
internal class PassengerWomenShotsAr : PassengerWomenShots(AR, "ar") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 3200, locale = "ar", layoutDirection = ResDirection.RTL), theme = "android:Theme.Material.Light.NoActionBar")
}
internal class PassengerWomenShotsFr : PassengerWomenShots(FR, "fr") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 3200, locale = "fr"), theme = "android:Theme.Material.Light.NoActionBar")
}
/** fontScale 1.3 on the ride confirm screen (button must stay reachable, nothing clipped). */
internal class PassengerWomenShotsEnLarge : PassengerWomenShots(EN, "en_x13") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 3200, fontScale = 1.3f), theme = "android:Theme.Material.Light.NoActionBar")
}
