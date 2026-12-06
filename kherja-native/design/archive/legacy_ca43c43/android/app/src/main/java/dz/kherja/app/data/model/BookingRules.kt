package dz.kherja.app.data.model

/** Why a ride cannot be booked. Each maps to a localised message in the UI. */
enum class BookingError { SAME_PLACE, MISSING_COORDINATES, NO_ESTIMATE, INVALID_FARE, REJECTED }

/**
 * Client-side booking preconditions. No pricing happens here: the server
 * computes the estimate and validates the proposed fare.
 */
object BookingRules {
    /**
     * The usable server estimate for [vehicleType]: it must carry a positive
     * fare computed from a known distance.
     */
    fun validEstimate(estimates: List<FareEstimate>, vehicleType: VehicleType): FareEstimate? =
        estimates.firstOrNull {
            it.vehicleType == vehicleType && it.fareDzd > 0 &&
                it.distanceKm != null && !it.distanceUnknown
        }

    /** Null when the ride may be sent to the server. */
    fun check(
        pickup: Place,
        destination: Place,
        estimate: FareEstimate?,
        proposedFare: Double?
    ): BookingError? = when {
        PlaceSelection.isSamePlace(pickup, destination) -> BookingError.SAME_PLACE
        !PlaceSelection.hasCoordinates(pickup) ||
            !PlaceSelection.hasCoordinates(destination) -> BookingError.MISSING_COORDINATES
        estimate == null -> BookingError.NO_ESTIMATE
        proposedFare != null && !(proposedFare > 0 && proposedFare.isFinite()) -> BookingError.INVALID_FARE
        else -> null
    }
}
