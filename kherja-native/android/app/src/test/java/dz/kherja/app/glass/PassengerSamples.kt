package dz.kherja.app.glass

import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuNavItem
import dz.kherja.app.ui.screens.passenger.glass.*

/** Deterministic sample states for the Paparazzi renders. NOT app data — only used by tests. */
object PassengerSamples {
    val route = RouteSummary("Hay Hydra", "Grande Poste", 5.2, 14)
    val driver = DriverInfo("Yassine Benali", 4.9, 2500, "Toyota Corolla", "00123-116-16", "+213555000111")
    val nav = listOf(
        BubuNavItem("home", "Home", "home"), BubuNavItem("trips", "My Trips", "directions_car"),
        BubuNavItem("deliveries", "Deliveries", "local_shipping"), BubuNavItem("profile", "Profile", "profile"),
    )
    val places = listOf(PlaceItem("1", "Home", "12 Rue Didouche Mourad, Alger", "home"), PlaceItem("2", "Work", "Hydra, Alger", "business"))
    val popular = listOf(PlaceItem("p1", "Grande Poste", "Grande Poste, Algiers"), PlaceItem("p2", "Aéroport Houari Boumediene", "Dar El Beïda, Alger"))
    val vehicle = VehicleType.CAR
}
