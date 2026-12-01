package dz.kherja.app.data.model

/** The passenger-facing stage of a ride, derived only from the server status. */
enum class RideStage { MATCHING, DRIVER_FOUND, DRIVER_ARRIVED, ON_TRIP, COMPLETED, CANCELLED, NO_DRIVER }

fun rideStage(status: RideStatus): RideStage = when (status) {
    // A counter-offer names a driver, but nobody is assigned until acceptance.
    RideStatus.SEARCHING, RideStatus.OFFERED, RideStatus.COUNTER_OFFERED -> RideStage.MATCHING
    RideStatus.ACCEPTED, RideStatus.MATCHED, RideStatus.DRIVER_EN_ROUTE -> RideStage.DRIVER_FOUND
    RideStatus.ARRIVED -> RideStage.DRIVER_ARRIVED
    RideStatus.IN_PROGRESS -> RideStage.ON_TRIP
    RideStatus.COMPLETED -> RideStage.COMPLETED
    RideStatus.CANCELLED -> RideStage.CANCELLED
    RideStatus.NO_DRIVER_FOUND -> RideStage.NO_DRIVER
}

/** Driver details reduced to what the server actually sent; blanks become null. */
data class DriverDetails(
    val name: String?,
    val vehicle: String?,
    val color: String?,
    val plate: String?,
    val rating: Double?,
    val ratingsCount: Int,
    val phone: String?,
    val latitude: Double?,
    val longitude: Double?
)

fun driverDetails(ride: RideRequest): DriverDetails? {
    val driver = ride.driver ?: return null
    fun String?.orNull() = this?.trim()?.takeIf { it.isNotEmpty() }
    val vehicle = driver.vehicle
    // Prefer the driver's last reported position, then the one on the trip.
    val position = listOf(
        driver.currentLatitude to driver.currentLongitude,
        ride.trip?.driverLatitude to ride.trip?.driverLongitude
    ).firstOrNull { it.first != null && it.second != null }
    return DriverDetails(
        name = driver.user?.fullName.orNull(),
        vehicle = listOfNotNull(vehicle?.make.orNull(), vehicle?.model.orNull())
            .joinToString(" ").orNull(),
        color = vehicle?.color.orNull(),
        plate = vehicle?.plateNumber.orNull(),
        // An unrated driver has no rating to show.
        rating = driver.averageRating.takeIf { driver.ratingsCount > 0 },
        ratingsCount = driver.ratingsCount,
        phone = driver.user?.phone.orNull(),
        latitude = position?.first,
        longitude = position?.second
    )
}
