package dz.kherja.app

import androidx.navigation.compose.rememberNavController
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.ui.screens.passenger.FoodCartScreen
import dz.kherja.app.ui.screens.passenger.FoodCheckoutScreen
import dz.kherja.app.ui.screens.passenger.RestaurantMenuScreen
import dz.kherja.app.ui.screens.passenger.RestaurantsScreen
import dz.kherja.app.ui.theme.KherjaTheme
import dz.kherja.app.ui.viewmodel.FoodMenuItem
import dz.kherja.app.ui.viewmodel.FoodRestaurant
import dz.kherja.app.ui.viewmodel.FoodViewModel
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi screenshot tests — food ordering (board Row 2/3).
 * Same rules as PassengerScreenshotTest: static data seeded
 * synchronously before the snapshot, KherjaTheme wrapper, virtual
 * time 0. The catalogue comes from the backend in production
 * (GET /restaurants); the tests seed the same board catalogue
 * synchronously with [FoodViewModel.seedCatalogue] because no
 * viewModelScope work runs at virtual time 0. Checkout places a real
 * food order (POST /food-orders) in production; the snapshot shows
 * the pre-place state, so no network is needed here.
 */
class FoodScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.Light.NoActionBar"
    )

    /** Board catalogue (Pizza House / Burger King / Sushi Zen). */
    private val boardCatalogue = listOf(
        FoodRestaurant(
            id = "pizza-house",
            name = "Pizza House",
            category = "Pizza",
            rating = 4.7,
            reviewsLabel = "12k",
            etaMinutes = 30,
            address = "Pizza House, Hydra, Algiers",
            deliveryFeeDzd = 150.0,
            items = listOf(
                FoodMenuItem("margherita", "Margherita", 460, "Tomato, mozzarella, basil"),
                FoodMenuItem("pepperoni", "Pepperoni", 520, "Tomato, mozzarella, pepperoni"),
                FoodMenuItem("coca-cola", "Coca Cola", 120, "33 cl, chilled"),
                FoodMenuItem("frites", "Frites", 150, "Crispy fries, salted")
            )
        ),
        FoodRestaurant(
            id = "burger-king",
            name = "Burger King",
            category = "Burgers",
            rating = 4.6,
            reviewsLabel = "9k",
            etaMinutes = 25,
            address = "Burger King, Bab Ezzouar, Algiers",
            deliveryFeeDzd = 150.0,
            items = listOf(
                FoodMenuItem("classic-burger", "Classic Burger", 480, "Beef, salad, tomato, sauce"),
                FoodMenuItem("cheese-burger", "Cheese Burger", 550, "Beef, cheddar, pickles"),
                FoodMenuItem("coca-cola", "Coca Cola", 120, "33 cl, chilled"),
                FoodMenuItem("frites", "Frites", 150, "Crispy fries, salted")
            )
        ),
        FoodRestaurant(
            id = "sushi-zen",
            name = "Sushi Zen",
            category = "Sushi",
            rating = 4.8,
            reviewsLabel = "5k",
            etaMinutes = 35,
            address = "Sushi Zen, Sidi Yahia, Algiers",
            deliveryFeeDzd = 150.0,
            items = listOf(
                FoodMenuItem("salmon-roll", "Salmon Roll", 650, "Salmon, avocado, rice, 8 pcs"),
                FoodMenuItem("california-roll", "California Roll", 580, "Crab, avocado, cucumber, 8 pcs"),
                FoodMenuItem("coca-cola", "Coca Cola", 120, "33 cl, chilled")
            )
        )
    )

    private fun foodVm() = FoodViewModel().also { it.seedCatalogue(boardCatalogue) }

    /** Restaurants — search + All/Pizza/Burgers/Sushi chips. */
    @Test
    fun food_restaurants() {
        val vm = foodVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                RestaurantsScreen(vm, rememberNavController())
            }
        }
    }

    /** Pizza House menu — Margherita 460, Pepperoni 520, Add to Cart. */
    @Test
    fun food_menu_pizza_house() {
        val vm = foodVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                RestaurantMenuScreen(vm, "pizza-house", rememberNavController())
            }
        }
    }

    /** Your Cart — Margherita 460 + Coca Cola 120, Total 580 DZD. */
    @Test
    fun food_cart() {
        val vm = foodVm().also {
            it.selectRestaurant("pizza-house")
            val menu = it.restaurant("pizza-house")!!.items
            it.addToCart(menu.first { item -> item.id == "margherita" })
            it.addToCart(menu.first { item -> item.id == "coca-cola" })
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                FoodCartScreen(vm, rememberNavController())
            }
        }
    }

    /** Checkout — order summary + cash, place a real food order. */
    @Test
    fun food_checkout() {
        val vm = foodVm().also {
            it.selectRestaurant("pizza-house")
            val menu = it.restaurant("pizza-house")!!.items
            it.addToCart(menu.first { item -> item.id == "margherita" })
        }
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                FoodCheckoutScreen(vm, rememberNavController())
            }
        }
    }
}
