package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.Place
import dz.kherja.app.ui.glass.BubuChoiceChip
import dz.kherja.app.ui.glass.BubuSpinner
import dz.kherja.app.ui.glass.BubuTextField
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassIconButton
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.NBTile
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.glass.Text
import kotlinx.coroutines.delay

/**
 * An address input that gives COORDINATES whenever it can: the passenger types, real geocoder suggestions appear under the
 * field, one tap selects one (name + coordinates). Typed text that is never matched is still accepted (the server then
 * prices an unknown distance and the UI says so). Shared by parcels, goods and the food delivery address.
 */
@Stable
class PlaceFieldController(initial: Place? = null) {
    var text by mutableStateOf(initial?.displayName.orEmpty())
        private set
    /** Selected place with coordinates (null while the text is free typing). */
    var place by mutableStateOf(initial?.takeIf { it.addressText.isNotBlank() })
        private set
    var results by mutableStateOf<List<Place>>(emptyList())
    var searching by mutableStateOf(false)

    fun onTyped(v: String) { text = v; place = null }
    fun select(p: Place) { place = p; text = p.displayName; results = emptyList() }
    /** Sets a value from outside (GPS, saved place) without triggering a search. */
    fun set(p: Place) = select(p)
    /** What to send: the selected place, else the typed text without coordinates, else null (empty). */
    fun resolved(): Place? = place ?: text.trim().takeIf { it.isNotEmpty() }?.let { Place(addressText = it) }
}

/** Remembers a [PlaceFieldController] and runs the debounced suggestion search for it (real geocoder results, nothing offline). */
@Composable
fun rememberPlaceField(initial: Place? = null, online: Boolean = true): PlaceFieldController {
    val ctx = LocalContext.current
    val c = remember { PlaceFieldController(initial) }
    LaunchedEffect(c.text, c.place, online) {
        val q = c.text.trim()
        c.results = emptyList()
        if (c.place != null || q.length < 2 || !online) { c.searching = false; return@LaunchedEffect }
        c.searching = true
        delay(350)
        c.results = PlaceSearch.search(ctx, q)
        c.searching = false
    }
    return c
}

@Composable
fun PlaceField(
    c: PlaceFieldController, label: String, placeholder: String, leadingIcon: String, modifier: Modifier = Modifier,
    error: String? = null, onMyLocation: (() -> Unit)? = null, myLocationDescription: String? = null, imeAction: ImeAction = ImeAction.Next,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BubuTextField(
            c.text, c::onTyped, label = label, placeholder = placeholder, leadingIcon = leadingIcon, error = error, minHeight = 56.dp,
            keyboardOptions = KeyboardOptions(imeAction = imeAction), keyboardActions = KeyboardActions.Default,
            trailing = if (onMyLocation != null) ({ GlassIconButton("my_location", onMyLocation, size = 48.dp, contentDescription = myLocationDescription) }) else null,
        )
        if (c.searching) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { BubuSpinner(size = 18.dp); Text(stringResource(R.string.rq_searching), style = BubuType.bodySm) }
        c.results.forEach { p -> PlaceSuggestionRow(p.displayName, p.addressText.takeIf { it != p.displayName }) { c.select(p) } }
    }
}

/** A row of one-tap saved places (Home / Work / …) that fill a [PlaceField]. */
@Composable
fun SavedPlaceChips(items: List<Pair<PlaceItem, Place>>, onPick: (Place) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (item, place) -> BubuChoiceChip(item.title, false, { onPick(place) }, icon = item.icon, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) }
    }
}

/** A white rounded suggestion row with a light-blue round pin tile (same look as the "Where to?" results). */
@Composable
private fun PlaceSuggestionRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).pressScale(onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        NBTile("location_on", BubuColor.LightBlue, BubuColor.Blue)
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = BubuType.bodySm.copy(fontSize = 13.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
