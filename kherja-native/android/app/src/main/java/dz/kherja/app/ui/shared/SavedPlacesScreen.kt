package dz.kherja.app.ui.shared

import androidx.compose.runtime.Composable
import androidx.navigation.compose.rememberNavController
import dz.kherja.app.ui.screens.passenger.glass.SavedPlacesScreenGlass
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel

/** Legacy entry point (older screenshot tests). The pre-Aqua Material list/dialog is gone: this is the Aqua glass screen. */
@Composable
fun SavedPlacesScreen(vm: SavedPlacesViewModel) = SavedPlacesScreenGlass(vm, rememberNavController())
