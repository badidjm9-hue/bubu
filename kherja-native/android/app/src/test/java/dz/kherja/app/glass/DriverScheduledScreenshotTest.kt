package dz.kherja.app.glass

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.model.*
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.driver.glass.*
import org.junit.Rule
import org.junit.Test

/** Tomorrow's rides + My accepted rides + notifications. EN / FR / AR (RTL); fontScale 1.3 on proposals and accepted list. Sample places are test data. */
private object SchedShots {
    fun render(lang: String, large: Boolean, snap: (String, @Composable () -> Unit) -> Unit) {
        val (p1, p2, p3) = when (lang) { "ar" -> Triple("حيدرة، شارع بوعداد", "بلوزداد، الجزائر", "باب الزوار"); "fr" -> Triple("Hydra, Rue Bouadou", "Belouizdad, Alger", "Bab Ezzouar"); else -> Triple("Hydra, Rue Bouadou", "Belouizdad, Algiers", "Bab Ezzouar") }
        fun r(id: String, t: String, from: String, to: String, ready: Boolean = false, women: Boolean = false) = SchedRideView(id, SchedPlace(from), SchedPlace(to), "car", "2026-12-07T$t:00Z", "2026-12-07 $t", 1250.0, 6.4, women, "assigned", ready)
        val a = SchedProposal("pa", "night", "proposed", null, r("ra", "07:30", p1, p2), emptyList())
        val b = SchedProposal("pb", "night", "proposed", null, r("rb", "08:00", p2, p3, women = true), listOf("pc"))
        val c = SchedProposal("pc", "direct", "proposed", null, r("rc", "08:10", p3, p1), listOf("pb"))
        val base = SchedState(proposals = listOf(a, b, c), rides = emptyList(), loading = false)
        snap("proposals") { SchedulerContent(base, SchedActions()) }
        if (large) {
            snap("mine") { SchedulerContent(base.copy(tab = 1, rides = listOf(r("ra", "07:30", p1, p2), r("rb", "09:00", p2, p3, ready = true))), SchedActions()) }
            return
        }
        snap("proposals_bundle_selected") { SchedulerContent(base.copy(selected = setOf("pa", "pb")), SchedActions()) }
        snap("proposals_conflict_error") { SchedulerContent(base.copy(selected = setOf("pa", "pc"), notice = SchedNotice(NoticeKind.FAILED, DispatchFailure.CONFLICT, listOf(RejectLine("08:10", "$p3 -> $p1", RejectReason.TIME_CONFLICT)))), SchedActions()) }
        snap("proposals_taken") { SchedulerContent(base.copy(notice = SchedNotice(NoticeKind.FAILED, DispatchFailure.TAKEN)), SchedActions()) }
        snap("proposals_confirmed") { SchedulerContent(base.copy(notice = SchedNotice(NoticeKind.ACCEPTED, count = 1)), SchedActions()) }
        snap("proposals_loading") { SchedulerContent(SchedState(), SchedActions()) }
        snap("proposals_empty") { SchedulerContent(base.copy(proposals = emptyList()), SchedActions()) }
        snap("mine") { SchedulerContent(base.copy(tab = 1, rides = listOf(r("ra", "07:30", p1, p2), r("rb", "09:00", p2, p3, ready = true))), SchedActions()) }
        snap("mine_cancel_sheet") { SchedulerContent(base.copy(tab = 1, rides = listOf(r("ra", "07:30", p1, p2)), confirmCancel = "ra"), SchedActions()) }
        snap("notifications") {
            DriverNotificationsContent(DriverNotifState(listOf(
                DriverNotifItem("1", if (lang == "ar") "رحلات الغد متاحة" else if (lang == "fr") "Courses de demain disponibles" else "Rides for tomorrow are available in your area", "3", false, NotificationType.NIGHT_DISPATCH_AVAILABLE),
                DriverNotifItem("2", if (lang == "ar") "هل أنت جاهز؟" else if (lang == "fr") "Êtes-vous prêt ?" else "Are you ready?", "07:30", false, NotificationType.SCHEDULED_READY_CHECK),
                DriverNotifItem("3", "", "", true, NotificationType.SCHEDULED_PASSENGER_CANCELLED).copy(title = if (lang == "ar") "أُلغيت الرحلة" else if (lang == "fr") "Course annulée" else "Ride cancelled"),
            )), DriverNotifActions())
        }
    }
}

private const val THEME = "android:Theme.Material.Light.NoActionBar"
private fun Paparazzi.snap(name: String, content: @Composable () -> Unit) = snapshot(name) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } }
private val RTL_ = com.android.resources.LayoutDirection.RTL

class DriverScheduledEnScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = THEME)
    @Test fun en() = SchedShots.render("en", false) { n, c -> paparazzi.snap("sd_en_$n", c) }
}
class DriverScheduledEnLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f), theme = THEME)
    @Test fun en_fs13() = SchedShots.render("en", true) { n, c -> paparazzi.snap("sd_en_fs13_$n", c) }
}
class DriverScheduledFrScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"), theme = THEME)
    @Test fun fr() = SchedShots.render("fr", false) { n, c -> paparazzi.snap("sd_fr_$n", c) }
}
class DriverScheduledArScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = RTL_), theme = THEME, supportsRtl = true)
    @Test fun ar() = SchedShots.render("ar", false) { n, c -> paparazzi.snap("sd_ar_$n", c) }
}
class DriverScheduledArLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = RTL_, fontScale = 1.3f), theme = THEME, supportsRtl = true)
    @Test fun ar_fs13() = SchedShots.render("ar", true) { n, c -> paparazzi.snap("sd_ar_fs13_$n", c) }
}
