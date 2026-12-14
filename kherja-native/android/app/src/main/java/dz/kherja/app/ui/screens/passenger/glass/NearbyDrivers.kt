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
import androidx.compose.ui.graphics.Brush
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
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuOrb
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

/** White-glass pill "N chauffeurs à proximité" + up to 5 locally drawn silhouette avatars and a "+K" chip. Draws nothing for a hidden count. */
@Composable
fun NearbyDriversPill(count: Int?, vehicle: VehicleType, modifier: Modifier = Modifier) {
    if (count == null || !NearbyDrivers.shown(count)) return
    val text = pluralStringResource(R.plurals.nearby_drivers, count, count)
    val reduced = bubuMotion().reduced
    val a = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(count) {
        if (first) { first = false; if (!reduced) { a.snapTo(0f); a.animateTo(1f, tween(320)) } }
        else if (!reduced) { a.snapTo(0f); a.animateTo(1f, tween(280)) }
    }
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp)
            .graphicsLayer { alpha = 0.35f + 0.65f * a.value; val s = 0.96f + 0.04f * a.value; scaleX = s; scaleY = s }
            .whiteGlass(shape).background(Color.White.copy(alpha = 0.6f))
            .semantics(mergeDescendants = true) { contentDescription = text }
            .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BubuOrb(if (vehicle == VehicleType.CAR) "directions_car" else "two_wheeler", 36.dp)
        Text(text, style = BubuType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        AvatarStack(count)
    }
}

/** Overlapping violet silhouette circles (drawn locally, never photos) and the "+K" chip. */
@Composable
private fun AvatarStack(count: Int) {
    val n = NearbyDrivers.avatars(count); val extra = NearbyDrivers.extra(count)
    val d = 26.dp; val step = 18.dp
    val total = n + if (extra > 0) 1 else 0
    Box(Modifier.size(width = d + step * (total - 1), height = d)) {
        for (i in 0 until n) Silhouette(Modifier.offset(x = step * i).size(d), i)
        if (extra > 0) Box(
            Modifier.offset(x = step * n).size(d).clip(CircleShape).background(BubuColor.Navy).border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) { Text("+$extra", style = BubuType.status.copy(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold), maxLines = 1) }
    }
}

private val silhouetteTints = listOf(Color(0xFFE4DCFF), Color(0xFFD3C6FB), Color(0xFFEDE8FC), Color(0xFFC9BAF7), Color(0xFFDCD0FF))

@Composable
private fun Silhouette(modifier: Modifier, i: Int) {
    Box(
        modifier.clip(CircleShape).background(Brush.verticalGradient(listOf(Color.White, silhouetteTints[i % silhouetteTints.size]))).border(1.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.BottomCenter
    ) { BubuIcon("person", size = 18.dp, tint = BubuColor.Navy, filled = true, modifier = Modifier.padding(top = 3.dp)) }
}
