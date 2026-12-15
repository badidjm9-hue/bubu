package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import dz.kherja.app.R
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.motion.bubuMotion
import dz.kherja.app.ui.glass.whiteGlass
import kotlinx.coroutines.delay

/** Pure rules of the "N drivers nearby" pill (unit-tested). The number is ALWAYS the server's count, never invented. */
object NearbyDrivers {
    const val POLL_MS = 20_000L
    const val MAX_AVATARS = 5
    const val RADIUS_KM = 5.0

    /** Show only a real, positive count. Null (error, offline, no location, not loaded) and 0 hide the pill. */
    fun shown(count: Int?): Boolean = count != null && count > 0
    fun avatars(count: Int): Int = count.coerceIn(0, MAX_AVATARS)
    /** The "+K" chip: only when more drivers exist than avatars drawn. */
    fun extra(count: Int): Int = (count - MAX_AVATARS).coerceAtLeast(0)
    fun apiVehicle(t: VehicleType): String = if (t == VehicleType.CAR) "car" else "motorcycle"
}

/**
 * Polls GET /drivers/nearby-count every [NearbyDrivers.POLL_MS] while the screen is RESUMED (cancelled when it is not),
 * for the selected vehicle, around the passenger's current location (else the last known one). Result is null (pill hidden)
 * when offline, with no location, or on any error: a stale number is never kept.
 */
@Composable
fun rememberNearbyDrivers(vehicle: VehicleType): State<Int?> {
    val c = rememberContainer()
    val online by rememberOnline()
    val owner = LocalLifecycleOwner.current
    val out = remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(vehicle, online) {
        out.value = null
        if (!online) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val loc = runCatching { c.locationService.requestCurrentLocation() }.getOrNull() ?: c.locationService.lastLocation.value
                out.value = if (loc == null) null else runCatching {
                    c.api.nearbyDriversCount(loc.latitude, loc.longitude, NearbyDrivers.RADIUS_KM, NearbyDrivers.apiVehicle(vehicle)).count
                }.getOrNull()
                delay(NearbyDrivers.POLL_MS)
            }
        }
    }
    return out
}

/**
 * Stage glass pill (`.gpill`) "N chauffeurs près de vous" with up to three overlapping dots (deep, electric, lilac). The number is
 * ALWAYS the server's count; draws nothing for a hidden count. Fades / settles in when the count changes.
 */
@Composable
fun NearbyDriversPill(count: Int?, vehicle: VehicleType, modifier: Modifier = Modifier) {
    if (count == null || !NearbyDrivers.shown(count)) return
    val text = pluralStringResource(R.plurals.nearby_drivers, count, count)
    val reduced = bubuMotion().reduced
    val a = remember { Animatable(1f) }
    LaunchedEffect(count) { if (!reduced) { a.snapTo(0f); a.animateTo(1f, tween(dz.kherja.app.ui.glass.motion.StageMotion.SHORT_MS, easing = dz.kherja.app.ui.glass.motion.StageMotion.EaseStage)) } }
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier.heightIn(min = 44.dp)
            .graphicsLayer { alpha = 0.35f + 0.65f * a.value; val s = 0.96f + 0.04f * a.value; scaleX = s; scaleY = s }
            .whiteGlass(shape)
            .semantics(mergeDescendants = true) { contentDescription = text }
            .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DotStack(count)
        Text(text, style = BubuType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = BubuColor.Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private val dotColors = listOf(BubuColor.StageDeep, BubuColor.Electric, BubuColor.Lilac)

/** Up to three overlapping 22 dp dots (one per real driver, max 3), white ring. */
@Composable
private fun DotStack(count: Int) {
    val n = count.coerceIn(1, 3)
    val d = 22.dp; val step = 14.dp
    Box(Modifier.size(width = d + step * (n - 1), height = d)) {
        for (i in 0 until n) Box(Modifier.offset(x = step * i).size(d).clip(CircleShape).background(dotColors[i]).border(2.dp, Color.White, CircleShape))
    }
}
