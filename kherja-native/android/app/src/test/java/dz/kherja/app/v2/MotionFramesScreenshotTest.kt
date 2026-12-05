package dz.kherja.app.v2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuNavItem
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.motion.AnimatedAmount
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.ui.glass.motion.CountdownRing
import dz.kherja.app.ui.glass.motion.ProvideBubuMotion
import org.junit.Rule
import org.junit.Test

/**
 * Motion KEY FRAMES. Finding (Paparazzi 1.3.5): `snapshot(view, name, offsetMillis)` does NOT advance Compose
 * animations in a ComposeView (all offsets rendered identical frames), so each animated component exposes a pinned
 * time/position parameter that runs the SAME frame math as at runtime (BubuEnterFrame, splash clock, indicator
 * position, countdown fraction, SOS hold progress). Specs/durations/easings themselves are unit-tested (MotionSpecTest).
 */
class MotionFramesScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1400), theme = "android:Theme.Material.Light.NoActionBar")
    private fun snap(name: String, reduced: Boolean = false, content: @Composable () -> Unit) =
        paparazzi.snapshot(name) { BubuTheme { ProvideBubuMotion(reduced) { BubuBackground { content() } } } }

    @Composable private fun cards(t: Long?) = Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) { i -> BubuEnterItem(i, frameMs = t) { GlassCard(Modifier.fillMaxWidth().height(72.dp)) { Text("Card ${i + 1} — enter t", style = BubuType.label) } } }
    }

    @Test fun listEnterStagger() {
        listOf(0L, 120L, 250L, 400L, 600L).forEach { t -> snap("motion_enter_stagger_t$t") { cards(t) } }
        snap("motion_enter_stagger_reduced", reduced = true) { cards(null) }
    }

    @Test fun bottomBarIndicatorGlide() {
        val items = listOf(BubuNavItem("home", "Home", "home"), BubuNavItem("trips", "My Trips", "directions_car"), BubuNavItem("deliveries", "Deliveries", "local_shipping"), BubuNavItem("profile", "Profile", "person"))
        listOf(0f, 0.8f, 1.9f, 3.04f, 3f).forEachIndexed { i, pos -> snap("motion_bottom_bar_glide_f$i") { Column { Box(Modifier.height(40.dp)); BubuBottomBar(items, "profile", {}, indicatorOverride = pos) } } }
    }

    @Test fun countdownRing() {
        snap("motion_countdown_ring") {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CountdownRing(18, 18, textStyle = BubuType.labelMd); CountdownRing(9, 18, textStyle = BubuType.labelMd); CountdownRing(4, 18, textStyle = BubuType.labelMd)
            }
        }
    }

    @Test fun staticRenderShowsFinalState() {
        // Odometer / loading button / state content rendered statically = their settled state (no half frames in previews).
        snap("motion_static_amount_and_button") {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AnimatedAmount(950.0, "950 DZD", BubuType.price); BubuButton("Verify PIN", {}, loading = true); BubuButton("Verify PIN", {})
            }
        }
    }
}
