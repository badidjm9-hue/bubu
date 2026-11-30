package dz.kherja.app.ui.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.SavedAddress
import dz.kherja.app.ui.theme.KherjaDestructiveTextButton
import dz.kherja.app.ui.theme.KherjaListRow
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.KherjaTextButton
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel

/** Saved places: add / edit / delete (GET/POST/PATCH/DELETE /users/me/addresses). */
@Composable
fun SavedPlacesScreen(vm: SavedPlacesViewModel) {
    val places by vm.places.collectAsState()
    val message by vm.message.collectAsState()
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavedAddress?>(null) }
    var label by remember { mutableStateOf("home") }
    var name by remember { mutableStateOf("") }
    var addressText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.refresh() }

    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.saved_places_title), style = MaterialTheme.typography.headlineSmall)
            if (places.isEmpty()) {
                Text(stringResource(R.string.saved_places_empty), color = Color.Gray)
            }
            message?.let {
                Text(
                    when (it) {
                        "saved" -> stringResource(R.string.saved_places_saved)
                        "deleted" -> stringResource(R.string.saved_places_deleted)
                        else -> it
                    },
                    color = Color.Gray
                )
            }
            KherjaPrimaryButton(
                text = stringResource(R.string.saved_places_add),
                onClick = {
                    editing = null
                    label = "home"
                    name = ""
                    addressText = ""
                    showForm = true
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
        }
        items(places) { place ->
            KherjaListRow(
                title = "${place.name ?: place.label} — ${place.addressText}",
                subtitle = place.label,
                icon = Icons.Filled.LocationOn,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                trailing = {
                    KherjaTextButton(
                        text = stringResource(R.string.saved_places_edit),
                        onClick = {
                            editing = place
                            label = place.label
                            name = place.name ?: ""
                            addressText = place.addressText
                            showForm = true
                        }
                    )
                    KherjaDestructiveTextButton(
                        text = stringResource(R.string.saved_places_delete),
                        onClick = { vm.delete(place) }
                    )
                }
            )
        }
    }

    if (showForm) {
        AlertDialog(
            onDismissRequest = { showForm = false },
            title = { Text(stringResource(if (editing == null) R.string.saved_places_add else R.string.saved_places_edit)) },
            text = {
                Column {
                    Row {
                        listOf("home" to R.string.saved_places_home, "work" to R.string.saved_places_work, "other" to R.string.saved_places_other).forEach { (value, labelRes) ->
                            FilterChip(
                                selected = label == value,
                                onClick = { label = value },
                                label = { Text(stringResource(labelRes)) },
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.auth_profile_name)) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                    OutlinedTextField(
                        value = addressText,
                        onValueChange = { addressText = it },
                        label = { Text(stringResource(R.string.saved_places_address)) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showForm = false
                        val target = editing
                        if (target == null) vm.add(label, name.ifBlank { null }, addressText)
                        else vm.update(target, name.ifBlank { null }, addressText)
                    },
                    enabled = addressText.isNotBlank()
                ) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showForm = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}
