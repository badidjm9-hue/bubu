package dz.kherja.app.ui.screens.passenger

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dz.kherja.app.R
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.PlaceField
import dz.kherja.app.data.model.PlaceSelection
import dz.kherja.app.data.model.SavedAddress
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.theme.BubuAppear
import dz.kherja.app.ui.theme.BubuLoadingState
import dz.kherja.app.ui.theme.BubuSearchBar
import dz.kherja.app.ui.theme.BubuToast
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaListRow
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.KherjaTextButton
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import kotlinx.coroutines.launch

private val locationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

/** The trip's two ends, each opening the picker, plus a swap button (Book Ride). */
@Composable
fun TripPlacesCard(
    pickup: Place,
    destination: Place,
    onPick: (PlaceField) -> Unit,
    onSwap: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
        KherjaListRow(
            title = pickup.displayName,
            subtitle = stringResource(R.string.ride_pickup),
            icon = Icons.Filled.MyLocation,
            onClick = { onPick(PlaceField.PICKUP) }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onSwap) {
                Icon(
                    Icons.Filled.SwapVert,
                    contentDescription = stringResource(R.string.picker_swap),
                    tint = RoyalBlue
                )
            }
        }
        KherjaListRow(
            title = destination.displayName,
            subtitle = stringResource(R.string.ride_destination),
            icon = Icons.Filled.LocationOn,
            onClick = { onPick(PlaceField.DESTINATION) }
        )
        if (PlaceSelection.isSamePlace(pickup, destination)) {
            Text(
                stringResource(R.string.picker_same_place),
                style = MaterialTheme.typography.bodySmall, color = Burgundy
            )
        } else if (!PlaceSelection.hasCoordinates(pickup) || !PlaceSelection.hasCoordinates(destination)) {
            Text(
                stringResource(R.string.picker_no_coordinates),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray
            )
        }
    }
}

/**
 * Pickup / destination selection. Sources are only real ones: a typed
 * address, the device position (pickup), the rider's saved places from the
 * server, and the app's reference places. There is no address search
 * service, so the search field filters the lists and offers the typed text.
 */
@Composable
fun LocationPickerScreen(
    field: PlaceField,
    vm: PassengerViewModel,
    savedPlacesVm: SavedPlacesViewModel,
    onManageSavedPlaces: () -> Unit,
    onClose: () -> Unit
) {
    val saved by savedPlacesVm.places.collectAsState()
    val savedFailed by savedPlacesVm.loadFailed.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var locating by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentLabel = stringResource(R.string.picker_current_location)

    LaunchedEffect(Unit) { savedPlacesVm.refresh() }

    fun choose(place: Place) {
        if (chosen) return // a double tap must not pop two screens
        if (vm.selectPlace(field, place)) {
            chosen = true
            onClose()
        } else {
            errorRes = R.string.picker_same_place
        }
    }

    fun locate() {
        if (locating) return
        errorRes = null
        locating = true
        // Scoped to this screen: leaving it cancels the request.
        scope.launch {
            val place = vm.currentLocationPlace(currentLabel)
            locating = false
            if (place != null) choose(place) else errorRes = R.string.picker_location_unavailable
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) locate() else errorRes = R.string.picker_location_denied
    }

    val typed = PlaceSelection.typedPlace(query)
    val savedMatches = saved.filter { PlaceSelection.matches(query, it.name, it.addressText) }
    val referenceMatches = Place.savedPlaces.filter {
        PlaceSelection.matches(query, it.placeName, it.addressText)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().screenBackground(),
        contentPadding = PaddingValues(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(CardGap)
    ) {
        item(key = "header") {
            Column {
                OfflineBanner()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.picker_back)
                        )
                    }
                    Text(
                        stringResource(
                            if (field == PlaceField.PICKUP) R.string.picker_pickup_title
                            else R.string.picker_destination_title
                        ),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                BubuSearchBar(
                    value = query,
                    onValueChange = { query = it; errorRes = null },
                    placeholder = stringResource(R.string.picker_search_hint),
                    modifier = Modifier.padding(top = 8.dp)
                )
                AnimatedVisibility(visible = errorRes != null) {
                    errorRes?.let {
                        BubuToast(stringResource(it), isError = true, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
        if (typed != null) {
            item(key = "typed") {
                KherjaListRow(
                    title = typed.addressText,
                    subtitle = stringResource(R.string.picker_use_typed),
                    icon = Icons.Filled.Edit,
                    onClick = { choose(typed) }
                )
            }
        }
        if (field == PlaceField.PICKUP) {
            item(key = "current") {
                if (locating) {
                    KherjaCard { BubuLoadingState(message = stringResource(R.string.picker_locating)) }
                } else {
                    BubuAppear(0) {
                        KherjaListRow(
                            title = currentLabel,
                            icon = Icons.Filled.MyLocation,
                            onClick = {
                                val granted = locationPermissions.any {
                                    ContextCompat.checkSelfPermission(context, it) ==
                                        PackageManager.PERMISSION_GRANTED
                                }
                                if (granted) locate() else permissionLauncher.launch(locationPermissions)
                            }
                        )
                    }
                }
            }
        }
        item(key = "savedHeader") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KherjaSectionHeader(
                    stringResource(R.string.saved_places_title),
                    modifier = Modifier.weight(1f)
                )
                KherjaTextButton(stringResource(R.string.picker_manage), onManageSavedPlaces)
            }
        }
        if (savedFailed) {
            item(key = "savedError") {
                Column {
                    Text(stringResource(R.string.picker_saved_failed), color = SecondaryGray)
                    KherjaTextButton(stringResource(R.string.ride_estimate_retry), savedPlacesVm::refresh)
                }
            }
        } else if (savedMatches.isEmpty()) {
            item(key = "savedEmpty") {
                Text(
                    stringResource(
                        if (saved.isEmpty()) R.string.saved_places_empty else R.string.picker_no_match
                    ),
                    color = SecondaryGray
                )
            }
        }
        items(savedMatches) { address: SavedAddress ->
            val place = PlaceSelection.fromSaved(address)
            KherjaListRow(
                title = place.displayName,
                subtitle = address.addressText,
                icon = when (address.label) {
                    "home" -> Icons.Filled.Home
                    "work" -> Icons.Filled.Work
                    else -> Icons.Filled.LocationOn
                },
                onClick = { choose(place) }
            )
        }
        if (referenceMatches.isNotEmpty()) {
            item(key = "referenceHeader") {
                HorizontalDivider(color = CardBorderGray)
                KherjaSectionHeader(stringResource(R.string.picker_suggested))
            }
            items(referenceMatches) { place ->
                KherjaListRow(
                    title = place.displayName,
                    subtitle = place.addressText,
                    icon = Icons.Filled.LocationOn,
                    onClick = { choose(place) }
                )
            }
        }
    }
}
