package dz.kherja.app.ui.shared

import androidx.compose.runtime.Composable
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.PaymentMethodsActions
import dz.kherja.app.ui.screens.passenger.glass.PaymentMethodsContent

/**
 * The pre-Aqua Settings / Support / Sync / Payment-methods / Notifications Material screens and the delete-account dialog
 * lived here; every route now uses the Aqua glass screens (see MainActivity outer NavHost and the passenger/driver glass
 * flows). Only this thin wrapper stays because older screenshot tests still call it.
 */
@Composable
fun PaymentMethodsScreen() = BubuTheme { PaymentMethodsContent(PaymentMethodsActions()) }
