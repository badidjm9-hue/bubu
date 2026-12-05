package dz.kherja.app.ui.screens.passenger

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import dz.kherja.app.ui.viewmodel.FoodViewModel

// The pre-Aqua passenger screens (PassengerFlow, Parcel/Food/Goods/Negotiation/Offline screens) were DELETED.
// These two empty symbols only exist so that stale `import` lines in MainActivity.kt and DriverFlow.kt keep compiling;
// they draw nothing and are not referenced by any navigation. Delete this file after those imports are removed
// (requested in design/status/passenger_requests.md).
@Deprecated("Removed — use PassengerGlassFlow") @Suppress("UNUSED_PARAMETER") fun PassengerFlow() = Unit
@Deprecated("Removed — the courier food list lives in the driver glass flow") @Suppress("UNUSED_PARAMETER") @Composable fun CourierFoodOrdersScreen(vm: FoodViewModel, nav: NavController) = Unit
