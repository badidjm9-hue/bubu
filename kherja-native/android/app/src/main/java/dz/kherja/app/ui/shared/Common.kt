package dz.kherja.app.ui.shared

import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverProfile
import dz.kherja.app.data.model.FareEstimate
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.ui.theme.BubuFur
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.KherjaAvatar
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaDestructiveButton
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.KherjaSecondaryButton
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.liquidGlassBackground
import dz.kherja.app.ui.theme.softCardShadow

/** Locale-aware DZD amount: grouping and digits follow the device locale,
 * with the "DA" suffix the product uses everywhere. Replaces the old
 * `"${amount} DA"` interpolation, which always rendered Latin digits with
 * no grouping (mirrors iOS `formatDZD`). */
fun formatDzd(amount: Double): String {
    val formatted = java.text.NumberFormat.getNumberInstance(java.util.Locale.getDefault())
        .format(amount.toLong())
    return "$formatted DA"
}

fun formatDzd(amount: Int): String = formatDzd(amount.toDouble())

/** Localised ride-status label (RideStatus -> R.string.ride_status_*).
 * The Activity screen used to show the raw enum name ("SEARCHING"). */
fun rideStatusLabelRes(status: RideStatus): Int = when (status) {
    RideStatus.SEARCHING -> R.string.ride_status_searching
    RideStatus.OFFERED -> R.string.ride_status_offered
    RideStatus.COUNTER_OFFERED -> R.string.ride_status_counter_offered
    RideStatus.ACCEPTED -> R.string.ride_status_accepted
    RideStatus.MATCHED -> R.string.ride_status_matched
    RideStatus.DRIVER_EN_ROUTE -> R.string.ride_status_driver_en_route
    RideStatus.ARRIVED -> R.string.ride_status_arrived
    RideStatus.IN_PROGRESS -> R.string.ride_status_in_progress
    RideStatus.COMPLETED -> R.string.ride_status_completed
    RideStatus.CANCELLED -> R.string.ride_status_cancelled
    RideStatus.NO_DRIVER_FOUND -> R.string.ride_status_no_driver_found
}

/** Localised parcel-stage label (existing parcel_stage_* keys). */
fun parcelStageLabelRes(stage: ParcelStage): Int = when (stage) {
    ParcelStage.CREATED -> R.string.parcel_stage_created
    ParcelStage.DRIVER_ASSIGNED -> R.string.parcel_stage_driver_assigned
    ParcelStage.PICKED_UP -> R.string.parcel_stage_picked_up
    ParcelStage.IN_TRANSIT -> R.string.parcel_stage_in_transit
    ParcelStage.AT_HUB -> R.string.parcel_stage_at_hub
    ParcelStage.OUT_FOR_DELIVERY -> R.string.parcel_stage_out_for_delivery
    ParcelStage.DELIVERED -> R.string.parcel_stage_delivered
}

/**
 * Goods-delivery status is a raw server string (created | searching |
 * matched | picked_up | in_transit | delivered | cancelled | failed).
 * Localised via the existing ride/parcel keys; null for unknown values so
 * callers show the raw string rather than hiding a new server status.
 */
fun goodsStatusLabelRes(status: String): Int? = when (status) {
    "created" -> R.string.parcel_stage_created
    "searching" -> R.string.ride_status_searching
    "matched" -> R.string.ride_status_matched
    "picked_up" -> R.string.parcel_stage_picked_up
    "in_transit" -> R.string.parcel_stage_in_transit
    "delivered" -> R.string.parcel_stage_delivered
    "cancelled" -> R.string.ride_status_cancelled
    "failed" -> R.string.goods_status_failed
    else -> null
}

/** Localised goods status text (falls back to the raw server string). */
@Composable
fun localizedGoodsStatus(status: String): String {
    val res = goodsStatusLabelRes(status)
    return if (res != null) stringResource(res) else status
}

/** Support-ticket status label (open | in_progress | resolved | closed). */
fun supportStatusLabelRes(status: String): Int? = when (status) {
    "open" -> R.string.support_status_open
    "in_progress" -> R.string.support_status_in_progress
    "resolved" -> R.string.support_status_resolved
    "closed" -> R.string.support_status_closed
    else -> null
}

/** Support-ticket category label (ride | parcel | payment | account | driver | other). */
fun supportCategoryLabelRes(category: String): Int? = when (category) {
    "ride" -> R.string.support_category_ride
    "parcel" -> R.string.support_category_parcel
    "payment" -> R.string.support_category_payment
    "account" -> R.string.support_category_account
    "driver" -> R.string.support_category_driver
    "other" -> R.string.support_category_other
    else -> null
}

/**
 * Locale-aware date: ISO 8601 / yyyy-MM-dd wire strings rendered with
 * `DateTimeFormatter.ofLocalizedDate(Time)` in the device locale
 * (ar-DZ / fr-DZ / en). No hardcoded `dd/MM/yyyy` anywhere.
 * Unparseable input is returned unchanged rather than hidden.
 */
fun formatIsoDate(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    val locale = java.util.Locale.getDefault()
    try {
        val instant = java.time.Instant.parse(raw)
        return java.time.format.DateTimeFormatter
            .ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT)
            .withLocale(locale).withZone(java.time.ZoneId.systemDefault()).format(instant)
    } catch (e: Exception) {
        // Not a full instant — try a plain date.
    }
    return try {
        val date = java.time.LocalDate.parse(raw)
        java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
            .withLocale(locale).format(date)
    } catch (e: Exception) {
        raw
    }
}

/**
 * Primary BUBU button (mirrors iOS kherjaPrimaryButton). Kept for every
 * existing caller; the style now comes from the design system (14 dp
 * corners, semibold 15 sp label, min 48 dp). `isDestructive` keeps the
 * burgundy fill for genuinely destructive confirms.
 */
@Composable
fun KherjaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDestructive: Boolean = false
) {
    if (isDestructive) {
        KherjaDestructiveButton(text, onClick, modifier, enabled)
    } else {
        KherjaPrimaryButton(text, onClick, modifier, enabled)
    }
}

/** Honest sync-state badge (mirrors iOS SyncStateBadge): 6 dp status dot
 * before the label. Colours/labels unchanged. */
@Composable
fun SyncStateBadge(state: SyncState, modifier: Modifier = Modifier) {
    val labelRes = when (state) {
        SyncState.AVAILABLE_OFFLINE -> R.string.sync_available_offline
        SyncState.PENDING_SYNC -> R.string.sync_pending
        SyncState.CONFIRMED_ONLINE -> R.string.sync_confirmed
        SyncState.SYNC_FAILED -> R.string.sync_failed
    }
    val color = when (state) {
        SyncState.AVAILABLE_OFFLINE -> Color.Gray
        SyncState.PENDING_SYNC -> Color(0xFFED8A00)
        SyncState.CONFIRMED_ONLINE -> Color(0xFF15803D)
        SyncState.SYNC_FAILED -> Burgundy
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(color)
        )
        Text(
            text = stringResource(labelRes),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

@Composable
fun PlaceCard(label: String, place: Place, modifier: Modifier = Modifier) {
    KherjaCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(LightGray, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                Text(place.displayName, style = MaterialTheme.typography.titleMedium)
                Text(place.addressText, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
        }
    }
}

@Composable
fun FareCard(estimate: FareEstimate, offlineEstimate: Boolean = false) {
    KherjaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(
                    "${formatDzd(estimate.fareDzd)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "${estimate.distanceKm?.let { "%.1f km".format(it) } ?: ""} · ${estimate.etaMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (offlineEstimate) SyncStateBadge(SyncState.AVAILABLE_OFFLINE)
        }
    }
}

/**
 * Driver card, matching reference screen 3: avatar + name + ★ rating +
 * vehicle/plate, and (when the ride carries one) the ETA as a big bold
 * royal-blue "N min" with a small car glyph — the real
 * `RideRequest.etaMinutes`, never an invented value.
 */
@Composable
fun DriverCard(driver: DriverProfile, etaMinutes: Int? = null) {
    KherjaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KherjaAvatar(driver.user?.fullName ?: "—")
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(driver.user?.fullName ?: "—", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${driver.vehicle?.displayName ?: ""} · ${driver.vehicle?.plateNumber ?: ""}",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
                // stringResource is @Composable: read it before the
                // (non-composable) semantics lambda.
                val ratingLabel = stringResource(R.string.rating_rated_label, "%.1f".format(driver.averageRating))
                Text(
                    "★ ${"%.1f".format(driver.averageRating)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = RoyalBlue,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics {
                        contentDescription = ratingLabel
                    }
                )
            }
        }
        if (etaMinutes != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_eta), style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    Text(
                        "$etaMinutes min",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(LightGray, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsCar,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Reads the Google Maps API key from the manifest meta-data
 * (`com.google.android.geo.API_KEY`). Returns false when the meta-data is
 * absent or still the placeholder — the key must come from the user (see
 * android/README.md "Maps"); it is never invented or committed.
 */
fun hasGoogleMapsApiKey(context: android.content.Context): Boolean {
    return try {
        val info = context.packageManager.getApplicationInfo(
            context.packageName, PackageManager.GET_META_DATA
        )
        val key = info.metaData?.getString("com.google.android.geo.API_KEY")
        !key.isNullOrBlank() && key != "YOUR_GOOGLE_MAPS_API_KEY"
    } catch (e: Exception) {
        false
    }
}

/**
 * Live Google Map (Maps Compose), guarded by the API key: when no real key
 * is configured it falls back to [MapPlaceholder] (the drawn Algiers route)
 * instead of showing a blank/error map. Pickup/dropoff/driver markers are
 * shown when supplied.
 */
@Composable
fun KherjaMap(
    modifier: Modifier = Modifier,
    pickup: Place? = null,
    dropoff: Place? = null,
    driverLatitude: Double? = null,
    driverLongitude: Double? = null
) {
    val context = LocalContext.current
    val hasKey = remember { hasGoogleMapsApiKey(context) }
    if (!hasKey) {
        MapPlaceholder(modifier)
        return
    }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(36.7538, 3.0588), 12f)
    }
    GoogleMap(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(12.dp))
            .softCardShadow(),
        cameraPositionState = cameraPositionState
    ) {
        pickup?.latitude?.let { lat ->
            pickup.longitude?.let { lng ->
                Marker(state = MarkerState(LatLng(lat, lng)), title = pickup.displayName)
            }
        }
        dropoff?.latitude?.let { lat ->
            dropoff.longitude?.let { lng ->
                Marker(state = MarkerState(LatLng(lat, lng)), title = dropoff.displayName)
            }
        }
        if (driverLatitude != null && driverLongitude != null) {
            // Glides between CONSECUTIVE server positions only (MarkerInterpolator); never extrapolates.
            val reduced = dz.kherja.app.ui.glass.motion.LocalReduceMotion.current
            val interp = remember { dz.kherja.app.ui.glass.motion.MarkerInterpolator() }
            val markerState = remember { MarkerState(LatLng(driverLatitude, driverLongitude)) }
            LaunchedEffect(driverLatitude, driverLongitude) {
                val received = System.currentTimeMillis()
                interp.push(dz.kherja.app.ui.glass.motion.MarkerInterpolator.Fix(driverLatitude, driverLongitude, received))
                if (reduced) { markerState.position = LatLng(driverLatitude, driverLongitude); return@LaunchedEffect }
                while (true) {
                    val p = interp.positionAt(System.currentTimeMillis(), received) ?: break
                    markerState.position = LatLng(p.lat, p.lng)
                    if (p.lat == driverLatitude && p.lng == driverLongitude) break
                    kotlinx.coroutines.delay(16)
                }
            }
            Marker(state = markerState)
        }
    }
    // Camera easing: follow the newest real driver fix with a short eased camera move (surface-in duration).
    if (driverLatitude != null && driverLongitude != null) {
        val reduced = dz.kherja.app.ui.glass.motion.LocalReduceMotion.current
        LaunchedEffect(driverLatitude, driverLongitude) {
            val update = com.google.android.gms.maps.CameraUpdateFactory.newLatLng(LatLng(driverLatitude, driverLongitude))
            try { if (reduced) cameraPositionState.move(update) else cameraPositionState.animate(update, dz.kherja.app.ui.glass.motion.BubuMotionTokens.SURFACE_IN_MS * 3) } catch (_: Exception) { }
        }
    }
}

/**
 * Illustrated placeholder map (mirrors iOS MapPlaceholderView): a styled
 * Algiers region — light-grey base, faint street grid, block shapes and
 * the drawn Hay Hydra → Grande Poste route with a royal-blue pickup pin
 * and a burgundy destination pin. A live Google Map replaces this once a
 * Maps API key is added (see README.md "Maps"). The honest note stays as
 * a small grey caption UNDER the map, not a confession inside it.
 *
 * Layout follows prototype P-12: the map carries two floating glass
 * labels — "Hydra" at the pickup end (top-start, royal blue) and
 * "Grande Poste" at the destination end (bottom-end, burgundy) — and a
 * soft blue bay tint in the top-right corner, as on the prototype map.
 * The labels name the route's fixed endpoints; they do not claim the
 * map is cached or live.
 */
@Composable
fun MapPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFEEF1F6))
            .softCardShadow()
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // The bay: soft blue wash in the top-right corner, as on the
            // prototype map (Algiers waterfront).
            drawOval(
                color = BubuFur.copy(alpha = 0.30f),
                topLeft = Offset(w * 0.62f, -h * 0.28f),
                size = Size(w * 0.62f, h * 0.62f)
            )
            // City blocks: soft rectangles between the streets.
            val blockColor = Color(0xFFE2E8F0)
            drawRoundRect(
                color = blockColor,
                topLeft = Offset(w * 0.06f, h * 0.08f),
                size = Size(w * 0.20f, h * 0.22f),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawRoundRect(
                color = blockColor,
                topLeft = Offset(w * 0.62f, h * 0.06f),
                size = Size(w * 0.30f, h * 0.18f),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawRoundRect(
                color = blockColor,
                topLeft = Offset(w * 0.38f, h * 0.62f),
                size = Size(w * 0.24f, h * 0.28f),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawRoundRect(
                color = blockColor,
                topLeft = Offset(w * 0.70f, h * 0.58f),
                size = Size(w * 0.22f, h * 0.30f),
                cornerRadius = CornerRadius(10f, 10f)
            )
            // Faint street grid (white streets on the grey base).
            val streetColor = Color.White
            listOf(0.15f, 0.35f, 0.55f, 0.75f, 0.90f).forEach { x ->
                drawLine(streetColor, Offset(w * x, 0f), Offset(w * x, h), strokeWidth = 4f)
            }
            listOf(0.20f, 0.42f, 0.62f, 0.82f).forEach { y ->
                drawLine(streetColor, Offset(0f, h * y), Offset(w, h * y), strokeWidth = 4f)
            }
            // Two diagonal avenues.
            val avenueColor = Color(0xFFDDE3EC)
            drawLine(avenueColor, Offset(0f, h * 0.85f), Offset(w, h * 0.15f), strokeWidth = 6f)
            drawLine(avenueColor, Offset(0f, h * 0.25f), Offset(w, h * 0.95f), strokeWidth = 6f)
            // Hay Hydra → Grande Poste route: white casing + royal-blue line.
            // Pickup sits top-left and the destination bottom-right, as on
            // the prototype map (P-12), so the floating labels sit over
            // their own pins.
            val path = Path().apply {
                moveTo(w * 0.18f, h * 0.28f)
                cubicTo(w * 0.35f, h * 0.65f, w * 0.55f, h * 0.25f, w * 0.82f, h * 0.72f)
            }
            drawPath(path, color = Color.White, style = Stroke(width = 10f))
            drawPath(path, color = RoyalBlue, style = Stroke(width = 6f))
            // Pickup pin (royal blue) and destination pin (burgundy).
            drawCircle(color = RoyalBlue, radius = 14f, center = Offset(w * 0.18f, h * 0.28f))
            drawCircle(color = Color.White, radius = 6f, center = Offset(w * 0.18f, h * 0.28f))
            drawCircle(color = Burgundy, radius = 14f, center = Offset(w * 0.82f, h * 0.72f))
            drawCircle(color = Color.White, radius = 6f, center = Offset(w * 0.82f, h * 0.72f))
        }
        // (the fixed "Hydra" / "Grande Poste" labels were fabricated place names — removed)
        Text(
            text = stringResource(R.string.map_placeholder),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .liquidGlassBackground(corner = 8.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
    Text(
        text = stringResource(R.string.map_placeholder_note),
        style = MaterialTheme.typography.labelSmall,
        color = Color.Gray,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/** Section title used across screens. */
@Composable
fun SectionTitle(text: String) {
    KherjaSectionHeader(text)
}

/**
 * Emergency SOS + share-trip row (shown on the active trip).
 * SOS opens the dialler for the police emergency number (1548) — it dials,
 * it does not place the call silently, so no CALL_PHONE permission is
 * needed. Share trip sends the route, driver and fare as plain text via
 * the system share sheet, with a Google Maps link for the pickup.
 */
@Composable
fun SosShareRow(ride: RideRequest?) {
    val context = LocalContext.current
    Row(modifier = Modifier.fillMaxWidth()) {
        KherjaSecondaryButton(
            text = stringResource(R.string.safety_sos),
            onClick = {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:1548"))
                context.startActivity(intent)
            },
            modifier = Modifier.weight(1f).padding(end = 4.dp),
            borderColor = Burgundy,
            textColor = Burgundy
        )
        KherjaSecondaryButton(
            text = stringResource(R.string.safety_share_trip),
            onClick = {
                val text = if (ride != null) {
                    context.getString(
                        R.string.safety_share_text,
                        ride.pickup.displayName,
                        ride.dropoff.displayName,
                        ride.driver?.user?.fullName ?: "—",
                        ride.driver?.vehicle?.displayName ?: "—",
                        ride.fareDzd.toInt()
                    ) + " https://maps.google.com/?q=" +
                        (ride.pickup.latitude ?: 36.745).toString() + "," +
                        (ride.pickup.longitude ?: 3.035).toString()
                } else {
                    "BUBU"
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(intent, context.getString(R.string.safety_share_trip)))
            },
            modifier = Modifier.weight(1f).padding(start = 4.dp)
        )
    }
    Text(
        stringResource(R.string.safety_sos_note),
        style = MaterialTheme.typography.bodySmall, color = Color.Gray,
        modifier = Modifier.padding(top = 4.dp)
    )
}
