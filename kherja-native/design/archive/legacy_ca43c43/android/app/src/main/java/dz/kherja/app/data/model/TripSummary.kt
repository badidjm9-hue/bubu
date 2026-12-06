package dz.kherja.app.data.model

/** What the completion screen may show: only values the server actually sent. */
data class TripSummary(
    val fareDzd: Double,
    val distanceKm: Double?,
    val completedAt: String?
)

fun tripSummary(ride: RideRequest): TripSummary {
    // Without coordinates at both ends the server stores a default distance.
    val measured = PlaceSelection.hasCoordinates(ride.pickup) &&
        PlaceSelection.hasCoordinates(ride.dropoff)
    return TripSummary(
        fareDzd = ride.trip?.finalFareDzd ?: ride.fareDzd,
        distanceKm = ride.distanceKm?.takeIf { measured && it > 0 },
        completedAt = ride.trip?.completedAt?.takeIf { it.isNotBlank() }
    )
}
