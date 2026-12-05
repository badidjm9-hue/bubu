package dz.kherja.app.ui.screens.passenger.glass

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dz.kherja.app.AppContainer
import dz.kherja.app.KherjaApp
import dz.kherja.app.data.model.DriverProfile
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.TripStatus

/** The app container (repositories, network monitor, database) for wiring composables. */
@Composable
fun rememberContainer(): AppContainer {
    val ctx = LocalContext.current
    return remember { (ctx.applicationContext as KherjaApp).container }
}

/** Live connectivity (true = online). */
@Composable
fun rememberOnline(): State<Boolean> = rememberContainer().networkMonitor.isOnline.collectAsState()

fun shareText(context: Context, text: String, chooserTitle: String) {
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun dialPhone(context: Context, phone: String?) {
    if (phone.isNullOrBlank()) return
    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun smsPhone(context: Context, phone: String?, body: String? = null) {
    val uri = Uri.parse("smsto:${phone.orEmpty()}")
    val i = Intent(Intent.ACTION_SENDTO, uri).apply { if (body != null) putExtra("sms_body", body) }
    context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Pure ride-state → UI-phase logic (unit-tested). The trip's own status wins over the ride's when present. */
object TripLogic {
    fun phaseOf(ride: RideRequest): TripPhase {
        val ts = ride.trip?.status
        if (ts != null) return when (ts) {
            TripStatus.MATCHED -> TripPhase.FOUND
            TripStatus.DRIVER_EN_ROUTE -> TripPhase.APPROACHING
            TripStatus.ARRIVED -> TripPhase.ARRIVED
            TripStatus.IN_PROGRESS -> TripPhase.STARTED
            TripStatus.COMPLETED -> TripPhase.COMPLETED
            TripStatus.CANCELLED -> TripPhase.CANCELLED
        }
        return when (ride.status) {
            RideStatus.ACCEPTED, RideStatus.MATCHED -> TripPhase.FOUND
            RideStatus.DRIVER_EN_ROUTE -> TripPhase.APPROACHING
            RideStatus.ARRIVED -> TripPhase.ARRIVED
            RideStatus.IN_PROGRESS -> TripPhase.STARTED
            RideStatus.COMPLETED -> TripPhase.COMPLETED
            RideStatus.CANCELLED, RideStatus.NO_DRIVER_FOUND -> TripPhase.CANCELLED
            else -> TripPhase.FOUND
        }
    }

    /** Stage-based progress (0..1). Not GPS: the driver's live position is not part of the ride payload. */
    fun progress(phase: TripPhase, etaMinutes: Int?, tripDurationMinutes: Int?): Float = when (phase) {
        TripPhase.FOUND -> 0.08f
        TripPhase.APPROACHING -> 0.4f
        TripPhase.ARRIVED -> 1f
        TripPhase.STARTED -> if (etaMinutes != null && tripDurationMinutes != null && tripDurationMinutes > 0)
            (1f - etaMinutes.toFloat() / tripDurationMinutes).coerceIn(0.1f, 0.95f) else 0.5f
        TripPhase.COMPLETED -> 1f
        TripPhase.CANCELLED -> 0f
    }

    fun driverInfo(d: DriverProfile?): DriverInfo? = d?.let {
        DriverInfo(
            name = it.user?.fullName ?: "", rating = it.averageRating, trips = it.totalTrips,
            vehicle = it.vehicle?.let { v -> listOfNotNull(v.make, v.model).joinToString(" ").ifBlank { null } },
            plate = it.vehicle?.plateNumber, phone = it.user?.phone
        )
    }
}

/** Maps the backend negotiation threads (one per driver) to the offer cards. Pure, unit-tested. */
object OfferMapping {
    fun parseExpiryMillis(iso: String?): Long? = iso?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }

    /** UI status: pending (open) | accepted | rejected | expired | closed_other | withdrawn. */
    fun uiStatus(status: String): String = when (status) {
        "pending", "countered", "driver_accepted" -> "pending"
        "accepted" -> "accepted"
        "rejected" -> "rejected"
        "expired" -> "expired"
        "closed_other_selected" -> "closed_other"
        else -> "withdrawn" // closed_ride_cancelled and anything unknown
    }

    fun toItem(t: dz.kherja.app.data.model.PassengerOfferThread, nowMillis: Long, busy: Boolean): OfferItem {
        val exp = parseExpiryMillis(t.expiresAt)
        val left = exp?.let { ((it - nowMillis) / 1000L).toInt().coerceAtLeast(0) }
        var ui = uiStatus(t.status)
        if (ui == "pending" && left != null && left <= 0) ui = "expired"
        val actor = if (t.status == "driver_accepted") "driver" else t.lastActor
        return OfferItem(
            id = t.id, priceDzd = t.currentFareDzd, isCounter = t.events.size > 1 || t.lastActor == "passenger",
            driverName = t.driver?.fullName, rating = t.driver?.averageRating, vehicle = t.driver?.vehicleLabel,
            lastActor = actor, status = ui, expiresInSeconds = if (ui == "pending") left else null, busy = busy, etaMinutes = t.etaMinutes ?: t.etaMin,
        )
    }
}
