package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.model.*
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.driver.glass.*
import dz.kherja.app.ui.screens.driver.stage.*
import org.junit.Rule
import org.junit.Test

/** Driver pages V3 on the purple stage. Every name, amount and date below is test data, never app data. */
private object StageShots {
    val summary = WalletSummary(1250.0, 40, false, null, 0.0)
    val lines = listOf(
        WalletLedgerLine("1", "topup", 625.0, "2026-12-07T10:00:00+01:00"), WalletLedgerLine("2", "ride_fee", -31.0, "2026-12-07T12:00:00+01:00"),
        WalletLedgerLine("3", "ride_fee", -31.0, "2026-12-06T12:00:00+01:00"), WalletLedgerLine("4", "refund", 31.0, "2026-12-05T12:00:00+01:00"))
    val pkgs = listOf(WalletPackage("a", 625.0, 20), WalletPackage("b", 1250.0, 40), WalletPackage("c", 2500.0, 80))
    val methods = listOf(InstructionMethod("baridimob", true, "BUBU SARL", rip = "00799999000123456789"), InstructionMethod("flexy", true, "BUBU SARL", number = "0550123456"))
    val topups = listOf(WalletTopup("t1", 625.0, "flexy", "pending", "2026-12-07T10:00:00+01:00"), WalletTopup("t2", 1250.0, "baridimob", "approved", "2026-12-01T10:00:00+01:00"), WalletTopup("t3", 625.0, "flexy", "rejected", "2026-11-28T10:00:00+01:00", "Receipt unreadable"))
    val review = listOf(
        ReviewRow("info", dz.kherja.app.R.string.dp_rv_info, ReviewStatus.OK), ReviewRow("v", dz.kherja.app.R.string.dp_rv_vphoto, ReviewStatus.MISSING),
        ReviewRow("c", dz.kherja.app.R.string.dp_rv_cert, ReviewStatus.FIX, "Blurry"), ReviewRow("id", dz.kherja.app.R.string.dp_rv_id, ReviewStatus.OK), ReviewRow("x", dz.kherja.app.R.string.dp_rv_criminal, ReviewStatus.OPTIONAL, required = false))

    fun render(large: Boolean, snap: (String, @Composable () -> Unit) -> Unit) {
        val w = WizardUi(brand = "Renault", model = "Clio", colourId = "blue", year = "2019", plate = "12345 119 16", moto = false)
        val acts = WizardActions()
        snap("wiz1_vehicle") { WizardContent(WizardUi(moto = false), acts) }
        if (!large) {
            snap("wiz2_capacity_sheet") { WizardContent(WizardUi(page = WizardPage.CAPACITY, moto = true, sheet = WizardSheet.CAPACITY), acts) }
            snap("wiz3_cert") { WizardContent(WizardUi(page = WizardPage.CERT, cert = CertType.PERMANENT), acts) }
            snap("wiz4_info_errors") { WizardContent(WizardUi(page = WizardPage.INFO, showErrors = true), acts) }
            snap("wiz5_vehicle_photo") { WizardContent(WizardUi(page = WizardPage.VEHICLE_PHOTO), acts) }
            snap("wiz6_cert_photo_done") { WizardContent(WizardUi(page = WizardPage.CERT_PHOTO, certPhoto = PhotoUi(PhotoState.DONE)), acts) }
            snap("wiz7_criminal") { WizardContent(WizardUi(page = WizardPage.CRIMINAL), acts) }
            snap("wiz8_review_blocked") { WizardContent(WizardUi(page = WizardPage.REVIEW, review = review), acts) }
            snap("wiz9_status") { WizardContent(WizardUi(page = WizardPage.STATUS, verify = VerifyUi(false, false)), acts) }
            snap("access_partial") { AccessSetupContent(AccessUi(notifications = true), AccessActions()) }
            snap("wallet_loading") { WalletHomeContent(WalletHomeUi(LoadPhase.LOADING), WalletHomeActions()) }
            snap("wallet_error") { WalletHomeContent(WalletHomeUi(LoadPhase.ERROR), WalletHomeActions()) }
            snap("wallet_offline") { WalletHomeContent(WalletHomeUi(LoadPhase.OFFLINE, offline = true), WalletHomeActions()) }
            snap("wallet_empty") { WalletHomeContent(WalletHomeUi(summary = WalletSummary(), recent = emptyList()), WalletHomeActions()) }
            snap("wallet_blocked") { WalletHomeContent(WalletHomeUi(summary = WalletSummary(10.0, 0, true, "low_balance", 625.0), recent = lines), WalletHomeActions()) }
            snap("topup_errors") { TopUpContent(TopUpUi(packages = pkgs, methods = methods, showErrors = true), TopUpActions()) }
            snap("topup_status") { TopUpStatusContent(TopUpStatusUi(topups[0]), {}, {}) }
            snap("topups_history") { TopUpHistoryContent(TopUpHistoryUi(topups = topups), {}, {}, {}) }
            snap("topups_empty") { TopUpHistoryContent(TopUpHistoryUi(topups = emptyList()), {}, {}, {}) }
            snap("tx_empty") { TransactionsContent(TransactionsUi(lines = emptyList()), {}, {}, {}) }
            snap("profile_unverified") { ProfileEditContent(ProfileEditUi("Sample", "Driver", "", "Alger", "05••••••51"), ProfileEditActions()) }
            snap("dash_blocked") { DriverDashboardContent(DriverSamples.dash.copy(wallet = WalletSummary(10.0, 0, true), walletBlocked = true), DriverDashboardActions()) }
            val q = listOf(DriverQueueRow("a", RequestKind.RIDE, "Hay Hydra", "Belouizdad", "", 620.0, 18, canAccept = true, canCounter = true, riderName = "Sample P", riderRating = "4.8", pickupKm = 1.1, pickupEtaMin = 3, tripKm = 4.2))
            snap("queue") { DriverQueueContent(DriverQueueState(rows = q), DriverQueueActions()) }
            snap("request_detail") { DriverRequestContent(DriverSamples.ride.copy(canCounter = true, suggestions = CounterSuggestions.of(DriverSamples.ride.priceDzd)), DriverRequestActions()) }
        }
        snap("wallet_home") { WalletHomeContent(WalletHomeUi(summary = summary.copy(pendingTopupDzd = 625.0), recent = lines), WalletHomeActions()) }
        snap("topup_form") { TopUpContent(TopUpUi(packages = pkgs, methods = methods, packageId = "a", method = "flexy", proofName = "p.jpg"), TopUpActions()) }
        snap("tx_list") { TransactionsContent(TransactionsUi(lines = lines, hasMore = true), {}, {}, {}) }
        snap("access_all_off") { AccessSetupContent(AccessUi(sheet = AccessItem.LOCATION), AccessActions()) }
        snap("wiz4_info") { WizardContent(w.copy(page = WizardPage.INFO), acts) }
        snap("wiz4_brand_sheet") { WizardContent(w.copy(page = WizardPage.INFO, sheet = WizardSheet.BRAND), acts) }
        snap("wiz4_colour_sheet") { WizardContent(w.copy(page = WizardPage.INFO, sheet = WizardSheet.COLOUR), acts) }
        snap("wiz8_review_ok") { WizardContent(WizardUi(page = WizardPage.REVIEW, review = review.map { ReviewRow(it.key, it.titleRes, if (it.required) ReviewStatus.OK else it.status, required = it.required) }, sendEnabled = true), acts) }
        snap("profile_verified") { ProfileEditContent(ProfileEditUi("Sample", "Driver", "", "Alger", "05••••••51", verified = true), ProfileEditActions()) }
    }
}

private const val T = "android:Theme.Material.Light.NoActionBar"
private fun Paparazzi.s(name: String, c: @Composable () -> Unit) = snapshot(name) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { c() } } }
private val RTL2 = com.android.resources.LayoutDirection.RTL

class StageDriverFrTest {
    @get:Rule val p = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"), theme = T)
    @Test fun fr() = StageShots.render(false) { n, c -> p.s("sd_fr_$n", c) }
}
class StageDriverFrLargeTest {
    @get:Rule val p = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr", fontScale = 1.3f), theme = T)
    @Test fun fr_fs13() = StageShots.render(true) { n, c -> p.s("sd_fr_fs13_$n", c) }
}
class StageDriverArTest {
    @get:Rule val p = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = RTL2), theme = T, supportsRtl = true)
    @Test fun ar() = StageShots.render(false) { n, c -> p.s("sd_ar_$n", c) }
}
class StageDriverArLargeTest {
    @get:Rule val p = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = RTL2, fontScale = 1.3f), theme = T, supportsRtl = true)
    @Test fun ar_fs13() = StageShots.render(true) { n, c -> p.s("sd_ar_fs13_$n", c) }
}
