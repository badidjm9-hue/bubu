package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.repository.PinOutcome
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.driver.glass.*
import org.junit.Rule
import org.junit.Test

/**
 * Women-driver badge + gender card, connection-lost Home, offline-PIN states (rejected + retry, invalid), curved registration header.
 * EN / FR / AR (RTL) and fontScale 1.3 on the offer and the active trip. Sample names are test data, not app data.
 */
private object WomenOfflineScreens {
    fun render(lang: String, fontScale: Boolean, snap: (String, @Composable () -> Unit) -> Unit) {
        val (from, to, pax) = when (lang) {
            "ar" -> Triple("حيدرة، شارع بوعداد", "بلوزداد، الجزائر", "أليكس مورغان")
            "fr" -> Triple("Hydra, Rue Bouadou", "Belouizdad, Alger", "Alexandre Morgan")
            else -> Triple("Hay Hydra, Rue Bouadou", "Belouizdad, Algiers", "Alex Morgan")
        }
        val offer = DriverRequestUi(RequestKind.RIDE, "r1", 4.8, 9, from, to, "1.4 km", pax, "4.9", priceDzd = 620.0, secondsLeft = 96, canCounter = true, womenOnly = true, pickupEtaMin = 4)
        snap("offer_women") { DriverRequestContent(offer, DriverRequestActions()) }
        snap("trip_in_progress") { DriverTripContent(DriverTripUi(TripStage.IN_PROGRESS, pax, from, to, 620.0, 3, 1.1, "06:42", canCall = true), DriverTripActions(onSos = {})) }
        if (fontScale) return
        snap("queue_women") {
            DriverQueueContent(DriverQueueState(listOf(DriverQueueRow("a", RequestKind.RIDE, from, to, "1.4 km", 620.0, 96, canAccept = true, womenOnly = true), DriverQueueRow("b", RequestKind.RIDE, from, to, "2.1 km", 540.0, 70, canAccept = true))), DriverQueueActions(), bottomInset = androidx.compose.ui.unit.Dp(24f))
        }
        snap("profile_gender_pending") { Box(Modifier) { DriverProfileContent(DriverSamples.profile.copy(gender = "female"), DriverProfileActions()); BubuBottomBar(driverNavItems(), "profile", {}, Modifier.align(Alignment.BottomCenter)) } }
        snap("profile_gender_active") { Box(Modifier) { DriverProfileContent(DriverSamples.profile.copy(gender = "female", genderVerified = true), DriverProfileActions()); BubuBottomBar(driverNavItems(), "profile", {}, Modifier.align(Alignment.BottomCenter)) } }
        snap("home_connection_lost") {
            Box(Modifier) { DriverDashboardContent(DriverSamples.dash.copy(online = true, offline = true), DriverDashboardActions()); BubuBottomBar(driverNavItems(), "home", {}, Modifier.align(Alignment.BottomCenter)) }
        }
        snap("pin_offline_pending") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", "Amine K.", "El Biar", "048213", offline = true, pinLength = 6, offlineState = PinOutcome.PENDING_SYNC), DriverPinActions()) }
        snap("pin_offline_rejected_retry") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", "Amine K.", "El Biar", "", pinLength = 6, offlineState = PinOutcome.WRONG), DriverPinActions()) }
        snap("pin_offline_invalid") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", "Amine K.", "El Biar", "", pinLength = 6, offlineState = PinOutcome.INVALID), DriverPinActions()) }
        snap("welcome_curved") { DriverWelcomeContent(DriverRoleUi.RIDE_DELIVERY, {}, {}, null) }
        snap("register_vehicle_curved") { DriverVehicleFormContent(DriverVehicleFormUi(stepText = "1/3"), DriverVehicleFormActions()) }
        snap("pay_methods_enabled_only") { CommissionMethodContent(PayMethodUi(2100.0, listOf(MethodOption("baridimob", true)), "baridimob"), {}, {}, {}) }
    }
}

private const val THEME = "android:Theme.Material.Light.NoActionBar"
private fun Paparazzi.snap(name: String, content: @Composable () -> Unit) = snapshot(name) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } }
private val RTL = com.android.resources.LayoutDirection.RTL

class DriverWomenOfflineEnScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = THEME)
    @Test fun en() = WomenOfflineScreens.render("en", false) { n, c -> paparazzi.snap("wo_en_$n", c) }
}
class DriverWomenOfflineEnLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f), theme = THEME)
    @Test fun en_fs13() = WomenOfflineScreens.render("en", true) { n, c -> paparazzi.snap("wo_en_fs13_$n", c) }
}
class DriverWomenOfflineFrScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"), theme = THEME)
    @Test fun fr() = WomenOfflineScreens.render("fr", false) { n, c -> paparazzi.snap("wo_fr_$n", c) }
}
class DriverWomenOfflineFrLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr", fontScale = 1.3f), theme = THEME)
    @Test fun fr_fs13() = WomenOfflineScreens.render("fr", true) { n, c -> paparazzi.snap("wo_fr_fs13_$n", c) }
}
class DriverWomenOfflineArScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = RTL), theme = THEME, supportsRtl = true)
    @Test fun ar() = WomenOfflineScreens.render("ar", false) { n, c -> paparazzi.snap("wo_ar_$n", c) }
}
class DriverWomenOfflineArLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = RTL, fontScale = 1.3f), theme = THEME, supportsRtl = true)
    @Test fun ar_fs13() = WomenOfflineScreens.render("ar", true) { n, c -> paparazzi.snap("wo_ar_fs13_$n", c) }
}
