package dz.kherja.app.glass

import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.screens.passenger.glass.NearbyDrivers
import org.junit.Assert.*
import org.junit.Test

class NearbyDriversLogicTest {
    @Test fun hidden_for_null_and_zero_only() {
        assertFalse(NearbyDrivers.shown(null)); assertFalse(NearbyDrivers.shown(0)); assertTrue(NearbyDrivers.shown(1))
    }
    @Test fun avatars_capped_at_five_and_plus_chip_only_above() {
        assertEquals(3, NearbyDrivers.avatars(3)); assertEquals(0, NearbyDrivers.extra(3))
        assertEquals(5, NearbyDrivers.avatars(5)); assertEquals(0, NearbyDrivers.extra(5))
        assertEquals(5, NearbyDrivers.avatars(7)); assertEquals(2, NearbyDrivers.extra(7))
        assertEquals(5, NearbyDrivers.avatars(12)); assertEquals(7, NearbyDrivers.extra(12))
    }
    @Test fun vehicle_param_matches_backend() {
        assertEquals("car", NearbyDrivers.apiVehicle(VehicleType.CAR)); assertEquals("motorcycle", NearbyDrivers.apiVehicle(VehicleType.MOTORCYCLE))
        assertEquals(20_000L, NearbyDrivers.POLL_MS)
    }
}
